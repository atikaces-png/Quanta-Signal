package com.example.engine

import com.example.model.Position
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

enum class PerformanceWindow(val label: String, val maxTrades: Int?) {
    LAST_20("Last 20", 20),
    LAST_50("Last 50", 50),
    ALL("All", null)
}

data class EquityCurvePoint(
    val index: Int,
    val label: String,
    val equityUsd: Double,
    val cumulativePnlUsd: Double,
    val drawdownPct: Double,
    val symbol: String? = null,
    val tradePnlUsd: Double? = null,
    val closeReason: String? = null,
    val isLivePoint: Boolean = false
)

data class ExitReasonStat(
    val reasonCode: String,
    val displayLabel: String,
    val count: Int,
    val winCount: Int,
    val totalPnlUsd: Double
)

data class SymbolPerformanceStat(
    val symbol: String,
    val tradeCount: Int,
    val winCount: Int,
    val totalPnlUsd: Double
) {
    val winRatePct: Double
        get() = if (tradeCount > 0) (winCount.toDouble() / tradeCount) * 100.0 else 0.0
}

data class TradePerformanceSummary(
    val totalClosedTrades: Int = 0,
    val winningTrades: Int = 0,
    val losingTrades: Int = 0,
    val breakevenTrades: Int = 0,
    val winRatePct: Double = 0.0,
    val grossProfitUsd: Double = 0.0,
    val grossLossUsd: Double = 0.0,
    val profitFactor: Double = 0.0,
    val hasInfiniteProfitFactor: Boolean = false,
    val totalNetPnlUsd: Double = 0.0,
    val totalReturnPct: Double = 0.0,
    val expectancyUsd: Double = 0.0,
    val avgWinUsd: Double = 0.0,
    val avgLossUsd: Double = 0.0,
    val payoffRatio: Double = 0.0,
    val bestTradeUsd: Double = 0.0,
    val worstTradeUsd: Double = 0.0,
    val maxConsecutiveWins: Int = 0,
    val maxConsecutiveLosses: Int = 0,
    val currentStreak: Int = 0, // positive = win streak, negative = loss streak
    val maxDrawdownUsd: Double = 0.0,
    val maxDrawdownPct: Double = 0.0,
    val startCapitalUsd: Double = 100_000.0,
    val endingEquityUsd: Double = 100_000.0,
    val equityCurve: List<EquityCurvePoint> = emptyList(),
    val exitReasonBreakdown: List<ExitReasonStat> = emptyList(),
    val symbolBreakdown: List<SymbolPerformanceStat> = emptyList()
)

object TradePerformanceEngine {

