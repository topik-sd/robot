import asyncio
import json
import os
import platform
import secrets
import socket
import subprocess
import sys
import threading
import time
import uuid
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Optional

import MetaTrader5 as mt5
import psutil
from fastapi import Depends, FastAPI, HTTPException, Request, WebSocket, WebSocketDisconnect
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel

app = FastAPI(
    title="BotControl API",
    version="2.0.0",
    description="BotControl Android API bridge for the existing Windows MT5 robot.",
)

# Load local settings before resolving paths and secrets.
DEFAULT_BASE_DIR = Path(os.getenv("BOTCONTROL_BASE_DIR", r"D:\ALGO_TRADER_PRO"))
ENV_FILE = DEFAULT_BASE_DIR / "BotControlServer" / ".env"
if ENV_FILE.is_file():
    for raw_line in ENV_FILE.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if line and not line.startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            os.environ.setdefault(key.strip(), value.strip().strip('"').strip("'"))

# Existing Windows robot installation. Override with local .env if required.
BASE_DIR = Path(os.getenv("BOTCONTROL_BASE_DIR", r"D:\ALGO_TRADER_PRO"))
SERVER_DIR = BASE_DIR / "BotControlServer"
ROBOT_SCRIPT = Path(os.getenv("BOTCONTROL_ROBOT_SCRIPT", str(BASE_DIR / "forward_trading_engine_511.py")))
ROBOT_PYTHON = Path(os.getenv(
    "BOTCONTROL_PYTHON",
    r"C:\Users\Digitalisasi\AppData\Local\Programs\Python\Python311\python.exe",
))
MT5_TERMINAL_PATH = os.getenv("BOTCONTROL_MT5_TERMINAL", "").strip()

COMMAND_FILE = SERVER_DIR / "command.json"
STATUS_FILE = SERVER_DIR / "status.json"
PID_FILE = SERVER_DIR / "robot.pid"
LOG_FILE = SERVER_DIR / "robot.log"
AUDIT_FILE = SERVER_DIR / "audit.jsonl"

EXPECTED_LOGIN = 1005777264
EXPECTED_SERVER = "Monex-Demo"
EXPECTED_CURRENCY = "USD"
ROBOT_SYMBOL = "XAUUSD.m"
ROBOT_MAGIC_NUMBER = 532401

security = HTTPBearer(auto_error=False)
TOKEN = os.getenv("BOTCONTROL_TOKEN") or os.getenv("BOTCONTROL_API_TOKEN", "")
MT5_LOCK = threading.RLock()


class CommandRequest(BaseModel):
    command: str


class CloseAllRequest(BaseModel):
    confirm: bool
    confirmation_phrase: str


def utc_now():
    return datetime.now(timezone.utc)


def utc_iso():
    return utc_now().isoformat(timespec="seconds")


def verify_token(
    credentials: Optional[HTTPAuthorizationCredentials] = Depends(security),
):
    if not TOKEN or credentials is None or credentials.scheme.lower() != "bearer":
        raise HTTPException(status_code=401, detail="Unauthorized")
    if not secrets.compare_digest(credentials.credentials.strip(), TOKEN):
        raise HTTPException(status_code=401, detail="Invalid token")
    return True


def read_json(path: Path):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError, TypeError):
        return None


def atomic_write(path: Path, data: dict):
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_name(path.name + "." + uuid.uuid4().hex + ".tmp")
    try:
        with temp.open("w", encoding="utf-8") as handle:
            json.dump(data, handle, indent=2)
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(temp, path)
    finally:
        try:
            temp.unlink(missing_ok=True)
        except OSError:
            pass


def record_audit(action: str, outcome: str, detail: str, request: Optional[Request] = None):
    try:
        SERVER_DIR.mkdir(parents=True, exist_ok=True)
        client_ip = request.client.host if request and request.client else "unknown"
        entry = {
            "timestamp_utc": utc_iso(),
            "action": action,
            "outcome": outcome,
            "detail": detail,
            "client_ip": client_ip,
        }
        with AUDIT_FILE.open("a", encoding="utf-8") as handle:
            handle.write(json.dumps(entry, ensure_ascii=False) + "\n")
    except OSError:
        pass


