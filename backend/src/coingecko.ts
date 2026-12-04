import { TtlCache } from "./cache.js";
import { AppConfig } from "./config.js";
import { computeRiskShield, RiskShieldResult, WELL_KNOWN_SOLANA_MINTS } from "./riskEngine.js";

export interface PoolRadarItem {
  poolAddress: string;
  name: string;
  dex: string;
  baseTokenAddress: string;
  baseSymbol: string;
  quoteSymbol: string;
  priceUsd: number;
  priceChange1hPct: number;
  priceChange24hPct: number;
  volume24hUsd: number;
  liquidityUsd: number;
  fdvUsd: number | null;
  buys24h: number;
  sells24h: number;
  poolAgeHours: number | null;
  imageUrl: string | null;
  risk: RiskShieldResult;
}

export interface OhlcvPoint {
  timestamp: number;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
}

export interface TokenInspectionData {
  mint: string;
  symbol: string;
  name: string;
  imageUrl: string | null;
  priceUsd: number;
  priceVnd: number;
  priceChange24hPct: number;
  volume24hUsd: number;
  liquidityUsd: number;
  fdvUsd: number | null;
  marketCapUsd: number | null;
  topPoolAddress: string | null;
  topDex: string | null;
  buys24h: number;
  sells24h: number;
  poolAgeHours: number | null;
  ohlcv: OhlcvPoint[];
  topPools: PoolRadarItem[];
  risk: RiskShieldResult;
  source: string;
}

export interface MarketPulseData {
  solPriceUsd: number;
  solPriceVnd: number;
  solChange24hPct: number;
  usdToVndRate: number;
  topPools: PoolRadarItem[];
  updatedAt: string;
  source: string;
}

interface RawIncludedItem {
  id: string;
  type: string;
  attributes?: Record<string, unknown>;
}

interface RawPoolRecord {
  id: string;
  attributes: {
    address: string;
    name: string;
    base_token_price_usd?: string | null;
    pool_created_at?: string | null;
    fdv_usd?: string | null;
    reserve_in_usd?: string | null;
    price_change_percentage?: { h1?: string; h24?: string };
    volume_usd?: { h24?: string };
    transactions?: { h24?: { buys?: number; sells?: number } };
  };
  relationships?: {
    base_token?: { data?: { id?: string } };
    quote_token?: { data?: { id?: string } };
    dex?: { data?: { id?: string } };
  };
}

function num(val: unknown, fallback = 0): number {
  const parsed = typeof val === "number" ? val : Number(val);
  return Number.isFinite(parsed) ? parsed : fallback;
}

function computePoolAgeHours(iso?: string | null): number | null {
  if (!iso) return null;
  const ts = Date.parse(iso);
  if (!Number.isFinite(ts)) return null;
  return Math.max(0, (Date.now() - ts) / 3_600_000);
}

export class CoinGeckoService {
  private readonly cache: TtlCache;

  constructor(private readonly config: AppConfig) {
    this.cache = new TtlCache(config.cacheTtlMs);
  }

  getSourceLabel(): string {
    if (this.config.coingeckoTier === "pro") return "coingecko_pro_analyst";
    if (this.config.coingeckoTier === "demo") return "coingecko_demo_onchain";
    return "coingecko_public_geckoterminal";
  }

  cacheStats() {
    return this.cache.stats();
  }

  private async fetchJson<T>(url: string, headers: Record<string, string> = {}): Promise<T> {
    const res = await fetch(url, {
      headers: {
        Accept: "application/json",
        "User-Agent": "GeckoTap-Seeker-Proxy/1.0",
        ...headers,
      },
      signal: AbortSignal.timeout(12_000),
    });
    if (!res.ok) {
      const body = await res.text().catch(() => "");
      throw new Error(`CoinGecko HTTP ${res.status} on ${url}: ${body.slice(0, 180)}`);
    }
    return (await res.json()) as T;
  }

