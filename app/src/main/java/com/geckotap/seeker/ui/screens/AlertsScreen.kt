package com.geckotap.seeker.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geckotap.seeker.GeckoUiState
import com.geckotap.seeker.data.AlertCondition
import com.geckotap.seeker.ui.components.CoinGeckoAttributionFooter
import com.geckotap.seeker.ui.components.Formatters
import com.geckotap.seeker.ui.theme.GeckoColors
import com.geckotap.seeker.widget.GeckoPulseWidgetProvider

@Composable
fun AlertsScreen(
    state: GeckoUiState,
    onAddAlert: (mint: String, symbol: String, condition: AlertCondition, threshold: Double) -> Unit,
    onDeleteAlert: (String) -> Unit,
    onRunSentinelNow: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
) {
    val context = LocalContext.current
    var symbolDraft by remember { mutableStateOf("SOL") }
    var mintDraft by remember { mutableStateOf("So11111111111111111111111111111111111111112") }
    var thresholdDraft by remember { mutableStateOf("60.0") }
    var selectedCondition by remember { mutableStateOf(AlertCondition.PRICE_BELOW) }
    var widgetMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Sentinel & Widget", color = GeckoColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            "Native Android background alerts (WorkManager) + Home-Screen Pulse Widget",
            color = GeckoColors.TextSecondary,
            fontSize = 12.sp,
        )

        // 1-Tap Pin Native Android Home-Screen Widget
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = GeckoColors.SurfaceCard,
            border = BorderStroke(1.dp, GeckoColors.SolanaMint.copy(alpha = 0.45f)),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Widgets, contentDescription = null, tint = GeckoColors.SolanaMint)
                    Column {
                        Text("GeckoTap Solana Pulse Widget", color = GeckoColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Live CoinGecko SOL price & top radar pool on your Seeker home screen", color = GeckoColors.TextSecondary, fontSize = 11.sp)
                    }
                }
                Button(
                    onClick = {
                        val mgr = AppWidgetManager.getInstance(context)
                        val provider = ComponentName(context, GeckoPulseWidgetProvider::class.java)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && mgr.isRequestPinAppWidgetSupported) {
                            mgr.requestPinAppWidget(provider, null, null)
                            widgetMessage = "Pin prompt sent to your Android launcher!"
                        } else {
                            widgetMessage = "Long-press your home screen -> Widgets -> GeckoTap Solana Pulse"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GeckoColors.SolanaMint),
                ) {
                    Icon(Icons.Rounded.Widgets, contentDescription = null, tint = GeckoColors.Obsidian, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pin Home-Screen Widget", color = GeckoColors.Obsidian, fontWeight = FontWeight.Bold)
                }
                widgetMessage?.let { Text(it, color = GeckoColors.GeckoGreen, fontSize = 11.sp) }
            }
        }

        // Run Instant Background Sentinel Check
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    onRequestNotificationPermission()
                    onRunSentinelNow()
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GeckoColors.SolanaViolet),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Check Alerts Now", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        state.sentinelStatus?.let { st ->
            Text(st, color = GeckoColors.SolanaMint, fontSize = 12.sp)
        }

        // Active Alerts List
        Text("Active Background Alerts (${state.alerts.size})", color = GeckoColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        state.alerts.forEach { alert ->
            val triggered = !alert.lastTriggeredReason.isNullOrBlank()
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = GeckoColors.SurfaceCard,
                border = BorderStroke(1.dp, if (triggered) GeckoColors.Caution else GeckoColors.BorderSubtle),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = if (triggered) GeckoColors.Caution else GeckoColors.SolanaMint,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(alert.symbol, color = GeckoColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            alert.lastPriceUsd?.let { lp ->
                                Text(
                                    text = "Now ${Formatters.usd(lp)}",
                                    color = GeckoColors.TextMuted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                        Text(
                            text = "${alert.condition.label} ${if (alert.condition == AlertCondition.DROP_24H_PCT) "${alert.threshold}%" else Formatters.usd(alert.threshold)}",
                            color = GeckoColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                        alert.lastTriggeredReason?.let { r ->
                            Text("TRIGGERED: $r", color = GeckoColors.Caution, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    IconButton(onClick = { onDeleteAlert(alert.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = GeckoColors.TextMuted)
                    }
                }
            }
        }

        // Add New Alert Form
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = GeckoColors.SurfaceCard,
            border = BorderStroke(1.dp, GeckoColors.BorderSubtle),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add New Alert", color = GeckoColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = symbolDraft,
                        onValueChange = { symbolDraft = it },
                        label = { Text("Symbol") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = GeckoColors.TextPrimary,
                            unfocusedTextColor = GeckoColors.TextPrimary,
                            focusedBorderColor = GeckoColors.SolanaMint,
                        ),
                    )
                    OutlinedTextField(
                        value = thresholdDraft,
                        onValueChange = { thresholdDraft = it },
                        label = { Text(if (selectedCondition == AlertCondition.DROP_24H_PCT) "Drop %" else "USD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = GeckoColors.TextPrimary,
                            unfocusedTextColor = GeckoColors.TextPrimary,
                            focusedBorderColor = GeckoColors.SolanaMint,
                        ),
                    )
                }
                OutlinedTextField(
                    value = mintDraft,
                    onValueChange = { mintDraft = it },
                    label = { Text("Solana Token Mint") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = GeckoColors.TextPrimary,
                        unfocusedTextColor = GeckoColors.TextPrimary,
                        focusedBorderColor = GeckoColors.SolanaMint,
                    ),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlertCondition.entries.forEach { cond ->
                        val active = selectedCondition == cond
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedCondition = cond },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) GeckoColors.SolanaMint.copy(alpha = 0.2f) else GeckoColors.Obsidian,
                            border = BorderStroke(1.dp, if (active) GeckoColors.SolanaMint else GeckoColors.BorderSubtle),
                        ) {
                            Text(
                                text = when (cond) {
                                    AlertCondition.PRICE_BELOW -> "Below $"
                                    AlertCondition.PRICE_ABOVE -> "Above $"
                                    AlertCondition.DROP_24H_PCT -> "24h Drop %"
                                },
                                color = if (active) GeckoColors.SolanaMint else GeckoColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        val thr = thresholdDraft.toDoubleOrNull()
                        if (symbolDraft.isNotBlank() && mintDraft.isNotBlank() && thr != null && thr > 0.0) {
                            onAddAlert(mintDraft.trim(), symbolDraft.trim().uppercase(), selectedCondition, thr)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GeckoColors.SolanaMint),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = GeckoColors.SolanaMint)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Background Alert", color = GeckoColors.SolanaMint, fontWeight = FontWeight.Bold)
                }
            }
        }

        CoinGeckoAttributionFooter(transportLabel = state.transportLabel)
        Spacer(Modifier.height(12.dp))
    }
}
