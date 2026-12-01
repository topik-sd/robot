package com.example.data.repository

import com.example.core.notifications.NotificationHelper
import com.example.data.model.AccountResponse
import com.example.data.model.AppPreferences
import com.example.data.model.BridgeConnectionState
import com.example.data.model.CloseAllRequest
import com.example.data.model.CommandAckResponse
import com.example.data.model.CommandAuditEntry
import com.example.data.model.HealthCheckResponse
import com.example.data.model.HistoryResponse
import com.example.data.model.MarketQuoteResponse
import com.example.data.model.Mt5ConnectionStatus
import com.example.data.model.OrderEventType
import com.example.data.model.OrderExecutionEvent
import com.example.data.model.OrderSide
import com.example.data.model.PositionsResponse
import com.example.data.model.RobotCommandType
import com.example.data.model.RobotMode
import com.example.data.model.RobotOnlineStatus
import com.example.data.model.RobotStatusResponse
import com.example.data.model.TradingPosition
import com.example.data.network.BotFastApiService
import com.example.data.network.BotWebSocketClient
import com.example.data.network.DynamicServerClientFactory
import com.example.data.network.WebSocketStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class BotLiveSnapshot(
    val connectionState: BridgeConnectionState = BridgeConnectionState.DISCONNECTED,
    val webSocketStatus: WebSocketStatus = WebSocketStatus.IDLE,
    val robotStatus: RobotStatusResponse = RobotStatusResponse(),
    val account: AccountResponse = AccountResponse(),
    val marketQuote: MarketQuoteResponse = MarketQuoteResponse(),
    val marketQuotes: List<MarketQuoteResponse> = emptyList(),
    val positions: List<TradingPosition> = emptyList(),
    val orderHistory: List<OrderExecutionEvent> = emptyList(),
    val auditLog: List<CommandAuditEntry> = emptyList(),
    val observedEquityCurve: List<Double> = emptyList(),
    val lastSyncUtc: String = "--",
    val lastError: String? = null,
    val latencyMs: Int = 0
)

