package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BridgeConnectionState
import com.example.data.model.Mt5ConnectionStatus
import com.example.data.model.RobotMode
import com.example.data.model.RobotOnlineStatus
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CyanBridge
import com.example.ui.theme.GoldBorderGlow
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
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import java.util.Locale

@Composable
fun ObsidianCard(
    modifier: Modifier = Modifier,
    highlightedGold: Boolean = false,
    backgroundColor: Color = CharcoalSurface,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = backgroundColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlightedGold) GoldBorderGlow else GraphiteBorder
        )
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (highlightedGold) {
                        Modifier.drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0x1FD4AF37),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.85f, size.height * 0.15f),
                                    radius = size.maxDimension * 0.65f
                                )
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
fun BotStatusPill(
    robotStatus: RobotOnlineStatus,
    robotMode: RobotMode,
    mt5Status: Mt5ConnectionStatus,
    connectionState: BridgeConnectionState,
    modifier: Modifier = Modifier
) {
    val label: String
    val dotColor: Color
    val bgColor: Color

    when {
        connectionState == BridgeConnectionState.CONNECTING -> {
            label = "SYNCING"
            dotColor = CyanBridge
            bgColor = ObsidianElevated
        }
        connectionState != BridgeConnectionState.CONNECTED || mt5Status == Mt5ConnectionStatus.DISCONNECTED -> {
            label = if (connectionState == BridgeConnectionState.CONNECTED) "MT5 DISCONNECTED" else "SERVER OFFLINE"
            dotColor = LossCrimson
            bgColor = LossCrimsonBg
        }
        robotMode == RobotMode.EMERGENCY -> {
            label = "EMERGENCY"
            dotColor = LossCrimson
            bgColor = LossCrimsonBg
        }
        robotStatus == RobotOnlineStatus.OFFLINE -> {
            label = "BOT OFFLINE"
            dotColor = LossCrimson
            bgColor = LossCrimsonBg
        }
        robotMode == RobotMode.PAUSED -> {
            label = "ONLINE • PAUSED"
            dotColor = WarningAmber
            bgColor = WarningAmberBg
        }
        else -> {
            label = "ONLINE • ACTIVE"
            dotColor = ProfitEmerald
            bgColor = ProfitEmeraldBg
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "status_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val animatedBg by animateColorAsState(bgColor, label = "pill_bg")

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = animatedBg,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isPulsing = robotStatus == RobotOnlineStatus.ONLINE &&
                robotMode == RobotMode.RUNNING &&
                mt5Status == Mt5ConnectionStatus.CONNECTED &&
                connectionState == BridgeConnectionState.CONNECTED

            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(if (isPulsing) pulseAlpha else 1f)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MonoTextStyles.MicroBadge,
                color = dotColor
            )
        }
    }
}

@Composable
fun EquityCurveChart(
    points: List<Double>,
    modifier: Modifier = Modifier
) {
    val lineColor = SovereignGold
    val brightColor = LuminousGold
    val gridColor = GraphiteBorder

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(MaterialTheme.shapes.small)
            .background(ObsidianElevated)
            .border(1.dp, GraphiteBorder, MaterialTheme.shapes.small)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        if (points.size < 2) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Kurva ekuitas akan terbentuk dari data aktual MT5...",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val minVal = points.minOrNull() ?: 0.0
                val maxVal = points.maxOrNull() ?: 1.0
                val range = (maxVal - minVal).takeIf { it > 0.0001 } ?: 1.0

                listOf(0.2f, 0.5f, 0.8f).forEach { fraction ->
                    val y = size.height * fraction
                    drawLine(
                        color = gridColor.copy(alpha = 0.6f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val stepX = size.width / (points.size - 1).coerceAtLeast(1)
                val coordinates = points.mapIndexed { index, value ->
                    val normalizedY = ((value - minVal) / range).toFloat()
                    val x = index * stepX
                    val y = size.height - (normalizedY * size.height * 0.84f) - (size.height * 0.08f)
                    Offset(x, y)
                }

                val linePath = Path().apply {
                    coordinates.forEachIndexed { idx, pt ->
                        if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coordinates.last().x, size.height)
                    lineTo(coordinates.first().x, size.height)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.28f),
                            Color.Transparent
                        )
                    )
                )

                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(listOf(lineColor, brightColor)),
                    style = Stroke(
                        width = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                val last = coordinates.last()
                drawCircle(
                    color = brightColor.copy(alpha = 0.30f),
                    radius = 7.dp.toPx(),
                    center = last
                )
                drawCircle(
                    color = brightColor,
                    radius = 3.5.dp.toPx(),
                    center = last
                )
            }
        }
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = PlatinumText,
    subtitle: String? = null
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = ObsidianElevated,
        border = BorderStroke(1.dp, GraphiteBorder)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label.uppercase(Locale.US),
                style = MaterialTheme.typography.labelMedium,
                color = SlateMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MonoTextStyles.CardMetric,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(Locale.US),
            style = MaterialTheme.typography.labelLarge,
            color = SovereignGold
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = MonoTextStyles.MicroBadge,
                color = SlateMuted
            )
        }
    }
}

@Composable
fun EmptyBridgePlaceholder(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ObsidianCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(GoldContainer)
                    .border(1.dp, GoldBorderGlow, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = LuminousGold,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = PlatinumText
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = SilverText
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onAction) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = SovereignGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = LuminousGold
                    )
                }
            }
        }
    }
}

fun formatCurrency(amount: Double, currency: String = "$"): String {
    val sign = if (amount < 0) "-" else ""
    return "$sign$currency${String.format(Locale.US, "%,.2f", kotlin.math.abs(amount))}"
}

fun formatSignedCurrency(amount: Double, currency: String = "$"): String {
    val sign = when {
        amount > 0 -> "+"
        amount < 0 -> "-"
        else -> ""
    }
    return "$sign$currency${String.format(Locale.US, "%,.2f", kotlin.math.abs(amount))}"
}
