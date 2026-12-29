from __future__ import annotations

import json
import tempfile
import threading
import unittest
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from windows_companion.config import CompanionConfig
from windows_companion.server import create_companion_server


def _http_json(url: str, method: str = "GET", token: str = "", body: dict | None = None) -> tuple[int, dict]:
    headers = {}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    data = None
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    req = Request(url, data=data, headers=headers, method=method)
    try:
        with urlopen(req, timeout=5) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except HTTPError as err:
        return err.code, json.loads(err.read().decode("utf-8"))


class TestWindowsCompanion(unittest.TestCase):
    def setUp(self) -> None:
        self.tmpdir = tempfile.TemporaryDirectory()
        self.workspace = Path(self.tmpdir.name) / "workspace"
        self.workspace.mkdir(parents=True, exist_ok=True)
        (self.workspace / "notes.txt").write_text("AM AI companion note", encoding="utf-8")
        self.token = "test_secret_token_1234567890"
        cfg = CompanionConfig(host="127.0.0.1", port=0, auth_token=self.token, workspace_root=self.workspace)
        self.server = create_companion_server(cfg)
        self.port = self.server.server_address[1]
        self.base_url = f"http://127.0.0.1:{self.port}"
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)
        self.tmpdir.cleanup()

    def test_health_and_fail_closed_auth(self) -> None:
        status, health = _http_json(f"{self.base_url}/health")
        self.assertEqual(status, 200)
        self.assertTrue(health["authConfigured"])

        status, err = _http_json(f"{self.base_url}/api/v1/pc/telemetry")
        self.assertEqual(status, 401)
        self.assertEqual(err["code"], "UNAUTHORIZED")

        status, err = _http_json(f"{self.base_url}/api/v1/pc/telemetry", token="wrong_token")
        self.assertEqual(status, 401)

        status, telemetry = _http_json(f"{self.base_url}/api/v1/pc/telemetry", token=self.token)
        self.assertEqual(status, 200)
        self.assertIn("storage", telemetry)
        self.assertIn("cpu", telemetry)

    def test_unconfigured_token_returns_503(self) -> None:
        cfg = CompanionConfig(host="127.0.0.1", port=0, auth_token="", workspace_root=self.workspace)
        srv = create_companion_server(cfg)
        t = threading.Thread(target=srv.serve_forever, daemon=True)
        t.start()
        try:
            url = f"http://127.0.0.1:{srv.server_address[1]}/api/v1/pc/telemetry"
            status, body = _http_json(url, token="anything")
            self.assertEqual(status, 503)
            self.assertEqual(body["code"], "AUTH_TOKEN_NOT_CONFIGURED")
        finally:
            srv.shutdown()
            srv.server_close()
            t.join(timeout=2)

    def test_file_confinement_blocks_traversal_and_searches_inside_workspace(self) -> None:
        status, body = _http_json(f"{self.base_url}/api/v1/pc/files?dir=../../etc", token=self.token)
        self.assertEqual(status, 403)
        self.assertEqual(body["code"], "PATH_TRAVERSAL_BLOCKED")

        status, listed = _http_json(f"{self.base_url}/api/v1/pc/files", token=self.token)
        self.assertEqual(status, 200)
        self.assertEqual(len(listed["entries"]), 1)
        self.assertEqual(listed["entries"][0]["name"], "notes.txt")

        status, found = _http_json(
            f"{self.base_url}/api/v1/pc/files/search",
            method="POST",
            token=self.token,
            body={"query": "notes"},
        )
        self.assertEqual(status, 200)
        self.assertEqual(len(found["matches"]), 1)

    def test_allowlist_and_unsafe_url_guards(self) -> None:
        status, body = _http_json(
            f"{self.base_url}/api/v1/pc/apps/launch",
            method="POST",
            token=self.token,
            body={"app": "powershell_evil"},
        )
        self.assertEqual(status, 403)
        self.assertEqual(body["code"], "APP_NOT_ALLOWLISTED")

        status, bad_url = _http_json(
            f"{self.base_url}/api/v1/pc/browser/open",
            method="POST",
            token=self.token,
            body={"url": "file:///etc/passwd"},
        )
        self.assertEqual(status, 400)
        self.assertEqual(bad_url["code"], "UNSAFE_URL")

    def test_two_step_confirmation_required_for_delete_and_shutdown(self) -> None:
        # Request delete
        status, req = _http_json(
            f"{self.base_url}/api/v1/pc/destructive/request",
            method="POST",
            token=self.token,
            body={"action": "delete_file", "params": {"path": "notes.txt"}},
        )
        self.assertEqual(status, 200)
        self.assertTrue(req["requiresConfirmation"])
        self.assertTrue((self.workspace / "notes.txt").exists())

        # Cancel leaves file untouched
        status, cancel = _http_json(
            f"{self.base_url}/api/v1/pc/confirm",
            method="POST",
            token=self.token,
            body={"confirmationId": req["confirmationId"], "approved": False},
        )
        self.assertEqual(status, 200)
        self.assertFalse(cancel["executed"])
        self.assertTrue((self.workspace / "notes.txt").exists())

        # Request again and approve
        _, req2 = _http_json(
            f"{self.base_url}/api/v1/pc/destructive/request",
            method="POST",
            token=self.token,
            body={"action": "delete_file", "params": {"path": "notes.txt"}},
        )
        status, done = _http_json(
            f"{self.base_url}/api/v1/pc/confirm",
            method="POST",
            token=self.token,
            body={"confirmationId": req2["confirmationId"], "approved": True},
        )
        self.assertEqual(status, 200)
        self.assertTrue(done["executed"])
        self.assertFalse((self.workspace / "notes.txt").exists())

        # Shutdown stays blocked by host policy
        _, shut_req = _http_json(
            f"{self.base_url}/api/v1/pc/destructive/request",
            method="POST",
            token=self.token,
            body={"action": "shutdown"},
        )
        status, shut_res = _http_json(
            f"{self.base_url}/api/v1/pc/confirm",
            method="POST",
            token=self.token,
            body={"confirmationId": shut_req["confirmationId"], "approved": True},
        )
        self.assertEqual(status, 200)
        self.assertFalse(shut_res["executed"])

    def test_emergency_lock_blocks_remote_commands(self) -> None:
        status, lock = _http_json(
            f"{self.base_url}/api/v1/pc/emergency-lock",
            method="POST",
            token=self.token,
            body={"locked": True},
        )
        self.assertEqual(status, 200)
        self.assertTrue(lock["emergencyLocked"])

        status, err = _http_json(f"{self.base_url}/api/v1/pc/files", token=self.token)
        self.assertEqual(status, 423)
        self.assertEqual(err["code"], "EMERGENCY_LOCKED")


if __name__ == "__main__":
    unittest.main()
