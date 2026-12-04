# GeckoTap — Solana Pay QR & NFC Shield + Long-Tail Radar for Solana Seeker

> **Track:** Seeker Mobile Apps — *Long Tail: A Solana Hackathon (CoinGecko API × Superteam)*  
> **Data Attribution:** Powered by [CoinGecko API](https://www.coingecko.com/en/api)  
> **Scaffolded From:** Official Solana Mobile template (`npx solana-mobile@latest create gecko-tap --template kotlin-compose-minimal`)

**GeckoTap** is a native Android application (Kotlin + Jetpack Compose + Seeker Connect / Mobile Wallet Adapter) built specifically for **Solana Seeker** and Android phones. It turns phone-only hardware (**CameraX**, **NFC**, **Haptics**, **WorkManager Notifications**, and an **Android Home-Screen Widget**) into a real-time **Pre-Sign Liquidity & Fair-Value Shield** powered by **CoinGecko Onchain API** before you ever sign a Solana transaction.

---

## Installable APK & Demo

- **Android APK (v1.0.0):** [Download GeckoTap](./releases/GeckoTap-v1.0.0.apk)
- **Demo:** [Watch the narrated 48-second Android and Fake Wallet walkthrough](https://youtu.be/0I59Jb5pBIc).
- **Hosted proxy:** The APK defaults to the [GeckoTap CoinGecko proxy](https://geckotap-proxy.vercel.app/health). It currently uses public CoinGecko and GeckoTerminal data.
- **Wallet test:** Install an MWA-compatible wallet or the [Solana Mobile Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases). In GeckoTap, select **Devnet** on the **Wallet** tab, connect the wallet, and tap **Sign Proof** to approve a test message. A funded Devnet wallet is needed to broadcast a test SOL payment.
- **CoinGecko:** The APK falls back to public CoinGecko and GeckoTerminal endpoints when the proxy is unavailable. Configure the proxy below to use Analyst endpoints such as Megafilter. Public endpoints are subject to their own rate limits.

GeckoTap previews SOL and SPL token payment requests. The in-app signing flow sends native SOL transfers. SPL token scans provide a market and risk preview.

## Screenshots

Captured from the release APK on an Android 12 emulator with live CoinGecko data and Solana Mobile Fake Wallet on Devnet.

<img src="docs/screenshots/01-scan-shield.png" width="220" alt="Solana Pay preview with SOL amount, USD and VND estimates, and liquidity"> <img src="docs/screenshots/02-radar.png" width="220" alt="Long-Tail Radar with trending Solana DEX pools"> <img src="docs/screenshots/03-wallet-proof.png" width="220" alt="GeckoTap showing a signed test message from Fake Wallet on Devnet">

---

## Why It Only Makes Sense on a Phone

1. **CameraX + ML Kit Pre-Sign Solana Pay Shield:** Point your phone camera at any real-world **Solana Pay QR** (`solana:<recipient>?amount=...&spl-token=...&memo=...`) or **SPL Token Mint QR**. Before opening your wallet, GeckoTap checks live CoinGecko USD/VND fair-value conversion, DEX liquidity depth, estimated \$100/\$1,000 AMM slippage, and recipient on-chain state.
2. **Native Android NFC Tap-to-Pay (Read & Write):** Hold your Seeker/Android phone against any NDEF NFC card or sticker encoded with a `solana:` URI to automatically trigger the CoinGecko Shield and 1-tap wallet signing—or write your own merchant Solana Pay NFC tag right from the **Wallet** tab.
3. **Tactile Haptic Risk Warnings:** Physical vibration patterns differentiate safe blue-chip assets (single crisp tick) from thin long-tail or high-drawdown tokens (double/triple warning buzz) *before* you press Sign.
4. **Native Android Home-Screen Pulse Widget:** Pin the **GeckoTap Solana Pulse** widget straight to your Seeker launcher in 1 tap (`AppWidgetManager.requestPinAppWidget`) for live CoinGecko SOL price, 24h change, and top trending Solana long-tail pool.
5. **Background Price & Drawdown Sentinel (`WorkManager`):** Monitors saved Solana token alerts in the background and dispatches native Android status-bar notifications + vibration when CoinGecko thresholds trigger.

---

## How CoinGecko API Is Used

All CoinGecko Pro/Analyst API credentials stay strictly on the server inside [`backend/`](./backend) — **zero API keys are ever bundled into the Android APK**.

| App Feature | Backend Proxy Route | CoinGecko Endpoint (Pro/Analyst + Onchain) |
|---|---|---|
| **Long-Tail Pool Radar (Megafilter)** | `GET /api/radar?tab=megafilter&dex=...&minLiquidity=...` | `GET /api/v3/onchain/pools/megafilter?networks=solana` |
| **Trending & New Solana Pools** | `GET /api/radar?tab=trending\|new` | `GET /api/v3/onchain/networks/solana/trending_pools` & `new_pools` |
| **Pre-Sign QR/NFC Shield & Token Inspector** | `POST /api/shield/inspect`, `GET /api/token/:mint` | `GET /api/v3/onchain/networks/solana/tokens/{address}` + `/tokens/{address}/pools` |
| **Interactive 24h Touch-Scrub Chart** | `GET /api/token/:mint` | `GET /api/v3/onchain/networks/solana/pools/{pool}/ohlcv/hour` |
| **Connected Wallet Net Worth Enrichment** | `GET /api/wallet/:address` | `GET /api/v3/onchain/simple/networks/solana/token_price/{addresses}` |
| **Checkout Fair-Value (USD/VND) & Home Widget** | `GET /api/pulse` | `GET /api/v3/simple/price?ids=solana,usd-coin&vs_currencies=usd,vnd` |
| **Background Alert Sentinel** | `POST /api/alerts/evaluate` | Batch `onchain/simple/networks/solana/token_price` + `simple/price` |

Every pool and scanned token passes through our deterministic **Long-Tail Risk Shield Engine** (`backend/src/riskEngine.ts`), computing a transparent `0–100` safety score, constant-product AMM slippage estimates for \$100 and \$1,000 orders, FDV-to-liquidity checks, 24h drawdown checks, and buy/sell pressure flags directly from live CoinGecko telemetry.

---

## How Solana Mobile Is Used

- **Official Template Foundation:** Scaffolded directly via `npx solana-mobile@latest create gecko-tap --template kotlin-compose-minimal` (Native Kotlin, Jetpack Compose, Material 3, Android SDK 37).
- **Seeker Connect + Mobile Wallet Adapter (MWA):** Uses `com.solanamobile:seeker-connect:0.2.0` (`MwaSeekerLink`, `SharedPreferencesAuthorizationCache`, `SeekerConnectButton`, `SeekerConnectDialogs`) for:
  - 1-tap wallet authorization & session restore across Seed Vault (Seeker), Phantom, Solflare, and Solana Mobile Fake Wallet.
  - Wallet ownership proof through `signMessages` with an app-specific test message.
  - Real `signAndSendTransactions` using our pure-Kotlin Solana legacy transaction serializer (`SolanaTxBuilder.kt`) constructing verified `SystemProgram::Transfer` + optional `SPL Memo v2` transactions with live `getLatestBlockhash` + `minContextSlot`, returning clickable **Solscan** links on Devnet or Mainnet-Beta.
- **Seeker Hardware, SGT & SKR Awareness:** Detects Solana Seeker hardware (`Build.MODEL`) and inspects connected wallet Token-2022 accounts for **Seeker Genesis Token (SGT)** and **SKR** holdings.
- **Solana dApp Store Readiness:** Includes [`publishing/config.yaml`](./publishing/config.yaml), [`publishing/assets/icon-512.png`](./publishing/assets/icon-512.png), [`PRIVACY.md`](./PRIVACY.md), and [`LICENSE`](./LICENSE).

---

## Architecture

```text
gecko-tap/
├── app/                          # Native Android Kotlin + Jetpack Compose APK (zero API keys)
│   └── src/main/java/com/geckotap/seeker/
│       ├── data/                 # GeckoTapApi, Models, PreferencesStore, SolanaTxBuilder
│       ├── hardware/             # HapticsAndNfc (NFC Read/Write, Haptics, ZXing QR, Seeker detect)
│       ├── ui/screens/           # ScanAndTapScreen (CameraX+MLKit), RadarScreen, WalletScreen, AlertsScreen
│       ├── ui/components/        # InteractiveOhlcvChart, RiskShieldPill, CoinGeckoAttributionFooter
│       ├── widget/               # GeckoPulseWidgetProvider (Android Home-Screen Widget)
│       └── worker/               # AlertSentinelWorker (WorkManager background notifications)
├── backend/                      # Secure Node.js/TypeScript CoinGecko + Solana RPC Proxy
│   ├── src/                      # coingecko.ts, riskEngine.ts, solanaPay.ts, solanaRpc.ts, app.ts
│   ├── tests/                    # Automated unit tests (7/7 passing)
│   ├── api/index.ts              # Vercel serverless entrypoint
│   └── Dockerfile & render.yaml  # 1-click cloud deployment configs
├── publishing/                   # Solana dApp Store manifest & 512px icon
└── releases/                     # Prebuilt signed GeckoTap-v1.0.0.apk
```

---

## Local Setup & Build Instructions

### 1. Run the Secure CoinGecko Backend Proxy
```bash
cd backend
cp .env.example .env
# Add your CoinGecko Analyst / Pro API key to COINGECKO_API_KEY in backend/.env
# (or leave empty to run via public CoinGecko/GeckoTerminal fallback)
npm ci
npm test
npm run dev
```
The proxy starts on `http://0.0.0.0:3001`. Test health at `http://127.0.0.1:3001/health`.

### 2. Build & Test the Native Android APK
```bash
# From repo root (requires JDK 17+ and Android SDK 37)
./gradlew testDebugUnitTest
./gradlew assembleRelease

# Optional: Bake a deployed cloud proxy URL into BuildConfig
./gradlew assembleRelease -PGECKOTAP_PROXY_URL=https://your-proxy.onrender.com
```
Install on a connected Android / Seeker device:
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
# If using the local backend over USB, run this command and set the proxy URL
# to http://127.0.0.1:3001 in the app's Wallet tab.
adb reverse tcp:3001 tcp:3001
```

### 3. Deploy Backend Proxy (Render or Vercel)
- **Render:** Connect this repo using `backend/render.yaml` and set secret env var `COINGECKO_API_KEY`.
- **Vercel:** Run `cd backend && npx vercel --prod` and set `COINGECKO_API_KEY` in Vercel Project Settings.
- Paste your HTTPS proxy URL inside the app's **Wallet → CoinGecko Backend Proxy URL** box (or pass `-PGECKOTAP_PROXY_URL=...` when building the APK).

---

## Attribution & License

Market, DEX pool, token, and OHLCV data provided by **CoinGecko** ([coingecko.com/en/api](https://www.coingecko.com/en/api)).  
Released under the [MIT License](./LICENSE).
