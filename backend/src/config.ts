import dotenv from "dotenv";

dotenv.config();

export type CoinGeckoTier = "pro" | "demo" | "public";

export interface AppConfig {
  port: number;
  cacheTtlMs: number;
  coingeckoApiKey: string;
  coingeckoTier: CoinGeckoTier;
  solanaMainnetRpc: string;
  solanaDevnetRpc: string;
}

function resolveTier(key: string, requested?: string): CoinGeckoTier {
  if (!key) return "public";
  if (requested === "demo") return "demo";
  if (requested === "public") return "public";
  return "pro";
}

export function loadConfig(): AppConfig {
  const key = (process.env.COINGECKO_API_KEY ?? "").trim();
  const tier = resolveTier(key, process.env.COINGECKO_API_TIER?.trim().toLowerCase());
  return {
    port: Number(process.env.PORT ?? 3001),
    cacheTtlMs: Number(process.env.CACHE_TTL_MS ?? 45_000),
    coingeckoApiKey: key,
    coingeckoTier: tier,
    solanaMainnetRpc:
      process.env.SOLANA_MAINNET_RPC?.trim() || "https://api.mainnet-beta.solana.com",
    solanaDevnetRpc:
      process.env.SOLANA_DEVNET_RPC?.trim() || "https://api.devnet.solana.com",
  };
}

export const ATTRIBUTION = {
  provider: "CoinGecko",
  label: "Data by CoinGecko",
  url: "https://www.coingecko.com/en/api",
};
