import { AppConfig } from "./config.js";

export type SolanaCluster = "mainnet-beta" | "devnet";

const TOKEN_PROGRAM_ID = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA";
const TOKEN_2022_PROGRAM_ID = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb";
const SKR_MINT = "SKRbvo6db7LR3zyBvMq1M11k7uG58Y2uX32x8e33333";
// Solana Mobile Seeker Genesis Token (SGT) Token-2022 mint authority / group identifier
const SGT_GROUP_ADDRESS = "GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te";

export interface SplHolding {
  mint: string;
  uiAmount: number;
  decimals: number;
  program: "spl-token" | "token-2022";
}

export interface WalletChainSnapshot {
  address: string;
  cluster: SolanaCluster;
  solBalance: number;
  holdings: SplHolding[];
  hasSeekerGenesisToken: boolean;
  skrBalance: number;
}

export interface AccountInspection {
  address: string;
  cluster: SolanaCluster;
  exists: boolean;
  solBalance: number;
  accountType: "TOKEN_MINT" | "WALLET" | "PROGRAM" | "UNFUNDED";
  ownerProgram: string | null;
}

export interface LatestBlockhashInfo {
  cluster: SolanaCluster;
  blockhash: string;
  lastValidBlockHeight: number;
  minContextSlot: number;
}

export class SolanaRpcClient {
  constructor(private readonly config: AppConfig) {}

  private rpcUrl(cluster: SolanaCluster): string {
    return cluster === "devnet" ? this.config.solanaDevnetRpc : this.config.solanaMainnetRpc;
  }