def ensure_mt5():
    """Connect only to the expected Monex Demo account; never accept another account."""
    with MT5_LOCK:
        try:
            terminal = mt5.terminal_info()
            account = mt5.account_info()
            if terminal is None or account is None:
                initialized = (
                    mt5.initialize(path=MT5_TERMINAL_PATH)
                    if MT5_TERMINAL_PATH
                    else mt5.initialize()
                )
                if not initialized:
                    return False, None, f"MT5 initialize failed: {mt5.last_error()}"
                account = mt5.account_info()
                terminal = mt5.terminal_info()

            if account is None or terminal is None:
                return False, None, "MT5 terminal or account is unavailable"
            if (
                int(account.login) != EXPECTED_LOGIN
                or str(account.server) != EXPECTED_SERVER
                or str(account.currency) != EXPECTED_CURRENCY
                or int(account.trade_mode) != int(mt5.ACCOUNT_TRADE_MODE_DEMO)
            ):
                return False, None, (
                    "Safety guard blocked access: expected Demo account "
                    f"{EXPECTED_LOGIN} on {EXPECTED_SERVER} ({EXPECTED_CURRENCY})."
                )
            if not terminal.connected:
                return False, None, "MT5 terminal is not connected to broker"
            return True, account, None
        except Exception as exc:
            return False, None, f"MT5 error: {exc}"


def robot_process():
    if PID_FILE.exists():
        try:
            pid = int(PID_FILE.read_text(encoding="utf-8").strip())
            proc = psutil.Process(pid)
            cmdline = " ".join(proc.cmdline()).lower()
            if str(ROBOT_SCRIPT).lower() in cmdline and proc.is_running():
                return proc
        except (ValueError, psutil.Error, OSError):
            pass

    for proc in psutil.process_iter(["pid", "cmdline"]):
        try:
            cmdline = " ".join(proc.info.get("cmdline") or []).lower()
            if str(ROBOT_SCRIPT).lower() in cmdline:
                return proc
        except (psutil.Error, TypeError):
            continue
    return None


def read_robot_snapshot():
    data = read_json(STATUS_FILE) or {}
    proc = robot_process()
    running = proc is not None
    state = str(data.get("robot_state", "STOPPED")).upper()
    if not running:
        mode = "STOPPED"
    elif state in {"RUNNING", "PAUSED", "STOPPED", "EMERGENCY"}:
        mode = state
    else:
        mode = "RUNNING"

    try:
        pid = proc.pid if proc else None
        uptime = int(max(0, time.time() - proc.create_time())) if proc else 0
    except (psutil.Error, OSError):
        pid, uptime = None, 0

    return data, proc, {
        "robot_status": "ONLINE" if running else "OFFLINE",
        "robot_mode": mode,
        "robot_pid": pid,
        "allow_new_entries": bool(running and mode == "RUNNING"),
        "allow_position_management": bool(running),
        "emergency_active": False,
        "uptime_sec": uptime,
    }


def mt5_status_value(ok):
    return "CONNECTED" if ok else "DISCONNECTED"


def command_ack(action: str, success: bool, message: str):
    ok, _, _ = ensure_mt5()
    _, _, snap = read_robot_snapshot()
    return {
        "success": success,
        "action": action,
        "message": message,
        "robot_status": snap["robot_status"],
        "robot_mode": snap["robot_mode"],
        "mt5_status": mt5_status_value(ok),
        "timestamp_utc": utc_iso(),
    }


def send_robot_command(command: str):
    command = command.strip().upper()
    if command not in {"PAUSE", "RESUME", "STOP"}:
        return False, "Unsupported robot command."

    _, proc, snap = read_robot_snapshot()
    if proc is None:
        return False, "Robot is not running."

    status_data = read_json(STATUS_FILE) or {}
    if command == "STOP":
        updated_at = status_data.get("updated_at")
        if not updated_at:
            return False, "STOP rejected: robot heartbeat is unavailable."
        try:
            heartbeat = datetime.fromisoformat(updated_at.replace("Z", "+00:00"))
            if heartbeat.tzinfo is None:
                heartbeat = heartbeat.replace(tzinfo=timezone.utc)
            age = (utc_now() - heartbeat.astimezone(timezone.utc)).total_seconds()
        except (ValueError, TypeError):
            return False, "STOP rejected: robot heartbeat is invalid."
        if age < -5 or age > 15:
            return False, "STOP rejected: robot heartbeat is stale."
        try:
            if int(status_data.get("open_positions", 0) or 0) > 0:
                return False, "STOP rejected: there are still open robot positions."
        except (TypeError, ValueError):
            return False, "STOP rejected: open position count is invalid."

    old_command = read_json(COMMAND_FILE) or {}
    last_id = status_data.get("last_command_id")
    if old_command.get("command_id") != last_id:
        return False, "Previous command has not yet been acknowledged by the robot."

    command_data = {
        "command_id": str(uuid.uuid4()),
        "command": command,
        "created_at": utc_iso(),
    }
    atomic_write(COMMAND_FILE, command_data)
    return True, f"{command} command sent to robot."


