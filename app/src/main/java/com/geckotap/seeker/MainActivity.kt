package com.geckotap.seeker

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geckotap.seeker.hardware.HapticsAndNfc
import com.geckotap.seeker.ui.screens.AlertsScreen
import com.geckotap.seeker.ui.screens.RadarScreen
import com.geckotap.seeker.ui.screens.ScanAndTapScreen
import com.geckotap.seeker.ui.screens.WalletScreen
import com.geckotap.seeker.ui.theme.GeckoColors
import com.geckotap.seeker.ui.theme.GeckoTapTheme
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null
    private val cameraGranted = mutableStateOf(false)

    private val cameraPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraGranted.value = granted
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* handled smoothly */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        cameraGranted.value = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

        handleIncomingIntent(intent)

        setContent {
            GeckoTapTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val hasCamera by cameraGranted

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = GeckoColors.Obsidian,
                    bottomBar = {
                        NavigationBar(
                            containerColor = GeckoColors.SurfaceCard,
                        ) {
                            val tabs = listOf(
                                NavTab("Scan & Tap", Icons.Rounded.QrCodeScanner),
                                NavTab("Radar", Icons.Rounded.Radar),
                                NavTab("Wallet", Icons.Rounded.AccountBalanceWallet),
                                NavTab("Sentinel", Icons.Rounded.NotificationsActive),
                            )
                            tabs.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = state.selectedTab == idx,
                                    onClick = { viewModel.selectTab(idx) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = {
                                        Text(
                                            tab.label,
                                            fontSize = 11.sp,
                                            fontWeight = if (state.selectedTab == idx) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = GeckoColors.Obsidian,
                                        selectedTextColor = GeckoColors.SolanaMint,
                                        indicatorColor = GeckoColors.SolanaMint,
                                        unselectedIconColor = GeckoColors.TextMuted,
                                        unselectedTextColor = GeckoColors.TextMuted,
                                    ),
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        when (state.selectedTab) {
                            0 -> ScanAndTapScreen(
                                state = state,
                                hasCameraPermission = hasCamera,
                                nfcAvailable = nfcAdapter != null,
                                nfcEnabled = nfcAdapter?.isEnabled == true,
                                onRequestCameraPermission = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                                onInspectPayload = { viewModel.inspectScannedPayload(it) },
                                onClearShield = { viewModel.clearShieldResult() },
                                onSignAndPay = { shield -> viewModel.signAndPaySolanaPay(this@MainActivity, shield) },
                                onConnectWallet = { viewModel.connectWallet(this@MainActivity) },
                                onAddAlertFromToken = { m, s, p -> viewModel.addQuickWatchAlert(m, s, p) },
                                onSimulateRiskyLongTail = { viewModel.simulateRiskyLongTailScan() },
                            )
                            1 -> RadarScreen(
                                state = state,
                                onSelectTab = { viewModel.updateRadarFilter(tab = it) },
                                onSelectDex = { viewModel.updateRadarFilter(dex = it) },
                                onSelectMinLiquidity = { viewModel.updateRadarFilter(minLiquidity = it) },
                                onSearchChange = { viewModel.updateRadarFilter(search = it) },
                                onRefresh = { viewModel.refreshPulseAndRadar() },
                                onInspectPool = { pool -> viewModel.inspectTokenMint(pool.baseTokenAddress) },
                                onDismissTokenDetail = { viewModel.dismissTokenDetail() },
                                onAddAlert = { m, s, p -> viewModel.addQuickWatchAlert(m, s, p) },
                            )
                            2 -> WalletScreen(
                                state = state,
                                walletAvailability = viewModel.walletAvailability(),
                                onConnect = { viewModel.connectWallet(this@MainActivity) },
                                onDisconnect = { viewModel.disconnectWallet() },
                                onSignProof = { viewModel.signProofOfOwnership(this@MainActivity) },
                                onRefreshPortfolio = { viewModel.refreshPortfolio() },
                                onSwitchCluster = { viewModel.switchCluster(it) },
                                onSaveProxyUrl = { viewModel.saveProxyUrl(it) },
                                onArmNfcWrite = { viewModel.armNfcWrite(it) },
                                onCancelNfcWrite = { viewModel.cancelNfcWrite() },
                                onInspectMint = { mint ->
                                    viewModel.selectTab(1)
                                    viewModel.inspectTokenMint(mint)
                                },
                            )
                            3 -> AlertsScreen(
                                state = state,
                                onAddAlert = { m, s, c, t -> viewModel.addAlert(m, s, c, t) },
                                onDeleteAlert = { viewModel.deleteAlert(it) },
                                onRunSentinelNow = { viewModel.runSentinelCheckNow() },
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                            )
                        }
                    }
                }

                SeekerConnectDialogs(viewModel.dialogs)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val adapter = nfcAdapter ?: return
        if (!adapter.isEnabled) return
        val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, flags)
        runCatching { adapter.enableForegroundDispatch(this, pendingIntent, null, null) }
    }

    override fun onPause() {
        super.onPause()
        runCatching { nfcAdapter?.disableForegroundDispatch(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        // If user armed "Write to NFC Tag", write the Solana Pay URI onto the tapped tag!
        if (viewModel.uiState.value.pendingNfcWriteUri != null) {
            val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
            }
            if (tag != null) {
                viewModel.handleNfcTagForWrite(tag)
                return
            }
        }
        // Otherwise check if an NFC tag or solana: deep link delivered a Solana Pay URI
        val payload = HapticsAndNfc.extractNfcPayload(intent)
        if (!payload.isNullOrBlank()) {
            viewModel.inspectScannedPayload(payload)
        }
    }
}

private data class NavTab(val label: String, val icon: ImageVector)
