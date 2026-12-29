"""Permission-gated actions, workspace confinement, and two-step confirmations."""

from __future__ import annotations

import os
import platform
import secrets
import subprocess
import threading
import time
import webbrowser
from collections import deque
from dataclasses import dataclass
from pathlib import Path
from typing import Any
from urllib.parse import urlparse

from windows_companion.config import CompanionConfig, DESTRUCTIVE_ACTIONS


class CompanionActionError(Exception):
    """Raised when an action violates security policy or invalid parameters."""

    def __init__(self, message: str, status_code: int = 400, code: str = "ACTION_ERROR") -> None:
        super().__init__(message)
        self.message = message
        self.status_code = status_code
        self.code = code


@dataclass
class PendingConfirmation:
    confirmation_id: str
    action: str
    params: dict[str, Any]
    summary: str
    created_at: float
    expires_at: float


class CompanionController:
    def __init__(self, config: CompanionConfig) -> None:
        self.config = config
        self.workspace_root = config.workspace_root.resolve()
        self.workspace_root.mkdir(parents=True, exist_ok=True)
        self._lock = threading.Lock()
        self._pending: dict[str, PendingConfirmation] = {}
        self._audit_log: deque[dict[str, Any]] = deque(maxlen=250)
        self._emergency_locked = False

    def record_audit(self, event: str, status: str, detail: str = "") -> None:
        with self._lock:
            self._audit_log.append(
                {
                    "timestampMs": int(time.time() * 1000),
                    "event": event,
                    "status": status,
                    "detail": detail[:240],
                }
            )

    def get_audit_log(self, limit: int = 50) -> list[dict[str, Any]]:
        safe_limit = max(1, min(250, limit))
        with self._lock:
            return list(self._audit_log)[-safe_limit:]

    def set_emergency_locked(self, locked: bool) -> dict[str, Any]:
        with self._lock:
            self._emergency_locked = bool(locked)
            if self._emergency_locked:
                self._pending.clear()
        self.record_audit("emergency_lock", "LOCKED" if locked else "UNLOCKED")
        return {"remoteAccessEnabled": not self._emergency_locked, "emergencyLocked": self._emergency_locked}

    def _ensure_remote_enabled(self) -> None:
        if self._emergency_locked:
            raise CompanionActionError(
                "Remote access is paused by emergency disconnect.",
                status_code=423,
                code="EMERGENCY_LOCKED",
            )

    def resolve_confined_path(self, relative_path: str) -> Path:
        raw = (relative_path or ".").strip()
        if "\x00" in raw:
            raise CompanionActionError("Invalid null byte in path.", 400, "INVALID_PATH")
        candidate = (self.workspace_root / raw).resolve()
        try:
            candidate.relative_to(self.workspace_root)
        except ValueError as exc:
            raise CompanionActionError(
                "Path escapes the confined AM AI workspace root.",
                status_code=403,
                code="PATH_TRAVERSAL_BLOCKED",
            ) from exc
        return candidate

    def list_files(self, relative_dir: str = ".") -> dict[str, Any]:
        self._ensure_remote_enabled()
        target = self.resolve_confined_path(relative_dir)
        if not target.exists() or not target.is_dir():
            raise CompanionActionError("Directory not found inside workspace.", 404, "DIR_NOT_FOUND")
        entries: list[dict[str, Any]] = []
        for item in sorted(target.iterdir(), key=lambda p: (not p.is_dir(), p.name.lower()))[:200]:
            rel = str(item.relative_to(self.workspace_root))
            stat = item.stat()
            entries.append(
                {
                    "name": item.name,
                    "path": rel,
                    "isDir": item.is_dir(),
                    "sizeBytes": 0 if item.is_dir() else stat.st_size,
                }
            )
        self.record_audit("files.list", "OK", relative_dir)
        return {"directory": str(target.relative_to(self.workspace_root)), "entries": entries}

    def search_files(self, query: str, max_results: int = 50) -> dict[str, Any]:
        self._ensure_remote_enabled()
        needle = (query or "").strip().lower()
        if not needle:
            raise CompanionActionError("Search query is required.", 400, "MISSING_QUERY")
        safe_max = max(1, min(200, int(max_results)))
        matches: list[dict[str, Any]] = []
        for root, dirs, files in os.walk(self.workspace_root):
            dirs[:] = [d for d in dirs if not d.startswith(".")]
            for fname in files:
                if needle in fname.lower():
                    full = Path(root) / fname
                    try:
                        rel = str(full.resolve().relative_to(self.workspace_root))
                    except ValueError:
                        continue
                    matches.append({"name": fname, "path": rel, "sizeBytes": full.stat().st_size})
                    if len(matches) >= safe_max:
                        break
            if len(matches) >= safe_max:
                break
        self.record_audit("files.search", "OK", f"q={needle} hits={len(matches)}")
        return {"query": query, "matches": matches}

    def launch_app(self, app_key: str) -> dict[str, Any]:
        self._ensure_remote_enabled()
        key = (app_key or "").strip().lower()
        cmd = self.config.allowlisted_apps.get(key)
        if not cmd:
            raise CompanionActionError(
                f"App '{key}' is not in the allow-list.",
                status_code=403,
                code="APP_NOT_ALLOWLISTED",
            )
        if platform.system() != "Windows":
            self.record_audit("apps.launch", "DRY_RUN_NON_WINDOWS", key)
            return {
                "app": key,
                "launched": False,
                "reason": "Direct app launch is Windows-only; companion is running on " + platform.system(),
            }
        try:
            subprocess.Popen(cmd, shell=False)
            self.record_audit("apps.launch", "OK", key)
            return {"app": key, "launched": True}
        except OSError as exc:
            self.record_audit("apps.launch", "ERROR", f"{key}: {exc}")
            raise CompanionActionError(f"Could not launch '{key}': {exc}", 500, "LAUNCH_FAILED") from exc

    def close_app(self, app_key: str) -> dict[str, Any]:
        self._ensure_remote_enabled()
        key = (app_key or "").strip().lower()
        cmd = self.config.allowlisted_apps.get(key)
        if not cmd:
            raise CompanionActionError(
                f"App '{key}' is not in the allow-list.",
                status_code=403,
                code="APP_NOT_ALLOWLISTED",
            )
        if platform.system() != "Windows":
            self.record_audit("apps.close", "DRY_RUN_NON_WINDOWS", key)
            return {
                "app": key,
                "closed": False,
                "reason": "Direct app termination is Windows-only; companion is running on " + platform.system(),
            }
        exe_name = Path(cmd[0]).name
        result = subprocess.run(
            ["taskkill", "/IM", exe_name, "/T"],
            shell=False,
            capture_output=True,
            text=True,
            timeout=5,
        )
        ok = result.returncode == 0
        self.record_audit("apps.close", "OK" if ok else "ERROR", key)
        return {"app": key, "closed": ok, "detail": (result.stdout or result.stderr).strip()[:200]}

    def open_url(self, url: str) -> dict[str, Any]:
        self._ensure_remote_enabled()
        parsed = urlparse((url or "").strip())
        if parsed.scheme not in ("http", "https") or not parsed.netloc:
            raise CompanionActionError(
                "Only valid http:// and https:// URLs are permitted.",
                status_code=400,
                code="UNSAFE_URL",
            )
        if platform.system() != "Windows":
            self.record_audit("browser.open", "DRY_RUN_NON_WINDOWS", parsed.netloc)
            return {
                "url": url,
                "opened": False,
                "reason": "Browser launch is disabled on non-Windows host (" + platform.system() + ").",
            }
        opened = bool(webbrowser.open(url))
        self.record_audit("browser.open", "OK" if opened else "ERROR", parsed.netloc)
        return {"url": url, "opened": opened}

    def request_destructive_action(self, action: str, params: dict[str, Any] | None = None) -> dict[str, Any]:
        self._ensure_remote_enabled()
        safe_action = (action or "").strip().lower()
        if safe_action not in DESTRUCTIVE_ACTIONS:
            raise CompanionActionError(
                f"Unsupported destructive action '{safe_action}'.",
                status_code=400,
                code="UNSUPPORTED_DESTRUCTIVE_ACTION",
            )
        payload = dict(params or {})
        if safe_action == "delete_file":
            rel_path = str(payload.get("path", "")).strip()
            target = self.resolve_confined_path(rel_path)
            if target == self.workspace_root:
                raise CompanionActionError("Cannot delete the workspace root directory.", 403, "ROOT_PROTECTED")
            summary = f"Delete file inside workspace: {target.relative_to(self.workspace_root)}"
        elif safe_action == "shutdown":
            summary = "Shut down the Windows PC"
        elif safe_action == "restart":
            summary = "Restart the Windows PC"
        else:
            pkg = str(payload.get("package", "")).strip()
            if not pkg:
                raise CompanionActionError("Package name is required for install_software.", 400, "MISSING_PACKAGE")
            summary = f"Install software package: {pkg}"

        now = time.time()
        token = f"cfm_{secrets.token_urlsafe(12)}"
        expires = now + self.config.confirmation_ttl_seconds
        pending = PendingConfirmation(
            confirmation_id=token,
            action=safe_action,
            params=payload,
            summary=summary,
            created_at=now,
            expires_at=expires,
        )
        with self._lock:
            self._prune_expired(now)
            self._pending[token] = pending
        self.record_audit("destructive.requested", "AWAITING_CONFIRMATION", summary)
        return {
            "confirmationId": token,
            "action": safe_action,
            "summary": summary,
            "expiresAtMs": int(expires * 1000),
            "requiresConfirmation": True,
        }

    def confirm_destructive_action(self, confirmation_id: str, approved: bool) -> dict[str, Any]:
        self._ensure_remote_enabled()
        now = time.time()
        with self._lock:
            self._prune_expired(now)
            pending = self._pending.pop((confirmation_id or "").strip(), None)
        if pending is None:
            raise CompanionActionError(
                "Confirmation ID not found or expired.",
                status_code=404,
                code="CONFIRMATION_NOT_FOUND",
            )
        if not approved:
            self.record_audit("destructive.cancelled", "CANCELLED", pending.summary)
            return {"action": pending.action, "executed": False, "cancelled": True}

        if pending.action == "delete_file":
            target = self.resolve_confined_path(str(pending.params.get("path", "")))
            if not target.exists() or target.is_dir():
                raise CompanionActionError("Target file does not exist.", 404, "FILE_NOT_FOUND")
            target.unlink()
            self.record_audit("destructive.delete_file", "EXECUTED", pending.summary)
            return {"action": "delete_file", "executed": True, "summary": pending.summary}

        if pending.action in ("shutdown", "restart"):
            if platform.system() != "Windows" or not self.config.allow_system_power:
                self.record_audit("destructive.power", "BLOCKED_POLICY", pending.summary)
                return {
                    "action": pending.action,
                    "executed": False,
                    "reason": "System power control requires Windows host and AM_ALLOW_SYSTEM_POWER=true.",
                }
            flag = "/s" if pending.action == "shutdown" else "/r"
            subprocess.Popen(["shutdown", flag, "/t", "5"], shell=False)
            self.record_audit("destructive.power", "EXECUTED", pending.summary)
            return {"action": pending.action, "executed": True, "summary": pending.summary}

        # install_software is intentionally explicit & never runs silent arbitrary installers
        self.record_audit("destructive.install_software", "MANUAL_REQUIRED", pending.summary)
        return {
            "action": "install_software",
            "executed": False,
            "reason": "Software installation requires explicit review in Windows Terminal / winget on the host.",
        }

    def _prune_expired(self, now: float) -> None:
        expired = [key for key, item in self._pending.items() if item.expires_at <= now]
        for key in expired:
            del self._pending[key]