def require_mt5_or_error():
    ok, account, error = ensure_mt5()
    if not ok:
        raise HTTPException(status_code=503, detail=error or "MT5 unavailable")
    return account


@app.get("/")
def home():
    return {"success": True, "message": "BotControl API is running", "version": "2.0.0"}


@app.get("/api/health")
def health(auth: bool = Depends(verify_token)):
    started = time.perf_counter()
    mt5_ok, _, mt5_error = ensure_mt5()
    _, _, snap = read_robot_snapshot()
    return {
        "status": "ok" if mt5_ok else "degraded",
        "service": "BotControl FastAPI",
        "mt5_status": mt5_status_value(mt5_ok),
        "mt5_connected": mt5_ok,
        "robot_status": snap["robot_status"],
        "robot_mode": snap["robot_mode"],
        "robot_script_configured": ROBOT_SCRIPT.exists(),
        "robot_script_exists": ROBOT_SCRIPT.is_file(),
        "windows_host": socket.gethostname(),
        "python_version": platform.python_version(),
        "demo_only_guard": True,
        "latency_ms": max(1, int((time.perf_counter() - started) * 1000)),
        "server_time_utc": utc_iso(),
        "warning_message": mt5_error,
    }


@app.get("/api/status")
def status(auth: bool = Depends(verify_token)):
    data, proc, snap = read_robot_snapshot()
    mt5_ok, _, mt5_error = ensure_mt5()
    try:
        cpu = float(psutil.cpu_percent(interval=None))
        ram = float(psutil.virtual_memory().percent)
    except Exception:
        cpu, ram = 0.0, 0.0
    active_symbols = data.get("active_symbols", [])
    if not isinstance(active_symbols, list):
        active_symbols = []
    active_symbols = [str(symbol) for symbol in active_symbols[:5] if symbol]

    return {
        **{k: snap[k] for k in ("robot_status", "robot_mode", "robot_pid", "allow_new_entries", "allow_position_management", "emergency_active", "uptime_sec")},
        "active_symbols": active_symbols,
        "mt5_status": mt5_status_value(mt5_ok),
        "robot_script_configured": True,
        "robot_script_path_display": ROBOT_SCRIPT.name,
        "last_robot_heartbeat_utc": data.get("updated_at"),
        "last_data_sent_utc": utc_iso(),
        "windows_host": socket.gethostname(),
        "os_version": f"{platform.system()} {platform.release()}",
        "cpu_usage_pct": round(cpu, 1),
        "ram_usage_pct": round(ram, 1),
        "demo_only_guard": True,
        "warning_message": mt5_error,
    }


@app.get("/api/account")
def account(auth: bool = Depends(verify_token)):
    info = require_mt5_or_error()
    return {
        "mt5_status": "CONNECTED",
        "login": int(info.login),
        "broker_server": str(info.server),
        "currency": str(info.currency),
        "trade_mode": "DEMO",
        "balance": round(float(info.balance), 2),
        "equity": round(float(info.equity), 2),
        "margin": round(float(info.margin), 2),
        "free_margin": round(float(info.margin_free), 2),
        "margin_level_pct": round(float(info.margin_level), 2) if info.margin_level else 0.0,
        "floating_pnl": round(float(info.profit), 2),
        "leverage": int(info.leverage),
        "updated_utc": utc_iso(),
        "error": None,
    }


