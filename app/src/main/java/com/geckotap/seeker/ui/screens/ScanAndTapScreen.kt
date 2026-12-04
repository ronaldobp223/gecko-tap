package com.geckotap.seeker.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.geckotap.seeker.GeckoUiState
import com.geckotap.seeker.data.RiskLevel
import com.geckotap.seeker.data.ShieldInspection
import com.geckotap.seeker.data.SolanaCluster
import com.geckotap.seeker.ui.components.CoinGeckoAttributionFooter
import com.geckotap.seeker.ui.components.Formatters
import com.geckotap.seeker.ui.components.InteractiveOhlcvChart
import com.geckotap.seeker.ui.components.RiskShieldPill
import com.geckotap.seeker.ui.components.riskColor
import com.geckotap.seeker.ui.theme.GeckoColors
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun ScanAndTapScreen(
    state: GeckoUiState,
    hasCameraPermission: Boolean,
    nfcAvailable: Boolean,
    nfcEnabled: Boolean,
    onRequestCameraPermission: () -> Unit,
    onInspectPayload: (String) -> Unit,
    onClearShield: () -> Unit,
    onSignAndPay: (ShieldInspection) -> Unit,
    onConnectWallet: () -> Unit,
    onAddAlertFromToken: (mint: String, symbol: String, currentPrice: Double) -> Unit,
    onSimulateRiskyLongTail: () -> Unit,
) {
    var manualInput by remember { mutableStateOf("") }
    var scannerActive by remember { mutableStateOf(true) }
    var torchOn by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header + Cluster Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "GeckoTap Shield",
                    color = GeckoColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Scan Solana Pay QR or Tap NFC before signing",
                    color = GeckoColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (state.cluster == SolanaCluster.DEVNET) {
                    GeckoColors.SolanaViolet.copy(alpha = 0.2f)
                } else {
                    GeckoColors.SolanaMint.copy(alpha = 0.16f)
                },
                border = BorderStroke(
                    1.dp,
                    if (state.cluster == SolanaCluster.DEVNET) GeckoColors.SolanaViolet else GeckoColors.SolanaMint
                ),
            ) {
                Text(
                    text = state.cluster.label.uppercase(),
                    color = if (state.cluster == SolanaCluster.DEVNET) Color(0xFFD8B4FE) else GeckoColors.SolanaMint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        // Native NFC Tap Status Strip
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = GeckoColors.SurfaceCard,
            border = BorderStroke(
                1.dp,
                if (nfcEnabled) GeckoColors.SolanaMint.copy(alpha = 0.45f) else GeckoColors.BorderSubtle
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (nfcEnabled) GeckoColors.SolanaMint.copy(alpha = 0.16f)
                            else GeckoColors.SurfaceElevated
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Nfc,
                        contentDescription = "NFC",
                        tint = if (nfcEnabled) GeckoColors.SolanaMint else GeckoColors.TextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            state.pendingNfcWriteUri != null -> "NFC Write Mode — Hold tag to back of phone"
                            nfcEnabled -> "NFC Tap-to-Pay Ready"
                            nfcAvailable -> "NFC Detected (Turn on in Android Settings)"
                            else -> "Camera QR Mode (No NFC Hardware)"
                        },
                        color = if (state.pendingNfcWriteUri != null) GeckoColors.Caution else GeckoColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Tap any Solana Pay NDEF card or sticker for instant CoinGecko shield",
                        color = GeckoColors.TextSecondary,
                        fontSize = 11.sp,
                    )
                }
            }
        }

        // Live CameraX + ML Kit QR Viewfinder (collapses nicely while inspecting a shield result)
        if (state.shieldResult == null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp),
                shape = RoundedCornerShape(20.dp),
                color = GeckoColors.SurfaceCard,
                border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
            ) {
                if (hasCameraPermission && scannerActive) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        CameraQrPreview(
                            torchEnabled = torchOn,
                            onQrDetected = { raw ->
                                scannerActive = false
                                onInspectPayload(raw)
                            },
                        )
                        // Emerald Scanner Reticle Overlay
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(156.dp)
                                .border(2.dp, GeckoColors.SolanaMint.copy(alpha = 0.85f), RoundedCornerShape(22.dp))
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            IconButton(
                                onClick = { torchOn = !torchOn },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(GeckoColors.Obsidian.copy(alpha = 0.72f)),
                            ) {
                                Icon(
                                    imageVector = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                    contentDescription = "Torch",
                                    tint = if (torchOn) GeckoColors.SolanaMint else Color.White,
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp),
                            shape = RoundedCornerShape(999.dp),
                            color = GeckoColors.Obsidian.copy(alpha = 0.78f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.QrCodeScanner,
                                    contentDescription = null,
                                    tint = GeckoColors.SolanaMint,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    "Point at Solana Pay QR or SPL Token Mint",
                                    color = GeckoColors.TextPrimary,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = GeckoColors.SolanaMint,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (!hasCameraPermission) "Enable Camera for Live Solana Pay QR Shield" else "Scanner Paused",
                            color = GeckoColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (!hasCameraPermission) onRequestCameraPermission() else scannerActive = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GeckoColors.SolanaMint),
                        ) {
                            Text(
                                text = if (!hasCameraPermission) "Grant Camera Access" else "Resume Scanner",
                                color = GeckoColors.Obsidian,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Quick-Test / Judge Sandbox Pills (Real Live CoinGecko + Solana Pay Flows!)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Instant Live Shield Scans",
                color = GeckoColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickScanChip(
                    label = "Solana Pay (0.01 SOL)",
                    accent = GeckoColors.SolanaMint,
                    onClick = {
                        onInspectPayload(
                            "solana:Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU?amount=0.01&label=Saigon%20Coffee%20Seeker&memo=GeckoTap-Verified"
                        )
                    },
                )
                QuickScanChip(
                    label = "BONK Mint",
                    accent = GeckoColors.GeckoGreen,
                    onClick = {
                        onInspectPayload("DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263")
                    },
                )
                QuickScanChip(
                    label = "JUP Mint",
                    accent = GeckoColors.SolanaViolet,
                    onClick = {
                        onInspectPayload("JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN")
                    },
                )
                QuickScanChip(
                    label = "Live Risky Long-Tail",
                    accent = GeckoColors.Caution,
                    onClick = onSimulateRiskyLongTail,
                )
            }
        }

        // Manual Paste Input for any Solana Pay URI / Token Mint
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = manualInput,
                onValueChange = { manualInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = {
                    Text("Paste solana:... URI or SPL mint", color = GeckoColors.TextMuted, fontSize = 12.sp)
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GeckoColors.SolanaMint,
                    unfocusedBorderColor = GeckoColors.BorderSubtle,
                    focusedTextColor = GeckoColors.TextPrimary,
                    unfocusedTextColor = GeckoColors.TextPrimary,
                    focusedContainerColor = GeckoColors.SurfaceCard,
                    unfocusedContainerColor = GeckoColors.SurfaceCard,
                ),
                shape = RoundedCornerShape(14.dp),
            )
            Button(
                onClick = {
                    if (manualInput.isNotBlank()) onInspectPayload(manualInput.trim())
                },
                enabled = manualInput.isNotBlank() && !state.isShieldLoading,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GeckoColors.SolanaMint),
                modifier = Modifier.height(54.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Inspect", tint = GeckoColors.Obsidian)
            }
        }

        // Loading State
        if (state.isShieldLoading) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = GeckoColors.SurfaceCard,
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        color = GeckoColors.SolanaMint,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                    Column {
                        Text("Running CoinGecko Onchain Shield…", color = GeckoColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text("Checking DEX liquidity, slippage & Solana RPC state", color = GeckoColors.TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        // Transaction / Action Status Banner
        state.txBanner?.let { banner ->
            val ctx = LocalContext.current
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = GeckoColors.SolanaMint.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, GeckoColors.SolanaMint.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GeckoColors.SolanaMint)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(banner.title, color = GeckoColors.SolanaMint, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(banner.detail, color = GeckoColors.TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    banner.explorerUrl?.let { url ->
                        IconButton(onClick = {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Solscan", tint = GeckoColors.SolanaMint)
                        }
                    }
                }
            }
        }

        // Pre-Sign Shield Verdict Card!
        state.shieldResult?.let { shield ->
            ShieldVerdictCard(
                shield = shield,
                connectedWallet = state.walletAddress,
                isWalletBusy = state.isWalletBusy,
                onRescan = {
                    onClearShield()
                    scannerActive = true
                },
                onConnectWallet = onConnectWallet,
                onSignAndPay = { onSignAndPay(shield) },
                onAddAlert = {
                    onAddAlertFromToken(shield.token.mint, shield.token.symbol, shield.token.priceUsd)
                },
            )
        }

        state.errorMessage?.let { err ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = GeckoColors.Danger.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, GeckoColors.Danger.copy(alpha = 0.5f)),
            ) {
                Text(
                    text = err,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        CoinGeckoAttributionFooter(transportLabel = state.transportLabel)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun QuickScanChip(label: String, accent: Color, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun ShieldVerdictCard(
    shield: ShieldInspection,
    connectedWallet: String?,
    isWalletBusy: Boolean,
    onRescan: () -> Unit,
    onConnectWallet: () -> Unit,
    onSignAndPay: () -> Unit,
    onAddAlert: () -> Unit,
) {
    val accent = riskColor(shield.verdict.level)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = GeckoColors.SurfaceCard,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                    Column {
                        Text(
                            text = shield.label ?: when (shield.resolvedKind) {
                                "SOLANA_PAY" -> "Solana Pay Request"
                                "TOKEN_MINT" -> "${shield.token.symbol} Token Radar"
                                else -> "Solana Address Check"
                            },
                            color = GeckoColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = shield.verdict.headline,
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RiskShieldPill(level = shield.verdict.level, score = shield.verdict.score)
                    IconButton(onClick = onRescan, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = GeckoColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Live CoinGecko Fair-Value Checkout Conversion Box
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = GeckoColors.Obsidian,
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (shield.amount != null) {
                        Text(
                            text = "${shield.amount} ${shield.token.symbol}",
                            color = GeckoColors.TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "≈ ${Formatters.usd(shield.estimatedUsd ?: 0.0)}",
                                color = GeckoColors.SolanaMint,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = "(${Formatters.vnd(shield.estimatedVnd ?: 0.0)})",
                                color = GeckoColors.TextSecondary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column {
                                Text(
                                    text = "${shield.token.name} (${shield.token.symbol})",
                                    color = GeckoColors.TextSecondary,
                                    fontSize = 12.sp,
                                )
                                Text(
                                    text = Formatters.usd(shield.token.priceUsd),
                                    color = GeckoColors.TextPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Text(
                                text = Formatters.pct(shield.token.priceChange24hPct),
                                color = if (shield.token.priceChange24hPct >= 0) GeckoColors.SolanaMint else GeckoColors.Danger,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }

                    shield.recipient?.let { rec ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (shield.resolvedKind == "TOKEN_MINT") "Mint: ${Formatters.shortAddr(rec)}" else "To: ${Formatters.shortAddr(rec)}",
                            color = GeckoColors.TextMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    shield.memo?.let { memo ->
                        Text(
                            text = "Memo: $memo",
                            color = GeckoColors.TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                }
            }

            // Liquidity / Volume / Slippage Telemetry Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricMiniBox("Liquidity", Formatters.compactUsd(shield.token.liquidityUsd), Modifier.weight(1f))
                MetricMiniBox("24h Vol", Formatters.compactUsd(shield.token.volume24hUsd), Modifier.weight(1f))
                MetricMiniBox(
                    "\$1K Slip",
                    String.format("%.2f%%", shield.verdict.estimatedSlippage1000UsdPct),
                    Modifier.weight(1f),
                    highlight = if (shield.verdict.estimatedSlippage1000UsdPct > 3.0) GeckoColors.Danger else GeckoColors.SolanaMint,
                )
            }

            // Interactive 24h OHLCV Chart
            InteractiveOhlcvChart(
                points = shield.token.ohlcv,
                isPositive = shield.token.priceChange24hPct >= 0.0,
            )

            // Risk Flags Breakdown
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                shield.verdict.flags.take(4).forEach { flag ->
                    val fc = when (flag.severity) {
                        "danger" -> GeckoColors.Danger
                        "warn" -> GeckoColors.Caution
                        else -> GeckoColors.SolanaMint
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(fc.copy(alpha = 0.09f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (flag.severity == "info") Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = fc,
                            modifier = Modifier.size(16.dp),
                        )
                        Column {
                            Text(flag.label, color = GeckoColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(flag.detail, color = GeckoColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            // Action Buttons: Real Seeker Connect Sign & Pay + Watch Alert
            val canPaySol = shield.recipient != null &&
                shield.resolvedKind != "TOKEN_MINT" &&
                shield.splTokenMint == null

            if (canPaySol) {
                if (connectedWallet == null) {
                    Button(
                        onClick = onConnectWallet,
                        enabled = !isWalletBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GeckoColors.SolanaViolet),
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text("Connect Seeker Wallet to Pay", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onSignAndPay,
                        enabled = !isWalletBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (shield.verdict.level == RiskLevel.HIGH_RISK) GeckoColors.Danger else GeckoColors.SolanaMint
                        ),
                    ) {
                        if (isWalletBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = GeckoColors.Obsidian)
                        } else {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = GeckoColors.Obsidian)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Sign & Pay ${shield.amount ?: 0.01} SOL (${shield.cluster.label})",
                                color = GeckoColors.Obsidian,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onAddAlert,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = GeckoColors.GeckoGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Watch Alert", color = GeckoColors.TextPrimary, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onRescan,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = GeckoColors.SolanaMint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Another", color = GeckoColors.TextPrimary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun MetricMiniBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Color = GeckoColors.TextPrimary,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(GeckoColors.Obsidian)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, color = GeckoColors.TextMuted, fontSize = 10.sp)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = highlight,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraQrPreview(
    torchEnabled: Boolean,
    onQrDetected: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient() }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var lastDecoded by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { scanner.close() }
            executor.shutdown()
        }
    }

    cameraRef?.cameraControl?.enableTorch(torchEnabled)

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { imageProxy ->
                    val mediaImg = imageProxy.image
                    if (mediaImg != null) {
                        val img = InputImage.fromMediaImage(mediaImg, imageProxy.imageInfo.rotationDegrees)
                        scanner.process(img)
                            .addOnSuccessListener { barcodes ->
                                val raw = barcodes.firstNotNullOfOrNull { it.rawValue }
                                if (!raw.isNullOrBlank() && raw != lastDecoded) {
                                    lastDecoded = raw
                                    onQrDetected(raw)
                                }
                            }
                            .addOnCompleteListener { imageProxy.close() }
                    } else {
                        imageProxy.close()
                    }
                }
                runCatching {
                    provider.unbindAll()
                    cameraRef = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                    cameraRef?.cameraControl?.enableTorch(torchEnabled)
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
        update = {
            cameraRef?.cameraControl?.enableTorch(torchEnabled)
        },
    )
}
