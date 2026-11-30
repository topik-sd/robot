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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.OrderEventType
import com.example.data.model.OrderExecutionEvent
import com.example.data.model.OrderSide
import com.example.data.model.TradingPosition
import com.example.data.repository.BotLiveSnapshot
import com.example.ui.components.EmptyBridgePlaceholder
import com.example.ui.components.ObsidianCard
import com.example.ui.components.formatSignedCurrency
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CharcoalSurfaceHigh
import com.example.ui.theme.CyanBridge
import com.example.ui.theme.GoldContainer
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
import java.util.Locale

private enum class OrderFeedFilter(val label: String) {
    ALL("Semua"),
    FILLS("Entry Fill"),
    CLOSES("Close & TP/SL"),
    ALERTS("Rejected")
}

@Composable
fun PositionsOrdersScreen(
    snapshot: BotLiveSnapshot,
    isProcessingCommand: Boolean,
    onClosePosition: (Long) -> Unit,
    onCloseAllPositions: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf(OrderFeedFilter.ALL) }
    var pendingCloseTicket by remember { mutableStateOf<TradingPosition?>(null) }
    var showCloseAllDialog by remember { mutableStateOf(false) }
    var closeAllConfirmText by remember { mutableStateOf("") }

    pendingCloseTicket?.let { position ->
        AlertDialog(
            onDismissRequest = { pendingCloseTicket = null },
            containerColor = CharcoalSurfaceHigh,
            title = { Text("Tutup Posisi MT5 #${position.ticket}", color = LuminousGold) },
            text = {
                Text(
                    text = "Kirim perintah market close untuk ${position.side.name} ${position.volumeLots} lots ${position.symbol} (Floating: ${formatSignedCurrency(position.unrealizedPnl)})?",
                    color = SilverText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ticket = position.ticket
                        pendingCloseTicket = null
                        onClosePosition(ticket)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LossCrimson,
                        contentColor = PlatinumText
                    )
                ) {
                    Text("Tutup Posisi")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCloseTicket = null }) {
                    Text("Batal", color = SilverText)
                }
            }
        )
    }

    if (showCloseAllDialog) {
        AlertDialog(
            onDismissRequest = {
                showCloseAllDialog = false
                closeAllConfirmText = ""
            },
            containerColor = CharcoalSurfaceHigh,
            title = { Text("KONFIRMASI CLOSE ALL", color = LossCrimson) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Tindakan ini terpisah dari STOP dan EMERGENCY, dan akan menutup seluruh ${snapshot.positions.size} posisi aktif di MetaTrader 5 pada harga pasar.",
                        color = SilverText,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = closeAllConfirmText,
                        onValueChange = { closeAllConfirmText = it },
                        label = { Text("Ketik CLOSE ALL untuk konfirmasi") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("close_all_phrase_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LossCrimson,
                            unfocusedBorderColor = GraphiteBorder,
                            focusedTextColor = PlatinumText,
                            unfocusedTextColor = PlatinumText
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCloseAllDialog = false
                        closeAllConfirmText = ""
                        onCloseAllPositions()
                    },
                    enabled = closeAllConfirmText.trim().equals("CLOSE ALL", ignoreCase = true),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LossCrimson,
                        contentColor = PlatinumText,
                        disabledContainerColor = CharcoalSurface,
                        disabledContentColor = SlateMuted
                    ),
                    modifier = Modifier.testTag("confirm_close_all_button")
                ) {
                    Text("EKSEKUSI CLOSE ALL")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCloseAllDialog = false
                        closeAllConfirmText = ""
                    }
                ) {
                    Text("Batal", color = SilverText)
                }
            }
        )
    }

    val filteredHistory = remember(snapshot.orderHistory, selectedFilter) {
        when (selectedFilter) {
            OrderFeedFilter.ALL -> snapshot.orderHistory
            OrderFeedFilter.FILLS -> snapshot.orderHistory.filter { it.eventType == OrderEventType.ORDER_FILLED }
            OrderFeedFilter.CLOSES -> snapshot.orderHistory.filter {
                it.eventType == OrderEventType.ORDER_CLOSED ||
                    it.eventType == OrderEventType.TP_HIT ||
                    it.eventType == OrderEventType.SL_HIT
            }
            OrderFeedFilter.ALERTS -> snapshot.orderHistory.filter { it.eventType == OrderEventType.ORDER_REJECTED }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("orders_segmented_tabs")
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = GoldContainer,
                    activeContentColor = LuminousGold,
                    inactiveContainerColor = CharcoalSurface,
                    inactiveContentColor = SilverText,
                    activeBorderColor = SovereignGold,
                    inactiveBorderColor = GraphiteBorder
                ),
                modifier = Modifier.testTag("tab_open_positions")
            ) {
                Text("Posisi Aktif (${snapshot.positions.size})", style = MaterialTheme.typography.labelLarge)
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = GoldContainer,
                    activeContentColor = LuminousGold,
                    inactiveContainerColor = CharcoalSurface,
                    inactiveContentColor = SilverText,
                    activeBorderColor = SovereignGold,
                    inactiveBorderColor = GraphiteBorder
                ),
                modifier = Modifier.testTag("tab_execution_feed")
            ) {
                Text("Riwayat (${snapshot.orderHistory.size})", style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == 0) {
            if (snapshot.positions.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val totalFloat = snapshot.positions.sumOf { it.unrealizedPnl }
                    Column {
                        Text("TOTAL FLOATING", style = MaterialTheme.typography.labelMedium, color = SlateMuted)
                        Text(
                            text = formatSignedCurrency(totalFloat),
                            style = MonoTextStyles.CardMetric,
                            color = if (totalFloat >= 0) ProfitEmerald else LossCrimson
                        )
                    }
                    OutlinedButton(
                        onClick = { showCloseAllDialog = true },
                        enabled = !isProcessingCommand,
                        border = BorderStroke(1.dp, LossCrimson.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LossCrimson),
                        modifier = Modifier.testTag("close_all_positions_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CLOSE ALL", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (snapshot.positions.isEmpty()) {
                EmptyBridgePlaceholder(
                    icon = Icons.Rounded.CandlestickChart,
                    title = "Tidak Ada Posisi Terbuka",
                    description = "Posisi BUY dan SELL yang sedang aktif di MetaTrader 5 akan tampil secara real-time di sini."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(snapshot.positions, key = { it.ticket }) { pos ->
                        PositionCard(
                            position = pos,
                            isProcessing = isProcessingCommand,
                            onCloseClick = { pendingCloseTicket = pos }
                        )
                    }
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(OrderFeedFilter.entries) { filter ->
                    val selected = filter == selectedFilter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GoldContainer,
                            selectedLabelColor = LuminousGold,
                            containerColor = CharcoalSurface,
                            labelColor = SilverText
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = GraphiteBorder,
                            selectedBorderColor = SovereignGold
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredHistory.isEmpty()) {
                EmptyBridgePlaceholder(
                    icon = Icons.Rounded.History,
                    title = "Belum Ada Riwayat Transaksi",
                    description = "Riwayat order dari MetaTrader 5 dan notifikasi eksekusi real-time akan tercatat di sini."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredHistory, key = { it.id }) { event ->
                        ExecutionEventCard(event = event)
                    }
                }
            }
        }
    }
}

@Composable
private fun PositionCard(
    position: TradingPosition,
    isProcessing: Boolean,
    onCloseClick: () -> Unit
) {
    val isBuy = position.side == OrderSide.BUY
    val sideColor = if (isBuy) ProfitEmerald else LossCrimson
    val sideBg = if (isBuy) ProfitEmeraldBg else LossCrimsonBg
    val pnlColor = if (position.unrealizedPnl >= 0) ProfitEmerald else LossCrimson

    ObsidianCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = position.symbol,
                    style = MaterialTheme.typography.titleLarge,
                    color = PlatinumText
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = sideBg,
                    border = BorderStroke(1.dp, sideColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "${position.side.name} ${String.format(Locale.US, "%.2f", position.volumeLots)}",
                        style = MonoTextStyles.MicroBadge,
                        color = sideColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = formatSignedCurrency(position.unrealizedPnl),
                style = MonoTextStyles.CardMetric,
                color = pnlColor
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianElevated, MaterialTheme.shapes.small)
                .border(1.dp, GraphiteBorder, MaterialTheme.shapes.small)
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("ENTRY → CURRENT", style = MonoTextStyles.MicroBadge, color = SlateMuted)
                Text(
                    text = "${position.openPrice} → ${position.currentPrice}",
                    style = MonoTextStyles.DataValue,
                    color = PlatinumText
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("SL / TP", style = MonoTextStyles.MicroBadge, color = SlateMuted)
                Text(
                    text = "${position.stopLoss ?: "--"} / ${position.takeProfit ?: "--"}",
                    style = MonoTextStyles.DataValue,
                    color = SovereignGold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#${position.ticket} • Magic ${position.magic}",
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
            OutlinedButton(
                onClick = onCloseClick,
                enabled = !isProcessing,
                border = BorderStroke(1.dp, LossCrimson.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LossCrimson),
                modifier = Modifier.testTag("close_position_${position.ticket}")
            ) {
                Text("TUTUP", style = MonoTextStyles.MicroBadge)
            }
        }
    }
}

@Composable
private fun ExecutionEventCard(event: OrderExecutionEvent) {
    val typeColor = when (event.eventType) {
        OrderEventType.ORDER_FILLED -> LuminousGold
        OrderEventType.TP_HIT -> ProfitEmerald
        OrderEventType.SL_HIT, OrderEventType.ORDER_REJECTED -> LossCrimson
        OrderEventType.ORDER_CLOSED -> CyanBridge
    }

    ObsidianCard {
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
                    Text(event.symbol, style = MaterialTheme.typography.titleMedium, color = PlatinumText)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = typeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, typeColor.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = event.eventType.name.replace('_', ' '),
                            style = MonoTextStyles.MicroBadge,
                            color = typeColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${event.side.name} ${String.format(Locale.US, "%.2f", event.volumeLots)} lots @ ${event.executionPrice}",
                    style = MonoTextStyles.DataValue,
                    color = PlatinumText
                )
                if (event.comment.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(event.comment, style = MaterialTheme.typography.bodySmall, color = SilverText)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${event.displayTimestamp} • Ticket #${event.ticket}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }

            event.realizedPnl?.let { pnl ->
                Text(
                    text = formatSignedCurrency(pnl),
                    style = MonoTextStyles.CardMetric.copy(fontWeight = FontWeight.Bold),
                    color = if (pnl >= 0) ProfitEmerald else LossCrimson
                )
            }
        }
    }
}