@app.get("/api/positions")
def positions(auth: bool = Depends(verify_token)):
    require_mt5_or_error()
    with MT5_LOCK:
        raw = mt5.positions_get()
        if raw is None:
            raise HTTPException(status_code=503, detail=f"MT5 positions_get failed: {mt5.last_error()}")
        items = []
        for pos in raw:
            items.append({
                "ticket": int(pos.ticket),
                "symbol": str(pos.symbol),
                "side": "BUY" if pos.type == mt5.POSITION_TYPE_BUY else "SELL",
                "volume_lots": float(pos.volume),
                "open_price": float(pos.price_open),
                "current_price": float(pos.price_current),
                "stop_loss": float(pos.sl) if pos.sl > 0 else None,
                "take_profit": float(pos.tp) if pos.tp > 0 else None,
                "unrealized_pnl": round(float(pos.profit), 2),
                "swap": round(float(pos.swap), 2),
                "opened_at_utc": datetime.fromtimestamp(pos.time, timezone.utc).isoformat(timespec="seconds"),
                "magic": int(pos.magic),
                "comment": str(pos.comment or ""),
            })
    return {
        "mt5_status": "CONNECTED",
        "count": len(items),
        "total_floating_pnl": round(sum(x["unrealized_pnl"] for x in items), 2),
        "positions": items,
        "updated_utc": utc_iso(),
        "error": None,
    }


@app.get("/api/history")
def history(limit: int = 50, auth: bool = Depends(verify_token)):
    require_mt5_or_error()
    safe_limit = max(1, min(int(limit), 200))
    now = utc_now()
    start = now - timedelta(hours=72)
    with MT5_LOCK:
        raw = mt5.history_deals_get(start, now)
        if raw is None:
            raise HTTPException(status_code=503, detail=f"MT5 history_deals_get failed: {mt5.last_error()}")
        deals = []
        for deal in reversed(raw):
            if deal.type not in (mt5.DEAL_TYPE_BUY, mt5.DEAL_TYPE_SELL):
                continue
            side = "BUY" if deal.type == mt5.DEAL_TYPE_BUY else "SELL"
            if deal.entry == mt5.DEAL_ENTRY_IN:
                event_type, pnl = "ORDER_FILLED", None
            elif deal.entry in (mt5.DEAL_ENTRY_OUT, mt5.DEAL_ENTRY_OUT_BY):
                comment = str(deal.comment or "").lower()
                event_type = "TP_HIT" if "tp" in comment else "SL_HIT" if "sl" in comment else "ORDER_CLOSED"
                pnl = round(float(deal.profit), 2)
            else:
                event_type = "ORDER_FILLED"
                pnl = round(float(deal.profit), 2) if deal.profit else None
            stamp = datetime.fromtimestamp(deal.time, timezone.utc).isoformat(timespec="seconds")
            deals.append({
                "id": f"mt5-deal-{deal.ticket}",
                "ticket": int(deal.ticket),
                "order": int(deal.order),
                "event_type": event_type,
                "symbol": str(deal.symbol),
                "side": side,
                "volume_lots": float(deal.volume),
                "execution_price": float(deal.price),
                "realized_pnl": pnl,
                "commission": round(float(deal.commission), 2),
                "swap": round(float(deal.swap), 2),
                "timestamp_utc": stamp,
                "timestamp": stamp,
                "strategy_tag": f"MT5 Magic #{int(deal.magic)}",
                "comment": str(deal.comment or ""),
                "magic": int(deal.magic),
            })
            if len(deals) >= safe_limit:
                break
    return {"mt5_status": "CONNECTED", "count": len(deals), "deals": deals, "updated_utc": utc_iso(), "error": None}


@app.get("/api/market")
def market(symbol: str = "XAUUSD", auth: bool = Depends(verify_token)):
    require_mt5_or_error()
    requested = (symbol or "XAUUSD").strip()
    actual = ROBOT_SYMBOL if requested.upper() in {"XAUUSD", "XAUUSD.M"} else requested
    with MT5_LOCK:
        if not mt5.symbol_select(actual, True):
            return {
                "mt5_status": "CONNECTED", "symbol": actual, "bid": None, "ask": None,
                "last": None, "spread_points": None, "tick_time_utc": None,
                "updated_utc": utc_iso(), "error": f"MT5 symbol {actual} could not be selected",
            }
        tick = mt5.symbol_info_tick(actual)
        info = mt5.symbol_info(actual)
        if tick is None:
            return {
                "mt5_status": "CONNECTED", "symbol": actual, "bid": None, "ask": None,
                "last": None, "spread_points": None, "tick_time_utc": None,
                "updated_utc": utc_iso(), "error": f"No live tick for {actual}",
            }
        tick_time = datetime.fromtimestamp(tick.time, timezone.utc).isoformat(timespec="seconds")
        return {
            "mt5_status": "CONNECTED",
            "symbol": actual,
            "bid": float(tick.bid),
            "ask": float(tick.ask),
            "last": float(tick.last) if tick.last else float(tick.bid),
            "spread_points": int(info.spread) if info is not None else None,
            "tick_time_utc": tick_time,
            "updated_utc": utc_iso(),
            "error": None,
        }


