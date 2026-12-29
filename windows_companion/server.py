"""Authenticated HTTP server for the AM AI Windows PC Companion."""

from __future__ import annotations

import hmac
import json
import platform
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any
from urllib.parse import parse_qs, urlparse

from windows_companion.actions import CompanionActionError, CompanionController
from windows_companion.config import CompanionConfig
from windows_companion.telemetry import collect_telemetry


def _is_token_valid(expected: str, auth_header: str) -> bool:
    if not expected:
        return False
    prefix = "Bearer "
    if not auth_header.startswith(prefix):
        return False
    provided = auth_header[len(prefix) :].strip()
    if not provided:
        return False
    return hmac.compare_digest(expected.encode("utf-8"), provided.encode("utf-8"))


def create_companion_server(config: CompanionConfig) -> ThreadingHTTPServer:
    controller = CompanionController(config)

    class CompanionHandler(BaseHTTPRequestHandler):
        def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
            return  # Suppress raw HTTP stderr logs (never risk logging headers)

        def _send_json(self, status_code: int, payload: dict[str, Any]) -> None:
            body = json.dumps(payload).encode("utf-8")
            self.send_response(status_code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            origin = self.headers.get("Origin", "")
            if origin and origin in config.allowed_origins:
                self.send_header("Access-Control-Allow-Origin", origin)
                self.send_header("Vary", "Origin")
            self.send_header("Access-Control-Allow-Headers", "Authorization, Content-Type")
            self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            self.end_headers()
            self.wfile.write(body)

        def _require_auth(self) -> bool:
            if not config.auth_token:
                self._send_json(
                    503,
                    {
                        "code": "AUTH_TOKEN_NOT_CONFIGURED",
                        "error": "Set AM_COMPANION_TOKEN before enabling remote commands.",
                    },
                )
                return False
            header = self.headers.get("Authorization", "")
            if not _is_token_valid(config.auth_token, header):
                controller.record_audit("auth", "DENIED", self.path)
                self._send_json(401, {"code": "UNAUTHORIZED", "error": "Invalid or missing bearer token."})
                return False
            return True

        def _read_json(self) -> dict[str, Any]:
            try:
                content_len = int(self.headers.get("Content-Length", "0"))
            except ValueError as exc:
                raise CompanionActionError("Invalid Content-Length header.", 400, "BAD_CONTENT_LENGTH") from exc
            if content_len < 0 or content_len > config.max_body_bytes:
                raise CompanionActionError("Request body too large.", 413, "PAYLOAD_TOO_LARGE")
            if content_len == 0:
                return {}
            raw = self.rfile.read(content_len)
            try:
                parsed = json.loads(raw.decode("utf-8"))
            except Exception as exc:
                raise CompanionActionError("Invalid JSON body.", 400, "BAD_JSON") from exc
            if not isinstance(parsed, dict):
                raise CompanionActionError("JSON payload must be an object.", 400, "BAD_JSON")
            return parsed

        def do_OPTIONS(self) -> None:  # noqa: N802
            self.send_response(204)
            origin = self.headers.get("Origin", "")
            if origin and origin in config.allowed_origins:
                self.send_header("Access-Control-Allow-Origin", origin)
                self.send_header("Vary", "Origin")
            self.send_header("Access-Control-Allow-Headers", "Authorization, Content-Type")
            self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            self.end_headers()

        def do_GET(self) -> None:  # noqa: N802
            parsed = urlparse(self.path)
            if parsed.path == "/health":
                self._send_json(
                    200,
                    {
                        "service": "am-ai-windows-companion",
                        "version": "1.0.0",
                        "platform": platform.system(),
                        "authConfigured": bool(config.auth_token),
                        "allowlistedApps": sorted(config.allowlisted_apps.keys()),
                        "systemPowerEnabled": bool(config.allow_system_power),
                    },
                )
                return

            if not self._require_auth():
                return

            try:
                if parsed.path == "/api/v1/pc/telemetry":
                    self._send_json(200, collect_telemetry(str(controller.workspace_root)))
                elif parsed.path == "/api/v1/pc/files":
                    qs = parse_qs(parsed.query)
                    rel_dir = qs.get("dir", ["."])[0]
                    self._send_json(200, controller.list_files(rel_dir))
                elif parsed.path == "/api/v1/pc/audit-log":
                    qs = parse_qs(parsed.query)
                    try:
                        limit = int(qs.get("limit", ["50"])[0])
                    except ValueError:
                        limit = 50
                    self._send_json(200, {"entries": controller.get_audit_log(limit)})
                else:
                    self._send_json(404, {"code": "NOT_FOUND", "error": "Unknown endpoint."})
            except CompanionActionError as exc:
                self._send_json(exc.status_code, {"code": exc.code, "error": exc.message})

        def do_POST(self) -> None:  # noqa: N802
            if not self._require_auth():
                return
            parsed = urlparse(self.path)
            try:
                body = self._read_json()
                if parsed.path == "/api/v1/pc/files/search":
                    self._send_json(
                        200,
                        controller.search_files(
                            query=str(body.get("query", "")),
                            max_results=int(body.get("maxResults", 50)),
                        ),
                    )
                elif parsed.path == "/api/v1/pc/apps/launch":
                    self._send_json(200, controller.launch_app(str(body.get("app", ""))))
                elif parsed.path == "/api/v1/pc/apps/close":
                    self._send_json(200, controller.close_app(str(body.get("app", ""))))
                elif parsed.path == "/api/v1/pc/browser/open":
                    self._send_json(200, controller.open_url(str(body.get("url", ""))))
                elif parsed.path == "/api/v1/pc/destructive/request":
                    self._send_json(
                        200,
                        controller.request_destructive_action(
                            action=str(body.get("action", "")),
                            params=body.get("params") if isinstance(body.get("params"), dict) else {},
                        ),
                    )
                elif parsed.path == "/api/v1/pc/confirm":
                    self._send_json(
                        200,
                        controller.confirm_destructive_action(
                            confirmation_id=str(body.get("confirmationId", "")),
                            approved=bool(body.get("approved", False)),
                        ),
                    )
                elif parsed.path == "/api/v1/pc/emergency-lock":
                    self._send_json(200, controller.set_emergency_locked(bool(body.get("locked", True))))
                else:
                    self._send_json(404, {"code": "NOT_FOUND", "error": "Unknown endpoint."})
            except CompanionActionError as exc:
                self._send_json(exc.status_code, {"code": exc.code, "error": exc.message})

    server = ThreadingHTTPServer((config.host, config.port), CompanionHandler)
    server.companion_controller = controller  # type: ignore[attr-defined]
    return server


def main() -> None:
    cfg = CompanionConfig.from_env()
    server = create_companion_server(cfg)
    print(f"AM AI Windows Companion listening on http://{cfg.host}:{cfg.port} (auth={bool(cfg.auth_token)})")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
