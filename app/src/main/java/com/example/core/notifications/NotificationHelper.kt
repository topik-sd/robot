package com.example.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.OrderExecutionEvent
import com.example.data.model.OrderEventType
import java.util.Locale

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ORDER_EXECUTIONS = "botcontrol_order_executions"
        const val CHANNEL_BOT_HEALTH = "botcontrol_bot_health"
    }

    init {
        ensureChannels()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

            val orderChannel = NotificationChannel(
                CHANNEL_ORDER_EXECUTIONS,
                context.getString(R.string.notif_channel_orders_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_orders_desc)
                enableVibration(true)
                enableLights(true)
            }

            val healthChannel = NotificationChannel(
                CHANNEL_BOT_HEALTH,
                context.getString(R.string.notif_channel_health_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_health_desc)
            }

            manager.createNotificationChannel(orderChannel)
            manager.createNotificationChannel(healthChannel)
        }
    }

    fun notifyOrderExecution(event: OrderExecutionEvent) {
        if (!hasNotificationPermission()) return

        val title = when (event.eventType) {
            OrderEventType.ORDER_FILLED -> "Order Executed: ${event.side} ${event.symbol}"
            OrderEventType.ORDER_CLOSED -> "Position Closed: ${event.symbol}"
            OrderEventType.TP_HIT -> "Take Profit Hit: ${event.symbol}"
            OrderEventType.SL_HIT -> "Stop Loss Triggered: ${event.symbol}"
            OrderEventType.ORDER_REJECTED -> "Order Rejected: ${event.symbol}"
        }

        val pnlSuffix = event.realizedPnl?.let { pnl ->
            val sign = if (pnl >= 0) "+" else ""
            " • PnL $sign$${String.format(Locale.US, "%.2f", pnl)}"
        } ?: ""

        val body = "${String.format(Locale.US, "%.2f", event.volumeLots)} lots @ " +
            "${String.format(Locale.US, "%.5f", event.executionPrice)}$pnlSuffix" +
            if (event.ticket > 0) " (#${event.ticket})" else ""

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            event.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ORDER_EXECUTIONS)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\nStrategy: ${event.strategyTag}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(event.id.hashCode(), notification)
        }
    }

    fun notifyBotHealth(title: String, message: String, alertId: Int = 9001) {
        if (!hasNotificationPermission()) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            alertId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BOT_HEALTH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(alertId, notification)
        }
    }
}
