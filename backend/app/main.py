import asyncio
import platform
import socket
import sys
import time
from typing import List, Set

import psutil
from fastapi import Depends, FastAPI, HTTPException, Request, WebSocket, WebSocketDisconnect, status
from fastapi.middleware.cors import CORSMiddleware

from .config import settings
from .models import (
    AccountResponse,
    CloseAllRequest,
    CommandAckResponse,
    CommandAuditEntry,
    HealthResponse,
    HistoryResponse,
    MarketQuoteResponse,
    Mt5ConnectionStatus,
    RobotMode,
    RobotStatusResponse,
)
from .mt5_client import mt5_client
from .robot_adapter import robot_adapter
from .security import audit_logger, utc_now_iso, verify_bearer_token, verify_ws_token

app = FastAPI(
    title="BotControl MT5 Bridge API",
    version="1.0.0",
    description="Secure Windows 11 FastAPI bridge between BotControl Android, Python trading robot, and MetaTrader 5 Desktop.",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.cors_origins_list,
    allow_credentials=False,
    allow_methods=["GET", "POST"],
    allow_headers=["Authorization", "Content-Type"],
)


class OrderStreamManager:
    def __init__(self) -> None:
        self._connections: Set[WebSocket] = set()
        self._seen_deal_ids: Set[str] = set()

    async def connect(self, ws: WebSocket) -> None:
        await ws.accept()
        self._connections.add(ws)

    def disconnect(self, ws: WebSocket) -> None:
        self._connections.discard(ws)

    async def broadcast_json(self, payload: dict) -> None:
        dead: List[WebSocket] = []
        for conn in list(self._connections):
            try:
                await conn.send_json(payload)
            except Exception:
                dead.append(conn)
        for conn in dead:
            self._connections.discard(conn)

    async def poll_mt5_deals_loop(self) -> None:
        while True:
            try:
                if self._connections:
                    history = mt5_client.get_history(hours=24, limit=20)
                    if history.mt5_status == Mt5ConnectionStatus.CONNECTED:
                        if not self._seen_deal_ids:
                            self._seen_deal_ids.update(d.id for d in history.deals)
                        else:
                            for deal in reversed(history.deals):
                                if deal.id not in self._seen_deal_ids:
                                    self._seen_deal_ids.add(deal.id)
                                    await self.broadcast_json(
                                        {
                                            "type": "ORDER_EVENT",
                                            "order_event": {
                                                "id": deal.id,
                                                "ticket": deal.ticket,
                                                "event_type": deal.event_type,
                                                "symbol": deal.symbol,
                                                "side": deal.side,
                                                "volume_lots": deal.volume_lots,
                                                "execution_price": deal.execution_price,
                                                "realized_pnl": deal.realized_pnl,
                                                "timestamp": deal.timestamp_utc,
                                                "strategy_tag": f"MT5 Magic #{deal.magic}",
                                                "comment": deal.comment,
                                            },
                                        }
                                    )
            except Exception:
                pass
            await asyncio.sleep(2.0)


stream_manager = OrderStreamManager()


@app.on_event("startup")
async def on_startup() -> None:
    asyncio.create_task(stream_manager.poll_mt5_deals_loop())


@app.get("/api/health", response_model=HealthResponse, dependencies=[Depends(verify_bearer_token)])
async def get_health() -> HealthResponse:
    t0 = time.perf_counter()
    mt5_ok, _ = mt5_client.ensure_connected()
    snap = robot_adapter.get_runtime_snapshot()
    elapsed_ms = max(1, int((time.perf_counter() - t0) * 1000))
    return HealthResponse(
        status="ok",
        mt5_status=Mt5ConnectionStatus.CONNECTED if mt5_ok else Mt5ConnectionStatus.DISCONNECTED,
        mt5_connected=mt5_ok,
        robot_status=snap["robot_status"],
        robot_mode=snap["robot_mode"],
        robot_script_configured=snap["robot_script_configured"],
        robot_script_exists=snap["robot_script_exists"],
        windows_host=socket.gethostname(),
        python_version=platform.python_version(),
        demo_only_guard=settings.botcontrol_demo_only,
        latency_ms=elapsed_ms,
        server_time_utc=utc_now_iso(),
    )


