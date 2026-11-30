package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.security.BiometricCapability
import com.example.data.model.AppPreferences
import com.example.data.model.Mt5ConnectionStatus
import com.example.data.network.DynamicServerClientFactory
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.state.ConnectionTestState
import com.example.ui.theme.CharcoalSurfaceHigh
import com.example.ui.theme.CyanBridge
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.LossCrimsonBg
import com.example.ui.theme.LuminousGold
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PlatinumText
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldBg
import com.example.ui.theme.SilverText
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SovereignGold
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@Composable
fun ConnectionSecurityScreen(
    preferences: AppPreferences,
    biometricCapability: BiometricCapability,
    hasNotificationPermission: Boolean,
    connectionTestState: ConnectionTestState,
    onSaveConnection: (baseUrl: String, token: String) -> Unit,
    onTestConnection: (baseUrl: String, token: String) -> Unit,
    onUpdateSecurity: (lockEnabled: Boolean, criticalGuardEnabled: Boolean) -> Unit,
    onUpdateNotifications: (master: Boolean, fills: Boolean, closes: Boolean, health: Boolean) -> Unit,
    onNotificationPermissionResult: (Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onUpdatePollingInterval: (Int) -> Unit
) {
    var serverUrl by remember { mutableStateOf(preferences.serverBaseUrl) }
    var apiToken by remember { mutableStateOf(preferences.apiToken) }
    var tokenVisible by remember { mutableStateOf(false) }
    var showContractDocs by remember { mutableStateOf(false) }

    LaunchedEffect(preferences.serverBaseUrl, preferences.apiToken) {
        if (serverUrl.isEmpty() && preferences.serverBaseUrl.isNotEmpty()) {
            serverUrl = preferences.serverBaseUrl
        }
        if (apiToken.isEmpty() && preferences.apiToken.isNotEmpty()) {
            apiToken = preferences.apiToken
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onNotificationPermissionResult(granted)
    }

    val isCleartext = DynamicServerClientFactory.isInsecureCleartextUrl(serverUrl)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("connection_security_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ObsidianCard(highlightedGold = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Router, contentDescription = null, tint = SovereignGold, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    SectionHeader(title = "Windows 11 FastAPI + Tailscale", modifier = Modifier.weight(1f))
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = ObsidianElevated,
                    border = BorderStroke(1.dp, GraphiteBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.VpnLock, contentDescription = null, tint = ProfitEmerald, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Hubungkan via Tailscale VPN + Tailscale Serve HTTPS (https://<nama-pc>.<tailnet>.ts.net). Aplikasi tidak menyimpan password broker MT5.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SilverText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Alamat HTTPS Tailscale FastAPI") },
                    placeholder = { Text("https://laptop-win11.tail12345.ts.net") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("server_url_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SovereignGold,
                        unfocusedBorderColor = GraphiteBorder,
                        focusedLabelColor = LuminousGold,
                        unfocusedLabelColor = SilverText,
                        focusedTextColor = PlatinumText,
                        unfocusedTextColor = PlatinumText
                    )
                )

                if (isCleartext) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = WarningAmberBg,
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "HTTP tanpa TLS terdeteksi. Gunakan HTTPS melalui `tailscale serve` agar token API terenkripsi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PlatinumText
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = apiToken,
                    onValueChange = { apiToken = it },
                    label = { Text("FastAPI Bearer Token (Terenkripsi KeyStore)") },
                    placeholder = { Text("Tempel BOTCONTROL_API_TOKEN dari .env") },
                    singleLine = true,
                    visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { tokenVisible = !tokenVisible }) {
                            Icon(
                                imageVector = if (tokenVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (tokenVisible) "Sembunyikan token" else "Tampilkan token",
                                tint = SovereignGold
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_token_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SovereignGold,
                        unfocusedBorderColor = GraphiteBorder,
                        focusedLabelColor = LuminousGold,
                        unfocusedLabelColor = SilverText,
                        focusedTextColor = PlatinumText,
                        unfocusedTextColor = PlatinumText
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text("INTERVAL PEMBARUAN STATUS", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 3, 5, 10).forEach { sec ->
                        val active = preferences.pollingIntervalSec == sec
                        FilterChip(
                            selected = active,
                            onClick = { onUpdatePollingInterval(sec) },
                            label = { Text("${sec}s", style = MonoTextStyles.MicroBadge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldContainer,
                                selectedLabelColor = LuminousGold,
                                containerColor = CharcoalSurfaceHigh,
                                labelColor = SilverText
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = GraphiteBorder,
                                selectedBorderColor = SovereignGold
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onTestConnection(serverUrl, apiToken) },
                        enabled = DynamicServerClientFactory.isValidEndpointUrl(serverUrl) &&
                            connectionTestState !is ConnectionTestState.Testing,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("test_connection_button"),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, SovereignGold),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LuminousGold)
                    ) {
                        if (connectionTestState is ConnectionTestState.Testing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LuminousGold, strokeWidth = 2.dp)
                        } else {
                            Text("UJI /api/health", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Button(
                        onClick = { onSaveConnection(serverUrl, apiToken) },
                        enabled = DynamicServerClientFactory.isValidEndpointUrl(serverUrl),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_connection_button"),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SovereignGold,
                            contentColor = ObsidianBlack
                        )
                    ) {
                        Text("SIMPAN & KONEKSI", style = MaterialTheme.typography.labelLarge)
                    }
                }

                when (connectionTestState) {
                    is ConnectionTestState.Success -> {
                        val health = connectionTestState.health
                        val isMt5Ok = health.mt5Status == Mt5ConnectionStatus.CONNECTED
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = if (isMt5Ok) ProfitEmeraldBg else WarningAmberBg,
                            border = BorderStroke(1.dp, (if (isMt5Ok) ProfitEmerald else WarningAmber).copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "Host ${health.windowsHost} (${health.latencyMs}ms) • MT5: ${health.mt5Status.name} • Robot: ${health.robotStatus.name} • Demo Guard: ${if (health.demoOnlyGuard) "ON" else "OFF"}",
                                style = MonoTextStyles.DataValue,
                                color = if (isMt5Ok) ProfitEmerald else WarningAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    is ConnectionTestState.Failure -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = LossCrimsonBg,
                            border = BorderStroke(1.dp, LossCrimson.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = connectionTestState.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = LossCrimson,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }

        item {
            ObsidianCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = SovereignGold, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    SectionHeader(title = "Autentikasi Biometrik", modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(8.dp))

                val capLabel = when (biometricCapability) {
                    BiometricCapability.Ready -> "Biometrik / Kredensial Perangkat Siap"
                    BiometricCapability.NotEnrolled -> "Sidik jari / kunci layar belum terdaftar"
                    is BiometricCapability.Unavailable -> biometricCapability.reason
                }
                Text(
                    text = capLabel,
                    style = MonoTextStyles.MicroBadge,
                    color = if (biometricCapability is BiometricCapability.Ready) ProfitEmerald else WarningAmber
                )

                Spacer(modifier = Modifier.height(12.dp))

                ToggleSettingRow(
                    title = "Kunci Vault Biometrik",
                    subtitle = "Wajibkan sidik jari, wajah, atau PIN saat membuka aplikasi",
                    checked = preferences.biometricLockEnabled,
                    testTag = "toggle_biometric_lock",
                    onCheckedChange = { enabled ->
                        onUpdateSecurity(enabled, preferences.biometricForCriticalActions)
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                ToggleSettingRow(
                    title = "Konfirmasi Biometrik Perintah Kritis",
                    subtitle = "Verifikasi identitas untuk STOP, EMERGENCY, Tutup Order, dan CLOSE ALL",
                    checked = preferences.biometricForCriticalActions,
                    testTag = "toggle_biometric_critical",
                    onCheckedChange = { critical ->
                        onUpdateSecurity(preferences.biometricLockEnabled, critical)
                    }
                )
            }
        }

        item {
            ObsidianCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = SovereignGold, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    SectionHeader(title = "Notifikasi Eksekusi Order Real-Time", modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(10.dp))

                if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = WarningAmberBg,
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Izinkan notifikasi untuk memantau eksekusi order MT5 secara real-time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PlatinumText,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SovereignGold,
                                    contentColor = ObsidianBlack
                                ),
                                modifier = Modifier.testTag("grant_notifications_button")
                            ) {
                                Text("IZINKAN", style = MonoTextStyles.MicroBadge)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                ToggleSettingRow(
                    title = "Aktifkan Notifikasi Order",
                    subtitle = "Terima push alert dari WebSocket /ws/orders FastAPI",
                    checked = preferences.notificationsEnabled,
                    testTag = "toggle_notifications_master",
                    onCheckedChange = { master ->
                        onUpdateNotifications(
                            master,
                            preferences.notifyOrderFilled,
                            preferences.notifyOrderClosed,
                            preferences.notifyBotHealth
                        )
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                ToggleSettingRow(
                    title = "Order Fill & Penolakan",
                    subtitle = "Alert saat robot membuka posisi BUY/SELL baru",
                    checked = preferences.notifyOrderFilled,
                    testTag = "toggle_notify_filled",
                    onCheckedChange = { fills ->
                        onUpdateNotifications(
                            preferences.notificationsEnabled,
                            fills,
                            preferences.notifyOrderClosed,
                            preferences.notifyBotHealth
                        )
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                ToggleSettingRow(
                    title = "TP / SL & Penutupan Posisi",
                    subtitle = "Alert realized PnL saat posisi ditutup",
                    checked = preferences.notifyOrderClosed,
                    testTag = "toggle_notify_closed",
                    onCheckedChange = { closes ->
                        onUpdateNotifications(
                            preferences.notificationsEnabled,
                            preferences.notifyOrderFilled,
                            closes,
                            preferences.notifyBotHealth
                        )
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                ToggleSettingRow(
                    title = "Perubahan Status Robot",
                    subtitle = "Alert untuk START, PAUSE, RESUME, STOP, dan EMERGENCY",
                    checked = preferences.notifyBotHealth,
                    testTag = "toggle_notify_health",
                    onCheckedChange = { health ->
                        onUpdateNotifications(
                            preferences.notificationsEnabled,
                            preferences.notifyOrderFilled,
                            preferences.notifyOrderClosed,
                            health
                        )
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onSendTestNotification,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("send_test_notification_button"),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, CyanBridge.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanBridge)
                ) {
                    Text("UJI KANAL NOTIFIKASI ANDROID", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        item {
            ObsidianCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showContractDocs = !showContractDocs },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Code, contentDescription = null, tint = SovereignGold, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Endpoint Backend FastAPI (Windows 11)", style = MaterialTheme.typography.titleMedium, color = PlatinumText)
                    }
                    Icon(
                        imageVector = if (showContractDocs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "Toggle endpoint list",
                        tint = SovereignGold
                    )
                }

                AnimatedVisibility(visible = showContractDocs) {
                    Column(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth()
                            .background(ObsidianElevated, MaterialTheme.shapes.small)
                            .border(1.dp, GraphiteBorder, MaterialTheme.shapes.small)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Bearer Auth + Tailscale Serve HTTPS:", style = MonoTextStyles.MicroBadge, color = LuminousGold)
                        Text(
                            text = "GET  /api/health\n" +
                                "GET  /api/status\n" +
                                "GET  /api/account\n" +
                                "GET  /api/positions\n" +
                                "GET  /api/history\n" +
                                "GET  /api/market?symbol=XAUUSD\n" +
                                "POST /api/robot/start\n" +
                                "POST /api/robot/stop\n" +
                                "POST /api/robot/pause\n" +
                                "POST /api/robot/resume\n" +
                                "POST /api/robot/emergency\n" +
                                "POST /api/positions/{ticket}/close\n" +
                                "POST /api/positions/close-all\n" +
                                "GET  /api/audit\n" +
                                "WS   /ws/orders",
                            style = MonoTextStyles.DataValue,
                            color = SilverText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = PlatinumText)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SilverText)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = SovereignGold,
                uncheckedThumbColor = SilverText,
                uncheckedTrackColor = CharcoalSurfaceHigh
            )
        )
    }
}
