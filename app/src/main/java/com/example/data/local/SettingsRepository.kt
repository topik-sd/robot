package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.security.CryptoManager
import com.example.data.model.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.botControlDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "botcontrol_secure_prefs"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SERVER_BASE_URL = stringPreferencesKey("server_base_url")
        val ENCRYPTED_API_TOKEN = stringPreferencesKey("encrypted_api_token")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val BIOMETRIC_CRITICAL_ACTIONS = booleanPreferencesKey("biometric_critical_actions")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_ORDER_FILLED = booleanPreferencesKey("notify_order_filled")
        val NOTIFY_ORDER_CLOSED = booleanPreferencesKey("notify_order_closed")
        val NOTIFY_BOT_HEALTH = booleanPreferencesKey("notify_bot_health")
        val POLLING_INTERVAL_SEC = intPreferencesKey("polling_interval_sec")
    }

    val preferencesFlow: Flow<AppPreferences> = context.botControlDataStore.data.map { prefs ->
        val encryptedToken = prefs[Keys.ENCRYPTED_API_TOKEN].orEmpty()
        AppPreferences(
            serverBaseUrl = prefs[Keys.SERVER_BASE_URL].orEmpty(),
            apiToken = CryptoManager.decrypt(encryptedToken),
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: true,
            biometricForCriticalActions = prefs[Keys.BIOMETRIC_CRITICAL_ACTIONS] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notifyOrderFilled = prefs[Keys.NOTIFY_ORDER_FILLED] ?: true,
            notifyOrderClosed = prefs[Keys.NOTIFY_ORDER_CLOSED] ?: true,
            notifyBotHealth = prefs[Keys.NOTIFY_BOT_HEALTH] ?: true,
            pollingIntervalSec = prefs[Keys.POLLING_INTERVAL_SEC] ?: 3
        )
    }

    suspend fun saveConnectionConfig(baseUrl: String, plainApiToken: String) {
        val encrypted = CryptoManager.encrypt(plainApiToken.trim())
        context.botControlDataStore.edit { prefs ->
            prefs[Keys.SERVER_BASE_URL] = baseUrl.trim()
            prefs[Keys.ENCRYPTED_API_TOKEN] = encrypted
        }
    }

    suspend fun updateSecuritySettings(
        biometricLockEnabled: Boolean,
        biometricForCriticalActions: Boolean
    ) {
        context.botControlDataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_LOCK_ENABLED] = biometricLockEnabled
            prefs[Keys.BIOMETRIC_CRITICAL_ACTIONS] = biometricForCriticalActions
        }
    }

    suspend fun updateNotificationSettings(
        notificationsEnabled: Boolean,
        notifyOrderFilled: Boolean,
        notifyOrderClosed: Boolean,
        notifyBotHealth: Boolean
    ) {
        context.botControlDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = notificationsEnabled
            prefs[Keys.NOTIFY_ORDER_FILLED] = notifyOrderFilled
            prefs[Keys.NOTIFY_ORDER_CLOSED] = notifyOrderClosed
            prefs[Keys.NOTIFY_BOT_HEALTH] = notifyBotHealth
        }
    }

    suspend fun updatePollingInterval(seconds: Int) {
        context.botControlDataStore.edit { prefs ->
            prefs[Keys.POLLING_INTERVAL_SEC] = seconds.coerceIn(1, 30)
        }
    }
}