  private onchainUrl(pathAfterOnchain: string): { url: string; headers: Record<string, string> } {
    if (this.config.coingeckoTier === "pro" && this.config.coingeckoApiKey) {
      return {
        url: `https://pro-api.coingecko.com/api/v3/onchain${pathAfterOnchain}`,
        headers: { "x-cg-pro-api-key": this.config.coingeckoApiKey },
      };
    }
    return {
      url: `https://api.geckoterminal.com/api/v2${pathAfterOnchain}`,
      headers: { Accept: "application/json;version=20230203" },
    };
  }

  private spotUrl(path: string): { url: string; headers: Record<string, string> } {
    if (this.config.coingeckoTier === "pro" && this.config.coingeckoApiKey) {
      return {
        url: `https://pro-api.coingecko.com/api/v3${path}`,
        headers: { "x-cg-pro-api-key": this.config.coingeckoApiKey },
      };
    }
    const headers: Record<string, string> = {};
    if (this.config.coingeckoTier === "demo" && this.config.coingeckoApiKey) {
      headers["x-cg-demo-api-key"] = this.config.coingeckoApiKey;
    }
    return {
      url: `https://api.coingecko.com/api/v3${path}`,
      headers,
    };
  }

  private mapPools(records: RawPoolRecord[], included: RawIncludedItem[] = []): PoolRadarItem[] {
    const includedMap = new Map<string, RawIncludedItem>();
    for (const item of included) {
      includedMap.set(item.id, item);
    }

    return records.map((rec) => {
      const a = rec.attributes;
      const baseId = rec.relationships?.base_token?.data?.id ?? "";
      const quoteId = rec.relationships?.quote_token?.data?.id ?? "";
      const dexId = rec.relationships?.dex?.data?.id ?? "solana-dex";
      const baseAddress = baseId.replace(/^solana_/, "");

      const baseInc = includedMap.get(baseId);
      const quoteInc = includedMap.get(quoteId);
      const dexInc = includedMap.get(dexId);

      const nameParts = (a.name || "TOKEN / SOL").split("/").map((s) => s.trim());
      const baseSymbol =
        (baseInc?.attributes?.symbol as string | undefined) ||
        WELL_KNOWN_SOLANA_MINTS[baseAddress]?.symbol ||
        nameParts[0] ||
        "TOKEN";
      const quoteSymbol =
        (quoteInc?.attributes?.symbol as string | undefined) || nameParts[1] || "SOL";
      const dexName = (dexInc?.attributes?.name as string | undefined) || dexId;
      const imageUrl = (baseInc?.attributes?.image_url as string | undefined) ?? null;

      const liquidityUsd = num(a.reserve_in_usd, 0);
      const volume24hUsd = num(a.volume_usd?.h24, 0);
      const fdvUsd = a.fdv_usd ? num(a.fdv_usd, 0) : null;
      const priceChange1hPct = num(a.price_change_percentage?.h1, 0);
      const priceChange24hPct = num(a.price_change_percentage?.h24, 0);
      const buys24h = num(a.transactions?.h24?.buys, 0);
      const sells24h = num(a.transactions?.h24?.sells, 0);
      const poolAgeHours = computePoolAgeHours(a.pool_created_at);

      const risk = computeRiskShield({
        mint: baseAddress,
        symbol: baseSymbol,
        liquidityUsd,
        volume24hUsd,
        fdvUsd,
        priceChange24hPct,
        buys24h,
        sells24h,
        poolAgeHours,
      });

      return {
        poolAddress: a.address || rec.id.replace(/^solana_/, ""),
        name: a.name || `${baseSymbol} / ${quoteSymbol}`,
        dex: dexName,
        baseTokenAddress: baseAddress,
        baseSymbol,
        quoteSymbol,
        priceUsd: num(a.base_token_price_usd, 0),
        priceChange1hPct,
        priceChange24hPct,
        volume24hUsd,
        liquidityUsd,
        fdvUsd,
        buys24h,
        sells24h,
        poolAgeHours,
        imageUrl: imageUrl && imageUrl !== "missing.png" ? imageUrl : null,
        risk,
      };
    });
  }

