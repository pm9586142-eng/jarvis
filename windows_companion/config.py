"""Configuration for the AM AI Windows PC Companion service."""

from __future__ import annotations

import os
from dataclasses import dataclass, field
from pathlib import Path

DEFAULT_ALLOWLISTED_APPS: dict[str, list[str]] = {
    "notepad": ["notepad.exe"],
    "calculator": ["calc.exe"],
    "explorer": ["explorer.exe"],
    "chrome": ["chrome.exe"],
    "edge": ["msedge.exe"],
    "vscode": ["code"],
    "terminal": ["wt.exe"],
}

DESTRUCTIVE_ACTIONS = frozenset({
    "delete_file",
    "shutdown",
    "restart",
    "install_software",
})


@dataclass(frozen=True)
class CompanionConfig:
    host: str = "127.0.0.1"
    port: int = 8790
    auth_token: str = ""
    workspace_root: Path = field(default_factory=lambda: Path.home() / "AM_AI_Workspace")
    allowed_origins: tuple[str, ...] = ("http://localhost:5173", "http://127.0.0.1:5173")
    confirmation_ttl_seconds: int = 120
    max_body_bytes: int = 1_048_576  # 1 MiB
    allow_system_power: bool = False
    allowlisted_apps: dict[str, list[str]] = field(default_factory=lambda: dict(DEFAULT_ALLOWLISTED_APPS))

    @classmethod
    def from_env(cls) -> "CompanionConfig":
        raw_root = os.environ.get("AM_WORKSPACE_ROOT", "").strip()
        root = Path(raw_root).expanduser().resolve() if raw_root else (Path.home() / "AM_AI_Workspace").resolve()
        raw_origins = os.environ.get("AM_ALLOWED_ORIGINS", "http://localhost:5173,http://127.0.0.1:5173")
        origins = tuple(o.strip() for o in raw_origins.split(",") if o.strip())
        try:
            port = int(os.environ.get("AM_COMPANION_PORT", "8790"))
        except ValueError:
            port = 8790
        return cls(
            host=os.environ.get("AM_COMPANION_HOST", "127.0.0.1").strip() or "127.0.0.1",
            port=max(1024, min(65535, port)),
            auth_token=os.environ.get("AM_COMPANION_TOKEN", "").strip(),
            workspace_root=root,
            allowed_origins=origins,
            allow_system_power=os.environ.get("AM_ALLOW_SYSTEM_POWER", "").lower() in ("1", "true", "yes"),
        )
