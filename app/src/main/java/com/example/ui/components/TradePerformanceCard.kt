package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EquityCurvePoint
import com.example.engine.PerformanceWindow
import com.example.engine.RiskAnalyticsEngine
import com.example.engine.TradePerformanceEngine
import com.example.engine.TradePerformanceSummary
import com.example.model.Position
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun TradePerformanceCard(
    positions: List<Position>,
    initialCapitalUsd: Double,
    liveUnrealizedPnlUsd: Double,
    modifier: Modifier = Modifier
) {
    var selectedWindow by remember { mutableStateOf(PerformanceWindow.ALL) }
    var showDrawdownChart by remember { mutableStateOf(false) }
    var showBreakdowns by remember { mutableStateOf(false) }
    var scrubbedIndex by remember { mutableStateOf<Int?>(null) }

    val summary = remember(positions, initialCapitalUsd, liveUnrealizedPnlUsd, selectedWindow) {
        TradePerformanceEngine.compute(
            allPositions = positions,
            initialCapitalUsd = initialCapitalUsd,
            liveUnrealizedPnlUsd = liveUnrealizedPnlUsd,
            window = selectedWindow
        )
    }

    val returnColor = when {
        summary.totalClosedTrades == 0 -> TextMuted
        summary.totalNetPnlUsd >= 0.0 -> SignalEmerald
        else -> BearishCrimson
    }
    val pfColor = when {
        summary.totalClosedTrades == 0 -> TextMuted
        summary.hasInfiniteProfitFactor || summary.profitFactor >= 1.5 -> SignalEmerald
        summary.profitFactor >= 1.0 -> SignalCyan
        else -> BearishCrimson
    }
    val winRateColor = when {
        summary.totalClosedTrades == 0 -> TextMuted
        summary.winRatePct >= 55.0 -> SignalEmerald
        summary.winRatePct >= 45.0 -> QuantGold
        else -> BearishCrimson
    }

    val activeScrubPoint = scrubbedIndex?.let { idx ->
        summary.equityCurve.getOrNull(idx.coerceIn(0, (summary.equityCurve.size - 1).coerceAtLeast(0)))
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("trade_performance_card")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            val isWide = maxWidth >= 500.dp

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = SignalEmerald.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.3f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.ShowChart,
                                    contentDescription = null,
                                    tint = SignalEmerald,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "Trade Performance",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 17.sp,
                                    lineHeight = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.2).sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (summary.totalClosedTrades == 0) {
                                    "Closed-trade equity curve & KPIs"
                                } else {
                                    "${summary.totalClosedTrades} closed • ${summary.winningTrades}W / ${summary.losingTrades}L" +
                                        if (summary.breakevenTrades > 0) " / ${summary.breakevenTrades}BE" else ""
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 11.5.sp
                                ),
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        color = returnColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, returnColor.copy(alpha = 0.35f))
                    ) {
                        val sign = if (summary.totalReturnPct >= 0.0) "+" else ""
                        Text(
                            text = if (summary.totalClosedTrades == 0) "0.00%" else "$sign${String.format(Locale.US, "%.2f", summary.totalReturnPct)}%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = returnColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }

                // Compact Controls Row: Window + Curve Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = ObsidianCard,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.weight(1.35f)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            PerformanceWindow.entries.forEach { win ->
                                val selected = selectedWindow == win
                                Surface(
                                    color = if (selected) SignalEmerald.copy(alpha = 0.16f) else Color.Transparent,
                                    shape = RoundedCornerShape(7.dp),
                                    border = if (selected) BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.45f)) else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable {
                                            selectedWindow = win
                                            scrubbedIndex = null
                                        }
                                        .testTag("perf_window_${win.name.lowercase(Locale.US)}")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                        Text(
                                            text = win.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) SignalEmerald else TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        color = ObsidianCard,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            CurveModeSegment(
                                label = "Equity",
                                selected = !showDrawdownChart,
                                accent = SignalCyan,
                                onClick = { showDrawdownChart = false },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("perf_mode_equity")
                            )
                            CurveModeSegment(
                                label = "DD %",
                                selected = showDrawdownChart,
                                accent = BearishCrimson,
                                onClick = { showDrawdownChart = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("perf_mode_drawdown")
                            )
                        }
                    }
                }

                // Interactive Equity Curve / Drawdown Chart
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val displayPoint = activeScrubPoint ?: summary.equityCurve.lastOrNull()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = if (showDrawdownChart) "EQUITY DRAWDOWN" else "CUMULATIVE EQUITY CURVE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = TextMuted
                                )
                                if (displayPoint != null) {
                                    Text(
                                        text = if (showDrawdownChart) {
                                            "-${String.format(Locale.US, "%.2f", displayPoint.drawdownPct)}%"
                                        } else {
                                            "$${String.format(Locale.US, "%,.2f", displayPoint.equityUsd)}"
                                        },
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = if (showDrawdownChart) {
                                            if (displayPoint.drawdownPct > 0.05) BearishCrimson else SignalEmerald
                                        } else {
                                            if (displayPoint.equityUsd >= summary.startCapitalUsd) SignalEmerald else BearishCrimson
                                        }
                                    )
                                }
                            }

                            if (displayPoint != null) {
                                val badgeText = when {
                                    displayPoint.isLivePoint -> "LIVE MTM"
                                    displayPoint.symbol != null -> "${displayPoint.label} • ${displayPoint.symbol}"
                                    else -> displayPoint.label
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (displayPoint.isLivePoint) SignalCyan else TextMuted,
                                        maxLines = 1
                                    )
                                    val tradeDelta = displayPoint.tradePnlUsd
                                    if (tradeDelta != null) {
                                        Text(
                                            text = RiskAnalyticsEngine.formatSignedCurrency(tradeDelta),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (tradeDelta >= 0.0) SignalEmerald else BearishCrimson
                                        )
                                    }
                                }
                            }
                        }

                        if (summary.equityCurve.size >= 2) {
                            EquityCurveCanvas(
                                points = summary.equityCurve,
                                baselineEquity = summary.startCapitalUsd,
                                showDrawdown = showDrawdownChart,
                                scrubbedIndex = scrubbedIndex,
                                onScrub = { scrubbedIndex = it }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ShowChart,
                                        contentDescription = null,
                                        tint = TextMuted.copy(alpha = 0.6f),
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Text(
                                        text = "Close your first paper trade to plot the live equity curve",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        }

                        // Subtle chart footer
                        if (summary.equityCurve.size >= 2) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Start $${String.format(Locale.US, "%,.0f", summary.startCapitalUsd)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = TextMuted
                                )
                                Text(
                                    text = if (scrubbedIndex != null) "Tap to release" else "Drag chart to inspect",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = TextMuted.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = "Max DD -${String.format(Locale.US, "%.2f", summary.maxDrawdownPct)}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = if (summary.maxDrawdownPct > 0.05) BearishCrimson else TextMuted
                                )
                            }
                        }
                    }
                }

                // Primary KPI Grid: Win Rate, Profit Factor, Expectancy, Max Drawdown
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PerfKpiTile(
                            label = "WIN RATE",
                            value = if (summary.totalClosedTrades == 0) "--" else "${String.format(Locale.US, "%.1f", summary.winRatePct)}%",
                            sub = "${summary.winningTrades}W / ${summary.losingTrades}L",
                            accent = winRateColor,
                            modifier = Modifier.weight(1f)
                        )
                        PerfKpiTile(
                            label = "PROFIT FACTOR",
                            value = TradePerformanceEngine.formatProfitFactor(summary),
                            sub = "Gross W / L",
                            accent = pfColor,
                            modifier = Modifier.weight(1f)
                        )
                        PerfKpiTile(
                            label = "EXPECTANCY",
                            value = if (summary.totalClosedTrades == 0) "--" else RiskAnalyticsEngine.formatSignedCurrency(summary.expectancyUsd),
                            sub = "Avg / trade",
                            accent = if (summary.expectancyUsd >= 0.0) SignalCyan else BearishCrimson,
                            modifier = Modifier.weight(1f)
                        )
                        PerfKpiTile(
                            label = "MAX DRAWDOWN",
                            value = if (summary.totalClosedTrades == 0) "--" else "-${String.format(Locale.US, "%.2f", summary.maxDrawdownPct)}%",
                            sub = "-$${String.format(Locale.US, "%,.0f", summary.maxDrawdownUsd)}",
                            accent = if (summary.maxDrawdownPct > 5.0) BearishCrimson else QuantGold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PerfKpiTile(
                                label = "WIN RATE",
                                value = if (summary.totalClosedTrades == 0) "--" else "${String.format(Locale.US, "%.1f", summary.winRatePct)}%",
                                sub = "${summary.winningTrades}W / ${summary.losingTrades}L",
                                accent = winRateColor,
                                modifier = Modifier.weight(1f)
                            )
                            PerfKpiTile(
                                label = "PROFIT FACTOR",
                                value = TradePerformanceEngine.formatProfitFactor(summary),
                                sub = "Gross W / L",
                                accent = pfColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PerfKpiTile(
                                label = "EXPECTANCY",
                                value = if (summary.totalClosedTrades == 0) "--" else RiskAnalyticsEngine.formatSignedCurrency(summary.expectancyUsd),
                                sub = "Avg per trade",
                                accent = if (summary.expectancyUsd >= 0.0) SignalCyan else BearishCrimson,
                                modifier = Modifier.weight(1f)
                            )
                            PerfKpiTile(
                                label = "MAX DRAWDOWN",
                                value = if (summary.totalClosedTrades == 0) "--" else "-${String.format(Locale.US, "%.2f", summary.maxDrawdownPct)}%",
                                sub = "-$${String.format(Locale.US, "%,.0f", summary.maxDrawdownUsd)}",
                                accent = if (summary.maxDrawdownPct > 5.0) BearishCrimson else QuantGold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Compact Win/Loss Split Bar & Secondary Metrics
                if (summary.totalClosedTrades > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WinLossDistributionBar(summary)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactMetricPill(
                                label = "AVG WIN",
                                value = "+$${String.format(Locale.US, "%,.0f", summary.avgWinUsd)}",
                                color = SignalEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            CompactMetricPill(
                                label = "AVG LOSS",
                                value = "-$${String.format(Locale.US, "%,.0f", summary.avgLossUsd)}",
                                color = BearishCrimson,
                                modifier = Modifier.weight(1f)
                            )
                            CompactMetricPill(
                                label = "PAYOFF",
                                value = if (summary.avgLossUsd > 0.0) "${String.format(Locale.US, "%.2f", summary.payoffRatio)}x" else "--",
                                color = SignalCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Expandable Breakdown Section (keeps Portfolio dense by default)
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showBreakdowns = !showBreakdowns }
                                .testTag("perf_toggle_breakdown")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Exit & Pair Breakdown • Best ${RiskAnalyticsEngine.formatSignedCurrency(summary.bestTradeUsd)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (showBreakdowns) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (showBreakdowns) "Collapse breakdown" else "Expand breakdown",
                                    tint = SignalCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = showBreakdowns,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Best / Worst / Streak summary strip
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CompactMetricPill(
                                        label = "BEST TRADE",
                                        value = RiskAnalyticsEngine.formatSignedCurrency(summary.bestTradeUsd),
                                        color = SignalEmerald,
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactMetricPill(
                                        label = "WORST TRADE",
                                        value = RiskAnalyticsEngine.formatSignedCurrency(summary.worstTradeUsd),
                                        color = BearishCrimson,
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactMetricPill(
                                        label = "MAX STREAK",
                                        value = "${summary.maxConsecutiveWins}W / ${summary.maxConsecutiveLosses}L",
                                        color = QuantGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Exit Reason Breakdown
                                if (summary.exitReasonBreakdown.isNotEmpty()) {
                                    Surface(
                                        color = ObsidianCard,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, ObsidianBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "BY EXIT REASON",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = PlusJakartaFontFamily,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = 0.6.sp
                                                ),
                                                color = TextMuted
                                            )
                                            summary.exitReasonBreakdown.forEachIndexed { idx, stat ->
                                                val accent = when (stat.reasonCode) {
                                                    "TAKE_PROFIT" -> SignalEmerald
                                                    "STOP_LOSS" -> BearishCrimson
                                                    "TRAILING_STOP" -> QuantGold
                                                    else -> SignalCyan
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(7.dp)
                                                                .background(accent, CircleShape)
                                                        )
                                                        Text(
                                                            text = "${stat.displayLabel} (${stat.count})",
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                fontFamily = PlusJakartaFontFamily,
                                                                fontSize = 12.sp
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                    Text(
                                                        text = RiskAnalyticsEngine.formatSignedCurrency(stat.totalPnlUsd),
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        color = if (stat.totalPnlUsd >= 0.0) SignalEmerald else BearishCrimson
                                                    )
                                                }
                                                if (idx < summary.exitReasonBreakdown.lastIndex) {
                                                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.4f))
                                                }
                                            }
                                        }
                                    }
                                }

                                // Top Pairs Breakdown
                                if (summary.symbolBreakdown.isNotEmpty()) {
                                    Surface(
                                        color = ObsidianCard,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, ObsidianBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "BY INSTRUMENT",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = PlusJakartaFontFamily,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = 0.6.sp
                                                ),
                                                color = TextMuted
                                            )
                                            summary.symbolBreakdown.take(6).forEachIndexed { idx, symStat ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(
                                                            text = symStat.symbol,
                                                            style = MaterialTheme.typography.labelLarge.copy(
                                                                fontFamily = PlusJakartaFontFamily,
                                                                fontSize = 12.sp,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = "${symStat.tradeCount}T • ${String.format(Locale.US, "%.0f", symStat.winRatePct)}% W",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontSize = 10.sp
                                                            ),
                                                            color = TextMuted
                                                        )
                                                    }
                                                    Text(
                                                        text = RiskAnalyticsEngine.formatSignedCurrency(symStat.totalPnlUsd),
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            fontFeatureSettings = "tnum"
                                                        ),
                                                        color = if (symStat.totalPnlUsd >= 0.0) SignalEmerald else BearishCrimson
                                                    )
                                                }
                                                if (idx < minOf(5, summary.symbolBreakdown.lastIndex)) {
                                                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.4f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurveModeSegment(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
        shape = RoundedCornerShape(7.dp),
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.45f)) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) accent else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EquityCurveCanvas(
    points: List<EquityCurvePoint>,
    baselineEquity: Double,
    showDrawdown: Boolean,
    scrubbedIndex: Int?,
    onScrub: (Int?) -> Unit
) {
    val lineColor = if (showDrawdown) {
        BearishCrimson
    } else if (points.last().equityUsd >= baselineEquity) {
        SignalEmerald
    } else {
        BearishCrimson
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .pointerInput(points.size) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val idx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                    onScrub(if (scrubbedIndex == idx) null else idx)
                }
            }
            .pointerInput(points.size) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrub((frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onScrub((frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex))
                    }
                )
            }
    ) {
        val padTop = 10.dp.toPx()
        val padBottom = 10.dp.toPx()
        val plotW = size.width
        val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)

        val values = points.map { if (showDrawdown) -it.drawdownPct else it.equityUsd }
        val rawMin = if (showDrawdown) values.minOrNull() ?: -1.0 else minOf(values.minOrNull() ?: baselineEquity, baselineEquity)
        val rawMax = if (showDrawdown) 0.0 else maxOf(values.maxOrNull() ?: baselineEquity, baselineEquity)
        val span = max(rawMax - rawMin, if (showDrawdown) 0.5 else baselineEquity * 0.002)
        val minV = if (showDrawdown) rawMin - span * 0.08 else rawMin - span * 0.08
        val maxV = if (showDrawdown) 0.0 else rawMax + span * 0.08
        val vRange = max(maxV - minV, 1e-6)

        fun xFor(i: Int): Float = if (points.size <= 1) 0f else (i.toFloat() / (points.size - 1)) * plotW
        fun yFor(v: Double): Float = padTop + ((maxV - v) / vRange).toFloat() * plotH

        // Subtle horizontal grid lines
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        for (g in 1..2) {
            val gy = padTop + (plotH * g / 3f)
            drawLine(
                color = ObsidianBorder.copy(alpha = 0.45f),
                start = Offset(0f, gy),
                end = Offset(plotW, gy),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Baseline dashed reference (start equity or 0% drawdown)
        val baseY = yFor(if (showDrawdown) 0.0 else baselineEquity)
        drawLine(
            color = TextMuted.copy(alpha = 0.55f),
            start = Offset(0f, baseY),
            end = Offset(plotW, baseY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash
        )

        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { idx, v ->
            val x = xFor(idx)
            val y = yFor(v)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, baseY)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(xFor(values.lastIndex), baseY)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = if (showDrawdown) 0.08f else 0.28f),
                    lineColor.copy(alpha = if (showDrawdown) 0.30f else 0.02f)
                ),
                startY = padTop,
                endY = padTop + plotH
            )
        )

        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Highlight dots for closed trades when series isn't overcrowded
        if (points.size <= 24) {
            points.forEachIndexed { idx, pt ->
                if (idx == 0) return@forEachIndexed
                val cx = xFor(idx)
                val cy = yFor(values[idx])
                val dotColor = when {
                    pt.isLivePoint -> SignalCyan
                    showDrawdown -> BearishCrimson
                    (pt.tradePnlUsd ?: 0.0) >= 0.0 -> SignalEmerald
                    else -> BearishCrimson
                }
                drawCircle(
                    color = ObsidianCard,
                    radius = 3.8.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = dotColor,
                    radius = 2.6.dp.toPx(),
                    center = Offset(cx, cy)
                )
            }
        }

        // Scrub crosshair
        val focusIdx = scrubbedIndex?.coerceIn(0, points.lastIndex)
        if (focusIdx != null) {
            val fx = xFor(focusIdx)
            val fy = yFor(values[focusIdx])
            drawLine(
                color = SignalCyan.copy(alpha = 0.7f),
                start = Offset(fx, 0f),
                end = Offset(fx, size.height),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = dash
            )
            drawCircle(
                color = SignalCyan.copy(alpha = 0.28f),
                radius = 9.dp.toPx(),
                center = Offset(fx, fy)
            )
            drawCircle(
                color = SignalCyan,
                radius = 4.2.dp.toPx(),
                center = Offset(fx, fy)
            )
        }
    }
}