  async getSolSpot(): Promise<{ solUsd: number; solVnd: number; solChange24h: number; usdToVnd: number }> {
    return this.cache.getOrLoad(
      "spot:sol",
      async () => {
        try {
          const req = this.spotUrl(
            "/simple/price?ids=solana,usd-coin&vs_currencies=usd,vnd&include_24hr_change=true"
          );
          const data = await this.fetchJson<{
            solana?: { usd?: number; vnd?: number; usd_24h_change?: number };
            "usd-coin"?: { vnd?: number };
          }>(req.url, req.headers);

          const solUsd = num(data.solana?.usd, 0);
          const solVnd = num(data.solana?.vnd, 0);
          const usdcVnd = num(data["usd-coin"]?.vnd, 0);
          const usdToVnd = usdcVnd > 10_000 ? usdcVnd : solUsd > 0 && solVnd > 0 ? solVnd / solUsd : 25_400;

          if (solUsd > 0) {
            return {
              solUsd,
              solVnd: solVnd > 0 ? solVnd : solUsd * usdToVnd,
              solChange24h: num(data.solana?.usd_24h_change, 0),
              usdToVnd,
            };
          }
        } catch {
          // Fall back to on-chain WSOL token lookup below
        }

        // On-chain WSOL fallback via GeckoTerminal
        const req = this.onchainUrl(
          "/networks/solana/tokens/So11111111111111111111111111111111111111112"
        );
        const gt = await this.fetchJson<{
          data?: { attributes?: { price_usd?: string } };
        }>(req.url, req.headers);
        const solUsd = num(gt.data?.attributes?.price_usd, 150);
        const usdToVnd = 25_400;
        return {
          solUsd,
          solVnd: solUsd * usdToVnd,
          solChange24h: 0,
          usdToVnd,
        };
      },
      60_000
    );
  }

  async getRadarPools(params: {
    tab?: "trending" | "new" | "megafilter";
    dex?: string;
    minLiquidity?: number;
    sort?: "trending" | "volume" | "liquidity" | "change" | "safety";
    search?: string;
  }): Promise<{ pools: PoolRadarItem[]; endpointUsed: string; source: string }> {
    const tab = params.tab ?? "trending";
    const dex = (params.dex ?? "all").toLowerCase();
    const minLiq = Math.max(0, Number(params.minLiquidity ?? 0) || 0);
    const cacheKey = `radar:${tab}:${dex}:${minLiq}`;

    const loaded = await this.cache.getOrLoad(
      cacheKey,
      async () => {
        let path: string;
        let endpointUsed: string;

        // Use CoinGecko Analyst exclusive Megafilter when Pro key is configured!
        if (this.config.coingeckoTier === "pro" && this.config.coingeckoApiKey && tab === "megafilter") {
          const q = new URLSearchParams({
            networks: "solana",
            include: "base_token,quote_token,dex",
            page: "1",
          });
          if (dex !== "all") q.set("dexes", dex);
          if (minLiq > 0) q.set("reserve_in_usd_min", String(minLiq));
          path = `/pools/megafilter?${q.toString()}`;
          endpointUsed = "/onchain/pools/megafilter";
        } else if (tab === "new") {
          path = "/networks/solana/new_pools?include=base_token,quote_token,dex&page=1";
          endpointUsed = "/onchain/networks/solana/new_pools";
        } else {
          path = "/networks/solana/trending_pools?include=base_token,quote_token,dex&page=1";
          endpointUsed = "/onchain/networks/solana/trending_pools";
        }

        const req = this.onchainUrl(path);
        const raw = await this.fetchJson<{ data?: RawPoolRecord[]; included?: RawIncludedItem[] }>(
          req.url,
          req.headers
        );
        return {
          pools: this.mapPools(raw.data ?? [], raw.included ?? []),
          endpointUsed,
        };
      },
      45_000
    );

    let filtered = [...loaded.pools];
    if (dex !== "all") {
      filtered = filtered.filter((p) => p.dex.toLowerCase().includes(dex));
    }
    if (minLiq > 0) {
      filtered = filtered.filter((p) => p.liquidityUsd >= minLiq);
    }
    if (params.search?.trim()) {
      const q = params.search.trim().toLowerCase();
      filtered = filtered.filter(
        (p) =>
          p.baseSymbol.toLowerCase().includes(q) ||
          p.name.toLowerCase().includes(q) ||
          p.baseTokenAddress.toLowerCase().includes(q) ||
          p.dex.toLowerCase().includes(q)
      );
    }

    switch (params.sort) {
      case "volume":
        filtered.sort((a, b) => b.volume24hUsd - a.volume24hUsd);
        break;
      case "liquidity":
        filtered.sort((a, b) => b.liquidityUsd - a.liquidityUsd);
        break;
      case "change":
        filtered.sort((a, b) => b.priceChange24hPct - a.priceChange24hPct);
        break;
      case "safety":
        filtered.sort((a, b) => b.risk.score - a.risk.score);
        break;
      default:
        break;
    }

    return {
      pools: filtered,
      endpointUsed: loaded.endpointUsed,
      source: this.getSourceLabel(),
    };
  }

