# GeckoTap Privacy Policy

GeckoTap is a non-custodial Solana Mobile application.

- **Private Keys & Signing:** GeckoTap never accesses, stores, or transmits wallet private keys or seed phrases. All message and transaction signing happens inside your external wallet (Solana Seeker Seed Vault, Phantom, Solflare, or MWA-compatible wallet) via Seeker Connect / Mobile Wallet Adapter.
- **Camera & NFC:** Camera access is used strictly on-device with ML Kit Barcode Scanning to decode Solana Pay QR codes and token addresses. NFC access is used strictly to read/write Solana Pay NDEF URIs. No images or video frames ever leave your device.
- **Public On-Chain & Price Requests:** Token mint addresses, Solana Pay URIs, and connected public wallet addresses are sent to the GeckoTap backend proxy solely to retrieve public CoinGecko market data and public Solana RPC balances.
- **Local Storage:** Saved price alerts, network cluster preference (Devnet/Mainnet), proxy URL, and cached MWA authorization tokens remain locally in Android SharedPreferences on your device.
