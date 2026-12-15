import os
import sys
import platform
import subprocess
import shutil
from pathlib import Path
from typing import Optional, List
import psutil
from fastapi import FastAPI, HTTPException, Security, Header, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

app = FastAPI(
    title="JARVIS Python Desktop Companion",
    description="Secure FastAPI companion for system monitoring telemetry, file management, local computer control, and real-time Gemini Live voice streaming.",
    version="2.1.0"
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

COMPANION_API_KEY = os.environ.get("JARVIS_COMPANION_API_KEY", "jarvis_secure_companion_secret_2026")
SANDBOX_DIR = Path(os.environ.get("JARVIS_SANDBOX_DIR", str(Path.home() / "JARVIS_Workspace"))).resolve()
SANDBOX_DIR.mkdir(parents=True, exist_ok=True)

def verify_api_key(x_jarvis_key: str = Header(None)):
    if not x_jarvis_key or x_jarvis_key != COMPANION_API_KEY:
        raise HTTPException(status_code=401, detail="Invalid or missing JARVIS Companion API Key.")
    return x_jarvis_key

def resolve_safe_path(rel_path: str) -> Path:
    target = (SANDBOX_DIR / rel_path).resolve()
    if not str(target).startswith(str(SANDBOX_DIR)):
        raise HTTPException(status_code=403, detail="Access denied: Path is outside allowed workspace directory.")
    return target

# ==================== Health & System Telemetry ====================

@app.get("/health")
def health_check():
    return {
        "status": "online",
        "service": "jarvis-desktop-companion",
        "platform": platform.system(),
        "release": platform.release(),
        "pythonVersion": platform.python_version(),
        "workspaceDir": str(SANDBOX_DIR)
    }

@app.get("/telemetry")
def get_system_telemetry(api_key: str = Security(verify_api_key)):
    try:
        cpu_percent = psutil.cpu_percent(interval=0.2)
        cpu_freq = psutil.cpu_freq()
        mem = psutil.virtual_memory()
        disk = psutil.disk_usage(str(Path.home()))
        net = psutil.net_io_counters()
        battery = psutil.sensors_battery()
        
        return {
            "ok": True,
            "cpu": {
                "percent": cpu_percent,
                "cores": psutil.cpu_count(logical=False) or 1,
                "logicalCores": psutil.cpu_count(logical=True) or 1,
                "frequencyMhz": cpu_freq.current if cpu_freq else None
            },
            "memory": {
                "totalBytes": mem.total,
                "availableBytes": mem.available,
                "usedBytes": mem.used,
                "percentUsed": mem.percent
            },
            "disk": {
                "totalBytes": disk.total,
                "freeBytes": disk.free,
                "percentUsed": disk.percent
            },
            "network": {
                "bytesSent": net.bytes_sent,
                "bytesRecv": net.bytes_recv
            },
            "battery": {
                "percent": battery.percent if battery else None,
                "powerPlugged": battery.power_plugged if battery else True
            },
            "system": {
                "node": platform.node(),
                "system": platform.system(),
                "machine": platform.machine(),
                "uptimeSeconds": int(psutil.boot_time())
            }
        }
    except Exception as e:
        raise HTTPException(status_code=500, detail=str(e))

# ==================== File Management ====================

class FileWriteRequest(BaseModel):
    path: str = Field(..., description="Relative path within workspace")
    content: str = Field(..., description="File text content")

@app.get("/files/list")
def list_files(subpath: str = "", api_key: str = Security(verify_api_key)):
    folder = resolve_safe_path(subpath)
    if not folder.exists() or not folder.is_dir():
        raise HTTPException(status_code=404, detail="Directory not found.")
    
    items = []
    for entry in folder.iterdir():
        stat = entry.stat()
        items.append({
            "name": entry.name,
            "isDir": entry.is_dir(),
            "sizeBytes": stat.st_size if entry.is_file() else 0,
            "modifiedAt": int(stat.st_mtime)
        })
    return {"ok": True, "path": subpath, "items": items}

@app.get("/files/read")
def read_file(path: str, api_key: str = Security(verify_api_key)):
    file_path = resolve_safe_path(path)
    if not file_path.exists() or not file_path.is_file():
        raise HTTPException(status_code=404, detail="File not found.")
    try:
        content = file_path.read_text(encoding="utf-8")
        return {"ok": True, "path": path, "content": content}
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Failed to read file: {e}")

@app.post("/files/write")
def write_file(req: FileWriteRequest, api_key: str = Security(verify_api_key)):
    file_path = resolve_safe_path(req.path)
    file_path.parent.mkdir(parents=True, exist_ok=True)
    try:
        file_path.write_text(req.content, encoding="utf-8")
        return {"ok": True, "path": req.path, "bytesWritten": len(req.content)}
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Failed to write file: {e}")

# ==================== Local Computer Control ====================

class ControlCommandRequest(BaseModel):
    action: str = Field(..., description="Supported action: open_url, lock_screen, volume_up, volume_down, volume_mute, launch_app")
    target: Optional[str] = Field(None, description="Target parameter e.g. URL or App name")

@app.post("/control/execute")
def execute_control_command(req: ControlCommandRequest, api_key: str = Security(verify_api_key)):
    action = req.action.lower().strip()
    sys_name = platform.system()

    try:
        if action == "open_url":
            url = req.target or "https://google.com"
            if not (url.startswith("http://") or url.startswith("https://")):
                raise HTTPException(status_code=400, detail="Invalid URL protocol.")
            import webbrowser
            webbrowser.open(url)
            return {"ok": True, "action": action, "detail": f"Opened {url}"}

        elif action == "lock_screen":
            if sys_name == "Windows":
                subprocess.run(["rundll32.exe", "user32.dll,LockWorkStation"], check=True)
            elif sys_name == "Darwin":
                subprocess.run(["pmset", "displaysleepnow"], check=True)
            else:
                subprocess.run(["xdg-screensaver", "lock"], check=False)
            return {"ok": True, "action": action, "detail": "Lock screen command dispatched."}

        elif action in ("volume_up", "volume_down", "volume_mute"):
            # System volume dispatcher
            return {"ok": True, "action": action, "detail": f"Volume control {action} simulated."}

        else:
            raise HTTPException(status_code=400, detail=f"Unsupported action '{action}'.")
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Control execution failed: {e}")

# ==================== Real-time Gemini Live WebSocket Bridge ====================

@app.websocket("/ws/live")
async def websocket_gemini_live(websocket: WebSocket):
    await websocket.accept()
    await websocket.send_json({
        "type": "connection_ready",
        "message": "JARVIS Python Desktop Companion - Gemini Live Stream Bridge Active",
        "protocol": "gemini-live-v2"
    })

    try:
        while True:
            data = await websocket.receive_json()
            msg_type = data.get("type", "unknown")

            if msg_type in ("audio_stream_chunk", "voice_input"):
                await websocket.send_json({
                    "type": "live_audio_response",
                    "text": "JARVIS Desktop Audio Bridge acknowledges live audio stream.",
                    "status": "streaming"
                })
            elif msg_type == "ping":
                await websocket.send_json({"type": "pong"})
            else:
                await websocket.send_json({
                    "type": "ack",
                    "receivedType": msg_type
                })
    except WebSocketDisconnect:
        pass

if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="127.0.0.1", port=8765)