@app.get("/api/audit")
def audit(limit: int = 40, auth: bool = Depends(verify_token)):
    safe_limit = max(1, min(int(limit), 100))
    if not AUDIT_FILE.exists():
        return []
    try:
        lines = AUDIT_FILE.read_text(encoding="utf-8").splitlines()[-safe_limit:]
        result = []
        for line in reversed(lines):
            try:
                result.append(json.loads(line))
            except ValueError:
                continue
        return result
    except OSError:
        return []


@app.post("/api/robot/start")
@app.post("/api/start")
def start_robot(request: Request, auth: bool = Depends(verify_token)):
    ok, _, error = ensure_mt5()
    if not ok:
        msg = error or "MT5 Demo account is not ready."
        record_audit("START", "REJECTED", msg, request)
        return command_ack("START", False, msg)
    existing_process = robot_process()
    if existing_process:
        msg = (
            f"Robot is already active (PID {existing_process.pid}). "
            "Start request accepted; no duplicate process was launched."
        )
        record_audit("START", "ALREADY_RUNNING", msg, request)
        return command_ack("START", True, msg)
    if not ROBOT_PYTHON.is_file():
        msg = f"Python executable not found: {ROBOT_PYTHON}"
        record_audit("START", "REJECTED", msg, request)
        return command_ack("START", False, msg)
    if not ROBOT_SCRIPT.is_file():
        msg = f"Robot script not found: {ROBOT_SCRIPT}"
        record_audit("START", "REJECTED", msg, request)
        return command_ack("START", False, msg)
    try:
        SERVER_DIR.mkdir(parents=True, exist_ok=True)
        with LOG_FILE.open("a", encoding="utf-8") as log:
            proc = subprocess.Popen(
                [str(ROBOT_PYTHON), str(ROBOT_SCRIPT)],
                cwd=str(BASE_DIR),
                stdout=log,
                stderr=subprocess.STDOUT,
                creationflags=getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0),
            )
        PID_FILE.write_text(str(proc.pid), encoding="utf-8")
        msg = f"Robot process started (PID {proc.pid}). Confirm its live status before trading."
        record_audit("START", "SUCCESS", msg, request)
        return command_ack("START", True, msg)
    except Exception as exc:
        msg = f"START failed: {exc}"
        record_audit("START", "FAILED", msg, request)
        return command_ack("START", False, msg)


def handle_command(command: str, request: Request):
    ok, msg = send_robot_command(command)
    record_audit(command, "SENT" if ok else "REJECTED", msg, request)
    return command_ack(command, ok, msg)


@app.post("/api/robot/pause")
def pause_robot(request: Request, auth: bool = Depends(verify_token)):
    return handle_command("PAUSE", request)


@app.post("/api/robot/resume")
def resume_robot(request: Request, auth: bool = Depends(verify_token)):
    ok, _, error = ensure_mt5()
    if not ok:
        msg = error or "Cannot RESUME without the expected Monex Demo account."
        record_audit("RESUME", "REJECTED", msg, request)
        return command_ack("RESUME", False, msg)
    return handle_command("RESUME", request)


@app.post("/api/robot/stop")
def stop_robot(request: Request, auth: bool = Depends(verify_token)):
    return handle_command("STOP", request)


@app.post("/api/command")
def legacy_command(payload: CommandRequest, request: Request, auth: bool = Depends(verify_token)):
    return handle_command(payload.command, request)


@app.post("/api/robot/emergency")
def emergency_robot(request: Request, auth: bool = Depends(verify_token)):
    msg = "EMERGENCY is disabled: the current robot bridge does not support this command. Use PAUSE to block new entries while preserving position management."
    record_audit("EMERGENCY", "REJECTED", msg, request)
    return command_ack("EMERGENCY", False, msg)


