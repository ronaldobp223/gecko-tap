export type RiskLevel = "SAFE" | "CAUTION" | "HIGH_RISK";

export interface RiskFlag {
  severity: "info" | "warn" | "danger";
  code: string;
  label: string;
  detail: string;
}

export interface RiskShieldResult {
  score: number; // 0 (highest risk) to 100 (safest)
  level: RiskLevel;
  headline: string;
  estimatedSlippage100UsdPct: number;
  estimatedSlippage1000UsdPct: number;
  flags: RiskFlag[];
}

export interface RiskMetricsInput {
  mint?: string;
  symbol?: string;
  liquidityUsd: number;
  volume24hUsd: number;
  fdvUsd?: number | null;
  priceChange24hPct?: number | null;
  buys24h?: number | null;
  sells24h?: number | null;
  poolAgeHours?: number | null;
}

export const WELL_KNOWN_SOLANA_MINTS: Record<string, { symbol: string; name: string; blueChip: boolean }> = {
  So11111111111111111111111111111111111111112: { symbol: "SOL", name: "Wrapped SOL", blueChip: true },
  SOL: { symbol: "SOL", name: "Solana", blueChip: true },
  EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v: { symbol: "USDC", name: "USD Coin", blueChip: true },
  Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB: { symbol: "USDT", name: "Tether USD", blueChip: true },
  JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN: { symbol: "JUP", name: "Jupiter", blueChip: true },
  DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263: { symbol: "BONK", name: "Bonk", blueChip: true },
  jtojtomepa8beP8AuQc6eXt5FriJwfFMwQx2v2f9mCL: { symbol: "JTO", name: "Jito", blueChip: true },
  HZ1JovNiVvGrGNiiYvEozEVgZ58xaU3RKwX8eACQBCt3: { symbol: "PYTH", name: "Pyth Network", blueChip: true },
  EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm: { symbol: "WIF", name: "dogwifhat", blueChip: true },
  rndrizKT3MK1iimdxRdWabcF7Zg7AR5T4nud4EkHBof: { symbol: "RENDER", name: "Render Token", blueChip: true },
  mSoLzYCxHdYgdzU16g5QSh3i5K3z3KZK7ytfqcJm7So: { symbol: "mSOL", name: "Marinade Staked SOL", blueChip: true },
  J1toso1uCk3RLmjorhTtrVwY9HJ7X8V9yYac6Y7kGCPn: { symbol: "JitoSOL", name: "Jito Staked SOL", blueChip: true },
  SKRbvo6db7LR3zyBvMq1M11k7uG58Y2uX32x8e33333: { symbol: "SKR", name: "Seeker SKR", blueChip: true },
};

/**
 * Estimates constant-product AMM price impact for an order of `orderUsd`
 * against a two-sided pool with total liquidity `liquidityUsd`.
 * Half of pool reserve sits on each side -> delta / (L/2 + delta).
 */
export function estimateAmmSlippagePct(orderUsd: number, liquidityUsd: number): number {
  if (!Number.isFinite(liquidityUsd) || liquidityUsd <= 0) return 99.9;
  const sideReserve = liquidityUsd / 2;
  const impact = (orderUsd / (sideReserve + orderUsd)) * 100;
  return Math.min(99.9, Math.round(impact * 100) / 100);
}

export function formatUsdCompact(n: number): string {
  if (!Number.isFinite(n)) return "$0";
  if (n >= 1_000_000_000) return `$${(n / 1_000_000_000).toFixed(2)}B`;
  if (n >= 1_000_000) return `$${(n / 1_000_000).toFixed(2)}M`;
  if (n >= 1_000) return `$${(n / 1_000).toFixed(1)}K`;
  return `$${n.toFixed(0)}`;
}

/**
 * Deterministic, transparent Long-Tail Risk Shield score (0-100) driven strictly
 * by real CoinGecko on-chain DEX telemetry (liquidity depth, volume, FDV/Liq,
 * volatility, pool age, buy/sell imbalance).
 */