@app.get("/api/status", response_model=RobotStatusResponse, dependencies=[Depends(verify_bearer_token)])
async def get_status() -> RobotStatusResponse:
    mt5_ok, mt5_err = mt5_client.ensure_connected()
    snap = robot_adapter.get_runtime_snapshot()
    warning = None
    if snap["emergency_active"]:
        warning = "EMERGENCY: New order entries blocked. Existing positions preserved."
    elif not mt5_ok:
        warning = mt5_err

    return RobotStatusResponse(
        robot_status=snap["robot_status"],
        robot_mode=snap["robot_mode"],
        mt5_status=Mt5ConnectionStatus.CONNECTED if mt5_ok else Mt5ConnectionStatus.DISCONNECTED,
        allow_new_entries=snap["allow_new_entries"],
        allow_position_management=snap["allow_position_management"],
        emergency_active=snap["emergency_active"],
        robot_pid=snap["robot_pid"],
        robot_script_configured=snap["robot_script_configured"],
        robot_script_path_display=snap["robot_script_path_display"],
        last_robot_heartbeat_utc=snap["last_robot_heartbeat_utc"],
        last_data_sent_utc=utc_now_iso(),
        uptime_sec=snap["uptime_sec"],
        windows_host=socket.gethostname(),
        os_version=f"{platform.system()} {platform.release()}",
        cpu_usage_pct=round(float(psutil.cpu_percent(interval=None)), 1),
        ram_usage_pct=round(float(psutil.virtual_memory().percent), 1),
        demo_only_guard=settings.botcontrol_demo_only,
        warning_message=warning,
    )


@app.get("/api/account", response_model=AccountResponse, dependencies=[Depends(verify_bearer_token)])
async def get_account() -> AccountResponse:
    return mt5_client.get_account()


@app.get("/api/positions", response_model=PositionsResponse, dependencies=[Depends(verify_bearer_token)])
async def get_positions() -> PositionsResponse:
    return mt5_client.get_positions()


@app.get("/api/history", response_model=HistoryResponse, dependencies=[Depends(verify_bearer_token)])
async def get_history(limit: int = 50) -> HistoryResponse:
    safe_limit = max(1, min(limit, 200))
    return mt5_client.get_history(limit=safe_limit)


@app.get("/api/market", response_model=MarketQuoteResponse, dependencies=[Depends(verify_bearer_token)])
async def get_market(symbol: str = "XAUUSD") -> MarketQuoteResponse:
    return mt5_client.get_market_quote(symbol=symbol)


def _build_ack(action: str, success: bool, message: str) -> CommandAckResponse:
    mt5_ok, _ = mt5_client.ensure_connected()
    snap = robot_adapter.get_runtime_snapshot()
    return CommandAckResponse(
        success=success,
        action=action,
        message=message,
        robot_status=snap["robot_status"],
        robot_mode=snap["robot_mode"],
        mt5_status=Mt5ConnectionStatus.CONNECTED if mt5_ok else Mt5ConnectionStatus.DISCONNECTED,
        timestamp_utc=utc_now_iso(),
    )


@app.post("/api/robot/start", response_model=CommandAckResponse, dependencies=[Depends(verify_bearer_token)])
async def start_robot(request: Request) -> CommandAckResponse:
    mt5_ok, mt5_err = mt5_client.ensure_connected()
    if not mt5_ok:
        msg = mt5_err or "Cannot START robot while MetaTrader 5 is DISCONNECTED"
        audit_logger.record("START", "REJECTED", msg, request)
        return _build_ack("START", False, msg)

    ok, msg = await robot_adapter.start()
    audit_logger.record("START", "SUCCESS" if ok else "REJECTED", msg, request)
    if ok:
        await stream_manager.broadcast_json({"type": "BOT_STATE", "bot_state": "RUNNING", "message": msg})
    return _build_ack("START", ok, msg)