    fun compute(
        allPositions: List<Position>,
        initialCapitalUsd: Double,
        liveUnrealizedPnlUsd: Double = 0.0,
        window: PerformanceWindow = PerformanceWindow.ALL
    ): TradePerformanceSummary {
        val baseCap = max(initialCapitalUsd, 1.0)
        val sortedClosed = allPositions
            .filter { it.status == "CLOSED" && it.realizedPnl != null }
            .sortedBy { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }

        val scoped = window.maxTrades?.let { limit ->
            if (sortedClosed.size > limit) sortedClosed.takeLast(limit) else sortedClosed
        } ?: sortedClosed

        if (scoped.isEmpty()) {
            val liveEq = baseCap + liveUnrealizedPnlUsd
            val liveDdPct = if (liveEq < baseCap) ((baseCap - liveEq) / baseCap) * 100.0 else 0.0
            val curve = buildList {
                add(
                    EquityCurvePoint(
                        index = 0,
                        label = "Start",
                        equityUsd = baseCap,
                        cumulativePnlUsd = 0.0,
                        drawdownPct = 0.0
                    )
                )
                if (abs(liveUnrealizedPnlUsd) > 0.01) {
                    add(
                        EquityCurvePoint(
                            index = 1,
                            label = "Live",
                            equityUsd = liveEq,
                            cumulativePnlUsd = liveUnrealizedPnlUsd,
                            drawdownPct = liveDdPct,
                            tradePnlUsd = liveUnrealizedPnlUsd,
                            isLivePoint = true
                        )
                    )
                }
            }
            return TradePerformanceSummary(
                startCapitalUsd = baseCap,
                endingEquityUsd = liveEq,
                equityCurve = curve
            )
        }

        // If windowed to last N trades, anchor starting equity at prior realized cumulative P&L
        val droppedCount = sortedClosed.size - scoped.size
        val priorRealizedPnl = if (droppedCount > 0) {
            sortedClosed.take(droppedCount).sumOf { it.realizedPnl ?: 0.0 }
        } else 0.0
        val startEquity = (baseCap + priorRealizedPnl).coerceAtLeast(1.0)

        var wins = 0
        var losses = 0
        var breakeven = 0
        var grossProfit = 0.0
        var grossLoss = 0.0
        var bestTrade = Double.NEGATIVE_INFINITY
        var worstTrade = Double.POSITIVE_INFINITY
        var curWinStreak = 0
        var curLossStreak = 0
        var maxWinStreak = 0
        var maxLossStreak = 0
        var currentStreak = 0

        var runningEquity = startEquity
        var peakEquity = startEquity
        var maxDdUsd = 0.0
        var maxDdPct = 0.0

        val curve = ArrayList<EquityCurvePoint>(scoped.size + 2)
        curve.add(
            EquityCurvePoint(
                index = 0,
                label = if (droppedCount > 0) "T-$droppedCount" else "Start",
                equityUsd = startEquity,
                cumulativePnlUsd = 0.0,
                drawdownPct = 0.0
            )
        )

        val reasonAgg = linkedMapOf<String, MutableList<Double>>()
        val symbolAgg = linkedMapOf<String, MutableList<Double>>()

        scoped.forEachIndexed { idx, pos ->
            val pnl = pos.realizedPnl ?: 0.0
            if (pnl > 0.0) {
                wins++
                grossProfit += pnl
                curWinStreak++
                curLossStreak = 0
                currentStreak = curWinStreak
                if (curWinStreak > maxWinStreak) maxWinStreak = curWinStreak
            } else if (pnl < 0.0) {
                losses++
                grossLoss += abs(pnl)
                curLossStreak++
                curWinStreak = 0
                currentStreak = -curLossStreak
                if (curLossStreak > maxLossStreak) maxLossStreak = curLossStreak
            } else {
                breakeven++
                curWinStreak = 0
                curLossStreak = 0
                currentStreak = 0
            }

            if (pnl > bestTrade) bestTrade = pnl
            if (pnl < worstTrade) worstTrade = pnl

            runningEquity += pnl
            if (runningEquity > peakEquity) peakEquity = runningEquity
            val ddUsd = (peakEquity - runningEquity).coerceAtLeast(0.0)
            val ddPct = if (peakEquity > 0.0) (ddUsd / peakEquity) * 100.0 else 0.0
            if (ddUsd > maxDdUsd) maxDdUsd = ddUsd
            if (ddPct > maxDdPct) maxDdPct = ddPct

            val reasonCode = when (pos.closeReason?.uppercase(Locale.US)) {
                "TAKE_PROFIT" -> "TAKE_PROFIT"
                "STOP_LOSS" -> "STOP_LOSS"
                "TRAILING_STOP" -> "TRAILING_STOP"
                else -> "MANUAL"
            }
            reasonAgg.getOrPut(reasonCode) { mutableListOf() }.add(pnl)
            symbolAgg.getOrPut(pos.symbol.ifBlank { "UNKNOWN" }) { mutableListOf() }.add(pnl)

            curve.add(
                EquityCurvePoint(
                    index = idx + 1,
                    label = "#${droppedCount + idx + 1}",
                    equityUsd = runningEquity,
                    cumulativePnlUsd = runningEquity - startEquity,
                    drawdownPct = ddPct,
                    symbol = pos.symbol,
                    tradePnlUsd = pnl,
                    closeReason = reasonCode
                )
            )
        }

        // Append live mark-to-market point if there is active open unrealized P&L
        val endingEquity = if (window == PerformanceWindow.ALL && abs(liveUnrealizedPnlUsd) > 0.01) {
            val liveEq = runningEquity + liveUnrealizedPnlUsd
            val livePeak = max(peakEquity, liveEq)
            val liveDdPct = if (livePeak > 0.0) ((livePeak - liveEq) / livePeak) * 100.0 else 0.0
            curve.add(
                EquityCurvePoint(
                    index = curve.size,
                    label = "Live",
                    equityUsd = liveEq,
                    cumulativePnlUsd = liveEq - startEquity,
                    drawdownPct = liveDdPct,
                    tradePnlUsd = liveUnrealizedPnlUsd,
                    isLivePoint = true
                )
            )
            liveEq
        } else {
            runningEquity
        }

        val totalTrades = scoped.size
        val winRatePct = (wins.toDouble() / totalTrades) * 100.0
        val netPnl = runningEquity - startEquity
        val totalReturnPct = (netPnl / startEquity) * 100.0
        val expectancyUsd = netPnl / totalTrades
        val avgWin = if (wins > 0) grossProfit / wins else 0.0
        val avgLoss = if (losses > 0) grossLoss / losses else 0.0
        val payoffRatio = when {
            avgLoss > 1e-8 -> avgWin / avgLoss
            avgWin > 0.0 -> avgWin
            else -> 0.0
        }
        val hasInfPf = grossLoss <= 1e-8 && grossProfit > 0.0
        val profitFactor = when {
            grossLoss > 1e-8 -> grossProfit / grossLoss
            grossProfit > 0.0 -> 9.99
            else -> 0.0
        }

        val reasonOrder = listOf("TAKE_PROFIT", "TRAILING_STOP", "STOP_LOSS", "MANUAL")
        val reasonBreakdown = reasonOrder.mapNotNull { code ->
            val pnls = reasonAgg[code] ?: return@mapNotNull null
            val label = when (code) {
                "TAKE_PROFIT" -> "Auto TP"
                "STOP_LOSS" -> "Auto SL"
                "TRAILING_STOP" -> "Trail SL"
                else -> "Manual"
            }
            ExitReasonStat(
                reasonCode = code,
                displayLabel = label,
                count = pnls.size,
                winCount = pnls.count { it > 0.0 },
                totalPnlUsd = pnls.sum()
            )
        }

        val symbolBreakdown = symbolAgg.entries
            .map { (sym, pnls) ->
                SymbolPerformanceStat(
                    symbol = sym,
                    tradeCount = pnls.size,
                    winCount = pnls.count { it > 0.0 },
                    totalPnlUsd = pnls.sum()
                )
            }
            .sortedByDescending { it.totalPnlUsd }

        return TradePerformanceSummary(
            totalClosedTrades = totalTrades,
            winningTrades = wins,
            losingTrades = losses,
            breakevenTrades = breakeven,
            winRatePct = winRatePct,
            grossProfitUsd = grossProfit,
            grossLossUsd = grossLoss,
            profitFactor = profitFactor,
            hasInfiniteProfitFactor = hasInfPf,
            totalNetPnlUsd = netPnl,
            totalReturnPct = totalReturnPct,
            expectancyUsd = expectancyUsd,
            avgWinUsd = avgWin,
            avgLossUsd = avgLoss,
            payoffRatio = payoffRatio,
            bestTradeUsd = if (bestTrade.isFinite()) bestTrade else 0.0,
            worstTradeUsd = if (worstTrade.isFinite()) worstTrade else 0.0,
            maxConsecutiveWins = maxWinStreak,
            maxConsecutiveLosses = maxLossStreak,
            currentStreak = currentStreak,
            maxDrawdownUsd = maxDdUsd,
            maxDrawdownPct = maxDdPct,
            startCapitalUsd = startEquity,
            endingEquityUsd = endingEquity,
            equityCurve = curve,
            exitReasonBreakdown = reasonBreakdown,
            symbolBreakdown = symbolBreakdown
        )
    }

    fun formatProfitFactor(summary: TradePerformanceSummary): String = when {
        summary.totalClosedTrades == 0 -> "--"
        summary.hasInfiniteProfitFactor -> "∞"
        else -> String.format(Locale.US, "%.2f", summary.profitFactor)
    }
}
