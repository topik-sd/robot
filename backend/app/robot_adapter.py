import asyncio
import json
import subprocess
import sys
import time
from abc import ABC, abstractmethod
from pathlib import Path
from typing import Optional, Tuple

import psutil

from .config import settings
from .models import RobotMode, RobotOnlineStatus
from .security import utc_now_iso


class RobotAdapter(ABC):
    """
    Abstract adapter separating FastAPI from your existing Python trading robot.
    Does not alter trading algorithms, lot sizing, SL/TP, or risk logic.
    """

    @abstractmethod
    async def start(self) -> Tuple[bool, str]:
        ...

    @abstractmethod
    async def stop(self) -> Tuple[bool, str]:
        ...

    @abstractmethod
    async def pause(self) -> Tuple[bool, str]:
        ...

    @abstractmethod
    async def resume(self) -> Tuple[bool, str]:
        ...

    @abstractmethod
    async def emergency(self) -> Tuple[bool, str]:
        ...

    @abstractmethod
    def get_runtime_snapshot(self) -> dict:
        ...


class SubprocessFileIpcAdapter(RobotAdapter):
    """
    Safe process + JSON IPC adapter for an existing Python trading robot on Windows 11.
    - Reads ROBOT_SCRIPT_PATH from .env (never assumes a script filename).
    - Guarantees single-instance execution via PID file + OS process command-line scan.
    - Communicates START / STOP / PAUSE / RESUME / EMERGENCY via runtime/bot_control_state.json
      without interfering with active strategy internals.
    """

    def __init__(self, runtime_dir: Path) -> None:
        self._runtime_dir = runtime_dir
        self._state_file = runtime_dir / "bot_control_state.json"
        self._pid_file = runtime_dir / "robot.pid"
        self._lock = asyncio.Lock()
        self._started_epoch: Optional[float] = None
        if not self._state_file.exists():
            self._write_control_state(
                mode=RobotMode.STOPPED,
                allow_new_entries=False,
                allow_position_management=True,
                emergency_active=False,
                last_command="INIT",
            )

    def _configured_script(self) -> Optional[Path]:
        raw = settings.robot_script_path.strip()
        if not raw:
            return None
        return Path(raw).expanduser().resolve()

    def _read_control_state(self) -> dict:
        if not self._state_file.exists():
            return {
                "mode": RobotMode.STOPPED.value,
                "allow_new_entries": False,
                "allow_position_management": True,
                "emergency_active": False,
                "last_command": "INIT",
                "last_robot_heartbeat_utc": None,
                "updated_utc": utc_now_iso(),
            }
        try:
            return json.loads(self._state_file.read_text(encoding="utf-8"))
        except Exception:
            return {
                "mode": RobotMode.STOPPED.value,
                "allow_new_entries": False,
                "allow_position_management": True,
                "emergency_active": False,
                "last_command": "RECOVERED",
                "last_robot_heartbeat_utc": None,
                "updated_utc": utc_now_iso(),
            }

    def _write_control_state(
        self,
        mode: RobotMode,
        allow_new_entries: bool,
        allow_position_management: bool,
        emergency_active: bool,
        last_command: str,
    ) -> None:
        existing = self._read_control_state()
        payload = {
            "mode": mode.value,
            "allow_new_entries": allow_new_entries,
            "allow_position_management": allow_position_management,
            "emergency_active": emergency_active,
            "last_command": last_command,
            "last_robot_heartbeat_utc": existing.get("last_robot_heartbeat_utc"),
            "updated_utc": utc_now_iso(),
        }
        tmp_file = self._state_file.with_suffix(".tmp")
        tmp_file.write_text(json.dumps(payload, indent=2), encoding="utf-8")
        tmp_file.replace(self._state_file)

    def _find_running_pid(self) -> Optional[int]:
        # 1. Check tracked PID file
        if self._pid_file.exists():
            try:
                pid = int(self._pid_file.read_text(encoding="utf-8").strip())
                if psutil.pid_exists(pid):
                    proc = psutil.Process(pid)
                    if proc.is_running() and proc.status() != psutil.STATUS_ZOMBIE:
                        return pid
            except Exception:
                pass
            self._pid_file.unlink(missing_ok=True)

        # 2. Scan running processes to prevent launching a duplicate instance
        # even if the user started the robot manually outside FastAPI.
        script = self._configured_script()
        if script is not None:
            script_str = str(script).lower()
            script_name = script.name.lower()
            for proc in psutil.process_iter(["pid", "name", "cmdline"]):
                try:
                    cmdline = " ".join(proc.info.get("cmdline") or []).lower()
                    if not cmdline:
                        continue
                    if script_str in cmdline or (
                        "python" in (proc.info.get("name") or "").lower()
                        and script_name in cmdline
                    ):
                        pid = int(proc.info["pid"])
                        self._pid_file.write_text(str(pid), encoding="utf-8")
                        return pid
                except (psutil.NoSuchProcess, psutil.AccessDenied):
                    continue
        return None

    async def start(self) -> Tuple[bool, str]:
        async with self._lock:
            script = self._configured_script()
            if script is None:
                return (
                    False,
                    "ROBOT_SCRIPT_PATH is not configured in backend .env",
                )
            if not script.exists() or not script.is_file():
                return (
                    False,
                    f"Configured robot script not found: {script}",
                )

            existing_pid = self._find_running_pid()
            state = self._read_control_state()
            if existing_pid is not None:
                if state.get("mode") == RobotMode.RUNNING.value:
                    return (
                        False,
                        f"Robot is already RUNNING (PID {existing_pid}); duplicate launch blocked",
                    )
                # Process exists in PAUSED/EMERGENCY; adopt cleanly and switch to RUNNING
                self._write_control_state(
                    mode=RobotMode.RUNNING,
                    allow_new_entries=True,
                    allow_position_management=True,
                    emergency_active=False,
                    last_command="START",
                )
                return True, f"Robot process (PID {existing_pid}) transitioned to RUNNING"

            python_bin = settings.python_executable.strip() or sys.executable
            cwd = (
                Path(settings.robot_working_dir.strip()).expanduser().resolve()
                if settings.robot_working_dir.strip()
                else script.parent
            )

            self._write_control_state(
                mode=RobotMode.RUNNING,
                allow_new_entries=True,
                allow_position_management=True,
                emergency_active=False,
                last_command="START",
            )

            log_out = (self._runtime_dir / "robot_stdout.log").open("a", encoding="utf-8")
            proc = subprocess.Popen(
                [python_bin, str(script)],
                cwd=str(cwd),
                stdout=log_out,
                stderr=subprocess.STDOUT,
                creationflags=getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0),
            )
            self._pid_file.write_text(str(proc.pid), encoding="utf-8")
            self._started_epoch = time.time()
            return True, f"Started existing robot script (PID {proc.pid})"

    async def stop(self) -> Tuple[bool, str]:
        async with self._lock:
            pid = self._find_running_pid()
            state = self._read_control_state()
            if pid is None and state.get("mode") == RobotMode.STOPPED.value:
                return False, "Robot is already STOPPED"

            # Signal graceful stop; NEVER closes open MT5 positions
            self._write_control_state(
                mode=RobotMode.STOPPED,
                allow_new_entries=False,
                allow_position_management=True,
                emergency_active=False,
                last_command="STOP",
            )

            if pid is not None:
                try:
                    proc = psutil.Process(pid)
                    proc.terminate()
                    proc.wait(timeout=8)
                except psutil.TimeoutExpired:
                    # Wait gracefully; avoid killing mid-order unless hung
                    pass
                except (psutil.NoSuchProcess, psutil.AccessDenied):
                    pass
                finally:
                    if not psutil.pid_exists(pid):
                        self._pid_file.unlink(missing_ok=True)

            self._started_epoch = None
            return True, "Graceful STOP signal sent (open MT5 positions untouched)"

    async def pause(self) -> Tuple[bool, str]:
        async with self._lock:
            pid = self._find_running_pid()
            state = self._read_control_state()
            if pid is None:
                return False, "Cannot PAUSE: robot process is OFFLINE"
            if state.get("mode") == RobotMode.PAUSED.value:
                return False, "Robot is already PAUSED"

            self._write_control_state(
                mode=RobotMode.PAUSED,
                allow_new_entries=False,
                allow_position_management=True,
                emergency_active=False,
                last_command="PAUSE",
            )
            return True, "Robot PAUSED: new entries halted; SL/TP position management remains active"

    async def resume(self) -> Tuple[bool, str]:
        async with self._lock:
            pid = self._find_running_pid()
            state = self._read_control_state()
            if pid is None:
                return False, "Cannot RESUME: robot process is OFFLINE (use START instead)"
            if state.get("mode") == RobotMode.RUNNING.value:
                return False, "Robot is already RUNNING"

            self._write_control_state(
                mode=RobotMode.RUNNING,
                allow_new_entries=True,
                allow_position_management=True,
                emergency_active=False,
                last_command="RESUME",
            )
            return True, "Robot RESUMED: strategy execution active"

    async def emergency(self) -> Tuple[bool, str]:
        async with self._lock:
            state = self._read_control_state()
            if state.get("mode") == RobotMode.EMERGENCY.value:
                return False, "EMERGENCY entry-block is already active"

            # Blocks new entries & triggers warning WITHOUT auto-closing open positions
            self._write_control_state(
                mode=RobotMode.EMERGENCY,
                allow_new_entries=False,
                allow_position_management=True,
                emergency_active=True,
                last_command="EMERGENCY",
            )
            return True, "EMERGENCY ACTIVE: new entries blocked and alert issued (open positions preserved)"

    def get_runtime_snapshot(self) -> dict:
        pid = self._find_running_pid()
        state = self._read_control_state()
        script = self._configured_script()
        online = pid is not None
        raw_mode = state.get("mode", RobotMode.STOPPED.value)
        try:
            mode = RobotMode(raw_mode)
        except ValueError:
            mode = RobotMode.STOPPED

        if not online and mode not in (RobotMode.STOPPED, RobotMode.EMERGENCY):
            mode = RobotMode.STOPPED

        uptime = 0
        if online and pid is not None:
            try:
                uptime = int(max(0, time.time() - psutil.Process(pid).create_time()))
            except Exception:
                uptime = int(time.time() - self._started_epoch) if self._started_epoch else 0

        return {
            "robot_status": RobotOnlineStatus.ONLINE if online else RobotOnlineStatus.OFFLINE,
            "robot_mode": mode,
            "allow_new_entries": bool(state.get("allow_new_entries", False)) and online,
            "allow_position_management": bool(state.get("allow_position_management", True)),
            "emergency_active": bool(state.get("emergency_active", False)),
            "robot_pid": pid,
            "robot_script_configured": script is not None,
            "robot_script_exists": bool(script and script.exists() and script.is_file()),
            "robot_script_path_display": script.name if script else "Not configured",
            "last_robot_heartbeat_utc": state.get("last_robot_heartbeat_utc"),
            "uptime_sec": uptime,
        }


robot_adapter: RobotAdapter = SubprocessFileIpcAdapter(settings.runtime_path)
