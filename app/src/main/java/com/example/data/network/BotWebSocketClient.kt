package com.example.data.network

import com.example.data.model.WsEventEnvelope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

enum class WebSocketStatus {
    IDLE,
    CONNECTING,
    LIVE,
    CLOSED,
    FAILED
}

class BotWebSocketClient {

    private var webSocket: WebSocket? = null
    private var client: OkHttpClient? = null

    private val envelopeAdapter = DynamicServerClientFactory.moshi
        .adapter(WsEventEnvelope::class.java)

    private val _events = MutableSharedFlow<WsEventEnvelope>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<WsEventEnvelope> = _events.asSharedFlow()

    private val _status = MutableStateFlow(WebSocketStatus.IDLE)
    val status: StateFlow<WebSocketStatus> = _status.asStateFlow()

    fun connect(baseUrl: String, apiToken: String) {
        disconnect()
        if (!DynamicServerClientFactory.isValidEndpointUrl(baseUrl)) {
            _status.value = WebSocketStatus.FAILED
            return
        }

        val wsUrl = DynamicServerClientFactory.buildWebSocketUrl(baseUrl)
        val okHttp = DynamicServerClientFactory.buildOkHttpClient(apiToken)
        client = okHttp
        _status.value = WebSocketStatus.CONNECTING

        val request = Request.Builder()
            .url(wsUrl)
            .build()

        webSocket = okHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _status.value = WebSocketStatus.LIVE
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { envelopeAdapter.fromJson(text) }
                    .getOrNull()
                    ?.let { envelope -> _events.tryEmit(envelope) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                _status.value = WebSocketStatus.CLOSED
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _status.value = WebSocketStatus.CLOSED
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _status.value = WebSocketStatus.FAILED
            }
        })
    }

    fun disconnect() {
        runCatching { webSocket?.close(1000, "Client disconnected") }
        webSocket = null
        client?.dispatcher?.executorService?.shutdown()
        client = null
        _status.value = WebSocketStatus.IDLE
    }
}