@app.post("/api/robot/stop", response_model=CommandAckResponse, dependencies=[Depends(verify_bearer_token)])
async def stop_robot(request: Request) -> CommandAckResponse:
    ok, msg = await robot_adapter.stop()
    audit_logger.record("STOP", "SUCCESS" if ok else "REJECTED", msg, request)
    if ok:
        await stream_manager.broadcast_json({"type": "BOT_STATE", "bot_state": "STOPPED", "message": msg})
    return _build_ack("STOP", ok, msg)


@app.post("/api/robot/pause", response_model=CommandAckResponse, dependencies=[Depends(verify_bearer_token)])
async def pause_robot(request: Request) -> CommandAckResponse:
    ok, msg = await robot_adapter.pause()
    audit_logger.record("PAUSE", "SUCCESS" if ok else "REJECTED", msg, request)
    if ok:
        await stream_manager.broadcast_json({"type": "BOT_STATE", "bot_state": "PAUSED", "message": msg})
    return _build_ack("PAUSE", ok, msg)


@app.post("/api/robot/resume", response_model=CommandAckResponse, dependencies=[Depends(verify_bearer_token)])
async def resume_robot(request: Request) -> CommandAckResponse:
    mt5_ok, mt5_err = mt5_client.ensure_connected()
    if not mt5_ok:
        msg = mt5_err or "Cannot RESUME while MetaTrader 5 is DISCONNECTED"
        audit_logger.record("RESUME", "REJECTED", msg, request)
        return _build_ack("RESUME", False, msg)

    ok, msg = await robot_adapter.resume()
    audit_logger.record("RESUME", "SUCCESS" if ok else "REJECTED", msg, request)
    if ok:
        await stream_manager.broadcast_json({"type": "BOT_STATE", "bot_state": "RUNNING", "message": msg})
    return _build_ack("RESUME", ok, msg)


@app.post("/api/robot/emergency", response_model=CommandAckResponse, dependencies=[Depends(verify_bearer_token)])
async def emergency_halt(request: Request) -> CommandAckResponse:
    ok, msg = await robot_adapter.emergency()
    audit_logger.record("EMERGENCY", "SUCCESS" if ok else "REJECTED", msg, request)
    if ok:
        await stream_manager.broadcast_json({"type": "BOT_STATE", "bot_state": "EMERGENCY", "message": msg})
    return _build_ack("EMERGENCY", ok, msg)


@app.post("/api/positions/{ticket}/close", response_model=CommandAckResponse, dependencies=[Depends(verify_bearer_token)])
async def close_single_position(ticket: int, request: Request) -> CommandAckResponse:
    ok, msg = mt5_client.close_position_by_ticket(ticket)
    audit_logger.record(f"CLOSE_POSITION:{ticket}", "SUCCESS" if ok else "FAILED", msg, request)
    return _build_ack("CLOSE_POSITION", ok, msg)


@app.post("/api/positions/close-all", response_model=CommandAckResponse, dependencies=[Depends(verify_bearer_token)])
async def close_all_positions(payload: CloseAllRequest, request: Request) -> CommandAckResponse:
    if not payload.confirm or payload.confirmation_phrase.strip().upper() != "CLOSE ALL":
        audit_logger.record("CLOSE_ALL", "REJECTED", "Missing explicit CLOSE ALL confirmation", request)
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Explicit confirmation required: confirm=true and confirmation_phrase='CLOSE ALL'",
        )
    ok, msg = mt5_client.close_all_positions()
    audit_logger.record("CLOSE_ALL", "SUCCESS" if ok else "FAILED", msg, request)
    return _build_ack("CLOSE_ALL", ok, msg)


@app.get("/api/audit", response_model=List[CommandAuditEntry], dependencies=[Depends(verify_bearer_token)])
async def get_command_audit(limit: int = 40) -> List[CommandAuditEntry]:
    return audit_logger.read_recent(limit=max(1, min(limit, 100)))


@app.websocket("/ws/orders")
async def websocket_orders(websocket: WebSocket) -> None:
    auth_header = websocket.headers.get("authorization")
    if not verify_ws_token(auth_header):
        await websocket.close(code=1008)
        return

    await stream_manager.connect(websocket)
    try:
        while True:
            await websocket.receive_text()
    except WebSocketDisconnect:
        stream_manager.disconnect(websocket)
    except Exception:
        stream_manager.disconnect(websocket)
