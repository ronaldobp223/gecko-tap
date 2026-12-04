# GeckoTap · Long Tail Seeker Mobile Apps

**Project name** — GeckoTap

**Short description** — Check Solana Pay QR codes and NFC tags against CoinGecko price and liquidity data before approving payments on Android.

**Project description**

GeckoTap is a native Kotlin and Jetpack Compose app for people who pay or inspect tokens in person. Scan a Solana Pay QR code with the camera, tap an NFC tag, or paste a request. GeckoTap shows the recipient, estimated USD and VND value, pool liquidity, and estimated slippage before opening the wallet. Haptics alert users when available market data indicates thin liquidity or a sharp drawdown. The app also includes a Solana pool radar, an interactive OHLCV chart, price alerts, and a home-screen widget.

CoinGecko supplies spot prices, Solana pool and token data, and OHLCV history. The backend keeps any CoinGecko API key server-side, and the APK can use public market data when the proxy is unavailable. Solana Mobile's Seeker Connect and Mobile Wallet Adapter handle wallet authorization, message signing, and native SOL payment approval. GeckoTap can preview SPL token requests. Users can test the wallet flow on Devnet.

**Build verification** — Seven backend tests and two Android unit tests pass. The distributed APK verifies with Android APK Signature Scheme v2. A recording of the wallet flow and live-device screenshots still need to be added to the submission.

**Local APK** — [GeckoTap-v1.0.0.apk](./releases/GeckoTap-v1.0.0.apk)