@Composable
private fun WinLossDistributionBar(summary: TradePerformanceSummary) {
    val total = summary.totalClosedTrades.coerceAtLeast(1).toFloat()
    val winFrac = (summary.winningTrades / total).coerceAtLeast(0f)
    val beFrac = (summary.breakevenTrades / total).coerceAtLeast(0f)
    val lossFrac = (summary.losingTrades / total).coerceAtLeast(0f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(ObsidianCard)
        ) {
            if (winFrac > 0f) {
                Box(
                    modifier = Modifier
                        .weight(winFrac)
                        .height(7.dp)
                        .background(SignalEmerald)
                )
            }
            if (beFrac > 0f) {
                Box(
                    modifier = Modifier
                        .weight(beFrac)
                        .height(7.dp)
                        .background(QuantGold)
                )
            }
            if (lossFrac > 0f) {
                Box(
                    modifier = Modifier
                        .weight(lossFrac)
                        .height(7.dp)
                        .background(BearishCrimson)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Gross +$${String.format(Locale.US, "%,.0f", summary.grossProfitUsd)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                ),
                color = SignalEmerald
            )
            Text(
                text = "Gross -$${String.format(Locale.US, "%,.0f", summary.grossLossUsd)}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                ),
                color = BearishCrimson
            )
        }
    }
}

@Composable
private fun PerfKpiTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp
                ),
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactMetricPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                ),
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
