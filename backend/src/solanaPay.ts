const BASE58_REGEX = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;

export type ScannedKind = "SOLANA_PAY" | "SOLANA_ADDRESS" | "UNKNOWN";

export interface ParsedSolanaInput {
  kind: ScannedKind;
  raw: string;
  recipient?: string;
  amount?: number;
  splToken?: string;
  reference?: string;
  label?: string;
  message?: string;
  memo?: string;
  error?: string;
}

export function isValidSolanaAddress(value: string): boolean {
  return BASE58_REGEX.test(value.trim());
}

/**
 * Parses Solana Pay URIs (solana:<recipient>?amount=...&spl-token=...&label=...&message=...&memo=...),
 * web-wrapped Solana Pay links, or raw Base58 Solana mint/wallet addresses scanned via Camera QR or NFC.
 */
export function parseSolanaPayload(rawInput: string): ParsedSolanaInput {
  const raw = rawInput.trim();
  if (!raw) {
    return { kind: "UNKNOWN", raw, error: "Empty QR / NFC payload" };
  }

  // Case 1: Standard Solana Pay URI: solana:<recipient>?amount=...
  if (raw.toLowerCase().startsWith("solana:")) {
    const withoutScheme = raw.slice("solana:".length);
    // Reject interactive transaction request URLs gracefully if https:// is inside solana:
    if (withoutScheme.startsWith("https://") || withoutScheme.startsWith("http://")) {
      return {
        kind: "SOLANA_PAY",
        raw,
        label: "Solana Pay Transaction Request",
        message: withoutScheme,
      };
    }

    const qIdx = withoutScheme.indexOf("?");
    const recipientPart = (qIdx >= 0 ? withoutScheme.slice(0, qIdx) : withoutScheme).trim();
    const queryPart = qIdx >= 0 ? withoutScheme.slice(qIdx + 1) : "";

    if (!isValidSolanaAddress(recipientPart)) {
      return {
        kind: "UNKNOWN",
        raw,
        error: `Invalid Solana recipient address in URI: ${recipientPart}`,
      };
    }

    const params = new URLSearchParams(queryPart);
    const amountRaw = params.get("amount");
    let amount: number | undefined;
    if (amountRaw !== null && amountRaw !== "") {
      const parsed = Number(amountRaw);
      if (!Number.isFinite(parsed) || parsed < 0) {
        return {
          kind: "UNKNOWN",
          raw,
          error: `Invalid amount parameter: ${amountRaw}`,
        };
      }
      amount = parsed;
    }

    const splToken = params.get("spl-token")?.trim() || undefined;
    if (splToken && !isValidSolanaAddress(splToken)) {
      return {
        kind: "UNKNOWN",
        raw,
        error: `Invalid spl-token mint address: ${splToken}`,
      };
    }

    return {
      kind: "SOLANA_PAY",
      raw,
      recipient: recipientPart,
      amount,
      splToken,
      reference: params.get("reference")?.trim() || undefined,
      label: params.get("label")?.trim() || undefined,
      message: params.get("message")?.trim() || undefined,
      memo: params.get("memo")?.trim() || undefined,
    };
  }

  // Case 2: Explorer / DEX URL containing a Solana mint or address (e.g. solscan.io/token/<mint>, geckoterminal.com/solana/pools/<addr>)
  if (raw.startsWith("http://") || raw.startsWith("https://")) {
    try {
      const url = new URL(raw);
      const segments = url.pathname.split("/").filter(Boolean);
      const candidate = [...segments].reverse().find((seg) => isValidSolanaAddress(seg));
      if (candidate) {
        return {
          kind: "SOLANA_ADDRESS",
          raw,
          recipient: candidate,
          label: url.hostname,
        };
      }
    } catch {
      // fall through
    }
    return {
      kind: "UNKNOWN",
      raw,
      error: "URL does not contain a recognizable Solana address or Solana Pay URI",
    };
  }

  // Case 3: Bare Solana Base58 address (could be a Token Mint or a Wallet address)
  if (isValidSolanaAddress(raw)) {
    return {
      kind: "SOLANA_ADDRESS",
      raw,
      recipient: raw,
    };
  }

  return {
    kind: "UNKNOWN",
    raw,
    error: "Unrecognized QR / NFC payload. Expected a solana: Pay URI or Solana Base58 address.",
  };
}
