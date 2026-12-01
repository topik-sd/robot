import json
import os
import tempfile
from pathlib import Path
from datetime import datetime, timezone

CONTROL_DIR = Path(__file__).resolve().parent / "BotControlServer"
COMMAND_FILE = CONTROL_DIR / "command.json"
STATUS_FILE = CONTROL_DIR / "status.json"


def utc_timestamp():
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def atomic_write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temp_name = tempfile.mkstemp(
        prefix=path.stem + "_",
        suffix=".tmp",
        dir=str(path.parent),
    )
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as file:
            json.dump(data, file, indent=2)
            file.flush()
            os.fsync(file.fileno())
        os.replace(temp_name, path)
    finally:
        if os.path.exists(temp_name):
            os.remove(temp_name)


def read_command(last_command_id=None):
    if not COMMAND_FILE.exists():
        return None
    try:
        data = json.loads(COMMAND_FILE.read_text(encoding="utf-8"))
        command_id = data.get("command_id")
        if not command_id or command_id == last_command_id:
            return None

        command = str(data.get("command", "")).upper()
        if command not in {"PAUSE", "RESUME", "STOP", "CLOSE_POSITION"}:
            return None

        if command == "CLOSE_POSITION":
            try:
                ticket = int(data.get("ticket", 0))
            except (TypeError, ValueError):
                return None
            if ticket <= 0:
                return None
        return data
    except (OSError, ValueError, TypeError):
        return None


def write_status(data):
    payload = dict(data)
    payload["updated_at"] = utc_timestamp()
    atomic_write(STATUS_FILE, payload)