class BotControlRepository(
    private val notificationHelper: NotificationHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val webSocketClient = BotWebSocketClient()

    private val _snapshot = MutableStateFlow(BotLiveSnapshot())
    val snapshot: StateFlow<BotLiveSnapshot> = _snapshot.asStateFlow()

    private var currentPrefs = AppPreferences()
    private var apiService: BotFastApiService? = null
    private var pollingJob: Job? = null
    private var reconnectJob: Job? = null
    private var wsCollectJob: Job? = null
    private val notifiedOrderIds = HashSet<String>()
    private var reconnectAttempt = 0

    init {
        observeWebSocket()
    }

    private fun observeWebSocket() {
        wsCollectJob?.cancel()
        wsCollectJob = scope.launch {
            launch {
                webSocketClient.status.collect { wsState ->
                    _snapshot.update { it.copy(webSocketStatus = wsState) }
                    if (wsState == WebSocketStatus.LIVE) {
                        reconnectAttempt = 0
                    } else if ((wsState == WebSocketStatus.FAILED || wsState == WebSocketStatus.CLOSED) &&
                        DynamicServerClientFactory.isValidEndpointUrl(currentPrefs.serverBaseUrl)
                    ) {
                        scheduleWebSocketReconnect()
                    }
                }
            }
            launch {
                webSocketClient.events.collect { envelope ->
                    envelope.orderEvent?.let { event ->
                        handleIncomingOrderEvent(event, triggerNotification = true)
                    }
                    envelope.botState?.let { newMode ->
                        val prevMode = _snapshot.value.robotStatus.robotMode
                        _snapshot.update { current ->
                            current.copy(robotStatus = current.robotStatus.copy(robotMode = newMode))
                        }
                        if (prevMode != newMode &&
                            currentPrefs.notificationsEnabled &&
                            currentPrefs.notifyBotHealth
                        ) {
                            notificationHelper.notifyBotHealth(
                                title = "BotControl: ${newMode.name}",
                                message = envelope.message ?: "Robot mode updated to ${newMode.name}"
                            )
                        }
                    }
                }
            }
        }
    }

    private fun scheduleWebSocketReconnect() {
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            val backoffSec = when (reconnectAttempt) {
                0 -> 2L
                1 -> 4L
                2 -> 8L
                else -> 15L
            }
            reconnectAttempt++
            delay(backoffSec * 1000L)
            if (DynamicServerClientFactory.isValidEndpointUrl(currentPrefs.serverBaseUrl) &&
                webSocketClient.status.value != WebSocketStatus.LIVE
            ) {
                webSocketClient.connect(currentPrefs.serverBaseUrl, currentPrefs.apiToken)
            }
        }
    }

    fun applyPreferences(prefs: AppPreferences) {
        val changed =
            prefs.serverBaseUrl != currentPrefs.serverBaseUrl ||
                prefs.apiToken != currentPrefs.apiToken ||
                prefs.pollingIntervalSec != currentPrefs.pollingIntervalSec

        currentPrefs = prefs
        if (!changed) return

        if (DynamicServerClientFactory.isValidEndpointUrl(prefs.serverBaseUrl)) {
            connectLiveBridge(prefs)
        } else {
            stopLiveNetwork()
            _snapshot.value = BotLiveSnapshot(
                connectionState = BridgeConnectionState.DISCONNECTED,
                lastError = "Server FastAPI belum dikonfigurasi"
            )
        }
    }

    private fun connectLiveBridge(prefs: AppPreferences) {
        stopLiveNetwork()
        apiService = runCatching {
            DynamicServerClientFactory.createService(prefs.serverBaseUrl, prefs.apiToken)
        }.getOrNull()

        if (apiService == null) {
            _snapshot.update {
                it.copy(
                    connectionState = BridgeConnectionState.ERROR,
                    lastError = "URL server FastAPI tidak valid"
                )
            }
            return
        }

        _snapshot.update {
            it.copy(
                connectionState = BridgeConnectionState.CONNECTING,
                lastError = null
            )
        }

        reconnectAttempt = 0
        webSocketClient.connect(prefs.serverBaseUrl, prefs.apiToken)

        pollingJob = scope.launch {
            while (isActive) {
                refreshLiveNow()
                delay(prefs.pollingIntervalSec * 1000L)
            }
        }
    }

    private fun stopLiveNetwork() {
        pollingJob?.cancel()
        pollingJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        webSocketClient.disconnect()
        apiService = null
    }

    suspend fun refreshLiveNow() {
        val service = apiService ?: return
        val startedAt = System.currentTimeMillis()
        runCatching {
            coroutineScope {
                val statusDef = async { service.getStatus() }
                val accountDef = async { service.getAccount() }
                val positionsDef = async { service.getPositions() }
                val historyDef = async { service.getHistory(limit = 50) }
                val auditDef = async { runCatching { service.getCommandAudit(40) }.getOrDefault(emptyList()) }

                val status = statusDef.await()
                val selectedSymbols = status.activeSymbols
                    .asSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(5)
                    .toList()
                val marketQuotes = selectedSymbols.map { symbol ->
                    async { runCatching { service.getMarket(symbol) }.getOrNull() }
                }.awaitAll().filterNotNull()

                LoadedBundle(
                    status = status,
                    account = accountDef.await(),
                    positions = positionsDef.await(),
                    history = historyDef.await(),
                    markets = marketQuotes,
                    audit = auditDef.await()
                )
            }
        }.onSuccess { bundle ->
            val rtt = (System.currentTimeMillis() - startedAt).toInt().coerceAtLeast(1)
            val deals = bundle.history.deals
            if (notifiedOrderIds.isEmpty()) {
                notifiedOrderIds.addAll(deals.map { it.id })
            } else {
                deals.take(5).forEach { event ->
                    if (!notifiedOrderIds.contains(event.id)) {
                        handleIncomingOrderEvent(event, triggerNotification = true)
                    }
                }
            }

            _snapshot.update { current ->
                val actualEquity = bundle.account.equity
                val nextCurve = if (actualEquity != null && bundle.account.mt5Status == Mt5ConnectionStatus.CONNECTED) {
                    (current.observedEquityCurve.takeLast(24) + actualEquity)
                } else {
                    current.observedEquityCurve
                }

                current.copy(
                    connectionState = BridgeConnectionState.CONNECTED,
                    robotStatus = bundle.status,
                    account = bundle.account,
                    marketQuote = bundle.markets.firstOrNull() ?: MarketQuoteResponse(),
                    marketQuotes = bundle.markets,
                    positions = bundle.positions.positions,
                    orderHistory = deals,
                    auditLog = bundle.audit,
                    observedEquityCurve = nextCurve,
                    lastSyncUtc = currentUtcTime(),
                    lastError = bundle.account.error ?: bundle.status.warningMessage,
                    latencyMs = rtt
                )
            }
        }.onFailure { err ->
            val errorMessage = formatNetworkError(err)
            _snapshot.update { current ->
                current.copy(
                    connectionState = BridgeConnectionState.ERROR,
                    robotStatus = current.robotStatus.copy(
                        robotStatus = RobotOnlineStatus.OFFLINE,
                        mt5Status = Mt5ConnectionStatus.DISCONNECTED
                    ),
                    account = current.account.copy(mt5Status = Mt5ConnectionStatus.DISCONNECTED),
                    marketQuote = current.marketQuote.copy(mt5Status = Mt5ConnectionStatus.DISCONNECTED),
                    marketQuotes = current.marketQuotes.map { it.copy(mt5Status = Mt5ConnectionStatus.DISCONNECTED) },
                    lastError = errorMessage
                )
            }
        }
    }

    suspend fun testConnection(baseUrl: String, apiToken: String): Result<HealthCheckResponse> {
        return runCatching {
            val service = DynamicServerClientFactory.createService(baseUrl, apiToken)
            val started = System.currentTimeMillis()
            val health = service.getHealth()
            val measured = (System.currentTimeMillis() - started).toInt().coerceAtLeast(1)
            health.copy(latencyMs = if (health.latencyMs > 0) health.latencyMs else measured)
        }.recoverCatching { err ->
            throw IllegalStateException(formatNetworkError(err))
        }
    }

    suspend fun sendRobotCommand(command: RobotCommandType): Result<CommandAckResponse> {
        val service = apiService
            ?: return Result.failure(IllegalStateException("Server FastAPI belum dikonfigurasi atau terputus"))

        return runCatching {
            val ack = when (command) {
                RobotCommandType.START -> service.startRobot()
                RobotCommandType.STOP -> service.stopRobot()
                RobotCommandType.PAUSE -> service.pauseRobot()
                RobotCommandType.RESUME -> service.resumeRobot()
                RobotCommandType.EMERGENCY -> service.emergencyRobot()
                RobotCommandType.CLOSE_ALL -> service.closeAllPositions(
                    CloseAllRequest(confirm = true, confirmationPhrase = "CLOSE ALL")
                )
            }
            refreshLiveNow()
            if (ack.success && currentPrefs.notificationsEnabled && currentPrefs.notifyBotHealth) {
                notificationHelper.notifyBotHealth(
                    title = "Perintah Dikonfirmasi: ${ack.action}",
                    message = ack.message
                )
            }
            ack
        }.recoverCatching { err ->
            throw IllegalStateException(formatNetworkError(err))
        }
    }

    suspend fun closePosition(ticket: Long): Result<CommandAckResponse> {
        val service = apiService
            ?: return Result.failure(IllegalStateException("Server FastAPI belum dikonfigurasi"))

        return runCatching {
            val ack = service.closePosition(ticket)
            refreshLiveNow()
            ack
        }.recoverCatching { err ->
            throw IllegalStateException(formatNetworkError(err))
        }
    }

    fun dispatchTestOrderNotification() {
        val sampleEvent = OrderExecutionEvent(
            id = "alert-check-${UUID.randomUUID()}",
            ticket = 0L,
            eventType = OrderEventType.ORDER_FILLED,
            symbol = "XAUUSD",
            side = OrderSide.BUY,
            volumeLots = 0.01,
            executionPrice = _snapshot.value.marketQuote.ask ?: 0.0,
            realizedPnl = null,
            timestampUtc = currentUtcTime(),
            strategyTag = "NotificationChannelCheck",
            comment = "Uji kanal notifikasi Android BotControl"
        )
        notificationHelper.notifyOrderExecution(sampleEvent)
    }

    private fun handleIncomingOrderEvent(event: OrderExecutionEvent, triggerNotification: Boolean) {
        val isNew = notifiedOrderIds.add(event.id)
        _snapshot.update { current ->
            val updatedHistory = (listOf(event) + current.orderHistory)
                .distinctBy { it.id }
                .take(80)
            current.copy(orderHistory = updatedHistory)
        }

        if (triggerNotification && isNew && currentPrefs.notificationsEnabled) {
            val shouldNotify = when (event.eventType) {
                OrderEventType.ORDER_FILLED, OrderEventType.ORDER_REJECTED ->
                    currentPrefs.notifyOrderFilled
                OrderEventType.ORDER_CLOSED, OrderEventType.TP_HIT, OrderEventType.SL_HIT ->
                    currentPrefs.notifyOrderClosed
            }
            if (shouldNotify) {
                notificationHelper.notifyOrderExecution(event)
            }
        }
    }

    private fun formatNetworkError(err: Throwable): String {
        return when (err) {
            is HttpException -> when (err.code()) {
                401 -> "Autentikasi API gagal (401): Token tidak cocok dengan server FastAPI"
                503 -> "Server belum siap (503): Periksa konfigurasi .env atau MT5 di Windows 11"
                else -> "Server FastAPI merespons HTTP ${err.code()}"
            }
            else -> err.localizedMessage ?: "Server FastAPI tidak dapat dihubungi"
        }
    }

    private fun currentUtcTime(): String {
        val sdf = SimpleDateFormat("HH:mm:ss 'UTC'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private data class LoadedBundle(
        val status: RobotStatusResponse,
        val account: AccountResponse,
        val positions: PositionsResponse,
        val history: HistoryResponse,
        val markets: List<MarketQuoteResponse>,
        val audit: List<CommandAuditEntry>
    )
}
