package com.geckotap.seeker.worker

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
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.geckotap.seeker.MainActivity
import com.geckotap.seeker.data.GeckoTapApi
import com.geckotap.seeker.data.PreferencesStore
import com.geckotap.seeker.data.RiskLevel
import com.geckotap.seeker.hardware.HapticsAndNfc
import com.geckotap.seeker.widget.GeckoPulseWidgetProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class AlertSentinelWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = PreferencesStore(applicationContext)
        val api = GeckoTapApi(store)

        // 1. Refresh CoinGecko Solana Pulse for the Home-Screen Widget
        runCatching {
            val pulse = api.fetchPulse()
            val top = pulse.topPools.firstOrNull()
            val topLine = if (top != null) {
                "Top: ${top.baseSymbol} ${String.format("%+.1f%%", top.priceChange24hPct)} • Shield ${top.risk.score}/100"
            } else {
                "Solana Long-Tail Radar Active"
            }
            val clock = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            store.saveWidgetSnapshot(pulse.solPriceUsd, pulse.solChange24hPct, topLine, clock)
            GeckoPulseWidgetProvider.refreshAllWidgets(applicationContext)
        }

        // 2. Evaluate saved user price/drawdown alerts via CoinGecko Proxy
        val alerts = store.getAlerts()
        if (alerts.isNotEmpty()) {
            val evaluated = runCatching { api.evaluateAlerts(alerts) }.getOrDefault(alerts)
            store.saveAlerts(evaluated)

            val triggered = evaluated.filter { !it.lastTriggeredReason.isNullOrBlank() }
            if (triggered.isNotEmpty()) {
                val summary = triggered.joinToString("\n") { "• ${it.lastTriggeredReason}" }
                postAlertNotification(
                    applicationContext,
                    title = "GeckoTap Sentinel (${triggered.size} Triggered)",
                    body = summary,
                )
                HapticsAndNfc.triggerShieldHaptic(applicationContext, RiskLevel.CAUTION)
            }
        }

        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "geckotap_sentinel_alerts"
        private const val PERIODIC_WORK_NAME = "geckotap_sentinel_periodic"

        fun schedulePeriodic(context: Context) {
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<AlertSentinelWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }

        fun runImmediate(context: Context) {
            ensureChannel(context)
            val req = OneTimeWorkRequestBuilder<AlertSentinelWorker>().build()
            WorkManager.getInstance(context).enqueue(req)
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "GeckoTap Price & Risk Sentinel",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Background Solana price & CoinGecko liquidity alerts"
                    enableVibration(true)
                }
                mgr.createNotificationChannel(channel)
            }
        }

        fun postAlertNotification(context: Context, title: String, body: String) {
            ensureChannel(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                101,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body.lineSequence().firstOrNull().orEmpty())
                .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n\nData by CoinGecko"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()

            NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % 10000).toInt(), notification)
        }
    }
}
