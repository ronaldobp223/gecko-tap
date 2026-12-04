import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { computeRiskShield, estimateAmmSlippagePct } from "../src/riskEngine.js";
import { isValidSolanaAddress, parseSolanaPayload } from "../src/solanaPay.js";

describe("Solana Pay URI & Address Parser", () => {
  it("parses full Solana Pay URI with amount, spl-token, label, and memo", () => {
    const uri =
      "solana:Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU?amount=1.25&spl-token=EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v&label=Saigon%20Coffee&memo=Order-42";
    const parsed = parseSolanaPayload(uri);
    assert.equal(parsed.kind, "SOLANA_PAY");
    assert.equal(parsed.recipient, "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU");
    assert.equal(parsed.amount, 1.25);
    assert.equal(parsed.splToken, "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v");
    assert.equal(parsed.label, "Saigon Coffee");
    assert.equal(parsed.memo, "Order-42");
  });

  it("parses bare Base58 Solana token mint address", () => {
    const mint = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263";
    const parsed = parseSolanaPayload(mint);
    assert.equal(parsed.kind, "SOLANA_ADDRESS");
    assert.equal(parsed.recipient, mint);
    assert.equal(isValidSolanaAddress(mint), true);
  });

  it("extracts address from explorer URL", () => {
    const parsed = parseSolanaPayload(
      "https://solscan.io/token/JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN"
    );
    assert.equal(parsed.kind, "SOLANA_ADDRESS");
    assert.equal(parsed.recipient, "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN");
  });

  it("rejects malformed Solana Pay URI", () => {
    const parsed = parseSolanaPayload("solana:not-a-valid-address?amount=abc");
    assert.equal(parsed.kind, "UNKNOWN");
    assert.ok(parsed.error);
  });
});

describe("Long-Tail Risk Shield Engine", () => {
  it("scores blue-chip SOL/USDC as SAFE with minimal slippage", () => {
    const sol = computeRiskShield({
      mint: "So11111111111111111111111111111111111111112",
      symbol: "SOL",
      liquidityUsd: 100_000_000,
      volume24hUsd: 500_000_000,
    });
    assert.equal(sol.level, "SAFE");
    assert.ok(sol.score >= 90);
    assert.ok(sol.estimatedSlippage1000UsdPct < 0.1);
  });

  it("flags micro-liquidity brand-new token with steep drawdown as HIGH_RISK", () => {
    const rug = computeRiskShield({
      mint: "11111111111111111111111111111111",
      symbol: "RUGME",
      liquidityUsd: 4_500,
      volume24hUsd: 400,
      fdvUsd: 1_200_000,
      priceChange24hPct: -62,
      poolAgeHours: 2,
      buys24h: 35,
      sells24h: 0,
    });
    assert.equal(rug.level, "HIGH_RISK");
    assert.ok(rug.score < 35);
    assert.ok(rug.flags.some((f) => f.code === "MICRO_LIQUIDITY"));
    assert.ok(rug.flags.some((f) => f.code === "ZERO_SELLS_HONEYPOT"));
  });

  it("estimates constant-product AMM slippage accurately", () => {
    // $1,000 order against $100,000 pool ($50,000 each side): 1000 / 51000 = 1.96%
    const slip = estimateAmmSlippagePct(1_000, 100_000);
    assert.ok(slip > 1.9 && slip < 2.05);
  });
});
