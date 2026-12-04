import cors from "cors";
import express, { Request, Response } from "express";
import { ATTRIBUTION, AppConfig } from "./config.js";
import { CoinGeckoService } from "./coingecko.js";
import { computeRiskShield, WELL_KNOWN_SOLANA_MINTS } from "./riskEngine.js";
import { isValidSolanaAddress, parseSolanaPayload } from "./solanaPay.js";
import { SolanaCluster, SolanaRpcClient } from "./solanaRpc.js";

function parseCluster(raw: unknown): SolanaCluster {
  return raw === "mainnet-beta" || raw === "mainnet" ? "mainnet-beta" : "devnet";
}

export function createApp(config: AppConfig) {
  const app = express();
  const cg = new CoinGeckoService(config);
  const rpc = new SolanaRpcClient(config);

  app.use(cors());
  app.use(express.json({ limit: "256kb" }));

  app.get("/", (_req: Request, res: Response) => {
    res.json({
      service: "GeckoTap Seeker Proxy",
      version: "1.0.0",
      attribution: ATTRIBUTION,
      endpoints: [
        "GET /health",
        "GET /api/pulse",
        "GET /api/radar",
        "GET /api/token/:mint",
        "POST /api/shield/inspect",
        "GET /api/wallet/:address",
        "POST /api/alerts/evaluate",
        "GET /api/rpc/blockhash",
      ],
    });
  });

  app.get("/health", (_req: Request, res: Response) => {
    res.json({
      ok: true,
      coingeckoTier: config.coingeckoTier,
      source: cg.getSourceLabel(),
      apiKeyConfigured: Boolean(config.coingeckoApiKey),
      cache: cg.cacheStats(),
      attribution: ATTRIBUTION,
      timestamp: new Date().toISOString(),
    });
  });

  // 1. Live Solana Pulse (Powers Android Home-Screen Widget & Ticker)
  app.get("/api/pulse", async (_req: Request, res: Response) => {
    try {
      const pulse = await cg.getMarketPulse();
      res.json({ ...pulse, attribution: ATTRIBUTION });
    } catch (err) {
      res.status(502).json({
        error: "Failed to fetch CoinGecko market pulse",
        detail: err instanceof Error ? err.message : String(err),
      });
    }
  });

  // 2. Long-Tail Pool Radar (Megafilter on Analyst Key + Trending/New Pools)
  app.get("/api/radar", async (req: Request, res: Response) => {
    try {
      const tabParam = String(req.query.tab ?? "trending").toLowerCase();
      const tab: "trending" | "new" | "megafilter" =
        tabParam === "new" || tabParam === "megafilter" ? tabParam : "trending";
      const dex = String(req.query.dex ?? "all");
      const minLiquidity = Number(req.query.minLiquidity ?? 0) || 0;
      const sortParam = String(req.query.sort ?? "trending").toLowerCase();
      const sort = (["trending", "volume", "liquidity", "change", "safety"].includes(sortParam)
        ? sortParam
        : "trending") as "trending" | "volume" | "liquidity" | "change" | "safety";
      const search = req.query.search ? String(req.query.search) : undefined;

      const data = await cg.getRadarPools({ tab, dex, minLiquidity, sort, search });
      res.json({
        ...data,
        count: data.pools.length,
        attribution: ATTRIBUTION,
        updatedAt: new Date().toISOString(),
      });
    } catch (err) {
      res.status(502).json({
        error: "Failed to load Solana pool radar",
        detail: err instanceof Error ? err.message : String(err),
      });
    }
  });

  // 3. Deep Token Inspector + 24h Hourly OHLCV + Liquidity Risk Shield
  app.get("/api/token/:mint", async (req: Request, res: Response) => {
    try {
      const mint = String(req.params.mint ?? "").trim();
      if (mint.toUpperCase() !== "SOL" && !isValidSolanaAddress(mint)) {
        res.status(400).json({ error: "Invalid Solana token mint address" });
        return;
      }
      const details = await cg.getTokenDetails(mint);
      res.json({ ...details, attribution: ATTRIBUTION });
    } catch (err) {
      res.status(502).json({
        error: "Failed to inspect token via CoinGecko Onchain API",
        detail: err instanceof Error ? err.message : String(err),
      });
    }
  });

  // 4. Camera QR & NFC Solana Pay Pre-Sign Shield
  app.post("/api/shield/inspect", async (req: Request, res: Response) => {
    try {
      const body = req.body as {
        payload?: string;
        cluster?: string;
      };
      const payload = String(body?.payload ?? "").trim();
      const cluster = parseCluster(body?.cluster);

      const parsed = parseSolanaPayload(payload);
      if (parsed.kind === "UNKNOWN" || !parsed.recipient) {
        res.status(400).json({
          error: parsed.error || "Invalid Solana Pay URI or Solana address",
          parsed,
        });
        return;
      }

      const [accountInfo, spot] = await Promise.all([
        rpc.inspectAccount(parsed.recipient, cluster),
        cg.getSolSpot(),
      ]);

      // Decide whether the scanned bare address is actually a Token Mint or a Recipient Wallet
      let resolvedKind: "SOLANA_PAY" | "TOKEN_MINT" | "WALLET" =
        parsed.kind === "SOLANA_PAY" ? "SOLANA_PAY" : "WALLET";

      let targetMint =
        parsed.splToken ?? "So11111111111111111111111111111111111111112";

      if (parsed.kind === "SOLANA_ADDRESS") {
        // Also check mainnet if devnet didn't show mint (common when scanning mainnet token QR)
        let mainnetAcc = accountInfo;
        if (cluster === "devnet" && accountInfo.accountType !== "TOKEN_MINT") {
          mainnetAcc = await rpc.inspectAccount(parsed.recipient, "mainnet-beta");
        }
        if (
          accountInfo.accountType === "TOKEN_MINT" ||
          mainnetAcc.accountType === "TOKEN_MINT" ||
          Boolean(WELL_KNOWN_SOLANA_MINTS[parsed.recipient])
        ) {
          resolvedKind = "TOKEN_MINT";
          targetMint = parsed.recipient;
        }
      }

      const token = await cg.getTokenDetails(targetMint);
      if (parsed.splToken && (!Number.isFinite(token.priceUsd) || token.priceUsd <= 0)) {
        res.status(502).json({ error: "No market price is available for the requested SPL token" });
        return;
      }
      const amount = parsed.amount ?? null;
      const estimatedUsd = amount !== null ? amount * token.priceUsd : null;
      const estimatedVnd = amount !== null ? amount * token.priceVnd : null;

      // Combine token liquidity risk with recipient on-chain inspection
      const combinedFlags = [...token.risk.flags];
      let adjustedScore = token.risk.score;

      if (resolvedKind !== "TOKEN_MINT") {
        if (!accountInfo.exists) {
          adjustedScore = Math.max(0, adjustedScore - 8);
          combinedFlags.push({
            severity: "warn",
            code: "UNFUNDED_RECIPIENT",
            label: `Recipient has 0 SOL on ${cluster}`,
            detail: "Fresh or unfunded address — double-check recipient before sending.",
          });
        } else {
          combinedFlags.push({
            severity: "info",
            code: "RECIPIENT_ACTIVE",
            label: `Active on-chain wallet (${accountInfo.solBalance.toFixed(3)} SOL)`,
            detail: `Verified active account on Solana ${cluster}.`,
          });
        }
      }

      const finalLevel =
        adjustedScore >= 72 ? "SAFE" : adjustedScore >= 45 ? "CAUTION" : "HIGH_RISK";

      res.json({
        resolvedKind,
        cluster,
        parsed,
        recipientInfo: accountInfo,
        token,
        paymentPreview: {
          symbol: token.symbol,
          mint: token.mint,
          amount,
          estimatedUsd,
          estimatedVnd,
          solUsdRate: spot.solUsd,
          usdToVndRate: spot.usdToVnd,
        },
        verdict: {
          ...token.risk,
          score: adjustedScore,
          level: finalLevel,
          flags: combinedFlags,
          requiresHapticWarning: finalLevel !== "SAFE",
        },
        attribution: ATTRIBUTION,
      });
    } catch (err) {
      res.status(502).json({
        error: "Failed to run Pre-Sign Shield inspection",
        detail: err instanceof Error ? err.message : String(err),
      });
    }
  });

  // 5. Connected Seeker Wallet Portfolio + SKR / Genesis Token Recognition
  app.get("/api/wallet/:address", async (req: Request, res: Response) => {
    try {
      const address = String(req.params.address ?? "").trim();
      if (!isValidSolanaAddress(address)) {
        res.status(400).json({ error: "Invalid Solana wallet address" });
        return;
      }
      const cluster = parseCluster(req.query.cluster);
      const [snapshot, spot] = await Promise.all([
        rpc.getWalletSnapshot(address, cluster),
        cg.getSolSpot(),
      ]);

      const mints = snapshot.holdings.map((h) => h.mint);
      const prices = mints.length > 0 ? await cg.getBatchTokenPrices(mints) : {};

      const solUsdValue = snapshot.solBalance * spot.solUsd;
      const enrichedTokens = snapshot.holdings
        .map((h) => {
          const p = prices[h.mint];
          const known = WELL_KNOWN_SOLANA_MINTS[h.mint];
          const priceUsd = p?.priceUsd ?? 0;
          const usdValue = h.uiAmount * priceUsd;
          const risk = computeRiskShield({
            mint: h.mint,
            symbol: known?.symbol,
            liquidityUsd: known?.blueChip ? 10_000_000 : p?.volume24hUsd ? p.volume24hUsd * 0.4 : 0,
            volume24hUsd: p?.volume24hUsd ?? 0,
            priceChange24hPct: p?.priceChange24hPct ?? 0,
          });
          return {
            mint: h.mint,
            symbol: known?.symbol ?? `${h.mint.slice(0, 4)}…${h.mint.slice(-3)}`,
            name: known?.name ?? "SPL Token",
            uiAmount: h.uiAmount,
            decimals: h.decimals,
            program: h.program,
            priceUsd,
            usdValue,
            priceChange24hPct: p?.priceChange24hPct ?? 0,
            riskLevel: risk.level,
            riskScore: risk.score,
          };
        })
        .sort((a, b) => b.usdValue - a.usdValue);

      const totalTokensUsd = enrichedTokens.reduce((acc, t) => acc + t.usdValue, 0);
      const totalNetWorthUsd = solUsdValue + totalTokensUsd;

      res.json({
        address,
        cluster,
        solBalance: snapshot.solBalance,
        solPriceUsd: spot.solUsd,
        solUsdValue,
        solChange24hPct: spot.solChange24h,
        totalNetWorthUsd,
        totalNetWorthVnd: totalNetWorthUsd * spot.usdToVnd,
        hasSeekerGenesisToken: snapshot.hasSeekerGenesisToken,
        skrBalance: snapshot.skrBalance,
        tokens: enrichedTokens,
        source: cg.getSourceLabel(),
        attribution: ATTRIBUTION,
      });
    } catch (err) {
      res.status(502).json({
        error: "Failed to load Solana wallet portfolio",
        detail: err instanceof Error ? err.message : String(err),
      });
    }
  });

  // 6. Batch Alert Evaluation for Android WorkManager Background Sentinel
  app.post("/api/alerts/evaluate", async (req: Request, res: Response) => {
    try {
      const body = req.body as {
        alerts?: Array<{
          id: string;
          mint: string;
          symbol: string;
          condition: "PRICE_ABOVE" | "PRICE_BELOW" | "DROP_24H_PCT";
          threshold: number;
        }>;
      };
      const alerts = Array.isArray(body?.alerts) ? body.alerts.slice(0, 25) : [];
      if (alerts.length === 0) {
        res.json({ evaluated: [], triggeredCount: 0, attribution: ATTRIBUTION });
        return;
      }

      const mints = alerts.map((a) =>
        a.mint.toUpperCase() === "SOL"
          ? "So11111111111111111111111111111111111111112"
          : a.mint
      );
      const [prices, spot] = await Promise.all([
        cg.getBatchTokenPrices(mints),
        cg.getSolSpot(),
      ]);

      const evaluated = alerts.map((alert) => {
        const normalizedMint =
          alert.mint.toUpperCase() === "SOL"
            ? "So11111111111111111111111111111111111111112"
            : alert.mint;
        const isSol = normalizedMint === "So11111111111111111111111111111111111111112";
        const currentPrice = isSol ? spot.solUsd : prices[normalizedMint]?.priceUsd ?? 0;
        const change24h = isSol
          ? spot.solChange24h
          : prices[normalizedMint]?.priceChange24hPct ?? 0;

        let triggered = false;
        let reason = "";
        if (currentPrice > 0) {
          if (alert.condition === "PRICE_ABOVE" && currentPrice >= alert.threshold) {
            triggered = true;
            reason = `${alert.symbol} reached $${currentPrice.toPrecision(5)} (>= $${alert.threshold})`;
          } else if (alert.condition === "PRICE_BELOW" && currentPrice <= alert.threshold) {
            triggered = true;
            reason = `${alert.symbol} dropped to $${currentPrice.toPrecision(5)} (<= $${alert.threshold})`;
          } else if (alert.condition === "DROP_24H_PCT" && change24h <= -Math.abs(alert.threshold)) {
            triggered = true;
            reason = `${alert.symbol} fell ${change24h.toFixed(1)}% in 24h`;
          }
        }

        return {
          id: alert.id,
          mint: alert.mint,
          symbol: alert.symbol,
          currentPriceUsd: currentPrice,
          priceChange24hPct: change24h,
          triggered,
          reason,
        };
      });

      res.json({
        evaluated,
        triggeredCount: evaluated.filter((e) => e.triggered).length,
        checkedAt: new Date().toISOString(),
        attribution: ATTRIBUTION,
      });
    } catch (err) {
      res.status(502).json({
        error: "Failed to evaluate background alerts",
        detail: err instanceof Error ? err.message : String(err),
      });
    }
  });

  // 7. Latest Blockhash helper for native Solana transaction building
  app.get("/api/rpc/blockhash", async (req: Request, res: Response) => {
    try {
      const cluster = parseCluster(req.query.cluster);
      const info = await rpc.getLatestBlockhash(cluster);
      res.json(info);
    } catch (err) {
      res.status(502).json({
        error: "Failed to fetch Solana latest blockhash",
        detail: err instanceof Error ? err.message : String(err),
      });
    }
  });

  return app;
}
