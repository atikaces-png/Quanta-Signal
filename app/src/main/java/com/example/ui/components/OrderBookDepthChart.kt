package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StackedLineChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketCatalog
import com.example.model.AssetClass
import com.example.model.OrderBookLevel
import com.example.model.OrderBookSnapshot
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrderBookDepthCard(
    snapshot: OrderBookSnapshot,
    selectedSymbol: String,
    priceDecimals: Int,
    onSelectPair: (String) -> Unit,
    onRefreshDepth: () -> Unit,
    modifier: Modifier = Modifier
) {
    var depthLevelsCap by remember { mutableIntStateOf(20) } // 10, 18, 24 (ALL)
    var showLadderTable by remember { mutableStateOf(false) }
    var inspectedIndex by remember(snapshot.symbol, depthLevelsCap) { mutableIntStateOf(-1) }

    val topPairs = remember { MarketCatalog.allCurrencyAndCryptoPairs }
    val bids = remember(snapshot.bids, depthLevelsCap) { snapshot.bids.take(depthLevelsCap) }
    val asks = remember(snapshot.asks, depthLevelsCap) { snapshot.asks.take(depthLevelsCap) }

    // Order left-to-right on price axis: lowest bid -> bestBid -> bestAsk -> highest ask
    val bidsOrdered = remember(bids) { bids.reversed() }
    val combinedLevels = remember(bidsOrdered, asks) { bidsOrdered + asks }

    val textMeasurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = JetBrainsMonoFontFamily,
        fontFeatureSettings = "tnum",
        fontSize = 10.sp,
        color = TextMuted
    )

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("order_book_depth_card")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 600.dp
            val chartHeight = if (isWide) 240.dp else 196.dp
            val leftAxisGutterPx = with(LocalDensity.current) { 48.dp.toPx() }
            val bottomAxisPx = with(LocalDensity.current) { 20.dp.toPx() }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Header + Live L2 Feed Status
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.StackedLineChart,
                                contentDescription = null,
                                tint = SignalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Order Book Depth & Liquidity",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    lineHeight = 20.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = onRefreshDepth,
                            modifier = Modifier.testTag("refresh_depth_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh order book depth",
                                tint = SignalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "$selectedSymbol • Real-time Bid/Ask Spread",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp
                            ),
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = if (snapshot.isLiveExchangeBook) SignalEmerald.copy(alpha = 0.16f) else QuantGold.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(
                                            if (snapshot.isLiveExchangeBook) SignalEmerald else QuantGold,
                                            CircleShape
                                        )
                                )
                                Text(
                                    text = if (snapshot.latencyMs > 0L) "${snapshot.feedSource} • ${snapshot.latencyMs}ms" else snapshot.feedSource,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (snapshot.isLiveExchangeBook) SignalEmerald else QuantGold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // 2. Top Crypto & Forex Pairs Switcher
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(topPairs, key = { it.symbol }) { pair ->
                        val isSelected = pair.symbol == selectedSymbol
                        val accent = if (pair.assetClass == AssetClass.CRYPTO) SignalCyan else QuantGold
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectPair(pair.symbol) }
                                .testTag("depth_pair_chip_${pair.symbol}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = if (isSelected) accent.copy(alpha = 0.18f) else ObsidianCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.2.dp else 1.dp,
                                    color = if (isSelected) accent else ObsidianBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (pair.assetClass == AssetClass.CRYPTO) "C" else "FX",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = accent
                                    )
                                    Text(
                                        text = pair.symbol,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Best Bid / Spread / Best Ask + Liquidity Imbalance
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = "BEST BID",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = TextMuted,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (snapshot.bestBid > 0.0) formatPrice(snapshot.bestBid, priceDecimals) else "--",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SignalEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "SPREAD",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = TextMuted,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (snapshot.midPrice > 0.0) formatPrice(snapshot.spreadAbs, max(priceDecimals, 2)) else "--",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = QuantGold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (snapshot.midPrice > 0.0) {
                                    Text(
                                        text = "${String.format(Locale.US, "%.2f", snapshot.spreadBps)} bps",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum",
                                            fontSize = 10.sp
                                        ),
                                        color = QuantGold.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "BEST ASK",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = TextMuted,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (snapshot.bestAsk > 0.0) formatPrice(snapshot.bestAsk, priceDecimals) else "--",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = BearishCrimson,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Liquidity Imbalance Bar
                        val bidFrac = (snapshot.imbalancePct / 100.0).toFloat().coerceIn(0.05f, 0.95f)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Bids ${formatCompactUsd(snapshot.totalBidLiquidityUsd)} (${String.format(Locale.US, "%.0f", snapshot.imbalancePct)}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SignalEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Asks ${formatCompactUsd(snapshot.totalAskLiquidityUsd)} (${String.format(Locale.US, "%.0f", 100.0 - snapshot.imbalancePct)}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = BearishCrimson,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                            ) {
                                drawRoundRect(
                                    color = BearishCrimson.copy(alpha = 0.78f),
                                    size = size,
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = SignalEmerald,
                                    size = Size(size.width * bidFrac, size.height),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                            }
                        }
                    }
                }

                // 4. Depth Range Selector & Crosshair Inspection Readout
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DEPTH",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                letterSpacing = 0.5.sp
                            ),
                            color = TextMuted,
                            modifier = Modifier.padding(end = 2.dp)
                        )
                        listOf(10 to "10 LVL", 18 to "18 LVL", 24 to "ALL").forEach { (lvlCap, label) ->
                            val selected = depthLevelsCap == lvlCap
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { depthLevelsCap = lvlCap }
                                    .testTag("depth_range_$lvlCap"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = if (selected) SignalCyan.copy(alpha = 0.18f) else ObsidianCard,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (selected) SignalCyan else ObsidianBorder)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) SignalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    val inspectedLevel = combinedLevels.getOrNull(inspectedIndex)
                    if (inspectedLevel != null && snapshot.midPrice > 0.0) {
                        val distPct = ((inspectedLevel.price - snapshot.midPrice) / snapshot.midPrice) * 100.0
                        val sideColor = if (inspectedLevel.isBid) SignalEmerald else BearishCrimson
                        Text(
                            text = "${if (inspectedLevel.isBid) "BID" else "ASK"} ${formatPrice(inspectedLevel.price, priceDecimals)} • Cum ${formatCompactSize(inspectedLevel.cumulative)} (${String.format(Locale.US, "%+.2f", distPct)}%)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = sideColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Tap or drag depth curve to inspect liquidity walls",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = TextMuted
                        )
                    }
                }

                // 5. Real-Time Cumulative Bid/Ask Depth Chart Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight)
                        .background(ObsidianCard, RoundedCornerShape(12.dp))
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (bidsOrdered.isEmpty() || asks.isEmpty()) {
                        CircularProgressIndicator(color = SignalCyan, modifier = Modifier.size(28.dp))
                    } else {
                        val currentCombined by rememberUpdatedState(combinedLevels)
                        val minPrice = bidsOrdered.first().price
                        val maxPrice = asks.last().price
                        val midPrice = if (snapshot.midPrice > 0.0) snapshot.midPrice else (bids.first().price + asks.first().price) / 2.0
                        val maxCum = max(bids.maxOf { it.cumulative }, asks.maxOf { it.cumulative }).coerceAtLeast(1e-6)

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("order_book_depth_canvas")
                                .pointerInput(snapshot.symbol, depthLevelsCap) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val plotLeft = leftAxisGutterPx
                                        val plotW = max(1f, size.width.toFloat() - plotLeft)

                                        fun updateIndexAtX(px: Float) {
                                            val levels = currentCombined
                                            if (levels.isEmpty()) return
                                            val minP = levels.first().price
                                            val maxP = levels.last().price
                                            val span = max(maxP - minP, 1e-9)
                                            val frac = ((px - plotLeft) / plotW).coerceIn(0f, 1f)
                                            val targetPrice = minP + frac * span
                                            var bestIdx = 0
                                            var bestDist = Double.MAX_VALUE
                                            levels.forEachIndexed { idx, lvl ->
                                                val d = abs(lvl.price - targetPrice)
                                                if (d < bestDist) {
                                                    bestDist = d
                                                    bestIdx = idx
                                                }
                                            }
                                            inspectedIndex = bestIdx
                                        }

                                        var accumDx = 0f
                                        var accumDy = 0f
                                        var draggingHorizontally = false
                                        updateIndexAtX(down.position.x)

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val active = event.changes.firstOrNull { it.pressed } ?: break
                                            val delta = active.positionChange()
                                            accumDx += delta.x
                                            accumDy += delta.y
                                            if (!draggingHorizontally && kotlin.math.hypot(accumDx, accumDy) > viewConfiguration.touchSlop) {
                                                if (abs(accumDx) >= abs(accumDy) * 0.85f) {
                                                    draggingHorizontally = true
                                                } else {
                                                    break
                                                }
                                            }
                                            if (draggingHorizontally) {
                                                active.consume()
                                                updateIndexAtX(active.position.x)
                                            }
                                        }
                                    }
                                }
                        ) {
                            val totalW = size.width
                            val totalH = size.height
                            val plotLeft = leftAxisGutterPx
                            val plotW = max(40f, totalW - plotLeft)
                            val plotH = max(40f, totalH - bottomAxisPx)
                            val priceSpan = max(maxPrice - minPrice, 1e-9)

                            fun xForPrice(p: Double): Float {
                                val norm = ((p - minPrice) / priceSpan).toFloat().coerceIn(0f, 1f)
                                return plotLeft + norm * plotW
                            }

                            fun yForCum(c: Double): Float {
                                val norm = (c / maxCum).toFloat().coerceIn(0f, 1f)
                                return plotH - norm * (plotH - 12f) - 2f
                            }

                            // Horizontal liquidity grid & Y-axis labels
                            val gridLevels = 3
                            for (g in 1..gridLevels) {
                                val frac = g.toFloat() / (gridLevels + 1f)
                                val gy = plotH - frac * (plotH - 12f) - 2f
                                drawLine(
                                    color = ObsidianBorder.copy(alpha = 0.45f),
                                    start = Offset(plotLeft, gy),
                                    end = Offset(totalW, gy),
                                    strokeWidth = 1f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                                )
                                val labelVal = maxCum * frac
                                val txt = textMeasurer.measure(formatCompactSize(labelVal), axisStyle)
                                drawText(
                                    textLayoutResult = txt,
                                    topLeft = Offset(
                                        x = max(0f, plotLeft - txt.size.width - 6f),
                                        y = (gy - txt.size.height / 2f).coerceIn(0f, plotH - txt.size.height)
                                    )
                                )
                            }

                            // Center Spread Corridor
                            val bestBidX = xForPrice(bids.first().price)
                            val bestAskX = xForPrice(asks.first().price)
                            val midX = xForPrice(midPrice)
                            drawRect(
                                color = QuantGold.copy(alpha = 0.09f),
                                topLeft = Offset(min(bestBidX, bestAskX), 0f),
                                size = Size(max(2f, abs(bestAskX - bestBidX)), plotH)
                            )
                            drawLine(
                                color = QuantGold.copy(alpha = 0.65f),
                                start = Offset(midX, 0f),
                                end = Offset(midX, plotH),
                                strokeWidth = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            )

                            // Stepped Cumulative BID Mountain (left)
                            val bidLine = Path()
                            val bidFill = Path()
                            bidsOrdered.forEachIndexed { idx, lvl ->
                                val x = xForPrice(lvl.price)
                                val y = yForCum(lvl.cumulative)
                                if (idx == 0) {
                                    bidLine.moveTo(x, y)
                                    bidFill.moveTo(x, plotH)
                                    bidFill.lineTo(x, y)
                                } else {
                                    val prevY = yForCum(bidsOrdered[idx - 1].cumulative)
                                    bidLine.lineTo(x, prevY)
                                    bidLine.lineTo(x, y)
                                    bidFill.lineTo(x, prevY)
                                    bidFill.lineTo(x, y)
                                }
                                if (idx == bidsOrdered.lastIndex) {
                                    bidFill.lineTo(x, plotH)
                                    bidFill.close()
                                }
                            }
                            drawPath(
                                path = bidFill,
                                brush = Brush.verticalGradient(
                                    colors = listOf(SignalEmerald.copy(alpha = 0.36f), SignalEmerald.copy(alpha = 0.04f)),
                                    startY = 0f,
                                    endY = plotH
                                )
                            )
                            drawPath(
                                path = bidLine,
                                color = SignalEmerald,
                                style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                            )

                            // Stepped Cumulative ASK Mountain (right)
                            val askLine = Path()
                            val askFill = Path()
                            asks.forEachIndexed { idx, lvl ->
                                val x = xForPrice(lvl.price)
                                val y = yForCum(lvl.cumulative)
                                if (idx == 0) {
                                    askLine.moveTo(x, y)
                                    askFill.moveTo(x, plotH)
                                    askFill.lineTo(x, y)
                                } else {
                                    val prevY = yForCum(asks[idx - 1].cumulative)
                                    askLine.lineTo(x, prevY)
                                    askLine.lineTo(x, y)
                                    askFill.lineTo(x, prevY)
                                    askFill.lineTo(x, y)
                                }
                                if (idx == asks.lastIndex) {
                                    askFill.lineTo(x, plotH)
                                    askFill.close()
                                }
                            }
                            drawPath(
                                path = askFill,
                                brush = Brush.verticalGradient(
                                    colors = listOf(BearishCrimson.copy(alpha = 0.36f), BearishCrimson.copy(alpha = 0.04f)),
                                    startY = 0f,
                                    endY = plotH
                                )
                            )
                            drawPath(
                                path = askLine,
                                color = BearishCrimson,
                                style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                            )

                            // Axes dividers
                            drawLine(
                                color = ObsidianBorder,
                                start = Offset(plotLeft, 0f),
                                end = Offset(plotLeft, plotH),
                                strokeWidth = 1f
                            )
                            drawLine(
                                color = ObsidianBorder,
                                start = Offset(plotLeft, plotH),
                                end = Offset(totalW, plotH),
                                strokeWidth = 1f
                            )

                            // Bottom X-axis price ticks (Min Bid, Mid, Max Ask)
                            val xTicks = listOf(minPrice, midPrice, maxPrice)
                            xTicks.forEachIndexed { idx, tickPrice ->
                                val label = formatPrice(tickPrice, priceDecimals)
                                val measured = textMeasurer.measure(
                                    text = label,
                                    style = if (idx == 1) axisStyle.copy(color = QuantGold, fontWeight = FontWeight.Bold) else axisStyle
                                )
                                val rawX = xForPrice(tickPrice) - measured.size.width / 2f
                                val clampedX = rawX.coerceIn(plotLeft, max(plotLeft, totalW - measured.size.width))
                                drawText(
                                    textLayoutResult = measured,
                                    topLeft = Offset(clampedX, plotH + 4f)
                                )
                            }

                            // Interactive crosshair marker
                            val inspected = combinedLevels.getOrNull(inspectedIndex)
                            if (inspected != null) {
                                val ix = xForPrice(inspected.price)
                                val iy = yForCum(inspected.cumulative)
                                val cColor = if (inspected.isBid) SignalEmerald else BearishCrimson
                                drawLine(
                                    color = Color.White.copy(alpha = 0.55f),
                                    start = Offset(ix, 0f),
                                    end = Offset(ix, plotH),
                                    strokeWidth = 1.4f
                                )
                                drawLine(
                                    color = cColor.copy(alpha = 0.45f),
                                    start = Offset(plotLeft, iy),
                                    end = Offset(totalW, iy),
                                    strokeWidth = 1.2f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                                )
                                drawCircle(
                                    color = cColor.copy(alpha = 0.28f),
                                    radius = 12f,
                                    center = Offset(ix, iy)
                                )
                                drawCircle(
                                    color = cColor,
                                    radius = 5.5f,
                                    center = Offset(ix, iy)
                                )
                            }
                        }
                    }
                }

                // 6. Collapsible Compact L2 Price Ladder
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showLadderTable = !showLadderTable }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showLadderTable) "Hide L2 Price Ladder (${bids.size} levels)" else "Show L2 Price Ladder (${bids.size} levels)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = SignalCyan
                    )
                    Icon(
                        imageVector = if (showLadderTable) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = "Toggle L2 price ladder",
                        tint = SignalCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }

                AnimatedVisibility(visible = showLadderTable) {
                    val topBids = bids.take(8)
                    val topAsks = asks.take(8)
                    val maxBidCum = topBids.maxOfOrNull { it.cumulative }?.coerceAtLeast(0.001) ?: 1.0
                    val maxAskCum = topAsks.maxOfOrNull { it.cumulative }?.coerceAtLeast(0.001) ?: 1.0

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "BID",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SignalEmerald
                                )
                                Text(
                                    text = "CUM SIZE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = TextMuted
                                )
                            }
                            topBids.forEach { lvl ->
                                Column {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = formatPrice(lvl.price, priceDecimals),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = SignalEmerald,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = formatCompactSize(lvl.cumulative),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (lvl.cumulative / maxBidCum).toFloat().coerceIn(0f, 1f) },
                                        color = SignalEmerald.copy(alpha = 0.5f),
                                        trackColor = ObsidianCard,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "ASK",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = BearishCrimson
                                )
                                Text(
                                    text = "CUM SIZE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = TextMuted
                                )
                            }
                            topAsks.forEach { lvl ->
                                Column {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = formatPrice(lvl.price, priceDecimals),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = BearishCrimson,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = formatCompactSize(lvl.cumulative),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (lvl.cumulative / maxAskCum).toFloat().coerceIn(0f, 1f) },
                                        color = BearishCrimson.copy(alpha = 0.5f),
                                        trackColor = ObsidianCard,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCompactUsd(amount: Double): String {
    return when {
        amount >= 1_000_000_000.0 -> String.format(Locale.US, "$%.2fB", amount / 1_000_000_000.0)
        amount >= 1_000_000.0 -> String.format(Locale.US, "$%.2fM", amount / 1_000_000.0)
        amount >= 1_000.0 -> String.format(Locale.US, "$%.1fK", amount / 1_000.0)
        else -> String.format(Locale.US, "$%.0f", amount)
    }
}

private fun formatCompactSize(qty: Double): String {
    return when {
        qty >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", qty / 1_000_000.0)
        qty >= 1_000.0 -> String.format(Locale.US, "%.1fK", qty / 1_000.0)
        qty >= 10.0 -> String.format(Locale.US, "%.1f", qty)
        else -> String.format(Locale.US, "%.2f", qty)
    }
}
