package com.example.notifications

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
import java.util.concurrent.atomic.AtomicInteger

data class AlertPreferences(
    val executionAlertsEnabled: Boolean = true,
    val botSignalAlertsEnabled: Boolean = true,
    val obRetestAlertsEnabled: Boolean = true,
    val liquiditySweepAlertsEnabled: Boolean = true
)

class TradeNotificationManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val nextNotificationId = AtomicInteger(1000)

    init {
        ensureChannels()
    }

    fun loadPreferences(): AlertPreferences = AlertPreferences(
        executionAlertsEnabled = prefs.getBoolean(KEY_EXECUTION_ALERTS, true),
        botSignalAlertsEnabled = prefs.getBoolean(KEY_BOT_ALERTS, true),
        obRetestAlertsEnabled = prefs.getBoolean(KEY_OB_RETEST_ALERTS, true),
        liquiditySweepAlertsEnabled = prefs.getBoolean(KEY_LIQ_SWEEP_ALERTS, true)
    )

    fun setExecutionAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXECUTION_ALERTS, enabled).apply()
    }

    fun setBotSignalAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BOT_ALERTS, enabled).apply()
    }

    fun setObRetestAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OB_RETEST_ALERTS, enabled).apply()
    }

    fun setLiquiditySweepAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIQ_SWEEP_ALERTS, enabled).apply()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun notifyOrderExecution(title: String, body: String) {
        if (!prefs.getBoolean(KEY_EXECUTION_ALERTS, true)) return
        postNotification(
            channelId = CHANNEL_EXECUTION,
            title = title,
            body = body,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyBotSignal(title: String, body: String) {
        if (!prefs.getBoolean(KEY_BOT_ALERTS, true)) return
        postNotification(
            channelId = CHANNEL_BOT_SIGNALS,
            title = title,
            body = body,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    fun notifyPriceAlert(title: String, body: String) {
        if (!prefs.getBoolean(KEY_EXECUTION_ALERTS, true)) return
        postNotification(
            channelId = CHANNEL_PRICE_ALERTS,
            title = title,
            body = body,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifySmcAlert(title: String, body: String, isSweep: Boolean) {
        val enabled = if (isSweep) {
            prefs.getBoolean(KEY_LIQ_SWEEP_ALERTS, true)
        } else {
            prefs.getBoolean(KEY_OB_RETEST_ALERTS, true)
        }
        if (!enabled) return
        postNotification(
            channelId = CHANNEL_SMC_ALERTS,
            title = title,
            body = body,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    private fun postNotification(
        channelId: String,
        title: String,
        body: String,
        priority: Int
    ) {
        if (!hasNotificationPermission()) return
        ensureChannels()

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(nextNotificationId.incrementAndGet(), notification)
        }
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val executionChannel = NotificationChannel(
                CHANNEL_EXECUTION,
                "Order Executions & SL/TP",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when Stop-Loss, Take-Profit, Trailing Stop, Limit, or Stop orders trigger."
            }
            val botChannel = NotificationChannel(
                CHANNEL_BOT_SIGNALS,
                "Bot Signal Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when an active Bot Lab strategy triggers a setup requiring 1-tap confirmation."
            }
            val priceAlertChannel = NotificationChannel(
                CHANNEL_PRICE_ALERTS,
                "Custom Price Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when a watched instrument crosses your target price."
            }
            val smcAlertChannel = NotificationChannel(
                CHANNEL_SMC_ALERTS,
                "Order Block & Liquidity Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when price retests an A+/A Order Block or sweeps a BSL/SSL liquidity pool."
            }
            nm.createNotificationChannel(executionChannel)
            nm.createNotificationChannel(botChannel)
            nm.createNotificationChannel(priceAlertChannel)
            nm.createNotificationChannel(smcAlertChannel)
        }
    }

    companion object {
        private const val PREFS_NAME = "quantsignal_alert_prefs"
        private const val KEY_EXECUTION_ALERTS = "execution_alerts_enabled"
        private const val KEY_BOT_ALERTS = "bot_signal_alerts_enabled"
        private const val KEY_OB_RETEST_ALERTS = "ob_retest_alerts_enabled"
        private const val KEY_LIQ_SWEEP_ALERTS = "liquidity_sweep_alerts_enabled"
        const val CHANNEL_EXECUTION = "execution_alerts"
        const val CHANNEL_BOT_SIGNALS = "bot_signal_alerts"
        const val CHANNEL_PRICE_ALERTS = "price_alerts"
        const val CHANNEL_SMC_ALERTS = "smc_alerts"
    }
}