  private async rpcCall<T>(cluster: SolanaCluster, method: string, params: unknown[]): Promise<T> {
    const res = await fetch(this.rpcUrl(cluster), {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ jsonrpc: "2.0", id: 1, method, params }),
      signal: AbortSignal.timeout(10_000),
    });
    if (!res.ok) {
      throw new Error(`Solana RPC HTTP ${res.status} (${cluster})`);
    }
    const json = (await res.json()) as { result?: T; error?: { message?: string } };
    if (json.error) {
      throw new Error(json.error.message || "Solana RPC error");
    }
    return json.result as T;
  }

  async getLatestBlockhash(cluster: SolanaCluster = "devnet"): Promise<LatestBlockhashInfo> {
    const result = await this.rpcCall<{
      context: { slot: number };
      value: { blockhash: string; lastValidBlockHeight: number };
    }>(cluster, "getLatestBlockhash", [{ commitment: "confirmed" }]);
    return {
      cluster,
      blockhash: result.value.blockhash,
      lastValidBlockHeight: result.value.lastValidBlockHeight,
      minContextSlot: result.context.slot,
    };
  }

  async inspectAccount(address: string, cluster: SolanaCluster = "mainnet-beta"): Promise<AccountInspection> {
    try {
      const result = await this.rpcCall<{
        value: {
          lamports: number;
          owner: string;
          executable: boolean;
          data: { parsed?: { type?: string }; space?: number } | [string, string];
        } | null;
      }>(cluster, "getAccountInfo", [address, { encoding: "jsonParsed", commitment: "confirmed" }]);

      if (!result?.value) {
        return {
          address,
          cluster,
          exists: false,
          solBalance: 0,
          accountType: "UNFUNDED",
          ownerProgram: null,
        };
      }

      const info = result.value;
      const isTokenOwner =
        info.owner === TOKEN_PROGRAM_ID || info.owner === TOKEN_2022_PROGRAM_ID;
      const parsedType =
        typeof info.data === "object" && !Array.isArray(info.data) ? info.data.parsed?.type : undefined;

      let accountType: AccountInspection["accountType"] = "WALLET";
      if (isTokenOwner && parsedType === "mint") {
        accountType = "TOKEN_MINT";
      } else if (info.executable) {
        accountType = "PROGRAM";
      }

      return {
        address,
        cluster,
        exists: true,
        solBalance: info.lamports / 1_000_000_000,
        accountType,
        ownerProgram: info.owner,
      };
    } catch {
      return {
        address,
        cluster,
        exists: false,
        solBalance: 0,
        accountType: "UNFUNDED",
        ownerProgram: null,
      };
    }
  }

  async getWalletSnapshot(address: string, cluster: SolanaCluster = "mainnet-beta"): Promise<WalletChainSnapshot> {
    const [balRes, splRes, t22Res] = await Promise.allSettled([
      this.rpcCall<{ value: number }>(cluster, "getBalance", [address, { commitment: "confirmed" }]),
      this.rpcCall<{
        value: Array<{
          account: {
            data: {
              parsed: {
                info: {
                  mint: string;
                  tokenAmount: { uiAmount: number | null; decimals: number };
                };
              };
            };
          };
        }>;
      }>(cluster, "getTokenAccountsByOwner", [
        address,
        { programId: TOKEN_PROGRAM_ID },
        { encoding: "jsonParsed", commitment: "confirmed" },
      ]),
      this.rpcCall<{
        value: Array<{
          account: {
            data: {
              parsed: {
                info: {
                  mint: string;
                  tokenAmount: { uiAmount: number | null; decimals: number };
                };
              };
            };
          };
        }>;
      }>(cluster, "getTokenAccountsByOwner", [
        address,
        { programId: TOKEN_2022_PROGRAM_ID },
        { encoding: "jsonParsed", commitment: "confirmed" },
      ]),
    ]);

    const solBalance =
      balRes.status === "fulfilled" ? (balRes.value?.value ?? 0) / 1_000_000_000 : 0;

    const holdings: SplHolding[] = [];
    const seen = new Map<string, SplHolding>();

    const ingest = (
      res: typeof splRes,
      program: "spl-token" | "token-2022"
    ) => {
      if (res.status !== "fulfilled") return;
      for (const item of res.value?.value ?? []) {
        const info = item.account?.data?.parsed?.info;
        if (!info) continue;
        const amt = info.tokenAmount?.uiAmount ?? 0;
        if (amt <= 0) continue;
        const prev = seen.get(info.mint);
        if (prev) {
          prev.uiAmount += amt;
        } else {
          const entry: SplHolding = {
            mint: info.mint,
            uiAmount: amt,
            decimals: info.tokenAmount?.decimals ?? 0,
            program,
          };
          seen.set(info.mint, entry);
          holdings.push(entry);
        }
      }
    };

    ingest(splRes, "spl-token");
    ingest(t22Res, "token-2022");

    const skrHolding = seen.get(SKR_MINT);
    // Check if any Token-2022 NFT (decimals == 0, uiAmount == 1) matches Seeker Genesis group
    let hasSeekerGenesisToken = false;
    const candidateNfts = holdings
      .filter((h) => h.program === "token-2022" && h.decimals === 0 && h.uiAmount === 1)
      .slice(0, 6);

    if (candidateNfts.length > 0 && cluster === "mainnet-beta") {
      const checks = await Promise.allSettled(
        candidateNfts.map((nft) =>
          this.rpcCall<{ value: { data?: { parsed?: { info?: { extensions?: unknown[] } } } } | null }>(
            cluster,
            "getAccountInfo",
            [nft.mint, { encoding: "jsonParsed" }]
          )
        )
      );
      for (const c of checks) {
        if (c.status === "fulfilled") {
          const rawStr = JSON.stringify(c.value?.value?.data ?? "");
          if (rawStr.includes(SGT_GROUP_ADDRESS) || rawStr.includes("Seeker")) {
            hasSeekerGenesisToken = true;
            break;
          }
        }
      }
    }

    return {
      address,
      cluster,
      solBalance,
      holdings,
      hasSeekerGenesisToken,
      skrBalance: skrHolding?.uiAmount ?? 0,
    };
  }
}
