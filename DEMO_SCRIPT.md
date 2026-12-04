# GeckoTap — Checklist Nộp Bài & Kịch Bản Quay Video Demo (2 phút 45 giây)

> **Track:** Seeker Mobile Apps (`https://superteam.fun/earn/listing/long-tail-seeker-mobile-apps-with-coingecko-data`)  
> **Hạn đăng ký CoinGecko Analyst API Key miễn phí:** `12/12/2026 23:59 UTC` tại https://tally.so/r/4arjxO  
> **Hạn nộp bài cuối cùng:** `15/12/2026 23:59 UTC` (06:59 sáng ngày 16/12/2026 giờ VN)

---

## 1. Checklist chuẩn bị trước khi nộp (15 phút thao tác của bạn)

1. **Đăng ký CoinGecko Analyst API Key miễn phí (1 phút):**
   - Vào https://tally.so/r/4arjxO điền Email, Tên, link Superteam Earn, Quốc gia: `Vietnam`.
   - Khi nhận được key qua email, **KHÔNG đưa key vào code Android** — chỉ dán vào `COINGECKO_API_KEY` trên Render/Vercel (hoặc `backend/.env` khi chạy local).
2. **Deploy Backend Proxy miễn phí lên Render hoặc Vercel (3 phút):**
   - Đẩy thư mục `gecko-tap` lên một **Public GitHub Repository** của bạn.
   - Trên [Render.com](https://render.com) → New Web Service → chọn repo → Root Directory: `backend`, Build: `npm install && npm run build`, Start: `npm start`, thêm Env Var `COINGECKO_API_KEY` (hoặc để trống nếu chưa có key email, backend vẫn chạy live bình thường!).
   - Mở `https://<ten-app>.onrender.com/health` thấy `"ok": true` là xong!
   - *(Mẹo ăn điểm tuyệt đối)*: Sau khi có URL Render, chạy lại 1 lệnh này để đóng gói URL đó vào thẳng bản APK chính thức:
     ```powershell
     .\gradlew.bat assembleRelease -PGECKOTAP_PROXY_URL=https://<ten-app>.onrender.com
     ```
3. **Cài APK lên điện thoại Android của bạn & chụp 4 ảnh màn hình (5 phút):**
   - Gửi file `releases/GeckoTap-v1.0.0.apk` sang điện thoại (hoặc cắm cáp USB bật USB Debugging rồi chạy `adb install -r releases\GeckoTap-v1.0.0.apk`).
   - Cài thêm **Phantom** hoặc **Solflare** (bật chế độ **Devnet** + xin miễn phí 1 SOL Devnet tại https://faucet.solana.com để test ký giao dịch thật không tốn tiền!).
   - Chụp 4 ảnh màn hình lưu vào `docs/screenshots/`:
     - `01-scan-shield.png`: Màn hình `Scan & Tap` đang hiện bảng **Pre-Sign Shield** (có giá USD/VND + Risk Score + nút `Sign & Pay`).
     - `02-radar.png`: Tab `Radar` đang hiện danh sách Solana Long-Tail Pools + thanh giá SOL.
     - `03-token-ohlcv.png`: Bottom Sheet chạm vào 1 token hiện **biểu đồ 24h OHLCV** + thanh khoản + slippage.
     - `04-wallet-widget.png`: Tab `Wallet` đã connect ví Seeker/Phantom (hoặc ảnh màn hình chính điện thoại có **GeckoTap Solana Pulse Widget**!).
   - Upload `GeckoTap-v1.0.0.apk` lên mục **GitHub Releases (`v1.0.0`)** của repo và gắn link vào `README.md`.

---

## 2. Kịch bản quay màn hình Video Demo (2:30 – 2:45 — không cần lộ mặt, có thể quay màn hình Android + phụ đề tiếng Anh)

* **0:00 – 0:25 | Hook & Vấn đề (Tab `Scan & Tap`):**
  - Mở app **GeckoTap** trên điện thoại Android.
  - Nội dung nói/phụ đề: *"When you scan a Solana Pay QR or tap an NFC card in real life, your wallet shows raw token numbers—never whether that long-tail token has thin liquidity or rug risk. Meet GeckoTap: a native Kotlin & Jetpack Compose Seeker app powered by CoinGecko Onchain API."*
* **0:25 – 1:05 | Camera QR & Pre-Sign Shield + Haptic Warning (Tab `Scan & Tap`):**
  - Cho camera quét thử 1 mã Solana Pay QR (hoặc bấm chip **`Solana Pay (0.01 SOL)`**).
  - Chỉ vào bảng Shield: giá quy đổi **USD & VND trực tiếp từ CoinGecko**, điểm an toàn (`SAFE`), thanh khoản, độ trượt giá (`$1K Slip`), biểu đồ 24h OHLCV.
  - Bấm tiếp chip **`Live Risky Long-Tail`** để cho giám khảo thấy cảnh báo màu vàng/đỏ (**CAUTION / HIGH RISK** + điện thoại rung cảnh báo thực tế!).
* **1:05 – 1:45 | Kết nối ví Seeker Connect / MWA & Ký giao dịch thật trên Devnet (Tab `Wallet` -> `Scan & Tap`):**
  - Qua tab **`Wallet`**, giữ mạng **`Devnet (Safe Test)`**, bấm **`SeekerConnectButton`** → chọn Phantom / Solflare → phê duyệt kết nối.
  - Bấm **`Sign Proof`** để ký thông điệp xác thực (hiện chữ ký Base58).
  - Quay lại tab **`Scan & Tap`**, chọn kèo `Solana Pay (0.01 SOL)` → bấm **`Sign & Pay 0.01 SOL (Devnet)`** → phê duyệt trên ví → hiện thông báo **Payment Broadcast on Solana Devnet** kèm link mở **Solscan**!
* **1:45 – 2:15 | Long-Tail Radar & Interactive OHLCV (Tab `Radar`):**
  - Mở tab **`Radar`**, chuyển giữa `Trending` / `New Pools` / `Megafilter`, lọc theo DEX (`Raydium` / `Orca`).
  - Chạm vào 1 pool → kéo ngón tay trực tiếp trên **biểu đồ 24h CoinGecko OHLCV** để xem giá từng giờ, sau đó bấm **`Watch Alert`**.
* **2:15 – 2:45 | Phone-Native Hardware: Background Sentinel, NFC Write & Home-Screen Widget (Tab `Sentinel` + Home Screen):**
  - Ở tab **`Sentinel`**, bấm **`Check Alerts Now`** (hiện thông báo đẩy Android) và bấm **`Pin Home-Screen Widget`** → thoát ra màn hình chính điện thoại cho giám khảo thấy **GeckoTap Solana Pulse Widget** hiển thị giá SOL trực tiếp cùng dòng **`Data by CoinGecko`**!
  - Kết thúc: *"Zero API keys bundled in the APK—everything flows through our open-source CoinGecko proxy. Thank you!"*

---

## 3. Mẫu bài đăng X (Twitter) "Build in public" (Khuyến khích bởi BTC)

> Just shipped **GeckoTap** for the #LongTailHackathon (Seeker Mobile Apps track)! 🚀📱
>
> A native Kotlin + Jetpack Compose app built with Seeker Connect / MWA & @coingecko_api Onchain data:
> • CameraX QR & NFC Tap-to-Pay pre-sign liquidity shield
> • Haptic rug-risk warnings before you sign
> • Live Solana Long-Tail Pool Radar + touch-scrub 24h OHLCV charts
> • Android Home-Screen Pulse Widget + WorkManager alerts
> • Zero API keys in APK (secure proxy backend)
>
> Repo + Installable APK: `<YOUR_GITHUB_URL>`
> Built for @superteam @coingecko_api @solanamobile 🦎⚡
