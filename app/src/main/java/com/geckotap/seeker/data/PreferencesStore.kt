package com.geckotap.seeker.data

import android.content.Context
import com.geckotap.seeker.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("geckotap_prefs", Context.MODE_PRIVATE)

    fun getProxyBaseUrl(): String {
        return prefs.getString(KEY_PROXY_URL, BuildConfig.DEFAULT_PROXY_URL)
            ?.trim()
            ?.trimEnd('/')
            ?.takeIf { it.isNotEmpty() }
            ?: BuildConfig.DEFAULT_PROXY_URL
    }

    fun setProxyBaseUrl(url: String) {
        prefs.edit().putString(KEY_PROXY_URL, url.trim().trimEnd('/')).apply()
    }

    fun getCluster(): SolanaCluster {
        val raw = prefs.getString(KEY_CLUSTER, SolanaCluster.DEVNET.apiValue)
        return if (raw == SolanaCluster.MAINNET.apiValue) SolanaCluster.MAINNET else SolanaCluster.DEVNET
    }

    fun setCluster(cluster: SolanaCluster) {
        prefs.edit().putString(KEY_CLUSTER, cluster.apiValue).apply()
    }

    fun getAlerts(): List<PriceAlert> {
        val raw = prefs.getString(KEY_ALERTS, null) ?: return defaultStarterAlerts()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PriceAlert(
                    id = o.getString("id"),
                    mint = o.getString("mint"),
                    symbol = o.getString("symbol"),
                    condition = AlertCondition.fromApi(o.getString("condition")),
                    threshold = o.getDouble("threshold"),
                    lastPriceUsd = if (o.has("lastPriceUsd") && !o.isNull("lastPriceUsd")) o.getDouble("lastPriceUsd") else null,
                    lastTriggeredReason = o.optString("lastTriggeredReason").takeIf { it.isNotEmpty() },
                )
            }
        } catch (_: Exception) {
            defaultStarterAlerts()
        }
    }

    fun saveAlerts(alerts: List<PriceAlert>) {
        val arr = JSONArray()
        for (a in alerts) {
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("mint", a.mint)
                    put("symbol", a.symbol)
                    put("condition", a.condition.apiValue)
                    put("threshold", a.threshold)
                    if (a.lastPriceUsd != null) put("lastPriceUsd", a.lastPriceUsd)
                    if (a.lastTriggeredReason != null) put("lastTriggeredReason", a.lastTriggeredReason)
                }
            )
        }
        prefs.edit().putString(KEY_ALERTS, arr.toString()).apply()
    }

    fun saveWidgetSnapshot(solPriceUsd: Double, solChange24h: Double, topPoolLine: String, updatedClock: String) {
        prefs.edit()
            .putString(KEY_WIDGET_SOL_PRICE, String.format("$%.2f", solPriceUsd))
            .putFloat(KEY_WIDGET_SOL_CHANGE, solChange24h.toFloat())
            .putString(KEY_WIDGET_TOP_POOL, topPoolLine)
            .putString(KEY_WIDGET_UPDATED, updatedClock)
            .apply()
    }

    fun getWidgetSnapshot(): WidgetSnapshot {
        return WidgetSnapshot(
            solPriceText = prefs.getString(KEY_WIDGET_SOL_PRICE, "$--") ?: "$--",
            solChange24h = prefs.getFloat(KEY_WIDGET_SOL_CHANGE, 0f).toDouble(),
            topPoolLine = prefs.getString(KEY_WIDGET_TOP_POOL, "Tap Sync to load CoinGecko pools") ?: "",
            updatedClock = prefs.getString(KEY_WIDGET_UPDATED, "--:--") ?: "--:--",
        )
    }

    private fun defaultStarterAlerts(): List<PriceAlert> = listOf(
        PriceAlert(
            id = "sol-dip-watch",
            mint = "So11111111111111111111111111111111111111112",
            symbol = "SOL",
            condition = AlertCondition.PRICE_BELOW,
            threshold = 55.0,
        ),
        PriceAlert(
            id = "bonk-drawdown-guard",
            mint = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263",
            symbol = "BONK",
            condition = AlertCondition.DROP_24H_PCT,
            threshold = 15.0,
        ),
    )

    companion object {
        private const val KEY_PROXY_URL = "proxy_base_url"
        private const val KEY_CLUSTER = "solana_cluster"
        private const val KEY_ALERTS = "price_alerts_v1"
        private const val KEY_WIDGET_SOL_PRICE = "widget_sol_price"
        private const val KEY_WIDGET_SOL_CHANGE = "widget_sol_change"
        private const val KEY_WIDGET_TOP_POOL = "widget_top_pool"
        private const val KEY_WIDGET_UPDATED = "widget_updated"
    }
}

data class WidgetSnapshot(
    val solPriceText: String,
    val solChange24h: Double,
    val topPoolLine: String,
    val updatedClock: String,
)
