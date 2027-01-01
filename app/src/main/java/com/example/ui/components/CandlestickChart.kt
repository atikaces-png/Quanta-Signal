package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.formatTimeLabel
import com.example.engine.KeyLiquidityLevels
import com.example.engine.MarketSessionEngine
import com.example.model.Candle
import com.example.model.CandleSignalMarker
import com.example.model.IndicatorSnapshot
import com.example.model.LiquidityPoolType
import com.example.model.OrderBlockSnapshot
import com.example.model.OrderBlockStatus
import com.example.model.OrderBlockType
import com.example.model.Position
import com.example.model.Timeframe
import com.example.model.TradeOrder
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class ChartGestureMode {
    UNDECIDED,
    PAN_X,
    PINCH,
    CROSSHAIR
}

@OptIn(ExperimentalLayoutApi::class)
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
    instrumentKey: String = "",
    activePositions: List<Position> = emptyList(),
    pendingOrders: List<TradeOrder> = emptyList(),
    showOrderBlocks: Boolean = false,
    showFvg: Boolean = true,
    showLiquidity: Boolean = true,
    showEquilibrium: Boolean = true,
    showSignals: Boolean = true,
    showKillzones: Boolean = true,
    showAsianRange: Boolean = true,
    showKeyLevels: Boolean = true,
    keyLiquidityLevels: KeyLiquidityLevels? = null,
    timeframe: Timeframe = Timeframe.M15,
    orderBlockSnapshot: OrderBlockSnapshot? = null,
    modifier: Modifier = Modifier
) {
    val totalCount = candles.size
    val minVisible = min(totalCount, 12).coerceAtLeast(1)
    val maxVisible = totalCount.coerceAtLeast(1)
    val defaultVisible = min(56, maxVisible).coerceAtLeast(minVisible)

    // Viewport state preserves pan & zoom across live ticks; resets cleanly per instrument/timeframe.
    var visibleCountFloat by remember(instrumentKey) { mutableFloatStateOf(defaultVisible.toFloat()) }
    var rightShiftFloat by remember(instrumentKey) { mutableFloatStateOf(0f) }
    var selectedGlobalIdx by remember(instrumentKey) { mutableIntStateOf(-1) }
    var isExpandedHeight by remember { mutableStateOf(false) }

    // Ensure state adjusts gracefully when candles load from 0 -> N on first fetch
    if (totalCount > 0 && visibleCountFloat < minVisible.toFloat()) {
        visibleCountFloat = defaultVisible.toFloat()
    }
    if (totalCount > 0 && visibleCountFloat > maxVisible.toFloat()) {
        visibleCountFloat = maxVisible.toFloat()
    }

    val visibleCountInt = visibleCountFloat.roundToInt().coerceIn(minVisible, maxVisible)
    val maxRightShiftInt = max(0, totalCount - visibleCountInt)
    val rightOffsetInt = rightShiftFloat.roundToInt().coerceIn(0, maxRightShiftInt)
    val endExclusive = (totalCount - rightOffsetInt).coerceIn(0, totalCount)
    val startIdx = (endExclusive - visibleCountInt).coerceAtLeast(0)
    val visibleCandles = remember(candles, startIdx, endExclusive) {
        if (startIdx < endExclusive && endExclusive <= candles.size) {
            candles.subList(startIdx, endExclusive)
        } else {
            emptyList()
        }
    }
    val offsetStart = startIdx
    val canMoveBack = rightOffsetInt < maxRightShiftInt && totalCount > visibleCountInt
    val canMoveForward = rightOffsetInt > 0
    val canZoomIn = visibleCountInt > minVisible
    val canZoomOut = visibleCountInt < maxVisible

    val moveBack: (Int) -> Unit = { bars ->
        val step = bars.coerceAtLeast(1).toFloat()
        rightShiftFloat = (rightShiftFloat + step).coerceIn(0f, maxRightShiftInt.toFloat())
        selectedGlobalIdx = -1
    }
    val moveForward: (Int) -> Unit = { bars ->
        val step = bars.coerceAtLeast(1).toFloat()
        rightShiftFloat = (rightShiftFloat - step).coerceIn(0f, maxRightShiftInt.toFloat())
        selectedGlobalIdx = -1
    }
    val jumpOldest: () -> Unit = {
        rightShiftFloat = maxRightShiftInt.toFloat()
        selectedGlobalIdx = -1
    }
    val jumpLive: () -> Unit = {
        rightShiftFloat = 0f
        selectedGlobalIdx = -1
    }
    val zoomByFactor: (Float) -> Unit = { factor ->
        if (totalCount > 0) {
            val oldCount = visibleCountFloat.coerceIn(minVisible.toFloat(), maxVisible.toFloat())
            val oldCenterOffset = rightShiftFloat + oldCount * 0.5f
            val newCount = (oldCount * factor).coerceIn(minVisible.toFloat(), maxVisible.toFloat())
            val newMaxShift = max(0f, totalCount - newCount)
            visibleCountFloat = newCount
            rightShiftFloat = (oldCenterOffset - newCount * 0.5f).coerceIn(0f, newMaxShift)
            selectedGlobalIdx = -1
        }
    }
    val applyZoomCount: (Int) -> Unit = { targetBars ->
        if (totalCount > 0) {
            val oldCount = visibleCountFloat.coerceIn(minVisible.toFloat(), maxVisible.toFloat())
            val oldCenterOffset = rightShiftFloat + oldCount * 0.5f
            val clampedCount = targetBars.coerceIn(minVisible, maxVisible).toFloat()
            val newMaxShift = max(0f, totalCount - clampedCount)
            visibleCountFloat = clampedCount
            rightShiftFloat = if (rightOffsetInt == 0) {
                0f
            } else {
                (oldCenterOffset - clampedCount * 0.5f).coerceIn(0f, newMaxShift)
            }
            selectedGlobalIdx = -1
        }
    }
    val resetViewport: () -> Unit = {
        visibleCountFloat = defaultVisible.toFloat()
        rightShiftFloat = 0f
        selectedGlobalIdx = -1
    }

    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val axisLabelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        color = TextMuted
    )
    val liveBadgeTextStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = ObsidianVoid
    )

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isCompactWidth = maxWidth < 380.dp
            val isWideScreen = maxWidth >= 600.dp
            val targetChartHeight = when {
                isWideScreen && isExpandedHeight -> 420.dp
                isWideScreen -> 300.dp
                isExpandedHeight -> 340.dp
                isCompactWidth -> 224.dp
                else -> 256.dp
            }
            val animatedChartHeight by animateDpAsState(
                targetValue = targetChartHeight,
                animationSpec = spring(stiffness = 500f),
                label = "chartHeight"
            )
            val yAxisGutterDp = if (priceDecimals >= 4 || isWideScreen) 64.dp else 56.dp
            val yAxisGutterPx = with(LocalDensity.current) { yAxisGutterDp.toPx() }
            val bottomAxisReservePx = with(LocalDensity.current) { 20.dp.toPx() }

            Column(modifier = Modifier.padding(12.dp)) {
                // 1. Responsive Crosshair OHLC Readout + Expand Button
                val selectedLocalIdx = if (selectedGlobalIdx in startIdx until endExclusive) {
                    selectedGlobalIdx - startIdx
                } else {
                    -1
                }
                val activeLocalIdx = if (selectedLocalIdx in visibleCandles.indices) {
                    selectedLocalIdx
                } else {
                    visibleCandles.lastIndex
                }
                val activeCandle = visibleCandles.getOrNull(activeLocalIdx)
                val activeRsi = if (activeLocalIdx >= 0) {
                    indicators.rsi14.getOrNull(offsetStart + activeLocalIdx)
                } else null

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeCandle != null) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            OhlcChip("O", formatPrice(activeCandle.open, priceDecimals))
                            OhlcChip("H", formatPrice(activeCandle.high, priceDecimals))
                            OhlcChip("L", formatPrice(activeCandle.low, priceDecimals))
                            OhlcChip(
                                "C",
                                formatPrice(activeCandle.close, priceDecimals),
                                color = if (activeCandle.close >= activeCandle.open) SignalEmerald else BearishCrimson
                            )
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
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    IconButton(
                        onClick = { isExpandedHeight = !isExpandedHeight },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("chart_expand_height_button")
                    ) {
                        Icon(
                            imageVector = if (isExpandedHeight) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                            contentDescription = if (isExpandedHeight) "Compact chart height" else "Expand chart height",
                            tint = SignalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 2. Responsive Navigation (Move Back / Forward / Live) + Zoom Options Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Move Back controls
                    ChartToolIconButton(
                        icon = Icons.Filled.FirstPage,
                        contentDescription = "Jump to oldest history",
                        enabled = canMoveBack,
                        onClick = jumpOldest,
                        testTag = "chart_jump_oldest_button"
                    )
                    ChartToolIconButton(
                        icon = Icons.Filled.ChevronLeft,
                        contentDescription = "Move chart backward",
                        enabled = canMoveBack,
                        onClick = { moveBack(max(3, visibleCountInt / 4)) },
                        testTag = "chart_move_back_button"
                    )

                    // Window / Live badge
                    Surface(
                        color = if (!canMoveForward) SignalEmerald.copy(alpha = 0.16f) else QuantGold.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (!canMoveForward) SignalEmerald.copy(alpha = 0.45f) else QuantGold.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .clickable(enabled = canMoveForward) { jumpLive() }
                            .testTag("chart_jump_live_button")
                    ) {
                        val rangeLabel = if (totalCount > 0) {
                            "${startIdx + 1}–$endExclusive/$totalCount"
                        } else {
                            "0/0"
                        }
                        Text(
                            text = if (!canMoveForward) "LIVE • $rangeLabel" else "GO LIVE ($rangeLabel)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (!canMoveForward) SignalEmerald else QuantGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }

                    // Move Forward controls
                    ChartToolIconButton(
                        icon = Icons.Filled.ChevronRight,
                        contentDescription = "Move chart forward",
                        enabled = canMoveForward,
                        onClick = { moveForward(max(3, visibleCountInt / 4)) },
                        testTag = "chart_move_forward_button"
                    )
                    ChartToolIconButton(
                        icon = Icons.Filled.LastPage,
                        contentDescription = "Jump to latest candle",
                        enabled = canMoveForward,
                        onClick = jumpLive,
                        testTag = "chart_jump_latest_button"
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    // Zoom In / Out & Presets
                    ChartToolIconButton(
                        icon = Icons.Filled.ZoomOut,
                        contentDescription = "Zoom out chart",
                        enabled = canZoomOut,
                        onClick = { zoomByFactor(1.35f) },
                        testTag = "chart_zoom_out_button"
                    )
                    ChartToolIconButton(
                        icon = Icons.Filled.ZoomIn,
                        contentDescription = "Zoom in chart",
                        enabled = canZoomIn,
                        onClick = { zoomByFactor(0.72f) },
                        testTag = "chart_zoom_in_button"
                    )

                    listOf(20 to "20", 56 to "56", maxVisible to "ALL").forEach { (bars, label) ->
                        val isPresetSelected = if (label == "ALL") {
                            visibleCountInt >= maxVisible && maxVisible > 0
                        } else {
                            abs(visibleCountInt - bars.coerceAtMost(maxVisible)) <= 2
                        }
                        Surface(
                            color = if (isPresetSelected) SignalCyan.copy(alpha = 0.2f) else ObsidianCard,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isPresetSelected) SignalCyan else ObsidianBorder
                            ),
                            modifier = Modifier
                                .clickable(enabled = totalCount > 0) { applyZoomCount(bars) }
                                .testTag("chart_zoom_preset_${label.lowercase(Locale.US)}")
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isPresetSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isPresetSelected) SignalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }

                    ChartToolIconButton(
                        icon = Icons.Filled.RestartAlt,
                        contentDescription = "Reset chart zoom and position",
                        enabled = canMoveForward || visibleCountInt != defaultVisible || selectedGlobalIdx != -1,
                        onClick = resetViewport,
                        testTag = "chart_reset_view_button"
                    )
                }

                // 3. Responsive Interactive Canvas (Pan, Pinch-to-Zoom, Crosshair, Price & Time Axes)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(animatedChartHeight),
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
                        val currentTotal by rememberUpdatedState(totalCount)
                        val currentMinVis by rememberUpdatedState(minVisible)
                        val currentMaxVis by rememberUpdatedState(maxVisible)
                        val currentStartIdx by rememberUpdatedState(startIdx)
                        val currentEndExcl by rememberUpdatedState(endExclusive)
                        val currentVisCount by rememberUpdatedState(visibleCountInt)

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("candlestick_canvas")
                                .pointerInput(instrumentKey) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val downPos = down.position
                                        val downTime = down.uptimeMillis
                                        var mode = ChartGestureMode.UNDECIDED
                                        var accumDx = 0f
                                        var accumDy = 0f

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val pressed = event.changes.filter { it.pressed }
                                            if (pressed.isEmpty()) {
                                                if (mode == ChartGestureMode.UNDECIDED) {
                                                    val plotW = max(1f, size.width.toFloat() - yAxisGutterPx)
                                                    if (downPos.x <= plotW && currentVisCount > 0) {
                                                        val step = plotW / currentVisCount.toFloat()
                                                        val localIdx = (downPos.x / step)
                                                            .toInt()
                                                            .coerceIn(0, max(0, currentEndExcl - currentStartIdx - 1))
                                                        val tappedGlobal = currentStartIdx + localIdx
                                                        selectedGlobalIdx = if (selectedGlobalIdx == tappedGlobal) -1 else tappedGlobal
                                                    }
                                                }
                                                break
                                            }

                                            if (pressed.size >= 2) {
                                                mode = ChartGestureMode.PINCH
                                                val zoom = event.calculateZoom()
                                                val pan = event.calculatePan()
                                                event.changes.forEach { it.consume() }

                                                val tot = currentTotal
                                                if (tot > 0) {
                                                    val minV = currentMinVis.toFloat()
                                                    val maxV = currentMaxVis.toFloat()
                                                    val oldCount = visibleCountFloat.coerceIn(minV, maxV)
                                                    val oldCenter = rightShiftFloat + oldCount * 0.5f
                                                    val safeZoom = zoom.coerceIn(0.6f, 1.6f)
                                                    val newCount = (oldCount / safeZoom).coerceIn(minV, maxV)
                                                    val plotW = max(1f, size.width.toFloat() - yAxisGutterPx)
                                                    val slotW = max(1f, plotW / newCount)
                                                    val newMaxShift = max(0f, tot - newCount)
                                                    visibleCountFloat = newCount
                                                    rightShiftFloat = (oldCenter - newCount * 0.5f + pan.x / slotW)
                                                        .coerceIn(0f, newMaxShift)
                                                    selectedGlobalIdx = -1
                                                }
                                            } else {
                                                val change = pressed.first()
                                                val delta = change.positionChange()
                                                accumDx += delta.x
                                                accumDy += delta.y

                                                when (mode) {
                                                    ChartGestureMode.UNDECIDED -> {
                                                        val dist = kotlin.math.hypot(accumDx, accumDy)
                                                        if (dist > viewConfiguration.touchSlop) {
                                                            if (abs(accumDx) >= abs(accumDy) * 0.85f) {
                                                                mode = ChartGestureMode.PAN_X
                                                                change.consume()
                                                                val plotW = max(1f, size.width.toFloat() - yAxisGutterPx)
                                                                val slotW = max(1f, plotW / max(1, currentVisCount))
                                                                val maxShift = max(0f, (currentTotal - currentVisCount).toFloat())
                                                                rightShiftFloat = (rightShiftFloat + accumDx / slotW).coerceIn(0f, maxShift)
                                                                selectedGlobalIdx = -1
                                                            } else {
                                                                // Vertical drag belongs to parent LazyColumn
                                                                break
                                                            }
                                                        } else if (change.uptimeMillis - downTime >= viewConfiguration.longPressTimeoutMillis) {
                                                            mode = ChartGestureMode.CROSSHAIR
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            val plotW = max(1f, size.width.toFloat() - yAxisGutterPx)
                                                            val slotW = max(1f, plotW / max(1, currentVisCount))
                                                            val localIdx = (change.position.x.coerceIn(0f, plotW) / slotW)
                                                                .toInt()
                                                                .coerceIn(0, max(0, currentEndExcl - currentStartIdx - 1))
                                                            selectedGlobalIdx = currentStartIdx + localIdx
                                                            change.consume()
                                                        }
                                                    }

                                                    ChartGestureMode.PAN_X -> {
                                                        change.consume()
                                                        val plotW = max(1f, size.width.toFloat() - yAxisGutterPx)
                                                        val slotW = max(1f, plotW / max(1, currentVisCount))
                                                        val maxShift = max(0f, (currentTotal - currentVisCount).toFloat())
                                                        rightShiftFloat = (rightShiftFloat + delta.x / slotW).coerceIn(0f, maxShift)
                                                        selectedGlobalIdx = -1
                                                    }

                                                    ChartGestureMode.CROSSHAIR -> {
                                                        change.consume()
                                                        val plotW = max(1f, size.width.toFloat() - yAxisGutterPx)
                                                        val slotW = max(1f, plotW / max(1, currentVisCount))
                                                        val localIdx = (change.position.x.coerceIn(0f, plotW) / slotW)
                                                            .toInt()
                                                            .coerceIn(0, max(0, currentEndExcl - currentStartIdx - 1))
                                                        selectedGlobalIdx = currentStartIdx + localIdx
                                                    }

                                                    ChartGestureMode.PINCH -> {
                                                        change.consume()
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                        ) {
                            val totalW = size.width
                            val totalH = size.height
                            val plotW = max(40f, totalW - yAxisGutterPx)
                            val plotH = max(40f, totalH - bottomAxisReservePx)
                            val chartHeight = if (showVolume) plotH * 0.80f else plotH * 0.96f
                            val volTop = chartHeight + 6f
                            val volHeight = max(8f, plotH - volTop)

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
                            val padMin = minP - priceRange * 0.07
                            val padMax = maxP + priceRange * 0.07
                            val totalSpan = max(padMax - padMin, 1e-9)

                            fun yForPrice(p: Double): Float {
                                val norm = ((p - padMin) / totalSpan).toFloat()
                                return chartHeight - norm * (chartHeight - 12f) - 6f
                            }

                            fun priceForY(y: Float): Double {
                                val norm = ((chartHeight - 6f - y) / max(1f, chartHeight - 12f)).toDouble()
                                return padMin + norm * totalSpan
                            }

                            // 1. Horizontal Price Grid & Right Y-Axis Price Labels
                            val gridColor = ObsidianBorder.copy(alpha = 0.45f)
                            val gridSteps = if (isWideScreen || isExpandedHeight) 5 else 4
                            for (g in 1..gridSteps) {
                                val gy = chartHeight * (g / (gridSteps + 1f))
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, gy),
                                    end = Offset(plotW, gy),
                                    strokeWidth = 1f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                                )
                                val levelPrice = priceForY(gy)
                                val labelLayout = textMeasurer.measure(
                                    text = formatPrice(levelPrice, priceDecimals),
                                    style = axisLabelStyle
                                )
                                drawText(
                                    textLayoutResult = labelLayout,
                                    topLeft = Offset(
                                        x = plotW + 6f,
                                        y = (gy - labelLayout.size.height / 2f).coerceIn(0f, plotH - labelLayout.size.height)
                                    )
                                )
                            }

                            // Axis divider line
                            drawLine(
                                color = ObsidianBorder,
                                start = Offset(plotW, 0f),
                                end = Offset(plotW, plotH),
                                strokeWidth = 1f
                            )

                            val slotW = plotW / visibleCandles.size.toFloat()
                            val candleW = max(2f, min(18f, slotW * 0.64f))
                            val maxVol = max(visibleCandles.maxOf { it.volume }, 1.0)

                            clipRect(left = 0f, top = 0f, right = plotW, bottom = plotH) {
                                // SMC Killzone Session Shading (intraday 1m–1h)
                                if (showKillzones) {
                                    val sessionSpans = MarketSessionEngine.computeChartSessionSpans(visibleCandles, timeframe)
                                    sessionSpans.forEach { span ->
                                        val xStart = span.startLocalIndex * slotW
                                        val xEnd = (span.endLocalIndex + 1) * slotW
                                        val bandW = max(2f, xEnd - xStart)
                                        val accent = span.session.accent
                                        drawRect(
                                            color = accent.copy(alpha = 0.065f),
                                            topLeft = Offset(xStart, 0f),
                                            size = Size(bandW, chartHeight)
                                        )
                                        drawLine(
                                            color = accent.copy(alpha = 0.45f),
                                            start = Offset(xStart, 0f),
                                            end = Offset(xEnd, 0f),
                                            strokeWidth = 2f
                                        )
                                        if (bandW >= 34f) {
                                            val kzLayout = textMeasurer.measure(
                                                text = span.session.shortLabel,
                                                style = liveBadgeTextStyle.copy(
                                                    color = accent.copy(alpha = 0.85f),
                                                    fontSize = 8.5.sp
                                                )
                                            )
                                            drawText(
                                                textLayoutResult = kzLayout,
                                                topLeft = Offset(
                                                    x = xStart + 4f,
                                                    y = 4f
                                                )
                                            )
                                        }
                                    }
                                }

                                // Asian Range High / Low Liquidity Lines (ASH / ASL)
                                if (showAsianRange) {
                                    val asianRange = MarketSessionEngine.computeAsianRange(visibleCandles, timeframe)
                                    if (asianRange != null) {
                                        val xOrigin = asianRange.startLocalIndex * slotW
                                        listOf(
                                            Triple(asianRange.high, "ASH", asianRange.highSwept),
                                            Triple(asianRange.low, "ASL", asianRange.lowSwept)
                                        ).forEach { (levelPrice, tag, swept) ->
                                            if (levelPrice in padMin..padMax) {
                                                val ly = yForPrice(levelPrice)
                                                val lineColor = if (swept) QuantGold else SignalCyan
                                                drawLine(
                                                    color = lineColor.copy(alpha = 0.80f),
                                                    start = Offset(xOrigin, ly),
                                                    end = Offset(plotW, ly),
                                                    strokeWidth = 1.4f,
                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                                                )
                                                val label = if (swept) "$tag SWEPT" else tag
                                                val ashLayout = textMeasurer.measure(
                                                    text = label,
                                                    style = liveBadgeTextStyle.copy(color = ObsidianVoid, fontSize = 8.5.sp)
                                                )
                                                val bW = ashLayout.size.width + 8f
                                                val bH = ashLayout.size.height + 3f
                                                val bX = (xOrigin + 4f).coerceIn(2f, max(2f, plotW - bW - 2f))
                                                val bY = (ly - bH / 2f).coerceIn(2f, max(2f, chartHeight - bH - 2f))
                                                drawRoundRect(
                                                    color = lineColor.copy(alpha = 0.90f),
                                                    topLeft = Offset(bX, bY),
                                                    size = Size(bW, bH),
                                                    cornerRadius = CornerRadius(3f, 3f)
                                                )
                                                drawText(
                                                    textLayoutResult = ashLayout,
                                                    topLeft = Offset(bX + 4f, bY + 1.5f)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Institutional Key Liquidity Levels: Previous Day (PDH/PDL) & Previous Week (PWH/PWL)
                                if (showKeyLevels && keyLiquidityLevels != null) {
                                    data class KeyLineSpec(
                                        val price: Double?,
                                        val tag: String,
                                        val swept: Boolean,
                                        val color: Color,
                                        val strokeWidth: Float,
                                        val dashOn: Float,
                                        val dashOff: Float
                                    )
                                    val specs = listOf(
                                        KeyLineSpec(keyLiquidityLevels.pdh, "PDH", keyLiquidityLevels.pdhSwept, SignalEmerald, 1.5f, 10f, 5f),
                                        KeyLineSpec(keyLiquidityLevels.pdl, "PDL", keyLiquidityLevels.pdlSwept, BearishCrimson, 1.5f, 10f, 5f),
                                        KeyLineSpec(keyLiquidityLevels.pwh, "PWH", keyLiquidityLevels.pwhSwept, QuantGold, 1.9f, 14f, 6f),
                                        KeyLineSpec(keyLiquidityLevels.pwl, "PWL", keyLiquidityLevels.pwlSwept, QuantGold, 1.9f, 14f, 6f)
                                    )
                                    specs.forEach { spec ->
                                        val lvl = spec.price ?: return@forEach
                                        if (lvl in padMin..padMax) {
                                            val ly = yForPrice(lvl)
                                            val effectiveColor = if (spec.swept) QuantGold.copy(alpha = 0.72f) else spec.color
                                            drawLine(
                                                color = effectiveColor.copy(alpha = 0.85f),
                                                start = Offset(0f, ly),
                                                end = Offset(plotW, ly),
                                                strokeWidth = spec.strokeWidth,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(spec.dashOn, spec.dashOff))
                                            )
                                            val badgeText = if (spec.swept) "${spec.tag} SWEPT" else spec.tag
                                            val layout = textMeasurer.measure(
                                                text = badgeText,
                                                style = liveBadgeTextStyle.copy(color = ObsidianVoid, fontSize = 8.5.sp)
                                            )
                                            val bW = layout.size.width + 8f
                                            val bH = layout.size.height + 3f
                                            val bX = (plotW - bW - 4f).coerceAtLeast(2f)
                                            val bY = (ly - bH / 2f).coerceIn(2f, max(2f, chartHeight - bH - 2f))
                                            drawRoundRect(
                                                color = effectiveColor.copy(alpha = 0.92f),
                                                topLeft = Offset(bX, bY),
                                                size = Size(bW, bH),
                                                cornerRadius = CornerRadius(3f, 3f)
                                            )
                                            drawText(
                                                textLayoutResult = layout,
                                                topLeft = Offset(bX + 4f, bY + 1.5f)
                                            )
                                        }
                                    }
                                }

                                // Volume bars
                                if (showVolume) {
                                    visibleCandles.forEachIndexed { i, c ->
                                        val xCenter = i * slotW + slotW / 2f
                                        val barH = ((c.volume / maxVol) * volHeight).toFloat().coerceAtLeast(2f)
                                        val color = if (c.close >= c.open) SignalEmerald.copy(alpha = 0.28f) else BearishCrimson.copy(alpha = 0.28f)
                                        drawRect(
                                            color = color,
                                            topLeft = Offset(xCenter - candleW / 2f, plotH - barH),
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

                                // Non-repainting Order Blocks, Fair Value Gaps, Equilibrium & BSL/SSL Liquidity Pools
                                val obSnap = orderBlockSnapshot
                                if (obSnap != null) {
                                    // 1. Dealing Range Equilibrium (50%) dashed midline
                                    if (showEquilibrium && obSnap.equilibriumPrice in padMin..padMax) {
                                        val eqY = yForPrice(obSnap.equilibriumPrice)
                                        drawLine(
                                            color = QuantGold.copy(alpha = 0.42f),
                                            start = Offset(0f, eqY),
                                            end = Offset(plotW, eqY),
                                            strokeWidth = 1.2f,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f))
                                        )
                                        val eqTag = textMeasurer.measure(
                                            text = "EQ 50%",
                                            style = liveBadgeTextStyle.copy(color = QuantGold, fontSize = 8.sp)
                                        )
                                        drawText(
                                            textLayoutResult = eqTag,
                                            topLeft = Offset(4f, (eqY - eqTag.size.height - 2f).coerceIn(2f, max(2f, chartHeight - eqTag.size.height - 2f)))
                                        )
                                    }

                                    // 2. Open Fair Value Gaps (top 2)
                                    if (showFvg) obSnap.fairValueGaps
                                        .filter { !it.filled }
                                        .takeLast(2)
                                        .forEach { fvg ->
                                            val startLocal = (fvg.candleIndex - offsetStart).coerceAtLeast(0)
                                            if (startLocal < visibleCandles.size) {
                                                val topP = min(fvg.gapHigh, padMax)
                                                val botP = max(fvg.gapLow, padMin)
                                                if (topP > botP) {
                                                    val xStart = (startLocal * slotW).coerceIn(0f, plotW)
                                                    val yTop = yForPrice(topP)
                                                    val yBot = yForPrice(botP)
                                                    val boxH = max(4f, yBot - yTop)
                                                    val fvgColor = if (fvg.type == OrderBlockType.BULLISH) SignalCyan else QuantGold
                                                    drawRect(
                                                        color = fvgColor.copy(alpha = 0.11f),
                                                        topLeft = Offset(xStart, yTop),
                                                        size = Size(max(12f, plotW - xStart), boxH)
                                                    )
                                                    drawRect(
                                                        color = fvgColor.copy(alpha = 0.30f),
                                                        topLeft = Offset(xStart, yTop),
                                                        size = Size(max(12f, plotW - xStart), boxH),
                                                        style = Stroke(width = 1f)
                                                    )
                                                    val fvgLayout = textMeasurer.measure(
                                                        text = "FVG",
                                                        style = liveBadgeTextStyle.copy(color = fvgColor, fontSize = 8.sp)
                                                    )
                                                    drawText(
                                                        textLayoutResult = fvgLayout,
                                                        topLeft = Offset(
                                                            x = (plotW - fvgLayout.size.width - 4f).coerceAtLeast(xStart + 2f),
                                                            y = yTop.coerceIn(2f, max(2f, chartHeight - fvgLayout.size.height - 2f))
                                                        )
                                                    )
                                                }
                                            }
                                        }

                                    // 3. Active Order Blocks (top 3 Bullish + top 3 Bearish)
                                    val drawnObs = if (showOrderBlocks) {
                                        obSnap.activeBullishObs.take(3) + obSnap.activeBearishObs.take(3)
                                    } else emptyList()
                                    drawnObs.forEach { ob ->
                                        val topP = min(ob.zoneHigh, padMax)
                                        val botP = max(ob.zoneLow, padMin)
                                        if (topP <= botP) return@forEach
                                        val xStart = max(0, ob.originCandleIndex - offsetStart) * slotW
                                        val clampedX = xStart.coerceIn(0f, plotW - 12f)
                                        val yTop = yForPrice(topP)
                                        val yBot = yForPrice(botP)
                                        val zoneH = max(8f, yBot - yTop)
                                        val isBull = ob.type == OrderBlockType.BULLISH
                                        val obColor = if (isBull) SignalEmerald else BearishCrimson
                                        val fillAlpha = if (ob.status == OrderBlockStatus.UNMITIGATED) 0.16f else 0.09f

                                        // Zone shaded box
                                        drawRect(
                                            color = obColor.copy(alpha = fillAlpha),
                                            topLeft = Offset(clampedX, yTop),
                                            size = Size(max(12f, plotW - clampedX), zoneH)
                                        )
                                        // Strong left origin accent edge
                                        drawLine(
                                            color = obColor.copy(alpha = 0.85f),
                                            start = Offset(clampedX, yTop),
                                            end = Offset(clampedX, yTop + zoneH),
                                            strokeWidth = 3f
                                        )
                                        // Top/bottom zone borders
                                        drawLine(
                                            color = obColor.copy(alpha = 0.55f),
                                            start = Offset(clampedX, yTop),
                                            end = Offset(plotW, yTop),
                                            strokeWidth = 1f
                                        )
                                        drawLine(
                                            color = obColor.copy(alpha = 0.55f),
                                            start = Offset(clampedX, yTop + zoneH),
                                            end = Offset(plotW, yTop + zoneH),
                                            strokeWidth = 1f
                                        )
                                        // Dashed 50% mean threshold midline
                                        if (ob.midPrice in padMin..padMax) {
                                            val midY = yForPrice(ob.midPrice)
                                            drawLine(
                                                color = obColor.copy(alpha = 0.40f),
                                                start = Offset(clampedX, midY),
                                                end = Offset(plotW, midY),
                                                strokeWidth = 1f,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                                            )
                                        }

                                        // Compact pill label (e.g. BULL OB A+ or TESTED)
                                        val pillText = if (ob.status == OrderBlockStatus.TESTED) {
                                            "${ob.type.shortLabel} ${ob.grade.label} • T"
                                        } else {
                                            "${ob.type.shortLabel} ${ob.grade.label}"
                                        }
                                        val obTagLayout = textMeasurer.measure(
                                            text = pillText,
                                            style = liveBadgeTextStyle.copy(color = ObsidianVoid, fontSize = 9.5.sp)
                                        )
                                        val pillW = obTagLayout.size.width + 10f
                                        val pillH = obTagLayout.size.height + 4f
                                        val pillX = (clampedX + 5f).coerceIn(2f, max(2f, plotW - pillW - 2f))
                                        val pillY = (yTop + 2f).coerceIn(2f, max(2f, chartHeight - pillH - 2f))
                                        drawRoundRect(
                                            color = obColor.copy(alpha = 0.88f),
                                            topLeft = Offset(pillX, pillY),
                                            size = Size(pillW, pillH),
                                            cornerRadius = CornerRadius(3f, 3f)
                                        )
                                        drawText(
                                            textLayoutResult = obTagLayout,
                                            topLeft = Offset(pillX + 4f, pillY + 1.5f)
                                        )
                                    }

                                    // 4. BSL / SSL Liquidity Pools (top 2 active each + up to 1 recent swept)
                                    val drawnPools = if (showLiquidity) {
                                        val bslActive = obSnap.liquidityPools.filter { it.type == LiquidityPoolType.BSL && !it.swept }.take(2)
                                        val sslActive = obSnap.liquidityPools.filter { it.type == LiquidityPoolType.SSL && !it.swept }.take(2)
                                        val sweptPool = obSnap.liquidityPools.filter { it.swept }.take(1)
                                        bslActive + sslActive + sweptPool
                                    } else emptyList()
                                    drawnPools.forEach { pool ->
                                        if (pool.price !in padMin..padMax) return@forEach
                                        val py = yForPrice(pool.price)
                                        val lpColor = when {
                                            pool.swept -> QuantGold
                                            pool.type == LiquidityPoolType.BSL -> BearishCrimson
                                            else -> SignalEmerald
                                        }
                                        val xStart = max(0, pool.firstCandleIndex - offsetStart) * slotW
                                        val clampedX = xStart.coerceIn(0f, plotW - 18f)
                                        drawLine(
                                            color = lpColor.copy(alpha = 0.72f),
                                            start = Offset(clampedX, py),
                                            end = Offset(plotW, py),
                                            strokeWidth = 1.3f,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 4f))
                                        )
                                        val label = buildString {
                                            append(pool.type.shortLabel)
                                            if (pool.touches >= 2) append(" ${pool.touches}×")
                                            if (pool.swept) append(" SWEPT")
                                        }
                                        val lpLayout = textMeasurer.measure(
                                            text = label,
                                            style = liveBadgeTextStyle.copy(color = ObsidianVoid, fontSize = 9.5.sp)
                                        )
                                        val pW = lpLayout.size.width + 10f
                                        val pH = lpLayout.size.height + 4f
                                        val pX = (plotW - pW - 4f).coerceIn(2f, max(2f, plotW - pW - 2f))
                                        val pY = (py - pH / 2f).coerceIn(2f, max(2f, chartHeight - pH - 2f))
                                        drawRoundRect(
                                            color = lpColor.copy(alpha = 0.86f),
                                            topLeft = Offset(pX, pY),
                                            size = Size(pW, pH),
                                            cornerRadius = CornerRadius(3f, 3f)
                                        )
                                        drawText(
                                            textLayoutResult = lpLayout,
                                            topLeft = Offset(pX + 4f, pY + 1f)
                                        )
                                    }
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
                                        strokeWidth = if (candleW > 6f) 2f else 1.5f,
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
                                    drawPath(ema9Path, color = SignalCyan, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
                                    drawPath(ema21Path, color = QuantGold, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
                                }

                                // Rightmost visible close line
                                val lastClose = visibleCandles.last().close
                                val lastY = yForPrice(lastClose)
                                drawLine(
                                    color = SignalEmerald.copy(alpha = 0.55f),
                                    start = Offset(0f, lastY),
                                    end = Offset(plotW, lastY),
                                    strokeWidth = 1.5f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                                )

                                // Automated SL / TP / Entry / Pending Limit-Stop Price Lines
                                fun drawOrderOverlayLine(price: Double, tag: String, lineColor: Color) {
                                    if (price < padMin || price > padMax) return
                                    val ly = yForPrice(price)
                                    drawLine(
                                        color = lineColor.copy(alpha = 0.85f),
                                        start = Offset(0f, ly),
                                        end = Offset(plotW, ly),
                                        strokeWidth = 1.6f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f))
                                    )
                                    val tagLayout = textMeasurer.measure(
                                        text = "$tag ${formatPrice(price, priceDecimals)}",
                                        style = liveBadgeTextStyle.copy(color = ObsidianVoid, fontSize = 9.sp)
                                    )
                                    val pillW = tagLayout.size.width + 10f
                                    val pillH = tagLayout.size.height + 4f
                                    val pillY = (ly - pillH / 2f).coerceIn(2f, max(2f, chartHeight - pillH - 2f))
                                    drawRoundRect(
                                        color = lineColor.copy(alpha = 0.92f),
                                        topLeft = Offset(6f, pillY),
                                        size = Size(pillW, pillH),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                    drawText(
                                        textLayoutResult = tagLayout,
                                        topLeft = Offset(11f, pillY + 2f)
                                    )
                                }

                                activePositions.forEach { pos ->
                                    drawOrderOverlayLine(pos.entryPrice, "ENTRY", SignalCyan)
                                    pos.stopLoss?.let { sl ->
                                        val tag = if (pos.trailingStopPct != null) "TRAIL SL" else "SL"
                                        drawOrderOverlayLine(sl, tag, BearishCrimson)
                                    }
                                    pos.takeProfit?.let { tp ->
                                        drawOrderOverlayLine(tp, "TP", SignalEmerald)
                                    }
                                }
                                pendingOrders.forEach { ord ->
                                    ord.limitPrice?.let { lp ->
                                        drawOrderOverlayLine(lp, "${ord.orderType} ${ord.side}", QuantGold)
                                    }
                                    ord.stopLoss?.let { sl -> drawOrderOverlayLine(sl, "ORD SL", BearishCrimson.copy(alpha = 0.7f)) }
                                    ord.takeProfit?.let { tp -> drawOrderOverlayLine(tp, "ORD TP", SignalEmerald.copy(alpha = 0.7f)) }
                                }

                                // Multi-Repo BUY / SELL Signal Markers
                                if (showSignals) signalMarkers.forEach { marker ->
                                    val localIdx = marker.candleIndex - offsetStart
                                    if (localIdx in visibleCandles.indices) {
                                        val c = visibleCandles[localIdx]
                                        val x = localIdx * slotW + slotW / 2f
                                        val markerSize = max(6f, min(11f, candleW * 0.9f))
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
                                if (selectedLocalIdx in visibleCandles.indices) {
                                    val selX = selectedLocalIdx * slotW + slotW / 2f
                                    val selY = yForPrice(visibleCandles[selectedLocalIdx].close)
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.55f),
                                        start = Offset(selX, 0f),
                                        end = Offset(selX, plotH),
                                        strokeWidth = 1.5f
                                    )
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.35f),
                                        start = Offset(0f, selY),
                                        end = Offset(plotW, selY),
                                        strokeWidth = 1.5f
                                    )
                                    drawCircle(
                                        color = SignalCyan,
                                        radius = 5.5f,
                                        center = Offset(selX, selY)
                                    )
                                }
                            }

                            // Highlighted Current/Window Price Badge on Y-axis
                            val lastCloseVal = visibleCandles.last().close
                            val badgeY = yForPrice(lastCloseVal).coerceIn(10f, plotH - 12f)
                            val badgeLayout = textMeasurer.measure(
                                text = formatPrice(lastCloseVal, priceDecimals),
                                style = liveBadgeTextStyle
                            )
                            val badgeColor = if (visibleCandles.last().close >= visibleCandles.last().open) SignalEmerald else BearishCrimson
                            drawRoundRect(
                                color = badgeColor,
                                topLeft = Offset(plotW + 3f, badgeY - badgeLayout.size.height / 2f - 2f),
                                size = Size(
                                    width = (yAxisGutterPx - 4f).coerceAtLeast(badgeLayout.size.width + 8f),
                                    height = badgeLayout.size.height + 4f
                                ),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                            drawText(
                                textLayoutResult = badgeLayout,
                                topLeft = Offset(plotW + 7f, badgeY - badgeLayout.size.height / 2f)
                            )

                            // Bottom X-axis Time Labels (start, mid, end)
                            val timeIndices = if (isWideScreen) {
                                listOf(0, visibleCandles.size / 3, (visibleCandles.size * 2) / 3, visibleCandles.lastIndex)
                            } else {
                                listOf(0, visibleCandles.size / 2, visibleCandles.lastIndex)
                            }.distinct().filter { it in visibleCandles.indices }

                            timeIndices.forEach { localI ->
                                val tickX = localI * slotW + slotW / 2f
                                val timeLayout = textMeasurer.measure(
                                    text = formatTimeLabel(visibleCandles[localI].timestampMs),
                                    style = axisLabelStyle
                                )
                                val drawX = (tickX - timeLayout.size.width / 2f)
                                    .coerceIn(0f, max(0f, plotW - timeLayout.size.width))
                                drawText(
                                    textLayoutResult = timeLayout,
                                    topLeft = Offset(drawX, plotH + 4f)
                                )
                            }
                        }
                    }
                }

                // 4. Visual Timeline Position Bar (shows pan window & zoom fraction across loaded history)
                if (totalCount > 1) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(4.dp)
                            .background(ObsidianCard, RoundedCornerShape(4.dp))
                    ) {
                        val leftFrac = (startIdx.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
                        val widthFrac = (visibleCandles.size.toFloat() / totalCount.toFloat()).coerceIn(0.04f, 1f)
                        drawRoundRect(
                            color = if (canMoveForward) QuantGold else SignalCyan,
                            topLeft = Offset(size.width * leftFrac, 0f),
                            size = Size(max(12f, size.width * widthFrac), size.height),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }

                // 5. Responsive Legend & Gesture Hint Row
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (showEma) {
                            Text("EMA 9", style = MaterialTheme.typography.labelSmall, color = SignalCyan)
                            Text("EMA 21", style = MaterialTheme.typography.labelSmall, color = QuantGold)
                        }
                        if (showBollinger) {
                            Text("BB(20,2)", style = MaterialTheme.typography.labelSmall, color = SignalCyan.copy(alpha = 0.8f))
                        }
                        if (showOrderBlocks && orderBlockSnapshot != null) {
                            Text("OB", style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                        }
                        if (showFvg && orderBlockSnapshot != null) {
                            Text("FVG", style = MaterialTheme.typography.labelSmall, color = QuantGold)
                        }
                        if (showLiquidity && orderBlockSnapshot != null) {
                            Text("BSL/SSL", style = MaterialTheme.typography.labelSmall, color = BearishCrimson)
                        }
                        if (showEquilibrium && orderBlockSnapshot != null) {
                            Text("EQ", style = MaterialTheme.typography.labelSmall, color = QuantGold.copy(alpha = 0.85f))
                        }
                        if (showKillzones) {
                            Text("KZ", style = MaterialTheme.typography.labelSmall, color = SignalCyan.copy(alpha = 0.85f))
                        }
                        if (showAsianRange) {
                            Text("ASH/ASL", style = MaterialTheme.typography.labelSmall, color = SignalCyan)
                        }
                        if (showKeyLevels && keyLiquidityLevels != null) {
                            Text("PDH/PDL", style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                            if (keyLiquidityLevels.pwh != null || keyLiquidityLevels.pwl != null) {
                                Text("PWH/PWL", style = MaterialTheme.typography.labelSmall, color = QuantGold)
                            }
                        }
                        if (showSignals && signalMarkers.isNotEmpty()) {
                            Text("▲ BUY", style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                            Text("▼ SELL", style = MaterialTheme.typography.labelSmall, color = BearishCrimson)
                        }
                    }
                    Text(
                        text = "Swipe ◀ ▶ pan • Pinch zoom • Tap/Hold OHLC",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartToolIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            if (enabled) ObsidianBorder else ObsidianBorder.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) SignalCyan else TextMuted.copy(alpha = 0.38f),
                modifier = Modifier.size(18.dp)
            )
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

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val curveHeight = if (maxWidth >= 600.dp) 184.dp else 148.dp
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(curveHeight)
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