@app.post("/api/positions/{ticket}/close")
def close_position(ticket: int, request: Request, auth: bool = Depends(verify_token)):
    if ticket <= 0:
        raise HTTPException(status_code=400, detail="Invalid position ticket.")

    ok, _, error = ensure_mt5()
    if not ok:
        msg = error or "MT5 Demo account is not ready."
        record_audit(f"CLOSE_POSITION:{ticket}", "REJECTED", msg, request)
        return command_ack("CLOSE_POSITION", False, msg)

    with MT5_LOCK:
        matches = mt5.positions_get(ticket=ticket)
        if matches is None:
            msg = f"MT5 positions_get failed: {mt5.last_error()}"
            record_audit(f"CLOSE_POSITION:{ticket}", "FAILED", msg, request)
            return command_ack("CLOSE_POSITION", False, msg)
        if len(matches) != 1:
            msg = f"Position ticket {ticket} was not found or is ambiguous."
            record_audit(f"CLOSE_POSITION:{ticket}", "REJECTED", msg, request)
            return command_ack("CLOSE_POSITION", False, msg)

        position = matches[0]
        if int(position.magic) != ROBOT_MAGIC_NUMBER:
            msg = "Close rejected: this position does not belong to the BotControl robot."
            record_audit(f"CLOSE_POSITION:{ticket}", "REJECTED", msg, request)
            return command_ack("CLOSE_POSITION", False, msg)

        symbol = str(position.symbol)
        tick = mt5.symbol_info_tick(symbol)
        info = mt5.symbol_info(symbol)
        if tick is None or info is None:
            msg = f"Close rejected: market quote or symbol information unavailable for {symbol}."
            record_audit(f"CLOSE_POSITION:{ticket}", "FAILED", msg, request)
            return command_ack("CLOSE_POSITION", False, msg)

        is_buy = int(position.type) == int(mt5.POSITION_TYPE_BUY)
        close_type = mt5.ORDER_TYPE_SELL if is_buy else mt5.ORDER_TYPE_BUY
        close_price = float(tick.bid if is_buy else tick.ask)
        if close_price <= 0:
            msg = f"Close rejected: invalid market price for {symbol}."
            record_audit(f"CLOSE_POSITION:{ticket}", "FAILED", msg, request)
            return command_ack("CLOSE_POSITION", False, msg)

        request_data = {
            "action": mt5.TRADE_ACTION_DEAL,
            "symbol": symbol,
            "volume": float(position.volume),
            "type": close_type,
            "position": int(position.ticket),
            "price": close_price,
            "deviation": 30,
            "magic": ROBOT_MAGIC_NUMBER,
            "comment": "BotControl manual close",
            "type_time": mt5.ORDER_TIME_GTC,
        }

        filling_candidates = []
        if int(info.filling_mode) & 2:
            filling_candidates.append(mt5.ORDER_FILLING_IOC)
        if int(info.filling_mode) & 1:
            filling_candidates.append(mt5.ORDER_FILLING_FOK)
        filling_candidates.append(mt5.ORDER_FILLING_RETURN)

        result = None
        last_error = None
        for filling in dict.fromkeys(filling_candidates):
            request_data["type_filling"] = filling
            check = mt5.order_check(request_data)
            if check is None:
                last_error = f"MT5 order_check failed: {mt5.last_error()}"
                continue
            check_retcode = int(getattr(check, "retcode", 0) or 0)
            if check_retcode not in (0, 10009):
                last_error = f"Order check rejected close: {getattr(check, 'comment', '')} (retcode {check_retcode})."
                continue
            result = mt5.order_send(request_data)
            if result is not None and int(getattr(result, "retcode", 0) or 0) in (
                int(mt5.TRADE_RETCODE_DONE),
                int(mt5.TRADE_RETCODE_DONE_PARTIAL),
            ):
                break
            last_error = (
                f"MT5 order_send failed: {getattr(result, 'comment', '') if result else mt5.last_error()} "
                f"(retcode {getattr(result, 'retcode', 'N/A') if result else 'N/A'})."
            )

        if result is None or int(getattr(result, "retcode", 0) or 0) not in (
            int(mt5.TRADE_RETCODE_DONE),
            int(mt5.TRADE_RETCODE_DONE_PARTIAL),
        ):
            msg = last_error or "MT5 rejected the manual close request."
            record_audit(f"CLOSE_POSITION:{ticket}", "FAILED", msg, request)
            return command_ack("CLOSE_POSITION", False, msg)

        remaining = mt5.positions_get(ticket=ticket)
        if remaining is None:
            msg = "Close order was accepted by MT5, but final position state could not be verified."
            record_audit(f"CLOSE_POSITION:{ticket}", "UNCERTAIN", msg, request)
            return command_ack("CLOSE_POSITION", False, msg)
        if len(remaining) > 0:
            msg = "MT5 partially closed the position; some volume remains open."
            record_audit(f"CLOSE_POSITION:{ticket}", "PARTIAL", msg, request)
            return command_ack("CLOSE_POSITION", False, msg)

        msg = f"Position {ticket} closed successfully by manual request."
        record_audit(f"CLOSE_POSITION:{ticket}", "SUCCESS", msg, request)
        return command_ack("CLOSE_POSITION", True, msg)


