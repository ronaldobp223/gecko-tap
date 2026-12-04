package com.geckotap.seeker

import android.app.Application
import android.nfc.Tag
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.funkatronics.encoders.Base58
import com.geckotap.seeker.data.AlertCondition
import com.geckotap.seeker.data.GeckoTapApi
import com.geckotap.seeker.data.MarketPulse
import com.geckotap.seeker.data.PoolItem
import com.geckotap.seeker.data.PreferencesStore
import com.geckotap.seeker.data.PriceAlert
import com.geckotap.seeker.data.RiskLevel
import com.geckotap.seeker.data.ShieldInspection
import com.geckotap.seeker.data.SolanaCluster
import com.geckotap.seeker.data.SolanaTxBuilder
import com.geckotap.seeker.data.TokenDetail
import com.geckotap.seeker.data.WalletPortfolio
import com.geckotap.seeker.hardware.HapticsAndNfc
import com.geckotap.seeker.widget.GeckoPulseWidgetProvider
import com.geckotap.seeker.worker.AlertSentinelWorker
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.SeekerSignAndSendOptions
import com.solanamobile.seekerconnect.WalletAvailability
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class TxBanner(
    val title: String,
    val detail: String,
    val explorerUrl: String? = null,
)

data class GeckoUiState(
    val selectedTab: Int = 0,
    val cluster: SolanaCluster = SolanaCluster.DEVNET,
    val proxyUrl: String = "",
    val transportLabel: String = "Backend Proxy",
    // Wallet
    val walletAddress: String? = null,
    val isWalletBusy: Boolean = false,
    val walletStatusMessage: String? = null,
    val portfolio: WalletPortfolio? = null,
    val isPortfolioLoading: Boolean = false,
    // Scan & Shield
    val isShieldLoading: Boolean = false,
    val shieldResult: ShieldInspection? = null,
    val txBanner: TxBanner? = null,
    val pendingNfcWriteUri: String? = null,
    val nfcWriteStatus: String? = null,
    // Radar
    val pulse: MarketPulse? = null,
    val radarTab: String = "trending",
    val radarDex: String = "all",
    val radarMinLiquidity: Long = 0L,
    val radarSearch: String = "",
    val radarPools: List<PoolItem> = emptyList(),
    val isRadarLoading: Boolean = false,
    val inspectedToken: TokenDetail? = null,
    val isTokenDetailLoading: Boolean = false,
    // Alerts
    val alerts: List<PriceAlert> = emptyList(),
    val sentinelStatus: String? = null,
    // Global error
    val errorMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()

    private val store = PreferencesStore(application)
    private val api = GeckoTapApi(store)
    private var authJob: Job? = null

    private var seekerConnect: SeekerConnect<ComponentActivity> = createSeekerConnect(store.getCluster())

    private val _uiState = MutableStateFlow(
        GeckoUiState(
            cluster = store.getCluster(),
            proxyUrl = store.getProxyBaseUrl(),
            alerts = store.getAlerts(),
        )
    )
    val uiState: StateFlow<GeckoUiState> = _uiState.asStateFlow()

    init {
        bindSeekerAuth()
        AlertSentinelWorker.schedulePeriodic(application)
        refreshPulseAndRadar()
    }

    private fun createSeekerConnect(cluster: SolanaCluster): SeekerConnect<ComponentActivity> {
        val app = getApplication<Application>()
        return SeekerConnect(
            SeekerConnectConfig(
                identity = DappIdentity("GeckoTap", "https://geckotap.app", "favicon.ico"),
                chain = cluster.chainId,
            ),
            MwaSeekerLink(app),
            SharedPreferencesAuthorizationCache(app),
            dialogs,
        )
    }

    private fun bindSeekerAuth() {
        authJob?.cancel()
        authJob = seekerConnect.authorization
            .onEach { auth ->
                val addr = auth?.accounts?.firstOrNull()?.address
                _uiState.update { it.copy(walletAddress = addr) }
                if (addr != null) {
                    refreshPortfolio(addr)
                } else {
                    _uiState.update { it.copy(portfolio = null) }
                }
            }
            .launchIn(viewModelScope)
        viewModelScope.launch { seekerConnect.restore() }
    }

    fun walletAvailability(): WalletAvailability = seekerConnect.walletAvailability()

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index, errorMessage = null) }
    }

    fun switchCluster(cluster: SolanaCluster) {
        if (_uiState.value.cluster == cluster) return
        store.setCluster(cluster)
        _uiState.update { it.copy(cluster = cluster, walletStatusMessage = "Switched to ${cluster.label}") }
        seekerConnect = createSeekerConnect(cluster)
        bindSeekerAuth()
        _uiState.value.walletAddress?.let { refreshPortfolio(it) }
    }

    fun saveProxyUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isEmpty()) return
        store.setProxyBaseUrl(clean)
        _uiState.update { it.copy(proxyUrl = clean, walletStatusMessage = "Proxy URL saved: $clean") }
        refreshPulseAndRadar()
    }

    // ---- Seeker Connect / MWA Wallet Operations ----

    fun connectWallet(host: ComponentActivity) = host.lifecycleScope.launch {
        _uiState.update { it.copy(isWalletBusy = true, errorMessage = null, walletStatusMessage = null) }
        try {
            seekerConnect.connect(host)
            HapticsAndNfc.triggerShieldHaptic(host, RiskLevel.SAFE)
            _uiState.update { it.copy(walletStatusMessage = "Connected via Seeker Connect (${it.cluster.label})") }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(errorMessage = "Wallet connect failed: ${e.code}") }
        } finally {
            _uiState.update { it.copy(isWalletBusy = false) }
        }
    }

    fun disconnectWallet() = viewModelScope.launch {
        _uiState.update { it.copy(isWalletBusy = true, errorMessage = null) }
        try {
            seekerConnect.disconnect()
            _uiState.update { it.copy(walletAddress = null, portfolio = null, walletStatusMessage = "Wallet disconnected") }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(errorMessage = "Disconnect failed: ${e.code}") }
        } finally {
            _uiState.update { it.copy(isWalletBusy = false) }
        }
    }

    fun signProofOfOwnership(host: ComponentActivity) = host.lifecycleScope.launch {
        val address = _uiState.value.walletAddress ?: return@launch
        _uiState.update { it.copy(isWalletBusy = true, errorMessage = null) }
        try {
            val payload = "GeckoTap Seeker Verification\nWallet: $address\nCluster: ${_uiState.value.cluster.apiValue}\nTimestamp: ${System.currentTimeMillis()}"
            val sig = seekerConnect
                .signMessages(host, listOf(address), listOf(payload.encodeToByteArray()))
                .single()
            HapticsAndNfc.triggerShieldHaptic(host, RiskLevel.SAFE)
            _uiState.update {
                it.copy(walletStatusMessage = "Signed SIWS proof:\n${Base58.encodeToString(sig).take(36)}…")
            }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(errorMessage = "Sign message failed: ${e.code}") }
        } finally {
            _uiState.update { it.copy(isWalletBusy = false) }
        }
    }

    fun signAndPaySolanaPay(host: ComponentActivity, shield: ShieldInspection) = host.lifecycleScope.launch {
        val fromAddr = _uiState.value.walletAddress ?: run {
            connectWallet(host)
            return@launch
        }
        val recipient = shield.recipient ?: return@launch
        val solAmount = shield.amount ?: 0.01

        _uiState.update { it.copy(isWalletBusy = true, errorMessage = null, txBanner = null) }
        try {
            val bh = api.fetchLatestBlockhash(shield.cluster)
            val txBytes = SolanaTxBuilder.buildSolTransferTransaction(
                fromPubkeyBase58 = fromAddr,
                toPubkeyBase58 = recipient,
                lamports = SolanaTxBuilder.solToLamports(solAmount),
                recentBlockhashBase58 = bh.blockhash,
                memo = shield.memo ?: "GeckoTap-Shield-${shield.verdict.score}",
            )
            val sigBytes = seekerConnect.signAndSendTransactions(
                host,
                listOf(txBytes),
                SeekerSignAndSendOptions(
                    minContextSlot = bh.minContextSlot.takeIf { it > 0 },
                    commitment = "confirmed",
                ),
            ).single()

            val sigBase58 = Base58.encodeToString(sigBytes)
            val explorer = if (shield.cluster == SolanaCluster.DEVNET) {
                "https://solscan.io/tx/$sigBase58?cluster=devnet"
            } else {
                "https://solscan.io/tx/$sigBase58"
            }
            HapticsAndNfc.triggerShieldHaptic(host, RiskLevel.SAFE)
            _uiState.update {
                it.copy(
                    txBanner = TxBanner(
                        title = "Payment Broadcast on Solana ${shield.cluster.label}!",
                        detail = "Tx: ${sigBase58.take(18)}…${sigBase58.takeLast(8)}",
                        explorerUrl = explorer,
                    ),
                )
            }
            refreshPortfolio(fromAddr)
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(errorMessage = "Wallet signing cancelled/failed: ${e.code}") }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Transaction failed: ${e.message}") }
        } finally {
            _uiState.update { it.copy(isWalletBusy = false) }
        }
    }

    // ---- Camera QR & NFC Pre-Sign Shield ----

    fun inspectScannedPayload(rawPayload: String) = viewModelScope.launch {
        _uiState.update {
            it.copy(
                selectedTab = 0,
                isShieldLoading = true,
                shieldResult = null,
                errorMessage = null,
                txBanner = null,
            )
        }
        try {
            val res = api.inspectShield(rawPayload, _uiState.value.cluster)
            HapticsAndNfc.triggerShieldHaptic(getApplication(), res.verdict.level)
            _uiState.update {
                it.copy(
                    shieldResult = res,
                    transportLabel = api.lastTransportLabel,
                )
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Shield scan failed: ${e.message}") }
        } finally {
            _uiState.update { it.copy(isShieldLoading = false) }
        }
    }

    fun simulateRiskyLongTailScan() = viewModelScope.launch {
        _uiState.update { it.copy(isShieldLoading = true, errorMessage = null) }
        try {
            val (newPools, _) = api.fetchRadar(tab = "new", sort = "trending")
            val candidate = newPools.minByOrNull { it.risk.score } ?: newPools.firstOrNull()
            if (candidate != null && candidate.baseTokenAddress.isNotBlank()) {
                inspectScannedPayload(candidate.baseTokenAddress)
            } else {
                inspectScannedPayload("DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263")
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(isShieldLoading = false, errorMessage = "Could not load live long-tail pool: ${e.message}") }
        }
    }

    fun clearShieldResult() {
        _uiState.update { it.copy(shieldResult = null, txBanner = null, errorMessage = null) }
    }

    fun armNfcWrite(uri: String) {
        _uiState.update { it.copy(pendingNfcWriteUri = uri, nfcWriteStatus = "Hold an NDEF NFC tag to the back of your phone…") }
    }

    fun cancelNfcWrite() {
        _uiState.update { it.copy(pendingNfcWriteUri = null, nfcWriteStatus = null) }
    }

    fun handleNfcTagForWrite(tag: Tag) {
        val uri = _uiState.value.pendingNfcWriteUri ?: return
        val res = HapticsAndNfc.writeSolanaPayNfcTag(tag, uri)
        res.onSuccess { msg ->
            HapticsAndNfc.triggerShieldHaptic(getApplication(), RiskLevel.SAFE)
            _uiState.update { it.copy(pendingNfcWriteUri = null, nfcWriteStatus = msg) }
        }.onFailure { err ->
            HapticsAndNfc.triggerShieldHaptic(getApplication(), RiskLevel.HIGH_RISK)
            _uiState.update { it.copy(nfcWriteStatus = "NFC write error: ${err.message}") }
        }
    }

    // ---- CoinGecko Pool Radar & Token Inspector ----

    fun refreshPulseAndRadar() = viewModelScope.launch {
        _uiState.update { it.copy(isRadarLoading = true, errorMessage = null) }
        try {
            val pulse = api.fetchPulse()
            val top = pulse.topPools.firstOrNull()
            val topLine = if (top != null) {
                "Top: ${top.baseSymbol} ${String.format("%+.1f%%", top.priceChange24hPct)} • Shield ${top.risk.score}"
            } else {
                "Solana Long-Tail Radar Active"
            }
            val clock = SimpleDateFormat("HH:mm", Locale.US).format(Date())
            store.saveWidgetSnapshot(pulse.solPriceUsd, pulse.solChange24hPct, topLine, clock)
            GeckoPulseWidgetProvider.refreshAllWidgets(getApplication())

            val s = _uiState.value
            val (pools, _) = api.fetchRadar(
                tab = s.radarTab,
                dex = s.radarDex,
                minLiquidity = s.radarMinLiquidity,
                search = s.radarSearch,
            )
            _uiState.update {
                it.copy(
                    pulse = pulse,
                    radarPools = pools,
                    transportLabel = api.lastTransportLabel,
                )
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Radar refresh failed: ${e.message}") }
        } finally {
            _uiState.update { it.copy(isRadarLoading = false) }
        }
    }

    fun updateRadarFilter(
        tab: String = _uiState.value.radarTab,
        dex: String = _uiState.value.radarDex,
        minLiquidity: Long = _uiState.value.radarMinLiquidity,
        search: String = _uiState.value.radarSearch,
    ) {
        _uiState.update {
            it.copy(radarTab = tab, radarDex = dex, radarMinLiquidity = minLiquidity, radarSearch = search)
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRadarLoading = true) }
            try {
                val (pools, _) = api.fetchRadar(tab, dex, minLiquidity, "trending", search)
                _uiState.update { it.copy(radarPools = pools, transportLabel = api.lastTransportLabel) }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message) }
            } finally {
                _uiState.update { it.copy(isRadarLoading = false) }
            }
        }
    }

    fun inspectTokenMint(mint: String) = viewModelScope.launch {
        _uiState.update { it.copy(isTokenDetailLoading = true, inspectedToken = null) }
        try {
            val detail = api.fetchTokenDetail(mint)
            HapticsAndNfc.triggerShieldHaptic(getApplication(), detail.risk.level)
            _uiState.update { it.copy(inspectedToken = detail, transportLabel = api.lastTransportLabel) }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Token inspection failed: ${e.message}") }
        } finally {
            _uiState.update { it.copy(isTokenDetailLoading = false) }
        }
    }

    fun dismissTokenDetail() {
        _uiState.update { it.copy(inspectedToken = null, isTokenDetailLoading = false) }
    }

    // ---- Wallet Portfolio ----

    fun refreshPortfolio(address: String = _uiState.value.walletAddress ?: "") = viewModelScope.launch {
        if (address.isBlank()) return@launch
        _uiState.update { it.copy(isPortfolioLoading = true) }
        try {
            val portfolio = api.fetchWalletPortfolio(address, _uiState.value.cluster)
            _uiState.update { it.copy(portfolio = portfolio, transportLabel = api.lastTransportLabel) }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Portfolio sync failed: ${e.message}") }
        } finally {
            _uiState.update { it.copy(isPortfolioLoading = false) }
        }
    }

    // ---- Background Alert Sentinel ----

    fun addAlert(mint: String, symbol: String, condition: AlertCondition, threshold: Double) {
        val next = _uiState.value.alerts + PriceAlert(
            id = UUID.randomUUID().toString().take(8),
            mint = mint,
            symbol = symbol,
            condition = condition,
            threshold = threshold,
        )
        store.saveAlerts(next)
        _uiState.update { it.copy(alerts = next, sentinelStatus = "Added alert for $symbol") }
    }

    fun addQuickWatchAlert(mint: String, symbol: String, currentPrice: Double) {
        val threshold = if (currentPrice > 0) currentPrice * 0.9 else 10.0
        addAlert(mint, symbol, AlertCondition.PRICE_BELOW, threshold)
        _uiState.update { it.copy(selectedTab = 3) }
    }

    fun deleteAlert(id: String) {
        val next = _uiState.value.alerts.filterNot { it.id == id }
        store.saveAlerts(next)
        _uiState.update { it.copy(alerts = next) }
    }

    fun runSentinelCheckNow() = viewModelScope.launch {
        _uiState.update { it.copy(sentinelStatus = "Evaluating alerts via CoinGecko proxy…") }
        try {
            val updated = api.evaluateAlerts(_uiState.value.alerts)
            store.saveAlerts(updated)
            val triggered = updated.filter { !it.lastTriggeredReason.isNullOrBlank() }
            if (triggered.isNotEmpty()) {
                AlertSentinelWorker.postAlertNotification(
                    getApplication(),
                    title = "GeckoTap Sentinel (${triggered.size} Alert${if (triggered.size > 1) "s" else ""})",
                    body = triggered.joinToString("\n") { "• ${it.lastTriggeredReason}" },
                )
                HapticsAndNfc.triggerShieldHaptic(getApplication(), RiskLevel.CAUTION)
            }
            _uiState.update {
                it.copy(
                    alerts = updated,
                    sentinelStatus = if (triggered.isEmpty()) {
                        "Checked ${updated.size} alerts against live CoinGecko prices — all clear."
                    } else {
                        "${triggered.size} alert(s) triggered & notification dispatched!"
                    },
                )
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(sentinelStatus = "Sentinel check error: ${e.message}") }
        }
    }
}
