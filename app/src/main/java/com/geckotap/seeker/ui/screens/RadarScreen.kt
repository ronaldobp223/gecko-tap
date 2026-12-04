package com.geckotap.seeker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geckotap.seeker.GeckoUiState
import com.geckotap.seeker.data.PoolItem
import com.geckotap.seeker.ui.components.CoinGeckoAttributionFooter
import com.geckotap.seeker.ui.components.Formatters
import com.geckotap.seeker.ui.components.InteractiveOhlcvChart
import com.geckotap.seeker.ui.components.RiskShieldPill
import com.geckotap.seeker.ui.theme.GeckoColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarScreen(
    state: GeckoUiState,
    onSelectTab: (String) -> Unit,
    onSelectDex: (String) -> Unit,
    onSelectMinLiquidity: (Long) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onInspectPool: (PoolItem) -> Unit,
    onDismissTokenDetail: () -> Unit,
    onAddAlert: (mint: String, symbol: String, price: Double) -> Unit,
) {
    var searchDraft by remember { mutableStateOf(state.radarSearch) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header + Live SOL Ticker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Long-Tail Radar",
                    color = GeckoColors.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "CoinGecko Onchain Solana DEX Telemetry",
                    color = GeckoColors.TextSecondary,
                    fontSize = 12.sp,
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = GeckoColors.SolanaMint)
            }
        }

        // Live SOL Market Pulse Strip
        state.pulse?.let { pulse ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = GeckoColors.SurfaceCard,
                border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("SOL / USD • VND", color = GeckoColors.TextMuted, fontSize = 10.sp)
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = Formatters.usd(pulse.solPriceUsd),
                                color = GeckoColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = Formatters.vnd(pulse.solPriceVnd),
                                color = GeckoColors.TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = (if (pulse.solChange24hPct >= 0) GeckoColors.SolanaMint else GeckoColors.Danger).copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = Formatters.pct(pulse.solChange24hPct),
                            color = if (pulse.solChange24hPct >= 0) GeckoColors.SolanaMint else GeckoColors.Danger,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // Feed Tabs: Trending | New Pools | Megafilter (Analyst Pro)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("trending" to "Trending", "new" to "New Pools", "megafilter" to "Megafilter").forEach { (id, label) ->
                val selected = state.radarTab == id
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectTab(id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) GeckoColors.SolanaMint else GeckoColors.SurfaceCard,
                    border = BorderStroke(1.dp, if (selected) GeckoColors.SolanaMint else GeckoColors.BorderSubtle),
                ) {
                    Box(modifier = Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (selected) GeckoColors.Obsidian else GeckoColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // DEX & Liquidity Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("all" to "All DEXs", "raydium" to "Raydium", "orca" to "Orca", "meteora" to "Meteora", "pump" to "PumpSwap").forEach { (id, label) ->
                FilterPill(label = label, selected = state.radarDex == id) { onSelectDex(id) }
            }
            FilterPill(label = "Liq ≥ \$50K", selected = state.radarMinLiquidity == 50_000L) {
                onSelectMinLiquidity(if (state.radarMinLiquidity == 50_000L) 0L else 50_000L)
            }
            FilterPill(label = "Liq ≥ \$250K", selected = state.radarMinLiquidity == 250_000L) {
                onSelectMinLiquidity(if (state.radarMinLiquidity == 250_000L) 0L else 250_000L)
            }
        }

        // Search input
        OutlinedTextField(
            value = searchDraft,
            onValueChange = {
                searchDraft = it
                onSearchChange(it)
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = GeckoColors.TextMuted) },
            placeholder = { Text("Filter symbol, mint, or DEX…", color = GeckoColors.TextMuted, fontSize = 12.sp) },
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

        if (state.isRadarLoading && state.radarPools.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = GeckoColors.SolanaMint)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.radarPools, key = { "${it.poolAddress}_${it.baseTokenAddress}" }) { pool ->
                    PoolRadarCard(pool = pool, onClick = { onInspectPool(pool) })
                }
                item {
                    CoinGeckoAttributionFooter(transportLabel = state.transportLabel)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    // Modal Bottom Sheet: Full CoinGecko Token Inspector + OHLCV Chart
    if (state.inspectedToken != null || state.isTokenDetailLoading) {
        ModalBottomSheet(
            onDismissRequest = onDismissTokenDetail,
            containerColor = GeckoColors.SurfaceCard,
        ) {
            if (state.isTokenDetailLoading && state.inspectedToken == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = GeckoColors.SolanaMint)
                }
            } else {
                state.inspectedToken?.let { tok ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${tok.name} (${tok.symbol})",
                                    color = GeckoColors.TextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = Formatters.shortAddr(tok.mint),
                                    color = GeckoColors.TextMuted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            RiskShieldPill(level = tok.risk.level, score = tok.risk.score)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column {
                                Text(
                                    text = Formatters.usd(tok.priceUsd),
                                    color = GeckoColors.TextPrimary,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                )
                                Text(
                                    text = Formatters.vnd(tok.priceVnd),
                                    color = GeckoColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            Text(
                                text = Formatters.pct(tok.priceChange24hPct),
                                color = if (tok.priceChange24hPct >= 0) GeckoColors.SolanaMint else GeckoColors.Danger,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                        }

                        InteractiveOhlcvChart(
                            points = tok.ohlcv,
                            isPositive = tok.priceChange24hPct >= 0.0,
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("Liquidity", Formatters.compactUsd(tok.liquidityUsd), Modifier.weight(1f))
                            StatTile("24h Vol", Formatters.compactUsd(tok.volume24hUsd), Modifier.weight(1f))
                            StatTile("FDV", tok.fdvUsd?.let { Formatters.compactUsd(it) } ?: "—", Modifier.weight(1f))
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("Slip \$100", String.format("%.2f%%", tok.risk.estimatedSlippage100UsdPct), Modifier.weight(1f))
                            StatTile("Slip \$1K", String.format("%.2f%%", tok.risk.estimatedSlippage1000UsdPct), Modifier.weight(1f))
                            StatTile("Buys/Sells", "${tok.buys24h}/${tok.sells24h}", Modifier.weight(1f))
                        }

                        OutlinedButton(
                            onClick = {
                                onAddAlert(tok.mint, tok.symbol, tok.priceUsd)
                                onDismissTokenDetail()
                            },
                            modifier = Modifier.fillMaxWidth().height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, GeckoColors.SolanaMint),
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = GeckoColors.SolanaMint)
                            Spacer(Modifier.width(8.dp))
                            Text("Watch ${tok.symbol} in Background Sentinel", color = GeckoColors.SolanaMint, fontWeight = FontWeight.Bold)
                        }

                        CoinGeckoAttributionFooter(transportLabel = tok.source)
                        Spacer(Modifier.height(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) GeckoColors.SolanaViolet.copy(alpha = 0.25f) else GeckoColors.SurfaceCard,
        border = BorderStroke(1.dp, if (selected) GeckoColors.SolanaViolet else GeckoColors.BorderSubtle),
    ) {
        Text(
            text = label,
            color = if (selected) GeckoColors.TextPrimary else GeckoColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun PoolRadarCard(pool: PoolItem, onClick: () -> Unit) {
    val chgColor = if (pool.priceChange24hPct >= 0) GeckoColors.SolanaMint else GeckoColors.Danger
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = GeckoColors.SurfaceCard,
        border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pool.name,
                        color = GeckoColors.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${pool.dex} • ${Formatters.shortAddr(pool.baseTokenAddress)}",
                        color = GeckoColors.TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                RiskShieldPill(level = pool.risk.level, score = pool.risk.score)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = Formatters.usd(pool.priceUsd),
                    color = GeckoColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "1h ${Formatters.pct(pool.priceChange1hPct)}",
                        color = if (pool.priceChange1hPct >= 0) GeckoColors.SolanaMint else GeckoColors.Danger,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = "24h ${Formatters.pct(pool.priceChange24hPct)}",
                        color = chgColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Liq ${Formatters.compactUsd(pool.liquidityUsd)}", color = GeckoColors.TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text("Vol 24h ${Formatters.compactUsd(pool.volume24hUsd)}", color = GeckoColors.TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = GeckoColors.TextMuted, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("${pool.buys24h}B/${pool.sells24h}S", color = GeckoColors.TextMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(GeckoColors.Obsidian)
            .padding(10.dp),
    ) {
        Text(label, color = GeckoColors.TextMuted, fontSize = 10.sp)
        Spacer(Modifier.height(2.dp))
        Text(value, color = GeckoColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}