@app.post("/api/positions/close-all")
def close_all_disabled(payload: CloseAllRequest, request: Request, auth: bool = Depends(verify_token)):
    msg = "CLOSE ALL is disabled in this release. No trading order was sent."
    record_audit("CLOSE_ALL", "REJECTED", msg, request)
    return command_ack("CLOSE_ALL", False, msg)


class OrderStream:
    def __init__(self):
        self.clients = set()
        self.seen_ids = set()

    async def broadcast(self, payload):
        stale = []
        for client in list(self.clients):
            try:
                await client.send_json(payload)
            except Exception:
                stale.append(client)
        for client in stale:
            self.clients.discard(client)

    async def poll(self):
        while True:
            try:
                if self.clients:
                    ok, _, _ = ensure_mt5()
                    if ok:
                        now = utc_now()
                        with MT5_LOCK:
                            raw = mt5.history_deals_get(now - timedelta(hours=24), now)
                        if raw:
                            ordered = list(raw)
                            for deal in ordered:
                                deal_id = f"mt5-deal-{deal.ticket}"
                                if deal_id in self.seen_ids:
                                    continue
                                self.seen_ids.add(deal_id)
                                if len(self.seen_ids) > 5000:
                                    self.seen_ids = set(list(self.seen_ids)[-2500:])
                                if deal.type not in (mt5.DEAL_TYPE_BUY, mt5.DEAL_TYPE_SELL):
                                    continue
                                side = "BUY" if deal.type == mt5.DEAL_TYPE_BUY else "SELL"
                                event_type = "ORDER_FILLED" if deal.entry == mt5.DEAL_ENTRY_IN else "ORDER_CLOSED"
                                stamp = datetime.fromtimestamp(deal.time, timezone.utc).isoformat(timespec="seconds")
                                await self.broadcast({
                                    "type": "ORDER_EVENT",
                                    "order_event": {
                                        "id": deal_id,
                                        "ticket": int(deal.ticket),
                                        "order": int(deal.order),
                                        "event_type": event_type,
                                        "symbol": str(deal.symbol),
                                        "side": side,
                                        "volume_lots": float(deal.volume),
                                        "execution_price": float(deal.price),
                                        "realized_pnl": round(float(deal.profit), 2),
                                        "commission": round(float(deal.commission), 2),
                                        "swap": round(float(deal.swap), 2),
                                        "timestamp_utc": stamp,
                                        "timestamp": stamp,
                                        "strategy_tag": f"MT5 Magic #{int(deal.magic)}",
                                        "comment": str(deal.comment or ""),
                                        "magic": int(deal.magic),
                                    },
                                })
            except Exception:
                pass
            await asyncio.sleep(2)


order_stream = OrderStream()


@app.on_event("startup")
async def startup_event():
    asyncio.create_task(order_stream.poll())


@app.websocket("/ws/orders")
async def websocket_orders(websocket: WebSocket):
    auth_header = websocket.headers.get("authorization", "")
    valid = bool(TOKEN) and auth_header.lower().startswith("bearer ") and secrets.compare_digest(
        auth_header[7:].strip(), TOKEN
    )
    if not valid:
        await websocket.close(code=1008)
        return
    await websocket.accept()
    order_stream.clients.add(websocket)
    try:
        while True:
            await websocket.receive_text()
    except WebSocketDisconnect:
        order_stream.clients.discard(websocket)
    except Exception:
        order_stream.clients.discard(websocket)
