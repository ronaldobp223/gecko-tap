package com.geckotap.seeker.data

enum class SolanaCluster(val apiValue: String, val chainId: String, val label: String) {
    DEVNET("devnet", "solana:devnet", "Devnet"),
    MAINNET("mainnet-beta", "solana:mainnet", "Mainnet"),
}

enum class RiskLevel {
    SAFE,
    CAUTION,
    HIGH_RISK;

    companion object {
        fun fromString(raw: String?): RiskLevel = when (raw?.uppercase()) {
            "SAFE" -> SAFE
            "CAUTION" -> CAUTION
            else -> HIGH_RISK
        }
    }
}

data class RiskFlag(
    val severity: String,
    val code: String,
    val label: String,
    val detail: String,
)

data class RiskShield(
    val score: Int,
    val level: RiskLevel,
    val headline: String,
    val estimatedSlippage100UsdPct: Double,
    val estimatedSlippage1000UsdPct: Double,
    val flags: List<RiskFlag>,
    val requiresHapticWarning: Boolean = level != RiskLevel.SAFE,
)

data class OhlcvPoint(
    val timestamp: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
)

data class PoolItem(
    val poolAddress: String,
    val name: String,
    val dex: String,
    val baseTokenAddress: String,
    val baseSymbol: String,
    val quoteSymbol: String,
    val priceUsd: Double,
    val priceChange1hPct: Double,
    val priceChange24hPct: Double,
    val volume24hUsd: Double,
    val liquidityUsd: Double,
    val fdvUsd: Double?,
    val buys24h: Int,
    val sells24h: Int,
    val poolAgeHours: Double?,
    val risk: RiskShield,
)

data class MarketPulse(
    val solPriceUsd: Double,
    val solPriceVnd: Double,
    val solChange24hPct: Double,
    val usdToVndRate: Double,
    val topPools: List<PoolItem>,
    val updatedAt: String,
    val source: String,
)

data class TokenDetail(
    val mint: String,
    val symbol: String,
    val name: String,
    val priceUsd: Double,
    val priceVnd: Double,
    val priceChange24hPct: Double,
    val volume24hUsd: Double,
    val liquidityUsd: Double,
    val fdvUsd: Double?,
    val topPoolAddress: String?,
    val topDex: String?,
    val buys24h: Int,
    val sells24h: Int,
    val poolAgeHours: Double?,
    val ohlcv: List<OhlcvPoint>,
    val topPools: List<PoolItem>,
    val risk: RiskShield,
    val source: String,
)

data class ShieldInspection(
    val resolvedKind: String, // SOLANA_PAY | TOKEN_MINT | WALLET
    val cluster: SolanaCluster,
    val rawPayload: String,
    val recipient: String?,
    val recipientExists: Boolean,
    val recipientSolBalance: Double,
    val amount: Double?,
    val splTokenMint: String?,
    val label: String?,
    val message: String?,
    val memo: String?,
    val estimatedUsd: Double?,
    val estimatedVnd: Double?,
    val token: TokenDetail,
    val verdict: RiskShield,
)

data class TokenHolding(
    val mint: String,
    val symbol: String,
    val name: String,
    val uiAmount: Double,
    val decimals: Int,
    val program: String,
    val priceUsd: Double,
    val usdValue: Double,
    val priceChange24hPct: Double,
    val riskLevel: RiskLevel,
    val riskScore: Int,
)

data class WalletPortfolio(
    val address: String,
    val cluster: SolanaCluster,
    val solBalance: Double,
    val solPriceUsd: Double,
    val solUsdValue: Double,
    val solChange24hPct: Double,
    val totalNetWorthUsd: Double,
    val totalNetWorthVnd: Double,
    val hasSeekerGenesisToken: Boolean,
    val skrBalance: Double,
    val tokens: List<TokenHolding>,
    val source: String,
)

enum class AlertCondition(val apiValue: String, val label: String) {
    PRICE_BELOW("PRICE_BELOW", "Price drops below"),
    PRICE_ABOVE("PRICE_ABOVE", "Price rises above"),
    DROP_24H_PCT("DROP_24H_PCT", "24h drop exceeds %");

    companion object {
        fun fromApi(raw: String): AlertCondition =
            entries.firstOrNull { it.apiValue == raw } ?: PRICE_BELOW
    }
}

data class PriceAlert(
    val id: String,
    val mint: String,
    val symbol: String,
    val condition: AlertCondition,
    val threshold: Double,
    val lastPriceUsd: Double? = null,
    val lastTriggeredReason: String? = null,
)

data class BlockhashInfo(
    val cluster: SolanaCluster,
    val blockhash: String,
    val lastValidBlockHeight: Long,
    val minContextSlot: Int,
)
