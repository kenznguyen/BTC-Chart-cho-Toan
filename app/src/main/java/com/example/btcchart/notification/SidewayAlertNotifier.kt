package com.example.btcchart.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.btcchart.MainActivity
import com.example.btcchart.R
import com.example.btcchart.chart.lwc.AlertDirection
import com.example.btcchart.chart.lwc.SidewayAlert
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** Two channels: a quiet persistent monitor channel and a high-importance alert channel. */
internal object SidewayAlertNotifier {
    const val MONITOR_CHANNEL = "sideway_monitor_v2"
    const val ALERT_CHANNEL = "sideway_alerts_v5"
    const val MONITOR_ID = 1001
    private val alertIds = AtomicInteger(2_000)
    private val VIBRATION = longArrayOf(0, 250, 150, 250, 150, 250)

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                MONITOR_CHANNEL,
                context.getString(R.string.alert_channel_monitor),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setLockscreenVisibility(Notification.VISIBILITY_PUBLIC)
                setSound(null, null)
                enableVibration(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL,
                context.getString(R.string.alert_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                vibrationPattern = VIBRATION
                // The chime is played by AlertSound so it does not depend on the system player.
                setSound(null, null)
            },
        )
        // Old alert channels linger in system settings under the same name and confuse users.
        listOf("sideway_alerts_v3", "sideway_alerts_v4").forEach(manager::deleteNotificationChannel)
    }

    fun monitorNotification(
        context: Context,
        price: Double?,
        rsi: Double?,
        stale: Boolean = false,
        muted: Boolean = false,
    ): Notification {
        val text = context.getString(
            if (stale) R.string.alert_monitor_stale else R.string.alert_monitor_text,
            price?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
            rsi?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
        ) + if (muted) " · " + context.getString(R.string.alert_monitor_muted) else ""
        return NotificationCompat.Builder(context, MONITOR_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(context.getString(R.string.alert_monitor_title))
            .setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(openApp(context))
            .build()
    }

    fun updateMonitor(
        context: Context,
        price: Double?,
        rsi: Double?,
        stale: Boolean = false,
        muted: Boolean = false,
    ) {
        context.getSystemService(NotificationManager::class.java).notify(
            MONITOR_ID,
            monitorNotification(context, price, rsi, stale, muted),
        )
    }

    fun notifyTest(context: Context, price: Double?) {
        createChannels(context)
        AlertSound.play(context)
        val text = if (price != null && price.isFinite()) {
            context.getString(R.string.alert_test_text, String.format(Locale.US, "%.2f", price))
        } else {
            context.getString(R.string.alert_test_text_no_price)
        }
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(context.getString(R.string.alert_test_title))
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify(alertIds.getAndIncrement(), notification)
    }

    fun notifyAlert(context: Context, alert: SidewayAlert, rsi: Double? = null) {
        AlertSound.play(context)
        val direction = when (alert.direction) {
            AlertDirection.UP -> context.getString(R.string.alert_direction_up)
            AlertDirection.DOWN -> context.getString(R.string.alert_direction_down)
        }
        val priceText = String.format(Locale.US, "%.2f", alert.price)
        val rsiText = rsi?.let { String.format(Locale.US, "%.2f", it) } ?: "—"
        val titleRes = if (alert.isBreakout) R.string.alert_breakout_title else R.string.alert_title
        val textRes = if (alert.isBreakout) R.string.alert_breakout_text else R.string.alert_text
        val text = context.getString(textRes, direction, priceText, rsiText)
        val notification = NotificationCompat.Builder(context, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(context.getString(titleRes))
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVibrate(VIBRATION)
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .addAction(0, context.getString(R.string.alert_action_open), openApp(context))
            .addAction(0, context.getString(R.string.alert_action_mute), muteAlerts(context))
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify(alertIds.getAndIncrement(), notification)
    }

    private fun muteAlerts(context: Context): PendingIntent {
        val intent = Intent(context, SidewayAlertService::class.java)
            .setAction(SidewayAlertService.ACTION_MUTE_1H)
        return PendingIntent.getService(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}