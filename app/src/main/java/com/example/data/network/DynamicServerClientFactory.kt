package com.example.data.network

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object DynamicServerClientFactory {

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val withSlash = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        return withSlash
    }

    fun isValidEndpointUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    fun isInsecureCleartextUrl(rawUrl: String): Boolean {
        return rawUrl.trim().startsWith("http://", ignoreCase = true)
    }

    fun buildOkHttpClient(apiToken: String): OkHttpClient {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
            redactHeader("X-API-Key")
        }

        return OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val builder = original.newBuilder()
                    .header("Accept", "application/json")
                if (apiToken.isNotBlank()) {
                    builder.header("Authorization", "Bearer $apiToken")
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(loggingInterceptor)
            .build()
    }

    fun createService(baseUrl: String, apiToken: String): BotFastApiService {
        val normalized = normalizeBaseUrl(baseUrl)
        require(isValidEndpointUrl(normalized)) {
            "Server URL must start with https:// or http://"
        }

        val client = buildOkHttpClient(apiToken)
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(BotFastApiService::class.java)
    }

    fun buildWebSocketUrl(baseUrl: String): String {
        val normalized = normalizeBaseUrl(baseUrl).removeSuffix("/")
        val wsBase = when {
            normalized.startsWith("https://", ignoreCase = true) ->
                "wss://" + normalized.removePrefix("https://").removePrefix("HTTPS://")
            normalized.startsWith("http://", ignoreCase = true) ->
                "ws://" + normalized.removePrefix("http://").removePrefix("HTTP://")
            else -> normalized
        }
        return "$wsBase/ws/orders"
    }
}
