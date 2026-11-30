package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.BridgeConnectionState
import com.example.data.model.CommandAuditEntry
import com.example.data.model.Mt5ConnectionStatus
import com.example.data.model.RobotOnlineStatus
import com.example.data.repository.BotLiveSnapshot
import com.example.ui.components.EmptyBridgePlaceholder
import com.example.ui.components.MetricTile
import com.example.ui.components.ObsidianCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.LossCrimson
import com.example.ui.theme.LossCrimsonBg
import com.example.ui.theme.LuminousGold
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PlatinumText
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldBg
import com.example.ui.theme.SilverText
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SovereignGold
import com.example.ui.theme.WarningAmber
import java.util.Locale

@Composable
fun RobotMonitorAuditScreen(
    snapshot: BotLiveSnapshot
) {
    val serverConnected = snapshot.connectionState == BridgeConnectionState.CONNECTED
    val mt5Connected = serverConnected && snapshot.marketQuote.mt5Status == Mt5ConnectionStatus.CONNECTED
    val status = snapshot.robotStatus
    val market = snapshot.marketQuote

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("robot_audit_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ObsidianCard(highlightedGold = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = null, tint = SovereignGold, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    SectionHeader(
                        title = "Market Watch Aktual (${market.symbol})",
                        trailing = if (mt5Connected) "MT5 CONNECTED" else "DISCONNECTED",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = "Bid",
                        value = if (mt5Connected && market.bid != null) String.format(Locale.US, "%.2f", market.bid) else "--",
                        valueColor = if (mt5Connected) ProfitEmerald else LossCrimson,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Ask",
                        value = if (mt5Connected && market.ask != null) String.format(Locale.US, "%.2f", market.ask) else "--",
                        valueColor = if (mt5Connected) LuminousGold else LossCrimson,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = "Spread",
                        value = if (mt5Connected && market.spreadPoints != null) "${market.spreadPoints} pts" else "--",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Tick Time",
                        value = if (mt5Connected) (market.tickTimeUtc ?: market.updatedUtc) else "--",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            ObsidianCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = SovereignGold, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    SectionHeader(
                        title = "Adapter Robot Python (Read-Only)",
                        trailing = if (status.robotStatus == RobotOnlineStatus.ONLINE && serverConnected) "ONLINE" else "OFFLINE",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Parameter strategi, lot, SL, TP, dan algoritma BUY/SELL dikelola penuh oleh skrip robot Python Anda dan tidak dimodifikasi oleh aplikasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverText
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = "Skrip Robot",
                        value = if (serverConnected) status.robotScriptPathDisplay else "--",
                        subtitle = if (!serverConnected) "Server offline" else if (status.robotScriptConfigured) "Terdaftar di .env" else "Belum diatur di .env",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Process PID",
                        value = if (serverConnected && status.robotPid != null) "#${status.robotPid}" else "--",
                        subtitle = if (serverConnected) "Uptime ${status.uptimeSec}s" else null,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = "Izin Entry Baru",
                        value = if (!serverConnected) "--" else if (status.allowNewEntries) "DIIZINKAN" else "DIBLOKIR",
                        valueColor = if (!serverConnected) SlateMuted else if (status.allowNewEntries) ProfitEmerald else WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Kelola SL / TP",
                        value = if (!serverConnected) "--" else if (status.allowPositionManagement) "AKTIF" else "NONAKTIF",
                        valueColor = if (!serverConnected) SlateMuted else if (status.allowPositionManagement) ProfitEmerald else LossCrimson,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    color = if (status.demoOnlyGuard) ProfitEmeraldBg else ObsidianElevated,
                    border = BorderStroke(1.dp, if (status.demoOnlyGuard) ProfitEmerald.copy(0.45f) else GraphiteBorder)
                ) {
                    Text(
                        text = if (status.demoOnlyGuard) {
                            "DEMO SAFETY GUARD AKTIF (BOTCONTROL_DEMO_ONLY=true)"
                        } else {
                            "MODE PRODUKSI (BOTCONTROL_DEMO_ONLY=false)"
                        },
                        style = MonoTextStyles.MicroBadge,
                        color = if (status.demoOnlyGuard) ProfitEmerald else WarningAmber,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Audit Aktivitas Perintah",
                trailing = "${snapshot.auditLog.size} ENTRI"
            )
        }

        if (snapshot.auditLog.isEmpty()) {
            item {
                EmptyBridgePlaceholder(
                    icon = Icons.AutoMirrored.Rounded.FactCheck,
                    title = "Belum Ada Catatan Audit",
                    description = "Setiap perintah START, STOP, PAUSE, RESUME, EMERGENCY, dan CLOSE ALL dicatat oleh server FastAPI."
                )
            }
        } else {
            items(snapshot.auditLog) { entry ->
                AuditEntryRow(entry = entry)
            }
        }
    }
}

@Composable
private fun AuditEntryRow(entry: CommandAuditEntry) {
    val isSuccess = entry.outcome.equals("SUCCESS", ignoreCase = true)
    val badgeColor = if (isSuccess) ProfitEmerald else LossCrimson
    val badgeBg = if (isSuccess) ProfitEmeraldBg else LossCrimsonBg

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianElevated, MaterialTheme.shapes.small)
            .border(1.dp, GraphiteBorder, MaterialTheme.shapes.small)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(entry.action, style = MaterialTheme.typography.titleSmall, color = LuminousGold)
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = badgeBg
            ) {
                Text(
                    text = entry.outcome,
                    style = MonoTextStyles.MicroBadge,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(entry.detail, style = MaterialTheme.typography.bodySmall, color = PlatinumText)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${entry.timestampUtc} • IP ${entry.clientIp}",
            style = MonoTextStyles.MicroBadge,
            color = SlateMuted
        )
    }
}
