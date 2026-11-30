from enum import Enum
from typing import List, Optional
from pydantic import BaseModel, Field


class RobotOnlineStatus(str, Enum):
    ONLINE = "ONLINE"
    OFFLINE = "OFFLINE"


class RobotMode(str, Enum):
    RUNNING = "RUNNING"
    PAUSED = "PAUSED"
    STOPPED = "STOPPED"
    EMERGENCY = "EMERGENCY"


class Mt5ConnectionStatus(str, Enum):
    CONNECTED = "CONNECTED"
    DISCONNECTED = "DISCONNECTED"


class HealthResponse(BaseModel):
    status: str
    service: str = "botcontrol-fastapi"
    mt5_status: Mt5ConnectionStatus
    mt5_connected: bool
    robot_status: RobotOnlineStatus
    robot_mode: RobotMode
    robot_script_configured: bool
    robot_script_exists: bool
    windows_host: str
    python_version: str
    demo_only_guard: bool
    latency_ms: int = 0
    server_time_utc: str


class RobotStatusResponse(BaseModel):
    robot_status: RobotOnlineStatus
    robot_mode: RobotMode
    mt5_status: Mt5ConnectionStatus
    allow_new_entries: bool
    allow_position_management: bool
    emergency_active: bool
    robot_pid: Optional[int] = None
    robot_script_configured: bool
    robot_script_path_display: str
    last_robot_heartbeat_utc: Optional[str] = None
    last_data_sent_utc: str
    uptime_sec: int = 0
    windows_host: str
    os_version: str
    cpu_usage_pct: float
    ram_usage_pct: float
    demo_only_guard: bool
    warning_message: Optional[str] = None


class AccountResponse(BaseModel):
    mt5_status: Mt5ConnectionStatus
    login: Optional[int] = None
    broker_server: Optional[str] = None
    currency: Optional[str] = None
    trade_mode: Optional[str] = None
    balance: Optional[float] = None
    equity: Optional[float] = None
    margin: Optional[float] = None
    free_margin: Optional[float] = None
    margin_level_pct: Optional[float] = None
    floating_pnl: Optional[float] = None
    leverage: Optional[int] = None
    updated_utc: str
    error: Optional[str] = None


class PositionItem(BaseModel):
    ticket: int
    symbol: str
    side: str
    volume_lots: float
    open_price: float
    current_price: float
    stop_loss: Optional[float] = None
    take_profit: Optional[float] = None
    unrealized_pnl: float
    swap: float = 0.0
    opened_at_utc: str
    magic: int = 0
    comment: str = ""


class PositionsResponse(BaseModel):
    mt5_status: Mt5ConnectionStatus
    count: int
    total_floating_pnl: float
    positions: List[PositionItem]
    updated_utc: str
    error: Optional[str] = None


class HistoryDealItem(BaseModel):
    id: str
    ticket: int
    order: int
    event_type: str
    symbol: str
    side: str
    volume_lots: float
    execution_price: float
    realized_pnl: Optional[float] = None
    commission: float = 0.0
    swap: float = 0.0
    timestamp_utc: str
    comment: str = ""
    magic: int = 0


class HistoryResponse(BaseModel):
    mt5_status: Mt5ConnectionStatus
    count: int
    deals: List[HistoryDealItem]
    updated_utc: str
    error: Optional[str] = None


class MarketQuoteResponse(BaseModel):
    mt5_status: Mt5ConnectionStatus
    symbol: str
    bid: Optional[float] = None
    ask: Optional[float] = None
    last: Optional[float] = None
    spread_points: Optional[int] = None
    tick_time_utc: Optional[str] = None
    updated_utc: str
    error: Optional[str] = None


class CommandAckResponse(BaseModel):
    success: bool
    action: str
    message: str
    robot_status: RobotOnlineStatus
    robot_mode: RobotMode
    mt5_status: Mt5ConnectionStatus
    timestamp_utc: str


class CloseAllRequest(BaseModel):
    confirm: bool = Field(..., description="Must be true to execute Close All")
    confirmation_phrase: str = Field(..., description="Must match 'CLOSE ALL'")


class CommandAuditEntry(BaseModel):
    timestamp_utc: str
    action: str
    outcome: str
    detail: str
    client_ip: str
