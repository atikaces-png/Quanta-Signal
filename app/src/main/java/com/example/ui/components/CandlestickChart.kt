package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.data.formatTimeLabel
import com.example.model.Candle
import com.example.model.CandleSignalMarker
import com.example.model.IndicatorSnapshot
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun InteractiveCandlestickChart(
    candles: List<Candle>,
    indicators: IndicatorSnapshot,
    priceDecimals: Int,
    showEma: Boolean,
    showBollinger: Boolean,
    showVolume: Boolean,
    isLoading: Boolean,
    signalMarkers: List<CandleSignalMarker> = emptyList(),
    modifier: Modifier = Modifier
) {
    var selectedIdx by remember(candles.size) { mutableIntStateOf(-1) }
    val visibleCandles = remember(candles) { candles.takeLast(56) }
    val offsetStart = remember(candles, visibleCandles) { max(0, candles.size - visibleCandles.size) }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Crosshair OHLC readout header
            val activeLocalIdx = if (selectedIdx in visibleCandles.indices) selectedIdx else visibleCandles.lastIndex
            val activeCandle = visibleCandles.getOrNull(activeLocalIdx)
            val activeRsi = indicators.rsi14.getOrNull(offsetStart + activeLocalIdx)

            if (activeCandle != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OhlcChip("O", formatPrice(activeCandle.open, priceDecimals))
                        OhlcChip("H", formatPrice(activeCandle.high, priceDecimals))
                        OhlcChip("L", formatPrice(activeCandle.low, priceDecimals))
                        OhlcChip(
                            "C",
                            formatPrice(activeCandle.close, priceDecimals),
                            color = if (activeCandle.close >= activeCandle.open) SignalEmerald else BearishCrimson
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeRsi != null) {
                            Text(
                                text = "RSI ${String.format(Locale.US, "%.1f", activeRsi)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeRsi > 70) BearishCrimson else if (activeRsi < 30) SignalEmerald else SignalCyan
                            )
                        }
                        Text(
                            text = formatTimeLabel(activeCandle.timestampMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(228.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading && visibleCandles.isEmpty()) {
                    CircularProgressIndicator(color = SignalEmerald)
                } else if (visibleCandles.isEmpty()) {
                    Text(
                        text = "No candle data available",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(visibleCandles) {
                                detectTapGestures { offset ->
                                    val step = size.width.toFloat() / max(visibleCandles.size, 1)
                                    val idx = (offset.x / step).roundToInt().coerceIn(0, visibleCandles.lastIndex)
                                    selectedIdx = if (selectedIdx == idx) -1 else idx
                                }
                            }
                            .pointerInput(visibleCandles) {
                                detectDragGestures(
                                    onDragEnd = { selectedIdx = -1 },
                                    onDragCancel = { selectedIdx = -1 }
                                ) { change, _ ->
                                    val step = size.width.toFloat() / max(visibleCandles.size, 1)
                                    val idx = (change.position.x / step).roundToInt().coerceIn(0, visibleCandles.lastIndex)
                                    selectedIdx = idx
                                }
                            }
                    ) {
                        val width = size.width
                        val height = size.height
                        val chartHeight = if (showVolume) height * 0.78f else height * 0.94f
                        val volTop = chartHeight + 8f
                        val volHeight = height - volTop

                        var minP = visibleCandles.minOf { it.low }
                        var maxP = visibleCandles.maxOf { it.high }
                        if (showBollinger) {
                            for (i in visibleCandles.indices) {
                                val u = indicators.bbUpper.getOrNull(offsetStart + i)
                                val l = indicators.bbLower.getOrNull(offsetStart + i)
                                if (u != null) maxP = max(maxP, u)
                                if (l != null) minP = min(minP, l)
                            }
                        }
                        val priceRange = max(maxP - minP, maxP * 0.001)
                        val padMin = minP - priceRange * 0.06
                        val padMax = maxP + priceRange * 0.06
                        val totalSpan = max(padMax - padMin, 1e-9)

                        fun yForPrice(p: Double): Float {
                            val norm = ((p - padMin) / totalSpan).toFloat()
                            return chartHeight - norm * (chartHeight - 10f) - 4f
                        }

                        // Grid lines
                        val gridColor = ObsidianBorder.copy(alpha = 0.45f)
                        for (g in 1..4) {
                            val gy = chartHeight * (g / 5f)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, gy),
                                end = Offset(width, gy),
                                strokeWidth = 1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            )
                        }

                        val slotW = width / visibleCandles.size.toFloat()
                        val candleW = max(2.5f, slotW * 0.62f)
                        val maxVol = max(visibleCandles.maxOf { it.volume }, 1.0)

                        // Volume bars
                        if (showVolume) {
                            visibleCandles.forEachIndexed { i, c ->
                                val xCenter = i * slotW + slotW / 2f
                                val barH = ((c.volume / maxVol) * volHeight).toFloat().coerceAtLeast(2f)
                                val color = if (c.close >= c.open) SignalEmerald.copy(alpha = 0.28f) else BearishCrimson.copy(alpha = 0.28f)
                                drawRect(
                                    color = color,
                                    topLeft = Offset(xCenter - candleW / 2f, height - barH),
                                    size = Size(candleW, barH)
                                )
                            }
                        }

                        // Bollinger Bands
                        if (showBollinger) {
                            val upperPath = Path()
                            val lowerPath = Path()
                            var started = false
                            for (i in visibleCandles.indices) {
                                val u = indicators.bbUpper.getOrNull(offsetStart + i)
                                val l = indicators.bbLower.getOrNull(offsetStart + i)
                                if (u != null && l != null) {
                                    val x = i * slotW + slotW / 2f
                                    val yu = yForPrice(u)
                                    val yl = yForPrice(l)
                                    if (!started) {
                                        upperPath.moveTo(x, yu)
                                        lowerPath.moveTo(x, yl)
                                        started = true
                                    } else {
                                        upperPath.lineTo(x, yu)
                                        lowerPath.lineTo(x, yl)
                                    }
                                }
                            }
                            drawPath(upperPath, color = SignalCyan.copy(alpha = 0.45f), style = Stroke(width = 2f))
                            drawPath(lowerPath, color = SignalCyan.copy(alpha = 0.45f), style = Stroke(width = 2f))
                        }

                        // Candlesticks
                        visibleCandles.forEachIndexed { i, c ->
                            val xCenter = i * slotW + slotW / 2f
                            val isBull = c.close >= c.open
                            val color = if (isBull) SignalEmerald else BearishCrimson
                            val yHigh = yForPrice(c.high)
                            val yLow = yForPrice(c.low)
                            val yOpen = yForPrice(c.open)
                            val yClose = yForPrice(c.close)

                            drawLine(
                                color = color,
                                start = Offset(xCenter, yHigh),
                                end = Offset(xCenter, yLow),
                                strokeWidth = 2f,
                                cap = StrokeCap.Round
                            )
                            val bodyTop = min(yOpen, yClose)
                            val bodyH = max(abs(yClose - yOpen), 2.5f)
                            drawRect(
                                color = color,
                                topLeft = Offset(xCenter - candleW / 2f, bodyTop),
                                size = Size(candleW, bodyH)
                            )
                        }

                        // EMA 9 and EMA 21 overlays
                        if (showEma) {
                            val ema9Path = Path()
                            val ema21Path = Path()
                            var s9 = false
                            var s21 = false
                            for (i in visibleCandles.indices) {
                                val e9 = indicators.ema9.getOrNull(offsetStart + i)
                                val e21 = indicators.ema21.getOrNull(offsetStart + i)
                                val x = i * slotW + slotW / 2f
                                if (e9 != null) {
                                    val y = yForPrice(e9)
                                    if (!s9) { ema9Path.moveTo(x, y); s9 = true } else ema9Path.lineTo(x, y)
                                }
                                if (e21 != null) {
                                    val y = yForPrice(e21)
                                    if (!s21) { ema21Path.moveTo(x, y); s21 = true } else ema21Path.lineTo(x, y)
                                }
                            }
                            drawPath(ema9Path, color = SignalCyan, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                            drawPath(ema21Path, color = QuantGold, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                        }

                        // Active price line
                        val lastClose = visibleCandles.last().close
                        val lastY = yForPrice(lastClose)
                        drawLine(
                            color = SignalEmerald.copy(alpha = 0.55f),
                            start = Offset(0f, lastY),
                            end = Offset(width, lastY),
                            strokeWidth = 1.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                        )

                        // Multi-Repo BUY / SELL Signal Markers
                        signalMarkers.forEach { marker ->
                            val localIdx = marker.candleIndex - offsetStart
                            if (localIdx in visibleCandles.indices) {
                                val c = visibleCandles[localIdx]
                                val x = localIdx * slotW + slotW / 2f
                                val markerSize = max(7f, candleW * 0.9f)
                                if (marker.side == "BUY") {
                                    val cy = min(chartHeight - markerSize - 2f, yForPrice(c.low) + markerSize + 4f)
                                    drawCircle(
                                        color = SignalEmerald.copy(alpha = 0.22f),
                                        radius = markerSize * 1.45f,
                                        center = Offset(x, cy)
                                    )
                                    val tri = Path().apply {
                                        moveTo(x, cy - markerSize)
                                        lineTo(x - markerSize * 0.85f, cy + markerSize * 0.65f)
                                        lineTo(x + markerSize * 0.85f, cy + markerSize * 0.65f)
                                        close()
                                    }
                                    drawPath(tri, color = SignalEmerald)
                                } else if (marker.side == "SELL") {
                                    val cy = max(markerSize + 2f, yForPrice(c.high) - markerSize - 4f)
                                    drawCircle(
                                        color = BearishCrimson.copy(alpha = 0.22f),
                                        radius = markerSize * 1.45f,
                                        center = Offset(x, cy)
                                    )
                                    val tri = Path().apply {
                                        moveTo(x, cy + markerSize)
                                        lineTo(x - markerSize * 0.85f, cy - markerSize * 0.65f)
                                        lineTo(x + markerSize * 0.85f, cy - markerSize * 0.65f)
                                        close()
                                    }
                                    drawPath(tri, color = BearishCrimson)
                                }
                            }
                        }

                        // Interactive crosshair
                        if (selectedIdx in visibleCandles.indices) {
                            val selX = selectedIdx * slotW + slotW / 2f
                            val selY = yForPrice(visibleCandles[selectedIdx].close)
                            drawLine(
                                color = Color.White.copy(alpha = 0.55f),
                                start = Offset(selX, 0f),
                                end = Offset(selX, height),
                                strokeWidth = 1.5f
                            )
                            drawLine(
                                color = Color.White.copy(alpha = 0.35f),
                                start = Offset(0f, selY),
                                end = Offset(width, selY),
                                strokeWidth = 1.5f
                            )
                            drawCircle(
                                color = SignalCyan,
                                radius = 6f,
                                center = Offset(selX, selY)
                            )
                        }
                    }
                }
            }

            // Legend row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (showEma) {
                        Text("EMA 9", style = MaterialTheme.typography.labelSmall, color = SignalCyan)
                        Text("EMA 21", style = MaterialTheme.typography.labelSmall, color = QuantGold)
                    }
                    if (showBollinger) {
                        Text("BB(20,2)", style = MaterialTheme.typography.labelSmall, color = SignalCyan.copy(alpha = 0.8f))
                    }
                    if (signalMarkers.isNotEmpty()) {
                        Text("▲ BUY", style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                        Text("▼ SELL", style = MaterialTheme.typography.labelSmall, color = BearishCrimson)
                    }
                }
                Text(
                    text = "Drag chart to inspect OHLC",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
fun EquityCurveChart(
    points: List<Double>,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(ObsidianCard, RoundedCornerShape(14.dp))
                .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Run a backtest to plot the institutional equity curve",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val isPositive = points.last() >= points.first()
    val strokeColor = if (isPositive) SignalEmerald else BearishCrimson

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .background(ObsidianSurface, RoundedCornerShape(14.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        val w = size.width
        val h = size.height
        val minV = points.minOrNull() ?: 0.0
        val maxV = points.maxOrNull() ?: 1.0
        val span = max(maxV - minV, 1e-6)

        val linePath = Path()
        val fillPath = Path()

        points.forEachIndexed { idx, value ->
            val x = (idx.toFloat() / (points.size - 1)) * w
            val norm = ((value - minV) / span).toFloat()
            val y = h - norm * (h - 12f) - 6f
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
                colors = listOf(strokeColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 3.5f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun OhlcChip(
    label: String,
    value: String,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(text = value, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

fun formatPrice(price: Double, decimals: Int): String {
    val safeDecimals = decimals.coerceIn(2, 5)
    return String.format(Locale.US, "%,.${safeDecimals}f", price)
}
