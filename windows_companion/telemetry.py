"""System telemetry collector for AM AI Windows PC Companion.

Uses psutil and nvidia-smi when available and reports honest "unavailable"
fields when optional dependencies or sensors are absent.
"""

from __future__ import annotations

import platform
import shutil
import subprocess
import time
from typing import Any


def _collect_gpu_info() -> dict[str, Any]:
    nvidia_smi = shutil.which("nvidia-smi")
    if not nvidia_smi:
        return {"available": False, "reason": "nvidia-smi not installed"}
    try:
        out = subprocess.check_output(
            [
                nvidia_smi,
                "--query-gpu=name,utilization.gpu,memory.used,memory.total",
                "--format=csv,noheader,nounits",
            ],
            stderr=subprocess.DEVNULL,
            text=True,
            timeout=3,
        ).strip()
        if not out:
            return {"available": False, "reason": "no GPU rows returned"}
        first = [part.strip() for part in out.splitlines()[0].split(",")]
        return {
            "available": True,
            "name": first[0] if len(first) > 0 else "Unknown GPU",
            "utilizationPercent": float(first[1]) if len(first) > 1 else None,
            "memoryUsedMb": float(first[2]) if len(first) > 2 else None,
            "memoryTotalMb": float(first[3]) if len(first) > 3 else None,
        }
    except Exception:
        return {"available": False, "reason": "failed to query nvidia-smi"}


def collect_telemetry(workspace_path: str | None = None) -> dict[str, Any]:
    disk_target = workspace_path or "/"
    try:
        usage = shutil.disk_usage(disk_target)
        storage: dict[str, Any] = {
            "available": True,
            "totalBytes": usage.total,
            "usedBytes": usage.used,
            "freeBytes": usage.free,
            "usedPercent": round((usage.used / usage.total) * 100.0, 2) if usage.total else 0.0,
        }
    except OSError:
        storage = {"available": False, "reason": "disk path unavailable"}

    cpu: dict[str, Any] = {"available": False, "reason": "install psutil for live CPU percent"}
    ram: dict[str, Any] = {"available": False, "reason": "install psutil for live RAM stats"}
    battery: dict[str, Any] = {"available": False, "reason": "install psutil or no battery sensor"}
    network: dict[str, Any] = {"available": False, "reason": "install psutil for network counters"}

    try:
        import psutil  # type: ignore

        cpu = {
            "available": True,
            "usagePercent": psutil.cpu_percent(interval=0.05),
            "logicalCores": psutil.cpu_count(logical=True),
        }
        vm = psutil.virtual_memory()
        ram = {
            "available": True,
            "totalBytes": vm.total,
            "usedBytes": vm.used,
            "availableBytes": vm.available,
            "usedPercent": vm.percent,
        }
        batt = psutil.sensors_battery()
        if batt is not None:
            battery = {
                "available": True,
                "percent": round(float(batt.percent), 1),
                "powerPlugged": bool(batt.power_plugged),
            }
        else:
            battery = {"available": False, "reason": "no battery detected"}
        net = psutil.net_io_counters()
        if net is not None:
            network = {
                "available": True,
                "bytesSent": net.bytes_sent,
                "bytesRecv": net.bytes_recv,
            }
    except ImportError:
        pass
    except Exception:
        pass

    return {
        "timestampMs": int(time.time() * 1000),
        "platform": platform.system(),
        "platformRelease": platform.release(),
        "machine": platform.machine(),
        "pythonVersion": platform.python_version(),
        "cpu": cpu,
        "ram": ram,
        "gpu": _collect_gpu_info(),
        "storage": storage,
        "battery": battery,
        "network": network,
    }
