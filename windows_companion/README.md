# AM AI Windows PC Companion

A separate, zero-paid-API Python 3 companion service that gives AM AI Web and Android secure, permission-gated access to a Windows PC.

## Security Model
- **Fail-closed Bearer Auth**: All `/api/v1/pc/*` endpoints require `Authorization: Bearer <AM_COMPANION_TOKEN>` checked with `hmac.compare_digest`. If `AM_COMPANION_TOKEN` is unset, protected routes return HTTP `503`.
- **Workspace Confinement**: File list, search, and delete operations are strictly confined to `AM_WORKSPACE_ROOT` (path traversal and root deletion are blocked).
- **Allow-listed App Launch/Close**: Only explicitly allow-listed apps (`notepad`, `calculator`, `explorer`, `chrome`, `edge`, `vscode`, `terminal`) can be launched or closed with `shell=False`.
- **Two-Step Confirmation**: Destructive actions (`delete_file`, `shutdown`, `restart`, `install_software`) require calling `/api/v1/pc/destructive/request` followed by `/api/v1/pc/confirm` within 120 seconds.
- **System Power Safety**: `shutdown`/`restart` are disabled unless `AM_ALLOW_SYSTEM_POWER=true` is explicitly set on a Windows host.
- **Emergency Disconnect**: `POST /api/v1/pc/emergency-lock` immediately pauses all remote actions and clears pending confirmations.

## Windows Setup (PowerShell)
```powershell
$env:AM_COMPANION_TOKEN = "replace_with_32_char_random_secret"
$env:AM_WORKSPACE_ROOT = "$env:USERPROFILE\AM_AI_Workspace"
$env:AM_COMPANION_HOST = "127.0.0.1"
$env:AM_COMPANION_PORT = "8790"
python -m windows_companion.server
```

For remote access from Android over a private network, bind to a VPN interface (for example, Tailscale) or place the companion behind HTTPS TLS termination. Do **not** expose an unencrypted port directly to the public internet.

## Optional Live Telemetry
```powershell
pip install psutil pillow pyautogui
```
Without `psutil`, CPU/RAM/battery/network fields honestly report `"available": false`.

## Verify Tests
```bash
python3 -m unittest discover -s windows_companion/tests -v
```
