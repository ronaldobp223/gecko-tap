package com.geckotap.seeker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geckotap.seeker.GeckoUiState
import com.geckotap.seeker.data.SolanaCluster
import com.geckotap.seeker.hardware.HapticsAndNfc
import com.geckotap.seeker.ui.components.CoinGeckoAttributionFooter
import com.geckotap.seeker.ui.components.Formatters
import com.geckotap.seeker.ui.components.RiskShieldPill
import com.geckotap.seeker.ui.theme.GeckoColors
import com.solanamobile.seekerconnect.WalletAvailability
import com.solanamobile.seekerconnect.compose.SeekerConnectButton

@Composable
fun WalletScreen(
    state: GeckoUiState,
    walletAvailability: WalletAvailability,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSignProof: () -> Unit,
    onRefreshPortfolio: () -> Unit,
    onSwitchCluster: (SolanaCluster) -> Unit,
    onSaveProxyUrl: (String) -> Unit,
    onArmNfcWrite: (String) -> Unit,
    onCancelNfcWrite: () -> Unit,
    onInspectMint: (String) -> Unit,
) {
    var showReceiveDialog by remember { mutableStateOf(false) }
    var receiveAmount by remember { mutableStateOf("0.05") }
    var receiveLabel by remember { mutableStateOf("GeckoTap Pay") }
    var proxyUrlDraft by remember(state.proxyUrl) { mutableStateOf(state.proxyUrl) }
    val isSeekerHw = remember { HapticsAndNfc.isSeekerHardware() }
    val hwLabel = remember { HapticsAndNfc.deviceHardwareLabel() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Seeker Wallet", color = GeckoColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Seeker Connect / MWA + CoinGecko Portfolio", color = GeckoColors.TextSecondary, fontSize = 12.sp)
            }
            if (state.walletAddress != null) {
                IconButton(onClick = onRefreshPortfolio) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = GeckoColors.SolanaMint)
                }
            }
        }

        // Device & Seeker Hardware / MWA Capability Banner
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = GeckoColors.SurfaceCard,
            border = BorderStroke(
                1.dp,
                if (isSeekerHw || state.portfolio?.hasSeekerGenesisToken == true) {
                    GeckoColors.SolanaMint.copy(alpha = 0.55f)
                } else {
                    GeckoColors.BorderSubtle
                },
            ),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isSeekerHw) Icons.Rounded.Verified else Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    tint = if (isSeekerHw) GeckoColors.SolanaMint else GeckoColors.SolanaViolet,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isSeekerHw) "Solana Seeker Certified Device" else "Android Device: $hwLabel",
                        color = GeckoColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when (walletAvailability) {
                            WalletAvailability.CERTIFIED -> "Seed Vault / Seeker Connect Certified Wallet Ready"
                            WalletAvailability.OTHER -> "Mobile Wallet Adapter (Phantom / Solflare / Fake Wallet) Ready"
                            WalletAvailability.NONE -> "Install Phantom, Solflare, or Solana Fake Wallet to sign"
                        },
                        color = GeckoColors.TextSecondary,
                        fontSize = 11.sp,
                    )
                }
            }
        }

        // Network Cluster Switcher (Devnet vs Mainnet)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SolanaCluster.entries.forEach { c ->
                val selected = state.cluster == c
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSwitchCluster(c) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) GeckoColors.SolanaViolet else GeckoColors.SurfaceCard,
                    border = BorderStroke(1.dp, if (selected) GeckoColors.SolanaViolet else GeckoColors.BorderSubtle),
                ) {
                    Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (c == SolanaCluster.DEVNET) "Devnet (Safe Test)" else "Mainnet-Beta",
                            color = if (selected) Color.White else GeckoColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Wallet Connection Card
        if (state.walletAddress == null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = GeckoColors.SurfaceCard,
                border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = GeckoColors.SolanaMint,
                        modifier = Modifier.size(40.dp),
                    )
                    Text(
                        text = "Connect via Seeker Connect",
                        color = GeckoColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Works with Seed Vault on Solana Seeker, Phantom, Solflare, or Solana Mobile Fake Wallet.",
                        color = GeckoColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                    SeekerConnectButton(
                        onClick = onConnect,
                        enabled = !state.isWalletBusy,
                    )
                }
            }
        } else {
            // Connected Portfolio Net Worth Card
            val portfolio = state.portfolio
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = GeckoColors.SurfaceCard,
                border = BorderStroke(1.dp, GeckoColors.SolanaMint.copy(alpha = 0.4f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = Formatters.shortAddr(state.walletAddress),
                            color = GeckoColors.SolanaMint,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (portfolio?.hasSeekerGenesisToken == true) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = GeckoColors.SolanaMint.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        "SGT VERIFIED",
                                        color = GeckoColors.SolanaMint,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            if ((portfolio?.skrBalance ?: 0.0) > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = GeckoColors.SolanaViolet.copy(alpha = 0.25f),
                                ) {
                                    Text(
                                        "SKR ${String.format("%.1f", portfolio?.skrBalance ?: 0.0)}",
                                        color = Color(0xFFD8B4FE),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (state.isPortfolioLoading && portfolio == null) {
                        CircularProgressIndicator(color = GeckoColors.SolanaMint, modifier = Modifier.size(24.dp))
                    } else if (portfolio != null) {
                        Text(
                            text = Formatters.usd(portfolio.totalNetWorthUsd),
                            color = GeckoColors.TextPrimary,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                        Text(
                            text = "≈ ${Formatters.vnd(portfolio.totalNetWorthVnd)} • ${String.format("%.4f SOL", portfolio.solBalance)}",
                            color = GeckoColors.TextSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSignProof,
                            enabled = !state.isWalletBusy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = GeckoColors.SolanaMint),
                        ) {
                            Icon(Icons.Rounded.Draw, contentDescription = null, tint = GeckoColors.Obsidian, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Sign Proof", color = GeckoColors.Obsidian, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { showReceiveDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GeckoColors.SolanaViolet),
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = Color(0xFFD8B4FE), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Pay QR / NFC", color = GeckoColors.TextPrimary, fontSize = 12.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = onDisconnect,
                        enabled = !state.isWalletBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
                    ) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = GeckoColors.TextMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Disconnect Wallet", color = GeckoColors.TextSecondary, fontSize = 12.sp)
                    }
                }
            }

            state.walletStatusMessage?.let { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = GeckoColors.SolanaMint.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, GeckoColors.SolanaMint.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GeckoColors.SolanaMint, modifier = Modifier.size(18.dp))
                        Text(msg, color = GeckoColors.TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            // SPL Token Holdings with CoinGecko Risk Badges
            portfolio?.tokens?.takeIf { it.isNotEmpty() }?.let { holdings ->
                Text("SPL Holdings (${holdings.size})", color = GeckoColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                holdings.forEach { tok ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInspectMint(tok.mint) },
                        shape = RoundedCornerShape(14.dp),
                        color = GeckoColors.SurfaceCard,
                        border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tok.symbol, color = GeckoColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    text = "${String.format("%.4f", tok.uiAmount)} • ${Formatters.usd(tok.usdValue)}",
                                    color = GeckoColors.TextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            RiskShieldPill(level = tok.riskLevel, score = tok.riskScore)
                        }
                    }
                }
            }
        }

        // Backend Proxy Configuration (Zero API Keys in APK!)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = GeckoColors.SurfaceCard,
            border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CoinGecko Backend Proxy URL", color = GeckoColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    "CoinGecko Pro/Analyst API keys stay strictly on your backend proxy — never bundled in the APK.",
                    color = GeckoColors.TextSecondary,
                    fontSize = 11.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = proxyUrlDraft,
                        onValueChange = { proxyUrlDraft = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GeckoColors.SolanaMint,
                            unfocusedBorderColor = GeckoColors.BorderSubtle,
                            focusedTextColor = GeckoColors.TextPrimary,
                            unfocusedTextColor = GeckoColors.TextPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Button(
                        onClick = { onSaveProxyUrl(proxyUrlDraft) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GeckoColors.SolanaMint),
                        modifier = Modifier.height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save", tint = GeckoColors.Obsidian)
                    }
                }
            }
        }

        CoinGeckoAttributionFooter(transportLabel = state.transportLabel)
        Spacer(Modifier.height(12.dp))
    }

    // Receive Solana Pay QR & NFC Writer Dialog
    if (showReceiveDialog && state.walletAddress != null) {
        val uri = buildString {
            append("solana:").append(state.walletAddress)
            val amt = receiveAmount.toDoubleOrNull()
            if (amt != null && amt > 0.0) append("?amount=$amt&label=${java.net.URLEncoder.encode(receiveLabel, "UTF-8")}&memo=GeckoTap-Seeker")
        }
        val qrBitmap = remember(uri) { HapticsAndNfc.generateQrBitmap(uri, 480) }

        AlertDialog(
            onDismissRequest = {
                onCancelNfcWrite()
                showReceiveDialog = false
            },
            containerColor = GeckoColors.SurfaceCard,
            title = { Text("Receive via Solana Pay QR / NFC", color = GeckoColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = receiveAmount,
                        onValueChange = { receiveAmount = it },
                        label = { Text("SOL Amount") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = GeckoColors.TextPrimary,
                            unfocusedTextColor = GeckoColors.TextPrimary,
                            focusedBorderColor = GeckoColors.SolanaMint,
                        ),
                    )
                    qrBitmap?.let { bmp ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .padding(10.dp),
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Solana Pay QR",
                                modifier = Modifier.size(210.dp),
                            )
                        }
                    }
                    Button(
                        onClick = { onArmNfcWrite(uri) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = GeckoColors.SolanaViolet),
                    ) {
                        Icon(Icons.Rounded.Nfc, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (state.pendingNfcWriteUri != null) "Hold Blank NFC Tag Now…" else "Write to NFC Tag",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    state.nfcWriteStatus?.let { st ->
                        Text(st, color = GeckoColors.SolanaMint, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCancelNfcWrite()
                    showReceiveDialog = false
                }) {
                    Text("Done", color = GeckoColors.SolanaMint)
                }
            },
        )
    }
}
