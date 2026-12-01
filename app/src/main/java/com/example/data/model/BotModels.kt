package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class RobotOnlineStatus {
    ONLINE,
    OFFLINE
}

enum class RobotMode {
    RUNNING,
    PAUSED,
    STOPPED,
    EMERGENCY
}

enum class Mt5ConnectionStatus {
    CONNECTED,
    DISCONNECTED
}

enum class BridgeConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class OrderSide {
    BUY,
    SELL
}

enum class OrderEventType {
    ORDER_FILLED,
    ORDER_CLOSED,
    TP_HIT,
    SL_HIT,
    ORDER_REJECTED
}

enum class RobotCommandType {
    START,
    STOP,
    PAUSE,
    RESUME,
    EMERGENCY,
    CLOSE_ALL
}

@JsonClass(generateAdapter = true)
data class HealthCheckResponse(
    @Json(name = "status") val status: String = "ok",
    @Json(name = "service") val service: String = "botcontrol-fastapi",
    @Json(name = "mt5_status") val mt5Status: Mt5ConnectionStatus = Mt5ConnectionStatus.DISCONNECTED,
    @Json(name = "mt5_connected") val mt5Connected: Boolean = false,
    @Json(name = "robot_status") val robotStatus: RobotOnlineStatus = RobotOnlineStatus.OFFLINE,
    @Json(name = "active_symbols") val activeSymbols: List<String> = emptyList(),
    @Json(name = "robot_mode") val robotMode: RobotMode = RobotMode.STOPPED,
    @Json(name = "robot_script_configured") val robotScriptConfigured: Boolean = false,
    @Json(name = "robot_script_exists") val robotScriptExists: Boolean = false,
    @Json(name = "windows_host") val windowsHost: String = "--",
    @Json(name = "python_version") val pythonVersion: String = "--",
    @Json(name = "demo_only_guard") val demoOnlyGuard: Boolean = true,
    @Json(name = "latency_ms") val latencyMs: Int = 0,
    @Json(name = "server_time_utc") val serverTimeUtc: String = "--"
)

@JsonClass(generateAdapter = true)
data class RobotStatusResponse(
    @Json(name = "robot_status") val robotStatus: RobotOnlineStatus = RobotOnlineStatus.OFFLINE,
    @Json(name = "robot_mode") val robotMode: RobotMode = RobotMode.STOPPED,
    @Json(name = "mt5_status") val mt5Status: Mt5ConnectionStatus = Mt5ConnectionStatus.DISCONNECTED,
    @Json(name = "allow_new_entries") val allowNewEntries: Boolean = false,
    @Json(name = "allow_position_management") val allowPositionManagement: Boolean = true,
    @Json(name = "emergency_active") val emergencyActive: Boolean = false,
    @Json(name = "robot_pid") val robotPid: Int? = null,
    @Json(name = "robot_script_configured") val robotScriptConfigured: Boolean = false,
    @Json(name = "robot_script_path_display") val robotScriptPathDisplay: String = "Not configured",
    @Json(name = "last_robot_heartbeat_utc") val lastRobotHeartbeatUtc: String? = null,
    @Json(name = "last_data_sent_utc") val lastDataSentUtc: String = "--",
    @Json(name = "uptime_sec") val uptimeSec: Long = 0L,
    @Json(name = "windows_host") val windowsHost: String = "--",
    @Json(name = "os_version") val osVersion: String = "Windows 11",
    @Json(name = "cpu_usage_pct") val cpuUsagePct: Double = 0.0,
    @Json(name = "ram_usage_pct") val ramUsagePct: Double = 0.0,
    @Json(name = "demo_only_guard") val demoOnlyGuard: Boolean = true,
    @Json(name = "warning_message") val warningMessage: String? = null
)

@JsonClass(generateAdapter = true)
data class AccountResponse(
    @Json(name = "mt5_status") val mt5Status: Mt5ConnectionStatus = Mt5ConnectionStatus.DISCONNECTED,
    @Json(name = "login") val login: Long? = null,
    @Json(name = "broker_server") val brokerServer: String? = null,
    @Json(name = "currency") val currency: String? = "USD",
    @Json(name = "trade_mode") val tradeMode: String? = null,
    @Json(name = "balance") val balance: Double? = null,
    @Json(name = "equity") val equity: Double? = null,
    @Json(name = "margin") val margin: Double? = null,
    @Json(name = "free_margin") val freeMargin: Double? = null,
    @Json(name = "margin_level_pct") val marginLevelPct: Double? = null,
    @Json(name = "floating_pnl") val floatingPnl: Double? = null,
    @Json(name = "leverage") val leverage: Int? = null,
    @Json(name = "updated_utc") val updatedUtc: String = "--",
    @Json(name = "error") val error: String? = null
)

@JsonClass(generateAdapter = true)
data class TradingPosition(
    @Json(name = "ticket") val ticket: Long,
    @Json(name = "symbol") val symbol: String,
    @Json(name = "side") val side: OrderSide,
    @Json(name = "volume_lots") val volumeLots: Double,
    @Json(name = "open_price") val openPrice: Double,
    @Json(name = "current_price") val currentPrice: Double,
    @Json(name = "stop_loss") val stopLoss: Double? = null,
    @Json(name = "take_profit") val takeProfit: Double? = null,
    @Json(name = "unrealized_pnl") val unrealizedPnl: Double,
    @Json(name = "swap") val swap: Double = 0.0,
    @Json(name = "opened_at_utc") val openedAtUtc: String,
    @Json(name = "magic") val magic: Long = 0L,
    @Json(name = "comment") val comment: String = ""
)

