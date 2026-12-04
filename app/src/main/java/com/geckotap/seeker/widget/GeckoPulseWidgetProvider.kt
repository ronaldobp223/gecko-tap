package com.geckotap.seeker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.geckotap.seeker.MainActivity
import com.geckotap.seeker.R
import com.geckotap.seeker.data.PreferencesStore
import com.geckotap.seeker.worker.AlertSentinelWorker

/**
 * Native Android Home-Screen Widget displaying live CoinGecko Solana Pulse
 * and the top long-tail Solana pool right on the Seeker / Android launcher.
 */
class GeckoPulseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (widgetId in appWidgetIds) {
            updateWidgetView(context, appWidgetManager, widgetId)
        }
        AlertSentinelWorker.runImmediate(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            AlertSentinelWorker.runImmediate(context)
            refreshAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.geckotap.seeker.ACTION_WIDGET_REFRESH"

        fun refreshAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, GeckoPulseWidgetProvider::class.java))
            for (id in ids) {
                updateWidgetView(context, mgr, id)
            }
        }

        private fun updateWidgetView(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val store = PreferencesStore(context)
            val snap = store.getWidgetSnapshot()
            val views = RemoteViews(context.packageName, R.layout.widget_gecko_pulse)

            views.setTextViewText(R.id.widget_sol_price, "SOL ${snap.solPriceText}")
            val signColor = if (snap.solChange24h >= 0.0) Color.parseColor("#14F195") else Color.parseColor("#F87171")
            views.setTextViewText(
                R.id.widget_sol_change,
                String.format("%+.2f%%", snap.solChange24h),
            )
            views.setTextColor(R.id.widget_sol_change, signColor)
            views.setTextViewText(R.id.widget_top_pool, snap.topPoolLine)
            views.setTextViewText(R.id.widget_updated_at, snap.updatedClock)

            // Tap root to open GeckoTap scanner directly
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val launchPending = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, launchPending)

            // Tap Sync to trigger immediate CoinGecko refresh
            val syncIntent = Intent(context, GeckoPulseWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val syncPending = PendingIntent.getBroadcast(
                context,
                1,
                syncIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, syncPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
