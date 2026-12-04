package com.geckotap.seeker.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geckotap.seeker.data.OhlcvPoint
import com.geckotap.seeker.data.RiskLevel
import com.geckotap.seeker.ui.theme.GeckoColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Formatters {
    fun usd(value: Double): String {
        if (!value.isFinite()) return "$0.00"
        return when {
            value == 0.0 -> "$0.00"
            abs(value) < 0.0001 -> String.format(Locale.US, "$%.8f", value)
            abs(value) < 0.01 -> String.format(Locale.US, "$%.6f", value)
            abs(value) < 1.0 -> String.format(Locale.US, "$%.4f", value)
            else -> String.format(Locale.US, "$%,.2f", value)
        }
    }

    fun vnd(value: Double): String {
        if (!value.isFinite() || value <= 0.0) return "0 ₫"
        val nf = NumberFormat.getIntegerInstance(Locale.US)
        return "${nf.format(value.toLong())} ₫"
    }

    fun compactUsd(value: Double): String {
        if (!value.isFinite()) return "$0"
        return when {
            value >= 1_000_000_000.0 -> String.format(Locale.US, "$%.2fB", value / 1_000_000_000.0)
            value >= 1_000_000.0 -> String.format(Locale.US, "$%.2fM", value / 1_000_000.0)
            value >= 1_000.0 -> String.format(Locale.US, "$%.1fK", value / 1_000.0)
            else -> String.format(Locale.US, "$%.0f", value)
        }
    }

    fun pct(value: Double): String {
        if (!value.isFinite()) return "0.0%"
        return String.format(Locale.US, "%+.2f%%", value)
    }

    fun shortAddr(addr: String?): String {
        if (addr.isNullOrBlank()) return "—"
        if (addr.length <= 12) return addr
        return "${addr.take(5)}…${addr.takeLast(5)}"
    }
}

fun riskColor(level: RiskLevel): Color = when (level) {
    RiskLevel.SAFE -> GeckoColors.Safe
    RiskLevel.CAUTION -> GeckoColors.Caution
    RiskLevel.HIGH_RISK -> GeckoColors.Danger
}

@Composable
fun RiskShieldPill(level: RiskLevel, score: Int, modifier: Modifier = Modifier) {
    val color = riskColor(level)
    val icon = when (level) {
        RiskLevel.SAFE -> Icons.Rounded.VerifiedUser
        RiskLevel.CAUTION -> Icons.Rounded.GppMaybe
        RiskLevel.HIGH_RISK -> Icons.Rounded.GppBad
    }
    val text = when (level) {
        RiskLevel.SAFE -> "SAFE $score"
        RiskLevel.CAUTION -> "CAUTION $score"
        RiskLevel.HIGH_RISK -> "RISK $score"
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
            Text(
                text = text,
                color = color,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
fun InteractiveOhlcvChart(
    points: List<OhlcvPoint>,
    isPositive: Boolean,
    modifier: Modifier = Modifier,
) {
    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(GeckoColors.Obsidian),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "24h OHLCV candles available on liquid DEX pools",
                color = GeckoColors.TextMuted,
                fontSize = 12.sp,
            )
        }
        return
    }

    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }
    val lineColor = if (isPositive) GeckoColors.SolanaMint else GeckoColors.Danger
    val minVal = remember(points) { points.minOf { it.low } }
    val maxVal = remember(points) { points.maxOf { it.high } }
    val range = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0
    val selectedPoint = selectedIdx?.let { points.getOrNull(it) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GeckoColors.Obsidian)
            .padding(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (selectedPoint != null) {
                    "Candle ${timeFmt.format(Date(selectedPoint.timestamp * 1000L))}: ${Formatters.usd(selectedPoint.close)}"
                } else {
                    "24h CoinGecko Onchain OHLCV (touch to scrub)"
                },
                color = if (selectedPoint != null) lineColor else GeckoColors.TextSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "H ${Formatters.usd(maxVal)}",
                color = GeckoColors.TextMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        Spacer(Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val idx = ((offset.x / size.width) * (points.size - 1))
                            .roundToInt()
                            .coerceIn(0, points.lastIndex)
                        selectedIdx = idx
                    }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures(
                        onDragEnd = { selectedIdx = null },
                        onDragCancel = { selectedIdx = null },
                        onHorizontalDrag = { change, _ ->
                            val idx = ((change.position.x / size.width) * (points.size - 1))
                                .roundToInt()
                                .coerceIn(0, points.lastIndex)
                            selectedIdx = idx
                        },
                    )
                },
        ) {
            val w = size.width
            val h = size.height
            val stepX = w / (points.size - 1).coerceAtLeast(1)

            val linePath = Path()
            val fillPath = Path()

            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val y = h - (((pt.close - minVal) / range).toFloat() * (h * 0.85f) + h * 0.08f)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                if (idx == points.lastIndex) {
                    fillPath.lineTo(x, h)
                    fillPath.close()
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                ),
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )

            selectedIdx?.let { idx ->
                val pt = points[idx]
                val x = idx * stepX
                val y = h - (((pt.close - minVal) / range).toFloat() * (h * 0.85f) + h * 0.08f)
                drawLine(
                    color = Color.White.copy(alpha = 0.35f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1.dp.toPx(),
                )
                drawCircle(color = lineColor, radius = 5.dp.toPx(), center = Offset(x, y))
                drawCircle(color = GeckoColors.Obsidian, radius = 2.dp.toPx(), center = Offset(x, y))
            }
        }
    }
}

@Composable
fun CoinGeckoAttributionFooter(
    transportLabel: String,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GeckoColors.SurfaceCard)
            .clickable {
                runCatching {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.coingecko.com/en/api"))
                    )
                }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(GeckoColors.GeckoGreen)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Data by CoinGecko • $transportLabel",
                color = GeckoColors.GeckoGreen,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = "CoinGecko API",
            tint = GeckoColors.TextMuted,
            modifier = Modifier.size(14.dp),
        )
    }
}
