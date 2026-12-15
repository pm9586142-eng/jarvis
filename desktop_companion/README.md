# JARVIS Desktop Companion (Python FastAPI)

Secure desktop companion script for JARVIS that provides local system monitoring telemetry, sandboxed file management, local computer control, and real-time Gemini Live voice streaming.

## Features
- **System Telemetry**: CPU load, frequency, RAM utilization, Disk capacity, Network I/O, Battery status.
- **File Management**: Sandboxed read, write, and directory listing within `~/JARVIS_Workspace`.
- **Local Control**: Safe commands for opening URLs, screen locking, and volume adjustments.
- **Gemini Live Stream Bridge**: WebSocket endpoint (`/ws/live`) for real-time low-latency voice streaming.
- **Security**: Token-authenticated endpoints with `x-jarvis-key` header verification.

## Quick Start

1. Install dependencies:
```bash
pip install -r requirements.txt
```

2. Run the companion server:
```bash
python companion.py
```
The server will start at `http://127.0.0.1:8765`.

3. Configure your API key (optional):
```bash
export JARVIS_COMPANION_API_KEY="your_custom_secret"
```
Default secret: `jarvis_secure_companion_secret_2026`.