export function computeRiskShield(input: RiskMetricsInput): RiskShieldResult {
  const known = input.mint ? WELL_KNOWN_SOLANA_MINTS[input.mint] : undefined;
  if (known?.blueChip && (input.mint === "SOL" || input.mint === "So11111111111111111111111111111111111111112" || input.mint === "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v" || input.mint === "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB")) {
    return {
      score: 96,
      level: "SAFE",
      headline: "Verified Blue-Chip Solana Asset",
      estimatedSlippage100UsdPct: 0.01,
      estimatedSlippage1000UsdPct: 0.02,
      flags: [
        {
          severity: "info",
          code: "BLUE_CHIP",
          label: `${known.symbol} Core Asset`,
          detail: "Deep multi-DEX liquidity across Raydium, Orca, Meteora & Jupiter.",
        },
      ],
    };
  }

  let score = 78;
  const flags: RiskFlag[] = [];
  const liq = Math.max(0, input.liquidityUsd || 0);
  const vol = Math.max(0, input.volume24hUsd || 0);

  // 1. Liquidity Depth
  if (liq >= 1_000_000) {
    score += 14;
    flags.push({
      severity: "info",
      code: "DEEP_LIQUIDITY",
      label: `Deep liquidity (${formatUsdCompact(liq)})`,
      detail: "Low price impact for retail and Seeker Pay transactions.",
    });
  } else if (liq >= 250_000) {
    score += 6;
    flags.push({
      severity: "info",
      code: "HEALTHY_LIQUIDITY",
      label: `Solid liquidity (${formatUsdCompact(liq)})`,
      detail: "Healthy on-chain depth on Solana DEX pools.",
    });
  } else if (liq >= 50_000) {
    score -= 6;
    flags.push({
      severity: "warn",
      code: "MEDIUM_LIQUIDITY",
      label: `Moderate liquidity (${formatUsdCompact(liq)})`,
      detail: "Typical long-tail token — keep single swaps modest.",
    });
  } else if (liq >= 10_000) {
    score -= 22;
    flags.push({
      severity: "warn",
      code: "THIN_LIQUIDITY",
      label: `Thin liquidity (${formatUsdCompact(liq)})`,
      detail: "High slippage risk; verify token mint before signing.",
    });
  } else {
    score -= 42;
    flags.push({
      severity: "danger",
      code: "MICRO_LIQUIDITY",
      label: `Critical liquidity (${formatUsdCompact(liq)})`,
      detail: "Pool depth under $10K — extreme slippage or rug risk.",
    });
  }

  // 2. 24h Volume Activity
  if (vol < 1_000) {
    score -= 14;
    flags.push({
      severity: "danger",
      code: "ILLIQUID_VOLUME",
      label: "Near-zero 24h volume",
      detail: `Only ${formatUsdCompact(vol)} traded in 24h; exiting may be difficult.`,
    });
  } else if (liq > 0 && vol / liq > 25) {
    score -= 10;
    flags.push({
      severity: "warn",
      code: "HYPER_TURNOVER",
      label: `Hyper-volatile turnover (${(vol / liq).toFixed(1)}x)`,
      detail: "24h volume greatly exceeds pool depth — rapid price swings likely.",
    });
  } else if (vol >= 100_000) {
    score += 5;
  }

  // 3. FDV-to-Liquidity Ratio
  if (input.fdvUsd && input.fdvUsd > 0 && liq > 0) {
    const fdvToLiq = input.fdvUsd / liq;
    if (fdvToLiq > 100) {
      score -= 18;
      flags.push({
        severity: "danger",
        code: "EXTREME_FDV_RATIO",
        label: `FDV/Liquidity imbalance (${Math.round(fdvToLiq)}x)`,
        detail: "Market valuation is disproportionately high relative to available DEX liquidity.",
      });
    } else if (fdvToLiq > 35) {
      score -= 8;
      flags.push({
        severity: "warn",
        code: "HIGH_FDV_RATIO",
        label: `Elevated FDV/Liq (${Math.round(fdvToLiq)}x)`,
        detail: "Large sell orders can sharply move the price.",
      });
    }
  }

  // 4. 24h Volatility / Drawdown
  if (typeof input.priceChange24hPct === "number" && Number.isFinite(input.priceChange24hPct)) {
    const chg = input.priceChange24hPct;
    if (chg <= -35) {
      score -= 18;
      flags.push({
        severity: "danger",
        code: "SHARP_DRAWDOWN",
        label: `Severe 24h drop (${chg.toFixed(1)}%)`,
        detail: "Sharp downward momentum detected in the last 24 hours.",
      });
    } else if (chg >= 150) {
      score -= 10;
      flags.push({
        severity: "warn",
        code: "PARABOLIC_PUMP",
        label: `Parabolic 24h surge (+${chg.toFixed(0)}%)`,
        detail: "Elevated reversal risk after rapid price expansion.",
      });
    }
  }

  // 5. Pool Age
  if (typeof input.poolAgeHours === "number" && Number.isFinite(input.poolAgeHours)) {
    if (input.poolAgeHours < 6) {
      score -= 16;
      flags.push({
        severity: "danger",
        code: "BRAND_NEW_POOL",
        label: `Brand-new pool (${Math.max(1, Math.round(input.poolAgeHours))}h old)`,
        detail: "Extremely young liquidity pool — inspect carefully before transacting.",
      });
    } else if (input.poolAgeHours < 48) {
      score -= 8;
      flags.push({
        severity: "warn",
        code: "FRESH_POOL",
        label: `New pool (${Math.round(input.poolAgeHours)}h old)`,
        detail: "Less than 48 hours of on-chain trading history.",
      });
    } else if (input.poolAgeHours >= 24 * 30) {
      score += 4;
    }
  }

  // 6. Buy / Sell Balance
  if (
    typeof input.buys24h === "number" &&
    typeof input.sells24h === "number" &&
    input.buys24h + input.sells24h >= 20
  ) {
    const totalTx = input.buys24h + input.sells24h;
    const sellShare = input.sells24h / totalTx;
    if (sellShare > 0.72) {
      score -= 10;
      flags.push({
        severity: "warn",
        code: "HEAVY_SELL_PRESSURE",
        label: `Heavy sell pressure (${Math.round(sellShare * 100)}% sells)`,
        detail: `${input.sells24h} sells vs ${input.buys24h} buys in the past 24h.`,
      });
    } else if (input.buys24h > 0 && input.sells24h === 0 && totalTx >= 25) {
      score -= 20;
      flags.push({
        severity: "danger",
        code: "ZERO_SELLS_HONEYPOT",
        label: "Zero sells recorded in 24h",
        detail: "Possible transfer restriction or freeze-authority risk.",
      });
    }
  }

  if (known?.blueChip) {
    score = Math.max(score, 85);
  }

  const clamped = Math.max(0, Math.min(100, Math.round(score)));
  const level: RiskLevel =
    clamped >= 72 ? "SAFE" : clamped >= 45 ? "CAUTION" : "HIGH_RISK";

  const headline =
    level === "SAFE"
      ? "Clear to Proceed — Healthy On-Chain Liquidity"
      : level === "CAUTION"
        ? "Caution — Thin Long-Tail Liquidity or Volatility"
        : "High Risk — Verify Mint & Liquidity Before Signing";

  return {
    score: clamped,
    level,
    headline,
    estimatedSlippage100UsdPct: estimateAmmSlippagePct(100, liq),
    estimatedSlippage1000UsdPct: estimateAmmSlippagePct(1000, liq),
    flags,
  };
}
