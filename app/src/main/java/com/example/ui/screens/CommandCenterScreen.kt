package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BridgeConnectionState
import com.example.data.model.Mt5ConnectionStatus
import com.example.data.model.OrderEventType
import com.example.data.model.RobotCommandType
import com.example.data.model.RobotMode
import com.example.data.model.RobotOnlineStatus
import com.example.data.repository.BotLiveSnapshot
import com.example.ui.components.EmptyBridgePlaceholder
import com.example.ui.components.EquityCurveChart
import com.example.ui.components.MetricTile
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatSignedCurrency
import com.example.ui.theme.CharcoalSurfaceHigh
import com.example.ui.theme.CyanBridge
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
import java.util.Locale

@Composable
fun CommandCenterScreen(
    snapshot: BotLiveSnapshot,
    isProcessingCommand: Boolean,
    onRobotCommand: (RobotCommandType) -> Unit,
    onBlockedCommandTap: (String) -> Unit,
    onRefreshBridge: () -> Unit,
    onOpenBridgeSettings: () -> Unit,
    onOpenOrdersTab: () -> Unit
) {
    var showEmergencyDialog by remember { mutableStateOf(false) }

    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            containerColor = CharcoalSurfaceHigh,
            titleContentColor = LossCrimson,
            textContentColor = PlatinumText,
            title = {
                Text(
                    text = "AKTIFKAN EMERGENCY BLOCK?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "Perintah EMERGENCY memblokir pembukaan posisi baru dan mengirim peringatan. Posisi terbuka di MetaTrader 5 TIDAK akan ditutup otomatis (gunakan menu Orders -> Close All jika ingin menutup semua posisi).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SilverText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEmergencyDialog = false
                        onRobotCommand(RobotCommandType.EMERGENCY)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LossCrimson,
                        contentColor = PlatinumText
                    ),
                    modifier = Modifier.testTag("confirm_emergency_dialog_button")
                ) {
                    Text("BLOKIR ENTRY BARU")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) {
                    Text("Batal", color = SilverText)
                }
            }
        )
    }

    val serverConnected = snapshot.connectionState == BridgeConnectionState.CONNECTED
    val mt5Connected = serverConnected && snapshot.account.mt5Status == Mt5ConnectionStatus.CONNECTED

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 760.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("command_center_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!serverConnected) {
                item {
                    EmptyBridgePlaceholder(
                        icon = Icons.Rounded.Router,
                        title = if (snapshot.connectionState == BridgeConnectionState.ERROR) {
                            "Server FastAPI Tidak Dapat Dihubungi"
                        } else {
                            "Hubungkan ke Windows 11 FastAPI"
                        },
                        description = snapshot.lastError
                            ?: "Masukkan alamat HTTPS Tailscale FastAPI dan API token di tab Bridge untuk memantau data aktual MetaTrader 5.",
                        actionLabel = "Konfigurasi Bridge",
                        onAction = onOpenBridgeSettings,
                        modifier = Modifier.testTag("bridge_setup_banner")
                    )
                }
            } else if (snapshot.robotStatus.emergencyActive) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = LossCrimsonBg,
                        border = BorderStroke(1.dp, LossCrimson)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = LossCrimson)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("EMERGENCY ENTRY-BLOCK AKTIF", style = MonoTextStyles.MicroBadge, color = LossCrimson)
                                Text(
                                    text = "Pembukaan posisi baru diblokir. Posisi terbuka tetap dipertahankan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PlatinumText
                                )
                            }
                        }
                    }
                }
            }

            if (isWide) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(modifier = Modifier.weight(1.15f)) {
                            AccountHeroCard(
                                snapshot = snapshot,
                                serverConnected = serverConnected,
                                mt5Connected = mt5Connected
                            )
                        }
                        Box(modifier = Modifier.weight(0.85f)) {
                            RobotCommandDeckCard(
                                robotStatus = snapshot.robotStatus.robotStatus,
                                robotMode = snapshot.robotStatus.robotMode,
                                serverConnected = serverConnected,
                                mt5Connected = mt5Connected,
                                isProcessing = isProcessingCommand,
                                onStart = {
                                    if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                                    else onRobotCommand(RobotCommandType.START)
                                },
                                onPause = {
                                    if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                                    else onRobotCommand(RobotCommandType.PAUSE)
                                },
                                onResume = {
                                    if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                                    else onRobotCommand(RobotCommandType.RESUME)
                                },
                                onStop = {
                                    if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                                    else onRobotCommand(RobotCommandType.STOP)
                                },
                                onEmergency = {
                                    if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                                    else showEmergencyDialog = true
                                }
                            )
                        }
                    }
                }
            } else {
                item {
                    AccountHeroCard(
                        snapshot = snapshot,
                        serverConnected = serverConnected,
                        mt5Connected = mt5Connected
                    )
                }
                item {
                    RobotCommandDeckCard(
                        robotStatus = snapshot.robotStatus.robotStatus,
                        robotMode = snapshot.robotStatus.robotMode,
                        serverConnected = serverConnected,
                        mt5Connected = mt5Connected,
                        isProcessing = isProcessingCommand,
                        onStart = {
                            if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                            else onRobotCommand(RobotCommandType.START)
                        },
                        onPause = {
                            if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                            else onRobotCommand(RobotCommandType.PAUSE)
                        },
                        onResume = {
                            if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                            else onRobotCommand(RobotCommandType.RESUME)
                        },
                        onStop = {
                            if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                            else onRobotCommand(RobotCommandType.STOP)
                        },
                        onEmergency = {
                            if (!serverConnected) onBlockedCommandTap("Hubungkan server FastAPI di tab Bridge terlebih dahulu")
                            else showEmergencyDialog = true
                        }
                    )
                }
            }

            item {
                ActiveMarketsAndHostCard(
                    snapshot = snapshot,
                    serverConnected = serverConnected,
                    mt5Connected = mt5Connected,
                    onRefreshBridge = onRefreshBridge
                )
            }

            item {
                RecentExecutionsCard(
                    snapshot = snapshot,
                    onOpenOrdersTab = onOpenOrdersTab
                )
            }
        }
    }
}

