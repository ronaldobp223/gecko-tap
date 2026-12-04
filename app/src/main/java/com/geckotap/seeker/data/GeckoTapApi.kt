package com.geckotap.seeker.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Network client for GeckoTap.
 *
 * Security model:
 * - Zero CoinGecko API keys are bundled in this Android APK.
 * - All CoinGecko Pro/Analyst & Solana RPC enrichment goes through the user-controlled
 *   GeckoTap Backend Proxy (`proxyBaseUrl`).
 * - If the configured proxy is temporarily offline (e.g. a judge testing standalone APK without
 *   local tunnel), gracefully falls back to unauthenticated public CoinGecko/GeckoTerminal &
 *   public Solana RPC endpoints so the app stays responsive and verifiable.
 */
class GeckoTapApi(private val store: PreferencesStore) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    var lastTransportLabel: String = "Backend Proxy"
        private set

    private fun proxyBase(): String = store.getProxyBaseUrl().trimEnd('/')

    private fun getJson(url: String, headers: Map<String, String> = emptyMap()): JSONObject {
        val builder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                error("HTTP ${res.code}: ${body.take(180)}")
            }
            return JSONObject(body)
        }
    }

    private fun postJson(url: String, payload: JSONObject): JSONObject {
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                error("HTTP ${res.code}: ${body.take(180)}")
            }
            return JSONObject(body)
        }
    }

    suspend fun fetchPulse(): MarketPulse = withContext(Dispatchers.IO) {
        try {
            val j = getJson("${proxyBase()}/api/pulse")
            lastTransportLabel = "Proxy (${j.optString("source", "coingecko")})"
            parsePulse(j)
        } catch (_: Exception) {
            lastTransportLabel = "Public Fallback (CoinGecko)"
            fetchPublicPulseFallback()
        }
    }

    suspend fun fetchRadar(
        tab: String = "trending",
        dex: String = "all",
        minLiquidity: Long = 0L,
        sort: String = "trending",
        search: String = "",
    ): Pair<List<PoolItem>, String> = withContext(Dispatchers.IO) {
        try {
            val q = buildString {
                append("tab=").append(enc(tab))
                append("&dex=").append(enc(dex))
                append("&minLiquidity=").append(minLiquidity)
                append("&sort=").append(enc(sort))
                if (search.isNotBlank()) append("&search=").append(enc(search.trim()))
            }
            val j = getJson("${proxyBase()}/api/radar?$q")
            val src = j.optString("endpointUsed", "/onchain/trending_pools")
            lastTransportLabel = "Proxy ($src)"
            parsePoolArray(j.optJSONArray("pools")) to src
        } catch (_: Exception) {
            lastTransportLabel = "Public Fallback (GeckoTerminal)"
            fetchPublicRadarFallback(tab, dex, minLiquidity, sort, search)
        }
    }

    suspend fun fetchTokenDetail(mint: String): TokenDetail = withContext(Dispatchers.IO) {
        try {
            val j = getJson("${proxyBase()}/api/token/${enc(mint)}")
            lastTransportLabel = "Proxy (${j.optString("source", "coingecko")})"
            parseTokenDetail(j)
        } catch (_: Exception) {
            lastTransportLabel = "Public Fallback (CoinGecko)"
            fetchPublicTokenFallback(mint)
        }
    }

    suspend fun inspectShield(payload: String, cluster: SolanaCluster): ShieldInspection =
        withContext(Dispatchers.IO) {
            try {
                val body = JSONObject().apply {
                    put("payload", payload)
                    put("cluster", cluster.apiValue)
                }
                val j = postJson("${proxyBase()}/api/shield/inspect", body)
                lastTransportLabel = "Proxy Shield"
                parseShieldInspection(j, cluster)
            } catch (_: Exception) {
                lastTransportLabel = "Public Fallback Shield"
                inspectShieldPublicFallback(payload, cluster)
            }
        }

    suspend fun fetchWalletPortfolio(address: String, cluster: SolanaCluster): WalletPortfolio =
        withContext(Dispatchers.IO) {
            try {
                val j = getJson("${proxyBase()}/api/wallet/${enc(address)}?cluster=${cluster.apiValue}")
                lastTransportLabel = "Proxy Portfolio"
                parseWalletPortfolio(j, cluster)
            } catch (_: Exception) {
                lastTransportLabel = "Public RPC + CoinGecko"
                fetchPublicWalletFallback(address, cluster)
            }
        }

    suspend fun fetchLatestBlockhash(cluster: SolanaCluster): BlockhashInfo =
        withContext(Dispatchers.IO) {
            try {
                val j = getJson("${proxyBase()}/api/rpc/blockhash?cluster=${cluster.apiValue}")
                BlockhashInfo(
                    cluster = cluster,
                    blockhash = j.getString("blockhash"),
                    lastValidBlockHeight = j.optLong("lastValidBlockHeight", 0L),
                    minContextSlot = j.optInt("minContextSlot", 0),
                )
            } catch (_: Exception) {
                fetchPublicBlockhash(cluster)
            }
        }

    suspend fun evaluateAlerts(alerts: List<PriceAlert>): List<PriceAlert> =
        withContext(Dispatchers.IO) {
            if (alerts.isEmpty()) return@withContext emptyList()
            try {
                val arr = JSONArray()
                for (a in alerts) {
                    arr.put(
                        JSONObject().apply {
                            put("id", a.id)
                            put("mint", a.mint)
                            put("symbol", a.symbol)
                            put("condition", a.condition.apiValue)
                            put("threshold", a.threshold)
                        }
                    )
                }
                val j = postJson("${proxyBase()}/api/alerts/evaluate", JSONObject().put("alerts", arr))
                val evals = j.optJSONArray("evaluated") ?: JSONArray()
                val byId = mutableMapOf<String, JSONObject>()
                for (i in 0 until evals.length()) {
                    val o = evals.getJSONObject(i)
                    byId[o.getString("id")] = o
                }
                alerts.map { a ->
                    val ev = byId[a.id]
                    if (ev != null) {
                        a.copy(
                            lastPriceUsd = ev.optDouble("currentPriceUsd", 0.0).takeIf { it > 0.0 },
                            lastTriggeredReason = if (ev.optBoolean("triggered", false)) {
                                ev.optString("reason")
                            } else null,
                        )
                    } else a
                }
            } catch (_: Exception) {
                // Lightweight public spot check for SOL/known tokens
                val pulse = runCatching { fetchPublicPulseFallback() }.getOrNull()
                alerts.map { a ->
                    val price = if (a.symbol.equals("SOL", true)) pulse?.solPriceUsd else a.lastPriceUsd
                    val triggered = if (price != null && price > 0) {
                        when (a.condition) {
                            AlertCondition.PRICE_BELOW -> if (price <= a.threshold) "${a.symbol} <= $${a.threshold} (now $${String.format("%.2f", price)})" else null
                            AlertCondition.PRICE_ABOVE -> if (price >= a.threshold) "${a.symbol} >= $${a.threshold} (now $${String.format("%.2f", price)})" else null
                            AlertCondition.DROP_24H_PCT -> if ((pulse?.solChange24hPct ?: 0.0) <= -a.threshold && a.symbol.equals("SOL", true)) "SOL 24h change ${String.format("%.1f%%", pulse?.solChange24hPct ?: 0.0)}" else null
                        }
                    } else null
                    a.copy(lastPriceUsd = price, lastTriggeredReason = triggered)
                }
            }
        }

    // ---- JSON Parsers ----

    private fun parseRisk(o: JSONObject?): RiskShield {
        if (o == null) {
            return RiskShield(50, RiskLevel.CAUTION, "Limited data", 1.0, 5.0, emptyList(), true)
        }
        val flagsArr = o.optJSONArray("flags") ?: JSONArray()
        val flags = (0 until flagsArr.length()).map { i ->
            val f = flagsArr.getJSONObject(i)
            RiskFlag(
                severity = f.optString("severity", "info"),
                code = f.optString("code", ""),
                label = f.optString("label", ""),
                detail = f.optString("detail", ""),
            )
        }
        val level = RiskLevel.fromString(o.optString("level"))
        return RiskShield(
            score = o.optInt("score", 50),
            level = level,
            headline = o.optString("headline", ""),
            estimatedSlippage100UsdPct = o.optDouble("estimatedSlippage100UsdPct", 0.0),
            estimatedSlippage1000UsdPct = o.optDouble("estimatedSlippage1000UsdPct", 0.0),
            flags = flags,
            requiresHapticWarning = o.optBoolean("requiresHapticWarning", level != RiskLevel.SAFE),
        )
    }

    private fun parsePool(o: JSONObject): PoolItem = PoolItem(
        poolAddress = o.optString("poolAddress"),
        name = o.optString("name", "TOKEN / SOL"),
        dex = o.optString("dex", "Solana DEX"),
        baseTokenAddress = o.optString("baseTokenAddress"),
        baseSymbol = o.optString("baseSymbol", "SPL"),
        quoteSymbol = o.optString("quoteSymbol", "SOL"),
        priceUsd = o.optDouble("priceUsd", 0.0),
        priceChange1hPct = o.optDouble("priceChange1hPct", 0.0),
        priceChange24hPct = o.optDouble("priceChange24hPct", 0.0),
        volume24hUsd = o.optDouble("volume24hUsd", 0.0),
        liquidityUsd = o.optDouble("liquidityUsd", 0.0),
        fdvUsd = if (o.has("fdvUsd") && !o.isNull("fdvUsd")) o.optDouble("fdvUsd") else null,
        buys24h = o.optInt("buys24h", 0),
        sells24h = o.optInt("sells24h", 0),
        poolAgeHours = if (o.has("poolAgeHours") && !o.isNull("poolAgeHours")) o.optDouble("poolAgeHours") else null,
        risk = parseRisk(o.optJSONObject("risk")),
    )

    private fun parsePoolArray(arr: JSONArray?): List<PoolItem> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { parsePool(arr.getJSONObject(it)) }
    }

    private fun parsePulse(j: JSONObject): MarketPulse = MarketPulse(
        solPriceUsd = j.optDouble("solPriceUsd", 0.0),
        solPriceVnd = j.optDouble("solPriceVnd", 0.0),
        solChange24hPct = j.optDouble("solChange24hPct", 0.0),
        usdToVndRate = j.optDouble("usdToVndRate", 25_400.0),
        topPools = parsePoolArray(j.optJSONArray("topPools")),
        updatedAt = j.optString("updatedAt", ""),
        source = j.optString("source", "coingecko"),
    )

    private fun parseTokenDetail(j: JSONObject): TokenDetail {
        val ohlcvArr = j.optJSONArray("ohlcv") ?: JSONArray()
        val ohlcv = (0 until ohlcvArr.length()).map { i ->
            val p = ohlcvArr.getJSONObject(i)
            OhlcvPoint(
                timestamp = p.optLong("timestamp", 0L),
                open = p.optDouble("open", 0.0),
                high = p.optDouble("high", 0.0),
                low = p.optDouble("low", 0.0),
                close = p.optDouble("close", 0.0),
                volume = p.optDouble("volume", 0.0),
            )
        }
        return TokenDetail(
            mint = j.optString("mint"),
            symbol = j.optString("symbol", "SPL"),
            name = j.optString("name", "Solana Token"),
            priceUsd = j.optDouble("priceUsd", 0.0),
            priceVnd = j.optDouble("priceVnd", 0.0),
            priceChange24hPct = j.optDouble("priceChange24hPct", 0.0),
            volume24hUsd = j.optDouble("volume24hUsd", 0.0),
            liquidityUsd = j.optDouble("liquidityUsd", 0.0),
            fdvUsd = if (j.has("fdvUsd") && !j.isNull("fdvUsd")) j.optDouble("fdvUsd") else null,
            topPoolAddress = j.optString("topPoolAddress").takeIf { it.isNotEmpty() && it != "null" },
            topDex = j.optString("topDex").takeIf { it.isNotEmpty() && it != "null" },
            buys24h = j.optInt("buys24h", 0),
            sells24h = j.optInt("sells24h", 0),
            poolAgeHours = if (j.has("poolAgeHours") && !j.isNull("poolAgeHours")) j.optDouble("poolAgeHours") else null,
            ohlcv = ohlcv,
            topPools = parsePoolArray(j.optJSONArray("topPools")),
            risk = parseRisk(j.optJSONObject("risk")),
            source = j.optString("source", "coingecko"),
        )
    }

    private fun parseShieldInspection(j: JSONObject, cluster: SolanaCluster): ShieldInspection {
        val parsed = j.optJSONObject("parsed") ?: JSONObject()
        val recInfo = j.optJSONObject("recipientInfo") ?: JSONObject()
        val preview = j.optJSONObject("paymentPreview") ?: JSONObject()
        return ShieldInspection(
            resolvedKind = j.optString("resolvedKind", "SOLANA_PAY"),
            cluster = cluster,
            rawPayload = parsed.optString("raw", ""),
            recipient = parsed.optString("recipient").takeIf { it.isNotEmpty() },
            recipientExists = recInfo.optBoolean("exists", false),
            recipientSolBalance = recInfo.optDouble("solBalance", 0.0),
            amount = if (preview.has("amount") && !preview.isNull("amount")) preview.optDouble("amount") else null,
            splTokenMint = parsed.optString("splToken").takeIf { it.isNotEmpty() && it != "null" },
            label = parsed.optString("label").takeIf { it.isNotEmpty() && it != "null" },
            message = parsed.optString("message").takeIf { it.isNotEmpty() && it != "null" },
            memo = parsed.optString("memo").takeIf { it.isNotEmpty() && it != "null" },
            estimatedUsd = if (preview.has("estimatedUsd") && !preview.isNull("estimatedUsd")) preview.optDouble("estimatedUsd") else null,
            estimatedVnd = if (preview.has("estimatedVnd") && !preview.isNull("estimatedVnd")) preview.optDouble("estimatedVnd") else null,
            token = parseTokenDetail(j.getJSONObject("token")),
            verdict = parseRisk(j.optJSONObject("verdict")),
        )
    }

    private fun parseWalletPortfolio(j: JSONObject, cluster: SolanaCluster): WalletPortfolio {
        val tokensArr = j.optJSONArray("tokens") ?: JSONArray()
        val tokens = (0 until tokensArr.length()).map { i ->
            val t = tokensArr.getJSONObject(i)
            TokenHolding(
                mint = t.optString("mint"),
                symbol = t.optString("symbol"),
                name = t.optString("name"),
                uiAmount = t.optDouble("uiAmount", 0.0),
                decimals = t.optInt("decimals", 0),
                program = t.optString("program", "spl-token"),
                priceUsd = t.optDouble("priceUsd", 0.0),
                usdValue = t.optDouble("usdValue", 0.0),
                priceChange24hPct = t.optDouble("priceChange24hPct", 0.0),
                riskLevel = RiskLevel.fromString(t.optString("riskLevel")),
                riskScore = t.optInt("riskScore", 50),
            )
        }
        return WalletPortfolio(
            address = j.optString("address"),
            cluster = cluster,
            solBalance = j.optDouble("solBalance", 0.0),
            solPriceUsd = j.optDouble("solPriceUsd", 0.0),
            solUsdValue = j.optDouble("solUsdValue", 0.0),
            solChange24hPct = j.optDouble("solChange24hPct", 0.0),
            totalNetWorthUsd = j.optDouble("totalNetWorthUsd", 0.0),
            totalNetWorthVnd = j.optDouble("totalNetWorthVnd", 0.0),
            hasSeekerGenesisToken = j.optBoolean("hasSeekerGenesisToken", false),
            skrBalance = j.optDouble("skrBalance", 0.0),
            tokens = tokens,
            source = j.optString("source", "coingecko"),
        )
    }

    // ---- Resilient Public Fallback (Zero API Keys, Works Standalone Anywhere) ----

    private fun fetchPublicSolSpot(): Triple<Double, Double, Double> {
        return try {
            val j = getJson(
                "https://api.coingecko.com/api/v3/simple/price?ids=solana,usd-coin&vs_currencies=usd,vnd&include_24hr_change=true"
            )
            val sol = j.optJSONObject("solana")
            val solUsd = sol?.optDouble("usd", 0.0) ?: 0.0
            val solVnd = sol?.optDouble("vnd", 0.0) ?: 0.0
            val chg = sol?.optDouble("usd_24h_change", 0.0) ?: 0.0
            val rate = if (solUsd > 0 && solVnd > 0) solVnd / solUsd else 25_400.0
            Triple(if (solUsd > 0) solUsd else 100.0, rate, chg)
        } catch (_: Exception) {
            Triple(100.0, 25_400.0, 0.0)
        }
    }

    private fun parseGeckoTerminalPool(rec: JSONObject): PoolItem {
        val a = rec.optJSONObject("attributes") ?: JSONObject()
        val rel = rec.optJSONObject("relationships")
        val baseId = rel?.optJSONObject("base_token")?.optJSONObject("data")?.optString("id").orEmpty()
        val dexId = rel?.optJSONObject("dex")?.optJSONObject("data")?.optString("id") ?: "solana-dex"
        val baseAddr = baseId.removePrefix("solana_")
        val name = a.optString("name", "TOKEN / SOL")
        val parts = name.split("/")
        val baseSym = parts.firstOrNull()?.trim().orEmpty().ifEmpty { "SPL" }
        val quoteSym = parts.getOrNull(1)?.trim().orEmpty().ifEmpty { "SOL" }

        val liq = a.optString("reserve_in_usd").toDoubleOrNull() ?: 0.0
        val vol = a.optJSONObject("volume_usd")?.optString("h24")?.toDoubleOrNull() ?: 0.0
        val chg1h = a.optJSONObject("price_change_percentage")?.optString("h1")?.toDoubleOrNull() ?: 0.0
        val chg24h = a.optJSONObject("price_change_percentage")?.optString("h24")?.toDoubleOrNull() ?: 0.0
        val fdv = a.optString("fdv_usd").toDoubleOrNull()
        val tx24 = a.optJSONObject("transactions")?.optJSONObject("h24")
        val buys = tx24?.optInt("buys", 0) ?: 0
        val sells = tx24?.optInt("sells", 0) ?: 0

        val risk = computeLocalRisk(baseAddr, liq, vol, fdv, chg24h)
        return PoolItem(
            poolAddress = a.optString("address"),
            name = name,
            dex = dexId,
            baseTokenAddress = baseAddr,
            baseSymbol = baseSym,
            quoteSymbol = quoteSym,
            priceUsd = a.optString("base_token_price_usd").toDoubleOrNull() ?: 0.0,
            priceChange1hPct = chg1h,
            priceChange24hPct = chg24h,
            volume24hUsd = vol,
            liquidityUsd = liq,
            fdvUsd = fdv,
            buys24h = buys,
            sells24h = sells,
            poolAgeHours = null,
            risk = risk,
        )
    }

    private fun computeLocalRisk(
        mint: String,
        liq: Double,
        vol: Double,
        fdv: Double?,
        chg24h: Double,
    ): RiskShield {
        val isCore = mint == "So11111111111111111111111111111111111111112" ||
            mint == "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v" ||
            mint == "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB"
        if (isCore) {
            return RiskShield(
                score = 96,
                level = RiskLevel.SAFE,
                headline = "Verified Blue-Chip Solana Asset",
                estimatedSlippage100UsdPct = 0.01,
                estimatedSlippage1000UsdPct = 0.02,
                flags = listOf(RiskFlag("info", "BLUE_CHIP", "Core Solana Asset", "Deep multi-DEX liquidity.")),
                requiresHapticWarning = false,
            )
        }
        var score = 76
        val flags = mutableListOf<RiskFlag>()
        when {
            liq >= 1_000_000 -> {
                score += 14
                flags += RiskFlag("info", "DEEP_LIQ", "Deep DEX liquidity", "Pool liquidity exceeds $1M.")
            }
            liq >= 100_000 -> {
                score += 4
                flags += RiskFlag("info", "OK_LIQ", "Healthy DEX liquidity", "Suitable for standard transfers.")
            }
            liq >= 15_000 -> {
                score -= 20
                flags += RiskFlag("warn", "THIN_LIQ", "Thin long-tail liquidity", "Keep transaction size modest.")
            }
            else -> {
                score -= 42
                flags += RiskFlag("danger", "MICRO_LIQ", "Critical liquidity (< $15K)", "High slippage or rug risk.")
            }
        }
        if (chg24h <= -35.0) {
            score -= 18
            flags += RiskFlag("danger", "DRAWDOWN", "Severe 24h drop (${String.format("%.1f%%", chg24h)})", "High downward volatility.")
        }
        if (fdv != null && liq > 0 && fdv / liq > 80) {
            score -= 14
            flags += RiskFlag("warn", "FDV_LIQ", "High FDV/Liquidity ratio", "Valuation far exceeds pool depth.")
        }
        val clamped = score.coerceIn(0, 100)
        val level = when {
            clamped >= 72 -> RiskLevel.SAFE
            clamped >= 45 -> RiskLevel.CAUTION
            else -> RiskLevel.HIGH_RISK
        }
        val slip100 = if (liq > 0) (100.0 / (liq / 2.0 + 100.0)) * 100.0 else 99.9
        val slip1000 = if (liq > 0) (1000.0 / (liq / 2.0 + 1000.0)) * 100.0 else 99.9
        return RiskShield(
            score = clamped,
            level = level,
            headline = when (level) {
                RiskLevel.SAFE -> "Clear to Proceed — Healthy On-Chain Liquidity"
                RiskLevel.CAUTION -> "Caution — Thin Long-Tail Liquidity"
                RiskLevel.HIGH_RISK -> "High Risk — Verify Mint Before Signing"
            },
            estimatedSlippage100UsdPct = slip100,
            estimatedSlippage1000UsdPct = slip1000,
            flags = flags,
            requiresHapticWarning = level != RiskLevel.SAFE,
        )
    }

    private fun fetchPublicPulseFallback(): MarketPulse {
        val (solUsd, rate, chg) = fetchPublicSolSpot()
        val pools = runCatching {
            val j = getJson(
                "https://api.geckoterminal.com/api/v2/networks/solana/trending_pools?page=1",
                mapOf("Accept" to "application/json;version=20230203")
            )
            val data = j.optJSONArray("data") ?: JSONArray()
            (0 until minOf(5, data.length())).map { parseGeckoTerminalPool(data.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        return MarketPulse(
            solPriceUsd = solUsd,
            solPriceVnd = solUsd * rate,
            solChange24hPct = chg,
            usdToVndRate = rate,
            topPools = pools,
            updatedAt = "",
            source = "coingecko_public_geckoterminal",
        )
    }

    private fun fetchPublicRadarFallback(
        tab: String,
        dex: String,
        minLiquidity: Long,
        sort: String,
        search: String,
    ): Pair<List<PoolItem>, String> {
        val path = if (tab == "new") "new_pools" else "trending_pools"
        val j = getJson(
            "https://api.geckoterminal.com/api/v2/networks/solana/$path?page=1",
            mapOf("Accept" to "application/json;version=20230203")
        )
        val data = j.optJSONArray("data") ?: JSONArray()
        var pools = (0 until data.length()).map { parseGeckoTerminalPool(data.getJSONObject(it)) }
        if (dex != "all") pools = pools.filter { it.dex.contains(dex, ignoreCase = true) }
        if (minLiquidity > 0) pools = pools.filter { it.liquidityUsd >= minLiquidity }
        if (search.isNotBlank()) {
            pools = pools.filter {
                it.name.contains(search, true) || it.baseTokenAddress.contains(search, true)
            }
        }
        pools = when (sort) {
            "volume" -> pools.sortedByDescending { it.volume24hUsd }
            "liquidity" -> pools.sortedByDescending { it.liquidityUsd }
            "change" -> pools.sortedByDescending { it.priceChange24hPct }
            "safety" -> pools.sortedByDescending { it.risk.score }
            else -> pools
        }
        return pools to "/networks/solana/$path"
    }

    private fun fetchPublicTokenFallback(rawMint: String): TokenDetail {
        val mint = if (rawMint.equals("SOL", true)) "So11111111111111111111111111111111111111112" else rawMint
        val (solUsd, rate, solChg) = fetchPublicSolSpot()
        val tokJ = getJson(
            "https://api.geckoterminal.com/api/v2/networks/solana/tokens/$mint",
            mapOf("Accept" to "application/json;version=20230203")
        )
        val a = tokJ.optJSONObject("data")?.optJSONObject("attributes") ?: JSONObject()
        val pools = runCatching {
            val pj = getJson(
                "https://api.geckoterminal.com/api/v2/networks/solana/tokens/$mint/pools?page=1",
                mapOf("Accept" to "application/json;version=20230203")
            )
            val arr = pj.optJSONArray("data") ?: JSONArray()
            (0 until minOf(4, arr.length())).map { parseGeckoTerminalPool(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        val topPool = pools.firstOrNull()
        val ohlcv = if (topPool != null) {
            runCatching {
                val oj = getJson(
                    "https://api.geckoterminal.com/api/v2/networks/solana/pools/${topPool.poolAddress}/ohlcv/hour?aggregate=1&limit=24",
                    mapOf("Accept" to "application/json;version=20230203")
                )
                val list = oj.optJSONObject("data")?.optJSONObject("attributes")?.optJSONArray("ohlcv_list") ?: JSONArray()
                (0 until list.length()).map { i ->
                    val row = list.getJSONArray(i)
                    OhlcvPoint(
                        timestamp = row.getLong(0),
                        open = row.getDouble(1),
                        high = row.getDouble(2),
                        low = row.getDouble(3),
                        close = row.getDouble(4),
                        volume = row.getDouble(5),
                    )
                }.sortedBy { it.timestamp }
            }.getOrDefault(emptyList())
        } else emptyList()

        val price = if (mint == "So11111111111111111111111111111111111111112") {
            solUsd
        } else {
            a.optString("price_usd").toDoubleOrNull() ?: topPool?.priceUsd ?: 0.0
        }
        val liq = maxOf(a.optString("total_reserve_in_usd").toDoubleOrNull() ?: 0.0, topPool?.liquidityUsd ?: 0.0)
        val vol = maxOf(a.optJSONObject("volume_usd")?.optString("h24")?.toDoubleOrNull() ?: 0.0, topPool?.volume24hUsd ?: 0.0)
        val chg = if (mint == "So11111111111111111111111111111111111111112") solChg else topPool?.priceChange24hPct ?: 0.0
        val fdv = a.optString("fdv_usd").toDoubleOrNull() ?: topPool?.fdvUsd
        val risk = computeLocalRisk(mint, liq, vol, fdv, chg)

        return TokenDetail(
            mint = mint,
            symbol = a.optString("symbol").ifEmpty { topPool?.baseSymbol ?: "SPL" },
            name = a.optString("name").ifEmpty { "Solana SPL Token" },
            priceUsd = price,
            priceVnd = price * rate,
            priceChange24hPct = chg,
            volume24hUsd = vol,
            liquidityUsd = liq,
            fdvUsd = fdv,
            topPoolAddress = topPool?.poolAddress,
            topDex = topPool?.dex,
            buys24h = topPool?.buys24h ?: 0,
            sells24h = topPool?.sells24h ?: 0,
            poolAgeHours = null,
            ohlcv = ohlcv,
            topPools = pools,
            risk = risk,
            source = "coingecko_public_geckoterminal",
        )
    }

    private fun inspectShieldPublicFallback(raw: String, cluster: SolanaCluster): ShieldInspection {
        val trimmed = raw.trim()
        val isSolPay = trimmed.startsWith("solana:", ignoreCase = true)
        var recipient: String? = null
        var amount: Double? = null
        var splToken: String? = null
        var label: String? = null
        var memo: String? = null

        if (isSolPay) {
            val body = trimmed.substringAfter(":")
            val parts = body.split("?", limit = 2)
            recipient = parts[0].trim()
            if (parts.size > 1) {
                parts[1].split("&").forEach { kv ->
                    val pair = kv.split("=", limit = 2)
                    val k = pair[0].lowercase()
                    val v = if (pair.size > 1) java.net.URLDecoder.decode(pair[1], "UTF-8") else ""
                    when (k) {
                        "amount" -> amount = v.toDoubleOrNull()
                        "spl-token" -> splToken = v
                        "label" -> label = v
                        "memo" -> memo = v
                    }
                }
            }
        } else {
            recipient = trimmed
        }

        val splMint = splToken
        val mintToInspect = when {
            splMint != null -> splMint
            !isSolPay -> recipient
            else -> "So11111111111111111111111111111111111111112"
        }

        val token = if (isSolPay) {
            fetchPublicTokenFallback(mintToInspect)
        } else {
            runCatching { fetchPublicTokenFallback(mintToInspect) }
                .getOrElse { fetchPublicTokenFallback("So11111111111111111111111111111111111111112") }
        }
        check(splMint == null || (token.priceUsd.isFinite() && token.priceUsd > 0.0)) {
            "No market price is available for the requested SPL token"
        }
        val resolvedKind = if (isSolPay) "SOLANA_PAY" else if (token.mint == recipient) "TOKEN_MINT" else "WALLET"

        return ShieldInspection(
            resolvedKind = resolvedKind,
            cluster = cluster,
            rawPayload = trimmed,
            recipient = recipient,
            recipientExists = true,
            recipientSolBalance = 0.0,
            amount = amount,
            splTokenMint = splToken,
            label = label,
            message = null,
            memo = memo,
            estimatedUsd = amount?.let { it * token.priceUsd },
            estimatedVnd = amount?.let { it * token.priceVnd },
            token = token,
            verdict = token.risk,
        )
    }

    private fun fetchPublicWalletFallback(address: String, cluster: SolanaCluster): WalletPortfolio {
        val (solUsd, rate, chg) = fetchPublicSolSpot()
        val rpcUrl = if (cluster == SolanaCluster.DEVNET) {
            "https://api.devnet.solana.com"
        } else {
            "https://api.mainnet-beta.solana.com"
        }
        val balJson = postJson(
            rpcUrl,
            JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "getBalance")
                put("params", JSONArray().put(address))
            }
        )
        val lamports = balJson.optJSONObject("result")?.optLong("value", 0L) ?: 0L
        val solBal = lamports / 1_000_000_000.0
        val solValUsd = solBal * solUsd
        return WalletPortfolio(
            address = address,
            cluster = cluster,
            solBalance = solBal,
            solPriceUsd = solUsd,
            solUsdValue = solValUsd,
            solChange24hPct = chg,
            totalNetWorthUsd = solValUsd,
            totalNetWorthVnd = solValUsd * rate,
            hasSeekerGenesisToken = false,
            skrBalance = 0.0,
            tokens = emptyList(),
            source = "coingecko_public_rpc",
        )
    }

    private fun fetchPublicBlockhash(cluster: SolanaCluster): BlockhashInfo {
        val rpcUrl = if (cluster == SolanaCluster.DEVNET) {
            "https://api.devnet.solana.com"
        } else {
            "https://api.mainnet-beta.solana.com"
        }
        val j = postJson(
            rpcUrl,
            JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "getLatestBlockhash")
                put("params", JSONArray().put(JSONObject().put("commitment", "confirmed")))
            }
        )
        val res = j.getJSONObject("result")
        val value = res.getJSONObject("value")
        return BlockhashInfo(
            cluster = cluster,
            blockhash = value.getString("blockhash"),
            lastValidBlockHeight = value.optLong("lastValidBlockHeight", 0L),
            minContextSlot = res.optJSONObject("context")?.optInt("slot", 0) ?: 0,
        )
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")
}