@JsonClass(generateAdapter = true)
data class PositionsResponse(
    @Json(name = "mt5_status") val mt5Status: Mt5ConnectionStatus = Mt5ConnectionStatus.DISCONNECTED,
    @Json(name = "count") val count: Int = 0,
    @Json(name = "total_floating_pnl") val totalFloatingPnl: Double = 0.0,
    @Json(name = "positions") val positions: List<TradingPosition> = emptyList(),
    @Json(name = "updated_utc") val updatedUtc: String = "--",
    @Json(name = "error") val error: String? = null
)

@JsonClass(generateAdapter = true)
data class OrderExecutionEvent(
    @Json(name = "id") val id: String,
    @Json(name = "ticket") val ticket: Long = 0L,
    @Json(name = "order") val order: Long = 0L,
    @Json(name = "event_type") val eventType: OrderEventType,
    @Json(name = "symbol") val symbol: String,
    @Json(name = "side") val side: OrderSide,
    @Json(name = "volume_lots") val volumeLots: Double,
    @Json(name = "execution_price") val executionPrice: Double,
    @Json(name = "realized_pnl") val realizedPnl: Double? = null,
    @Json(name = "commission") val commission: Double = 0.0,
    @Json(name = "swap") val swap: Double = 0.0,
    @Json(name = "timestamp_utc") val timestampUtc: String = "--",
    @Json(name = "timestamp") val timestamp: String? = null,
    @Json(name = "strategy_tag") val strategyTag: String = "MT5",
    @Json(name = "comment") val comment: String = "",
    @Json(name = "magic") val magic: Long = 0L
) {
    val displayTimestamp: String
        get() = if (!timestamp.isNullOrBlank()) timestamp else timestampUtc
}

@JsonClass(generateAdapter = true)
data class HistoryResponse(
    @Json(name = "mt5_status") val mt5Status: Mt5ConnectionStatus = Mt5ConnectionStatus.DISCONNECTED,
    @Json(name = "count") val count: Int = 0,
    @Json(name = "deals") val deals: List<OrderExecutionEvent> = emptyList(),
    @Json(name = "updated_utc") val updatedUtc: String = "--",
    @Json(name = "error") val error: String? = null
)

@JsonClass(generateAdapter = true)
data class MarketQuoteResponse(
    @Json(name = "mt5_status") val mt5Status: Mt5ConnectionStatus = Mt5ConnectionStatus.DISCONNECTED,
    @Json(name = "symbol") val symbol: String = "XAUUSD",
    @Json(name = "bid") val bid: Double? = null,
    @Json(name = "ask") val ask: Double? = null,
    @Json(name = "last") val last: Double? = null,
    @Json(name = "spread_points") val spreadPoints: Int? = null,
    @Json(name = "tick_time_utc") val tickTimeUtc: String? = null,
    @Json(name = "updated_utc") val updatedUtc: String = "--",
    @Json(name = "error") val error: String? = null
)

@JsonClass(generateAdapter = true)
data class CommandAckResponse(
    @Json(name = "success") val success: Boolean,
    @Json(name = "action") val action: String = "",
    @Json(name = "message") val message: String,
    @Json(name = "robot_status") val robotStatus: RobotOnlineStatus = RobotOnlineStatus.OFFLINE,
    @Json(name = "robot_mode") val robotMode: RobotMode = RobotMode.STOPPED,
    @Json(name = "mt5_status") val mt5Status: Mt5ConnectionStatus = Mt5ConnectionStatus.DISCONNECTED,
    @Json(name = "timestamp_utc") val timestampUtc: String = "--"
)

@JsonClass(generateAdapter = true)
data class CloseAllRequest(
    @Json(name = "confirm") val confirm: Boolean = true,
    @Json(name = "confirmation_phrase") val confirmationPhrase: String = "CLOSE ALL"
)

@JsonClass(generateAdapter = true)
data class CommandAuditEntry(
    @Json(name = "timestamp_utc") val timestampUtc: String,
    @Json(name = "action") val action: String,
    @Json(name = "outcome") val outcome: String,
    @Json(name = "detail") val detail: String,
    @Json(name = "client_ip") val clientIp: String
)

@JsonClass(generateAdapter = true)
data class WsEventEnvelope(
    @Json(name = "type") val type: String,
    @Json(name = "order_event") val orderEvent: OrderExecutionEvent? = null,
    @Json(name = "bot_state") val botState: RobotMode? = null,
    @Json(name = "message") val message: String? = null
)

data class AppPreferences(
    val serverBaseUrl: String = "",
    val apiToken: String = "",
    val biometricLockEnabled: Boolean = true,
    val biometricForCriticalActions: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val notifyOrderFilled: Boolean = true,
    val notifyOrderClosed: Boolean = true,
    val notifyBotHealth: Boolean = true,
    val pollingIntervalSec: Int = 3
)