  async getMarketPulse(): Promise<MarketPulseData> {
    const [spot, radar] = await Promise.all([
      this.getSolSpot(),
      this.getRadarPools({ tab: "trending" }),
    ]);

    return {
      solPriceUsd: spot.solUsd,
      solPriceVnd: spot.solVnd,
      solChange24hPct: spot.solChange24h,
      usdToVndRate: spot.usdToVnd,
      topPools: radar.pools.slice(0, 5),
      updatedAt: new Date().toISOString(),
      source: this.getSourceLabel(),
    };
  }

  async getTokenDetails(rawMint: string): Promise<TokenInspectionData> {
    const mint =
      rawMint.toUpperCase() === "SOL"
        ? "So11111111111111111111111111111111111111112"
        : rawMint.trim();

    return this.cache.getOrLoad(
      `token:${mint}`,
      async () => {
        const spot = await this.getSolSpot();
        const tokenReq = this.onchainUrl(`/networks/solana/tokens/${mint}?include=top_pools`);
        const poolsReq = this.onchainUrl(
          `/networks/solana/tokens/${mint}/pools?include=base_token,quote_token,dex&page=1`
        );

        const [tokenRes, poolsRes] = await Promise.allSettled([
          this.fetchJson<{
            data?: {
              attributes?: {
                address?: string;
                name?: string;
                symbol?: string;
                image_url?: string | null;
                price_usd?: string | null;
                fdv_usd?: string | null;
                total_reserve_in_usd?: string | null;
                volume_usd?: { h24?: string };
                market_cap_usd?: string | null;
              };
            };
            included?: RawIncludedItem[];
          }>(tokenReq.url, tokenReq.headers),
          this.fetchJson<{ data?: RawPoolRecord[]; included?: RawIncludedItem[] }>(
            poolsReq.url,
            poolsReq.headers
          ),
        ]);

        const tokenAttr =
          tokenRes.status === "fulfilled" ? tokenRes.value?.data?.attributes : undefined;
        const mappedPools =
          poolsRes.status === "fulfilled"
            ? this.mapPools(poolsRes.value?.data ?? [], poolsRes.value?.included ?? [])
            : [];

        const topPool = mappedPools[0] ?? null;
        const known = WELL_KNOWN_SOLANA_MINTS[mint];

        const priceUsd =
          mint === "So11111111111111111111111111111111111111112"
            ? spot.solUsd
            : num(tokenAttr?.price_usd, topPool?.priceUsd ?? 0);

        const liquidityUsd = Math.max(
          num(tokenAttr?.total_reserve_in_usd, 0),
          topPool?.liquidityUsd ?? 0
        );
        const volume24hUsd = Math.max(
          num(tokenAttr?.volume_usd?.h24, 0),
          topPool?.volume24hUsd ?? 0
        );
        const fdvUsd = tokenAttr?.fdv_usd
          ? num(tokenAttr.fdv_usd, 0)
          : topPool?.fdvUsd ?? null;
        const marketCapUsd = tokenAttr?.market_cap_usd
          ? num(tokenAttr.market_cap_usd, 0)
          : null;
        const priceChange24hPct =
          mint === "So11111111111111111111111111111111111111112"
            ? spot.solChange24h
            : topPool?.priceChange24hPct ?? 0;

        // Fetch 24h hourly OHLCV candles for the top liquidity pool (cached 5m to stay gentle on public limits)
        let ohlcv: OhlcvPoint[] = [];
        if (topPool?.poolAddress) {
          ohlcv = await this.cache
            .getOrLoad(
              `ohlcv:${topPool.poolAddress}`,
              async () => {
                const ohlcvReq = this.onchainUrl(
                  `/networks/solana/pools/${topPool.poolAddress}/ohlcv/hour?aggregate=1&limit=24`
                );
                const ohlcvRes = await this.fetchJson<{
                  data?: { attributes?: { ohlcv_list?: number[][] } };
                }>(ohlcvReq.url, ohlcvReq.headers);
                const rawList = ohlcvRes.data?.attributes?.ohlcv_list ?? [];
                return rawList
                  .map(([timestamp, open, high, low, close, volume]) => ({
                    timestamp,
                    open,
                    high,
                    low,
                    close,
                    volume,
                  }))
                  .sort((a, b) => a.timestamp - b.timestamp);
              },
              300_000
            )
            .catch(() => []);
        }

        const risk = computeRiskShield({
          mint,
          symbol: tokenAttr?.symbol || known?.symbol || topPool?.baseSymbol || "SPL",
          liquidityUsd,
          volume24hUsd,
          fdvUsd,
          priceChange24hPct,
          buys24h: topPool?.buys24h ?? null,
          sells24h: topPool?.sells24h ?? null,
          poolAgeHours: topPool?.poolAgeHours ?? null,
        });

        const img = tokenAttr?.image_url || topPool?.imageUrl || null;

        return {
          mint,
          symbol: tokenAttr?.symbol || known?.symbol || topPool?.baseSymbol || mint.slice(0, 6),
          name: tokenAttr?.name || known?.name || tokenAttr?.symbol || "Solana SPL Token",
          imageUrl: img && img !== "missing.png" ? img : null,
          priceUsd,
          priceVnd: priceUsd * spot.usdToVnd,
          priceChange24hPct,
          volume24hUsd,
          liquidityUsd,
          fdvUsd,
          marketCapUsd,
          topPoolAddress: topPool?.poolAddress ?? null,
          topDex: topPool?.dex ?? null,
          buys24h: topPool?.buys24h ?? 0,
          sells24h: topPool?.sells24h ?? 0,
          poolAgeHours: topPool?.poolAgeHours ?? null,
          ohlcv,
          topPools: mappedPools.slice(0, 4),
          risk,
          source: this.getSourceLabel(),
        };
      },
      45_000
    );
  }

