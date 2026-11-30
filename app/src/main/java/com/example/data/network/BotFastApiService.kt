package com.example.data.network

import com.example.data.model.AccountResponse
import com.example.data.model.CloseAllRequest
import com.example.data.model.CommandAckResponse
import com.example.data.model.CommandAuditEntry
import com.example.data.model.HealthCheckResponse
import com.example.data.model.HistoryResponse
import com.example.data.model.MarketQuoteResponse
import com.example.data.model.PositionsResponse
import com.example.data.model.RobotStatusResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface BotFastApiService {

    @GET("api/health")
    suspend fun getHealth(): HealthCheckResponse

    @GET("api/status")
    suspend fun getStatus(): RobotStatusResponse

    @GET("api/account")
    suspend fun getAccount(): AccountResponse

    @GET("api/positions")
    suspend fun getPositions(): PositionsResponse

    @GET("api/history")
    suspend fun getHistory(@Query("limit") limit: Int = 50): HistoryResponse

    @GET("api/market")
    suspend fun getMarket(@Query("symbol") symbol: String = "XAUUSD"): MarketQuoteResponse

    @POST("api/robot/start")
    suspend fun startRobot(): CommandAckResponse

    @POST("api/robot/stop")
    suspend fun stopRobot(): CommandAckResponse

    @POST("api/robot/pause")
    suspend fun pauseRobot(): CommandAckResponse

    @POST("api/robot/resume")
    suspend fun resumeRobot(): CommandAckResponse

    @POST("api/robot/emergency")
    suspend fun emergencyRobot(): CommandAckResponse

    @POST("api/positions/{ticket}/close")
    suspend fun closePosition(@Path("ticket") ticket: Long): CommandAckResponse

    @POST("api/positions/close-all")
    suspend fun closeAllPositions(@Body request: CloseAllRequest): CommandAckResponse

    @GET("api/audit")
    suspend fun getCommandAudit(@Query("limit") limit: Int = 40): List<CommandAuditEntry>
}