@Composable
private fun AccountHeroCard(
    snapshot: BotLiveSnapshot,
    serverConnected: Boolean,
    mt5Connected: Boolean
) {
    val account = snapshot.account
    val floating = account.floatingPnl
    val floatColor = when {
        !mt5Connected || floating == null -> SlateMuted
        floating >= 0 -> ProfitEmerald
        else -> LossCrimson
    }

    ObsidianCard(highlightedGold = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "MT5 EQUITY",
                        style = MaterialTheme.typography.labelLarge,
                        color = SovereignGold
                    )
                    account.tradeMode?.let { mode ->
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (mode == "DEMO") ProfitEmeraldBg else WarningAmberBg,
                            border = BorderStroke(1.dp, if (mode == "DEMO") ProfitEmerald.copy(0.5f) else WarningAmber.copy(0.5f))
                        ) {
                            Text(
                                text = mode,
                                style = MonoTextStyles.MicroBadge,
                                color = if (mode == "DEMO") ProfitEmerald else WarningAmber,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (mt5Connected && account.equity != null) formatCurrency(account.equity) else "--",
                    style = MonoTextStyles.HeroFigure,
                    color = PlatinumText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (mt5Connected) {
                        "Login #${account.login ?: "--"} • ${account.brokerServer ?: "--"}"
                    } else {
                        account.error ?: if (serverConnected) "MetaTrader 5 DISCONNECTED" else "Server OFFLINE"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (mt5Connected) SilverText else LossCrimson,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (!mt5Connected || floating == null) CharcoalSurfaceHigh else if (floating >= 0) ProfitEmeraldBg else LossCrimsonBg,
                border = BorderStroke(1.dp, floatColor.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text("FLOATING P/L", style = MonoTextStyles.MicroBadge, color = SlateMuted)
                    Text(
                        text = if (mt5Connected && floating != null) formatSignedCurrency(floating) else "--",
                        style = MonoTextStyles.DataValue,
                        color = floatColor
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        EquityCurveChart(points = snapshot.observedEquityCurve)

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                label = "Balance",
                value = if (mt5Connected && account.balance != null) formatCurrency(account.balance) else "--",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Posisi Aktif",
                value = if (mt5Connected) "${snapshot.positions.size}" else "--",
                subtitle = if (mt5Connected) "BUY/SELL terbuka" else "DISCONNECTED",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                label = "Margin",
                value = if (mt5Connected && account.margin != null) formatCurrency(account.margin) else "--",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Free Margin",
                value = if (mt5Connected && account.freeMargin != null) formatCurrency(account.freeMargin) else "--",
                subtitle = if (mt5Connected && account.marginLevelPct != null) {
                    "Lvl ${String.format(Locale.US, "%.0f", account.marginLevelPct)}%"
                } else null,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RobotCommandDeckCard(
    robotStatus: RobotOnlineStatus,
    robotMode: RobotMode,
    serverConnected: Boolean,
    mt5Connected: Boolean,
    isProcessing: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onEmergency: () -> Unit
) {
    ObsidianCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(title = "Kontrol Robot Python", modifier = Modifier.weight(1f))
            if (isProcessing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = SovereignGold,
                    strokeWidth = 2.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Live Dual Status Indicators (Green = Active / Connected, Red = Disconnected / Offline)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val botOnline = serverConnected && robotStatus == RobotOnlineStatus.ONLINE
            MetricTile(
                label = "Status Robot",
                value = if (botOnline) "ONLINE" else "OFFLINE",
                valueColor = if (botOnline) ProfitEmerald else LossCrimson,
                subtitle = "Mode: ${robotMode.name}",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Status MT5",
                value = if (mt5Connected) "CONNECTED" else "DISCONNECTED",
                valueColor = if (mt5Connected) ProfitEmerald else LossCrimson,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val startActive = serverConnected && (robotStatus == RobotOnlineStatus.OFFLINE || robotMode == RobotMode.STOPPED)
            Button(
                onClick = onStart,
                enabled = !isProcessing && (!serverConnected || startActive),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("start_bot_button"),
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (startActive) SovereignGold else CharcoalSurfaceHigh,
                    contentColor = if (startActive) ObsidianBlack else SilverText,
                    disabledContainerColor = CharcoalSurfaceHigh,
                    disabledContentColor = SlateMuted
                )
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("START", style = MaterialTheme.typography.labelLarge)
            }

            if (robotMode == RobotMode.PAUSED || robotMode == RobotMode.EMERGENCY) {
                val resumeActive = serverConnected && robotStatus == RobotOnlineStatus.ONLINE
                Button(
                    onClick = onResume,
                    enabled = !isProcessing && (!serverConnected || resumeActive),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("resume_bot_button"),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (resumeActive) ProfitEmerald else CharcoalSurfaceHigh,
                        contentColor = if (resumeActive) ObsidianBlack else SilverText,
                        disabledContainerColor = CharcoalSurfaceHigh,
                        disabledContentColor = SlateMuted
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("RESUME", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                val pauseActive = serverConnected && robotStatus == RobotOnlineStatus.ONLINE && robotMode == RobotMode.RUNNING
                OutlinedButton(
                    onClick = onPause,
                    enabled = !isProcessing && (!serverConnected || pauseActive),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pause_bot_button"),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(
                        1.dp,
                        if (pauseActive) WarningAmber else GraphiteBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (pauseActive) WarningAmber else SilverText,
                        disabledContentColor = SlateMuted
                    )
                ) {
                    Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("PAUSE", style = MaterialTheme.typography.labelLarge)
                }
            }

            val stopActive = serverConnected && robotStatus == RobotOnlineStatus.ONLINE
            OutlinedButton(
                onClick = onStop,
                enabled = !isProcessing && (!serverConnected || stopActive),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("stop_bot_button"),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, GraphiteBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (stopActive) PlatinumText else SilverText,
                    disabledContentColor = SlateMuted
                )
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("STOP", style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val emergencyActive = serverConnected && robotMode != RobotMode.EMERGENCY
        Button(
            onClick = onEmergency,
            enabled = !isProcessing && (!serverConnected || emergencyActive),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("emergency_block_button"),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (emergencyActive) LossCrimsonBg else ObsidianElevated,
                contentColor = if (emergencyActive) LossCrimson else SilverText,
                disabledContainerColor = ObsidianElevated,
                disabledContentColor = SlateMuted
            ),
            border = BorderStroke(
                1.dp,
                if (emergencyActive) LossCrimson.copy(alpha = 0.7f) else GraphiteBorder
            )
        ) {
            Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "EMERGENCY • BLOKIR ENTRY BARU",
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun ActiveMarketsAndHostCard(
    snapshot: BotLiveSnapshot,
    serverConnected: Boolean,
    mt5Connected: Boolean,
    onRefreshBridge: () -> Unit
) {
    val market = snapshot.marketQuote
    val status = snapshot.robotStatus

    ObsidianCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DesktopWindows, contentDescription = null, tint = SovereignGold, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "MARKET AKTIF ROBOT & HOST WINDOWS",
                    style = MaterialTheme.typography.labelLarge,
                    color = SovereignGold
                )
            }

            IconButton(
                onClick = onRefreshBridge,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("refresh_bridge_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh FastAPI", tint = LuminousGold)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "PILIHAN OTOMATIS ROBOT • MAKSIMAL 5 MARKET",
            style = MonoTextStyles.MicroBadge,
            color = SlateMuted
        )

        if (snapshot.marketQuotes.isEmpty()) {
            Text(
                text = "Menunggu daftar market aktif dari robot...",
                style = MaterialTheme.typography.bodySmall,
                color = SilverText
            )
        } else {
            snapshot.marketQuotes.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { market ->
                        MetricTile(
                            label = "${market.symbol} BID / ASK",
                            value = if (mt5Connected && market.bid != null && market.ask != null) {
                                "${String.format(Locale.US, "%.2f", market.bid)} / ${String.format(Locale.US, "%.2f", market.ask)}"
                            } else "--",
                            valueColor = if (mt5Connected && market.bid != null && market.ask != null) LuminousGold else LossCrimson,
                            subtitle = if (mt5Connected && market.spreadPoints != null) "Spread ${market.spreadPoints} pts" else "MT5 DISCONNECTED",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                label = "Host & CPU",
                value = if (serverConnected) status.windowsHost else "--",
                subtitle = if (serverConnected) "CPU ${status.cpuUsagePct}% • RAM ${status.ramUsagePct}%" else "OFFLINE",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Market Terpilih",
                value = "${snapshot.robotStatus.activeSymbols.take(5).size} / 5",
                subtitle = "Diperbarui otomatis oleh robot",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                label = "Data Terakhir",
                value = if (serverConnected) snapshot.lastSyncUtc else "--",
                subtitle = if (serverConnected) "Server: ${status.lastDataSentUtc}" else "Menunggu koneksi",
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "RTT & Stream",
                value = if (serverConnected) "${snapshot.latencyMs} ms" else "--",
                valueColor = if (serverConnected) CyanBridge else LossCrimson,
                subtitle = "WS: ${snapshot.webSocketStatus.name}",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RecentExecutionsCard(
    snapshot: BotLiveSnapshot,
    onOpenOrdersTab: () -> Unit
) {
    ObsidianCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = "Riwayat Transaksi Terbaru",
                trailing = "${snapshot.positions.size} AKTIF",
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onOpenOrdersTab) {
                Text("LIHAT SEMUA", style = MonoTextStyles.MicroBadge, color = LuminousGold)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (snapshot.orderHistory.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianElevated, MaterialTheme.shapes.small)
                    .border(1.dp, GraphiteBorder, MaterialTheme.shapes.small)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = SovereignGold, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Belum ada riwayat transaksi aktual dari MetaTrader 5.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverText
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                snapshot.orderHistory.take(4).forEach { event ->
                    val badgeColor = when (event.eventType) {
                        OrderEventType.TP_HIT -> ProfitEmerald
                        OrderEventType.SL_HIT, OrderEventType.ORDER_REJECTED -> LossCrimson
                        OrderEventType.ORDER_FILLED -> LuminousGold
                        OrderEventType.ORDER_CLOSED -> CyanBridge
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianElevated, MaterialTheme.shapes.small)
                            .border(1.dp, GraphiteBorder, MaterialTheme.shapes.small)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(event.symbol, style = MaterialTheme.typography.titleSmall, color = PlatinumText)
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = badgeColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${event.side.name} • ${event.eventType.name.replace('_', ' ')}",
                                        style = MonoTextStyles.MicroBadge,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${String.format(Locale.US, "%.2f", event.volumeLots)} lots @ ${event.executionPrice} • ${event.displayTimestamp}",
                                style = MonoTextStyles.DataValue,
                                color = SilverText
                            )
                        }

                        event.realizedPnl?.let { pnl ->
                            Text(
                                text = formatSignedCurrency(pnl),
                                style = MonoTextStyles.DataValue.copy(fontWeight = FontWeight.Bold),
                                color = if (pnl >= 0) ProfitEmerald else LossCrimson
                            )
                        }
                    }
                }
            }
        }
    }
}
