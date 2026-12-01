package com.example.ui.state

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.notifications.NotificationHelper
import com.example.core.security.BiometricAuthManager
import com.example.core.security.BiometricCapability
import com.example.data.local.SettingsRepository
import com.example.data.model.AppPreferences
import com.example.data.model.HealthCheckResponse
import com.example.data.model.RobotCommandType
import com.example.data.model.RobotMode
import com.example.data.model.RobotOnlineStatus
import com.example.data.repository.BotControlRepository
import com.example.data.repository.BotLiveSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val health: HealthCheckResponse) : ConnectionTestState
    data class Failure(val error: String) : ConnectionTestState
}

data class FeedbackBanner(
    val message: String,
    val isError: Boolean = false
)

class BotControlViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application.applicationContext)
    private val notificationHelper = NotificationHelper(application.applicationContext)
    private val botRepository = BotControlRepository(notificationHelper)

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppPreferences()
        )

    val liveSnapshot: StateFlow<BotLiveSnapshot> = botRepository.snapshot

    private val _isVaultUnlocked = MutableStateFlow(true)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _biometricCapability = MutableStateFlow(
        BiometricAuthManager.checkCapability(application.applicationContext)
    )
    val biometricCapability: StateFlow<BiometricCapability> = _biometricCapability.asStateFlow()

    private val _hasNotificationPermission = MutableStateFlow(
        notificationHelper.hasNotificationPermission()
    )
    val hasNotificationPermission: StateFlow<Boolean> = _hasNotificationPermission.asStateFlow()

    private val _isProcessingCommand = MutableStateFlow(false)
    val isProcessingCommand: StateFlow<Boolean> = _isProcessingCommand.asStateFlow()

    private val _connectionTestState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val connectionTestState: StateFlow<ConnectionTestState> = _connectionTestState.asStateFlow()

    private val _feedbackBanner = MutableStateFlow<FeedbackBanner?>(null)
    val feedbackBanner: StateFlow<FeedbackBanner?> = _feedbackBanner.asStateFlow()

    private var initializedLockState = false

    init {
        viewModelScope.launch {
            settingsRepository.preferencesFlow.collect { prefs ->
                botRepository.applyPreferences(prefs)
                if (!initializedLockState) {
                    initializedLockState = true
                    val hasConfiguredBridge = prefs.serverBaseUrl.isNotBlank() || prefs.apiToken.isNotBlank()
                    _isVaultUnlocked.value = !(prefs.biometricLockEnabled && hasConfiguredBridge)
                }
            }
        }
    }

    fun refreshCapabilities(context: Context) {
        _biometricCapability.value = BiometricAuthManager.checkCapability(context)
        _hasNotificationPermission.value = notificationHelper.hasNotificationPermission()
    }

    fun updateNotificationPermission(granted: Boolean) {
        _hasNotificationPermission.value = granted
        if (granted) {
            notificationHelper.ensureChannels()
            _feedbackBanner.value = FeedbackBanner("Notifikasi eksekusi order real-time aktif")
        } else {
            _feedbackBanner.value = FeedbackBanner(
                "Izin notifikasi ditolak. Alert hanya tampil di dalam aplikasi.",
                isError = true
            )
        }
    }

    fun unlockVault() {
        _isVaultUnlocked.value = true
    }

    fun lockVaultIfEnabled() {
        if (preferences.value.biometricLockEnabled) {
            _isVaultUnlocked.value = false
        }
    }

    fun showFeedback(message: String, isError: Boolean = false) {
        _feedbackBanner.value = FeedbackBanner(message = message, isError = isError)
    }

    fun executeRobotCommand(command: RobotCommandType) {
        if (_isProcessingCommand.value) return
        viewModelScope.launch {
            _isProcessingCommand.value = true
            val result = botRepository.sendRobotCommand(command)
            _isProcessingCommand.value = false
            result.onSuccess { ack ->
                val duplicateStartIsAlreadyHealthy =
                    command == RobotCommandType.START &&
                    ack.robotStatus == RobotOnlineStatus.ONLINE &&
                    ack.robotMode == RobotMode.RUNNING &&
                    (
                        ack.message.contains("already running", ignoreCase = true) ||
                        ack.message.contains("already active", ignoreCase = true) ||
                        ack.message.contains("duplicate", ignoreCase = true)
                    )
                val displayMessage = if (duplicateStartIsAlreadyHealthy && !ack.success) {
                    "Robot sudah berjalan. Tidak ada proses duplikat yang dibuat."
                } else {
                    ack.message
                }
                _feedbackBanner.value = FeedbackBanner(
                    displayMessage,
                    isError = !ack.success && !duplicateStartIsAlreadyHealthy
                )
            }.onFailure { err ->
                _feedbackBanner.value = FeedbackBanner(
                    err.localizedMessage ?: "Perintah gagal diproses oleh backend",
                    isError = true
                )
            }
        }
    }

    fun closePosition(ticket: Long) {
        if (_isProcessingCommand.value) return
        viewModelScope.launch {
            _isProcessingCommand.value = true
            val result = botRepository.closePosition(ticket)
            _isProcessingCommand.value = false
            result.onSuccess { ack ->
                _feedbackBanner.value = FeedbackBanner(ack.message, isError = !ack.success)
            }.onFailure { err ->
                _feedbackBanner.value = FeedbackBanner(
                    err.localizedMessage ?: "Gagal menutup posisi #$ticket",
                    isError = true
                )
            }
        }
    }

    fun refreshBridgeNow() {
        viewModelScope.launch {
            if (preferences.value.serverBaseUrl.isBlank()) {
                _feedbackBanner.value = FeedbackBanner(
                    "Alamat server FastAPI belum diisi. Buka tab Bridge untuk konfigurasi.",
                    isError = true
                )
                return@launch
            }
            botRepository.refreshLiveNow()
        }
    }

    fun saveConnectionConfig(baseUrl: String, apiToken: String) {
        viewModelScope.launch {
            settingsRepository.saveConnectionConfig(baseUrl, apiToken)
            _feedbackBanner.value = FeedbackBanner("Alamat server & token terenkripsi disimpan")
        }
    }

    fun testConnection(baseUrl: String, apiToken: String) {
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestState.Testing
            val result = botRepository.testConnection(baseUrl, apiToken)
            _connectionTestState.value = result.fold(
                onSuccess = { ConnectionTestState.Success(it) },
                onFailure = {
                    ConnectionTestState.Failure(
                        it.localizedMessage ?: "Server FastAPI tidak dapat dihubungi"
                    )
                }
            )
        }
    }

    fun updateSecuritySettings(lockEnabled: Boolean, criticalActionsEnabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSecuritySettings(lockEnabled, criticalActionsEnabled)
            _feedbackBanner.value = FeedbackBanner("Kebijakan keamanan biometrik diperbarui")
        }
    }

    fun updateNotificationSettings(
        notificationsEnabled: Boolean,
        notifyOrderFilled: Boolean,
        notifyOrderClosed: Boolean,
        notifyBotHealth: Boolean
    ) {
        viewModelScope.launch {
            settingsRepository.updateNotificationSettings(
                notificationsEnabled = notificationsEnabled,
                notifyOrderFilled = notifyOrderFilled,
                notifyOrderClosed = notifyOrderClosed,
                notifyBotHealth = notifyBotHealth
            )
        }
    }

    fun updatePollingInterval(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.updatePollingInterval(seconds)
        }
    }

    fun sendTestNotification() {
        if (!notificationHelper.hasNotificationPermission()) {
            _feedbackBanner.value = FeedbackBanner(
                "Berikan izin notifikasi terlebih dahulu untuk menerima alert sistem",
                isError = true
            )
            return
        }
        botRepository.dispatchTestOrderNotification()
        _feedbackBanner.value = FeedbackBanner("Notifikasi uji coba dikirim")
    }

    fun dismissBanner() {
        _feedbackBanner.value = null
    }
}