  async getBatchTokenPrices(mints: string[]): Promise<
    Record<
      string,
      {
        priceUsd: number;
        priceChange24hPct: number;
        volume24hUsd: number;
        marketCapUsd: number | null;
      }
    >
  > {
    const unique = [...new Set(mints.filter(Boolean))].slice(0, 30);
    if (unique.length === 0) return {};

    const key = `batch:${unique.sort().join(",")}`;
    return this.cache.getOrLoad(
      key,
      async () => {
        const joined = encodeURIComponent(unique.join(","));
        const req = this.onchainUrl(
          `/simple/networks/solana/token_price/${joined}?include_market_cap=true&include_24hr_vol=true&include_24hr_price_change=true`
        );
        const res = await this.fetchJson<{
          data?: {
            attributes?: {
              token_prices?: Record<string, string | null>;
              h24_price_change_percentage?: Record<string, string | null>;
              h24_volume_usd?: Record<string, string | null>;
              market_cap_usd?: Record<string, string | null>;
            };
          };
        }>(req.url, req.headers);

        const attr = res.data?.attributes;
        const out: Record<
          string,
          { priceUsd: number; priceChange24hPct: number; volume24hUsd: number; marketCapUsd: number | null }
        > = {};

        for (const m of unique) {
          const price = num(attr?.token_prices?.[m], 0);
          if (price > 0) {
            out[m] = {
              priceUsd: price,
              priceChange24hPct: num(attr?.h24_price_change_percentage?.[m], 0),
              volume24hUsd: num(attr?.h24_volume_usd?.[m], 0),
              marketCapUsd: attr?.market_cap_usd?.[m] ? num(attr.market_cap_usd[m], 0) : null,
            };
          }
        }
        return out;
      },
      45_000
    );
  }
}
