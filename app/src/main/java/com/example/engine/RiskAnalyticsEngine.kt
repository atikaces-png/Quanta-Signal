package com.example.engine

import com.example.model.AssetClass
import com.example.model.BacktestResult
import com.example.model.Candle
import com.example.model.MarketQuote
import com.example.model.PaperAccount
import com.example.model.PortfolioRiskMetrics
import com.example.model.Position
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object RiskAnalyticsEngine {

    private const val RISK_FREE_ANNUAL = 0.0425 // 4.25% annualized benchmark T-Bill rate

    fun computeRiskMetrics(
        account: PaperAccount,
        positions: List<Position>,
        quotes: Map<String, MarketQuote>,
        backtests: List<BacktestResult>,
        candleCache: Map<String, List<Candle>> = emptyMap(),
        liveEquityHistory: List<Double> = emptyList()
    ): PortfolioRiskMetrics {
        val openPositions = positions.filter { it.status == "OPEN" }
        var unrealizedPnl = 0.0
        var marginUsed = 0.0
        var cryptoNotional = 0.0
        var forexNotional = 0.0
        var stocksNotional = 0.0
        var portfolioDailyVolSquared = 0.0

        val positionVolWeights = mutableMapOf<String, Double>()
        val positionReturnSeries = mutableListOf<Pair<Double, List<Double>>>()

        for (pos in openPositions) {
            val quote = quotes[pos.symbol]
            val livePrice = quote?.price?.takeIf { it > 0.0 } ?: pos.entryPrice
            unrealizedPnl += pos.unrealizedPnl(livePrice)
            marginUsed += pos.marginUsedUsd()

            val notional = pos.notionalUsd(livePrice)
            val signedNotional = if (pos.side == "LONG") notional else -notional
            val assetClass = AssetClass.fromRaw(pos.assetClass)

            val priorVol = when (assetClass) {
                AssetClass.CRYPTO -> {
                    cryptoNotional += notional
                    0.036
                }
                AssetClass.FOREX -> {
                    forexNotional += notional
                    0.0065
                }
                AssetClass.STOCKS -> {
                    stocksNotional += notional
                    0.017
                }
            }

            // Estimate live Parkinson range volatility from active 24h High/Low quote
            val rangeVol = if (quote != null && quote.high24h > quote.low24h && quote.price > 0.0) {
                (((quote.high24h - quote.low24h) / quote.price) / 1.665).coerceIn(0.002, 0.14)
            } else {
                priorVol
            }

            // Compute empirical return volatility from live candles when cached for this symbol
            val symCandles = candleCache[pos.symbol].orEmpty()
            val empiricalReturns = extractDailyScaledReturns(symCandles)
            val dailyVol = if (empiricalReturns.size >= 10) {
                val meanR = empiricalReturns.average()
                val empStd = sqrt(empiricalReturns.sumOf { (it - meanR) * (it - meanR) } / empiricalReturns.size)
                (empStd * 0.65 + rangeVol * 0.35).coerceIn(0.002, 0.16)
            } else {
                (rangeVol * 0.55 + priorVol * 0.45).coerceIn(0.002, 0.16)
            }

            if (empiricalReturns.isNotEmpty()) {
                positionReturnSeries.add(signedNotional to empiricalReturns)
            } else {
                // Construct synthetic daily shocks centered on current quote bias if candle history isn't loaded yet
                val drift = ((quote?.change24hPct ?: 0.0) / 100.0).coerceIn(-0.08, 0.08) * 0.1
                val synth = List(30) { idx ->
                    val z = ((idx - 14.5) / 8.5)
                    drift + z * dailyVol
                }
                positionReturnSeries.add(signedNotional to synth)
            }

            val posStdUsd = notional * dailyVol
            portfolioDailyVolSquared += posStdUsd * posStdUsd
            positionVolWeights[pos.symbol] = 1.0 / max(dailyVol, 0.001)
        }

        val totalNotional = max(cryptoNotional + forexNotional + stocksNotional, 1.0)
        val totalEquity = (account.cashBalance + marginUsed + unrealizedPnl).coerceAtLeast(1.0)
        val marginUtilPct = (marginUsed / totalEquity) * 100.0
        val portfolioDailyStdUsd = sqrt(portfolioDailyVolSquared)
        val annualizedVolatilityPct = (portfolioDailyStdUsd / totalEquity) * sqrt(252.0) * 100.0

        // Historical + Parametric Simulation for Value at Risk (VaR) & Expected Shortfall (ES / CVaR)
        val simulatedPnlsUsd = if (openPositions.isNotEmpty() && positionReturnSeries.isNotEmpty()) {
            val minLen = positionReturnSeries.minOf { it.second.size }.coerceAtLeast(1)
            (0 until minLen).map { k ->
                var pnlSum = 0.0
                for ((signedNotional, series) in positionReturnSeries) {
                    val idx = series.size - minLen + k
                    pnlSum += signedNotional * series[idx]
                }
                pnlSum
            }
        } else {
            emptyList()
        }

        val paramVar95 = 1.6449 * portfolioDailyStdUsd
        val paramVar99 = 2.3263 * portfolioDailyStdUsd
        val paramEs95 = 2.0627 * portfolioDailyStdUsd
        val paramEs99 = 2.6652 * portfolioDailyStdUsd

        var var95Usd = paramVar95
        var var99Usd = paramVar99
        var es95Usd = paramEs95
        var es99Usd = paramEs99

        if (simulatedPnlsUsd.size >= 12) {
            val sortedAsc = simulatedPnlsUsd.sorted()
            val n = sortedAsc.size
            val idx95 = max(0, min(n - 1, (n * 0.05).toInt()))
            val idx99 = 0

            val histVar95 = max(0.0, -sortedAsc[idx95])
            val histVar99 = max(0.0, -sortedAsc[idx99])

            val tail95 = sortedAsc.subList(0, max(1, idx95 + 1)).map { max(0.0, -it) }
            val histEs95 = tail95.average()
            val histEs99 = max(histVar99, histEs95 * 1.15)

            var95Usd = histVar95 * 0.6 + paramVar95 * 0.4
            var99Usd = max(var95Usd * 1.1, histVar99 * 0.6 + paramVar99 * 0.4)
            es95Usd = max(var95Usd, histEs95 * 0.6 + paramEs95 * 0.4)
            es99Usd = max(max(var99Usd, es95Usd), histEs99 * 0.6 + paramEs99 * 0.4)
        }

        val var95Pct = (var95Usd / totalEquity) * 100.0
        val var99Pct = (var99Usd / totalEquity) * 100.0
        val es95Pct = (es95Usd / totalEquity) * 100.0
        val es99Pct = (es99Usd / totalEquity) * 100.0

        // Downsampled sorted distribution (24 points) for Tail Risk / VaR / ES Chart
        val histogramPoints = if (simulatedPnlsUsd.isNotEmpty()) {
            val sorted = simulatedPnlsUsd.sorted()
            val targetBins = 24
            (0 until targetBins).map { b ->
                val srcIdx = ((b.toDouble() / (targetBins - 1)) * (sorted.size - 1)).toInt()
                    .coerceIn(0, sorted.lastIndex)
                sorted[srcIdx]
            }
        } else {
            emptyList()
        }

        // Qlib Risk Parity Weights across active positions or top multi-asset basket
        val rawInvVols = if (positionVolWeights.isNotEmpty()) {
            positionVolWeights
        } else {
            mapOf(
                "BTC/USDT" to (1.0 / 0.036),
                "ETH/USDT" to (1.0 / 0.042),
                "EUR/USD" to (1.0 / 0.0065),
                "AAPL" to (1.0 / 0.016),
                "NVDA" to (1.0 / 0.025)
            )
        }
        val invSum = rawInvVols.values.sum().coerceAtLeast(1e-6)
        val riskParityWeights = rawInvVols.mapValues { (_, v) -> (v / invSum) * 100.0 }

        // Live Sharpe & Sortino Ratio Calculation:
        // 1) Closed trade ledger + current unrealized portfolio P&L return when >= 2 realized trades exist
        // 2) Simulated live portfolio bar returns from held positions + tick equity stream
        // 3) Fallback to saved strategy backtest Sharpe
        val baseCap = max(account.initialCapital, 1.0)
        val closedTrades = positions.filter { it.status == "CLOSED" && it.realizedPnl != null }
        val closedReturns = closedTrades.map { (it.realizedPnl ?: 0.0) / baseCap }
        val portfolioBarReturns = simulatedPnlsUsd.map { it / totalEquity }
        val tickReturns = if (liveEquityHistory.size >= 4) {
            liveEquityHistory.zipWithNext { a, b -> if (a > 0.0) (b - a) / a else 0.0 }
                .filter { abs(it) > 1e-8 }
        } else emptyList()

        val rfDaily = RISK_FREE_ANNUAL / 252.0
        val (portfolioSharpe, portfolioSortino, sharpeSource) = when {
            closedReturns.size >= 2 -> {
                val combined = if (abs(unrealizedPnl) > 0.01) {
                    closedReturns + (unrealizedPnl / baseCap)
                } else {
                    closedReturns
                }
                val sharpe = computeAnnualizedSharpe(combined, rfDaily, periodsPerYear = 252.0)
                val sortino = computeAnnualizedSortino(combined, rfDaily, periodsPerYear = 252.0)
                Triple(sharpe, sortino, "Closed Ledger (${closedReturns.size} trades) + Live MTM")
            }
            portfolioBarReturns.size >= 8 -> {
                val liveAdjusted = portfolioBarReturns + listOf((unrealizedPnl / totalEquity) * 0.5)
                val sharpe = computeAnnualizedSharpe(liveAdjusted, rfDaily, periodsPerYear = 252.0)
                val sortino = computeAnnualizedSortino(liveAdjusted, rfDaily, periodsPerYear = 252.0)
                Triple(sharpe, sortino, "Live Holdings (${portfolioBarReturns.size}-bar Empirical)")
            }
            tickReturns.size >= 3 -> {
                val sharpe = computeAnnualizedSharpe(tickReturns, rfDaily / 24.0, periodsPerYear = 252.0 * 24.0)
                val sortino = computeAnnualizedSortino(tickReturns, rfDaily / 24.0, periodsPerYear = 252.0 * 24.0)
                Triple(sharpe, sortino, "Live Equity Stream (${tickReturns.size} ticks)")
            }
            backtests.isNotEmpty() -> {
                Triple(
                    backtests.first().sharpeRatio,
                    backtests.first().sortinoRatio,
                    "Strategy Backtest Benchmark (${backtests.first().symbol})"
                )
            }
            else -> Triple(0.0, 0.0, "Open a trade or scan to stream live portfolio metrics")
        }

        val drawdownFromInitial = if (account.initialCapital > 0.0 && totalEquity < account.initialCapital) {
            ((account.initialCapital - totalEquity) / account.initialCapital) * 100.0
        } else 0.0
        val tickPeakDd = computeMaxDrawdownPct(liveEquityHistory)
        val maxDd = max(
            max(drawdownFromInitial, tickPeakDd),
            if (openPositions.isEmpty() && closedTrades.isEmpty()) (backtests.maxOfOrNull { it.maxDrawdownPct } ?: 0.0) else 0.0
        )

        val totalReturnPct = ((totalEquity - baseCap) / baseCap) * 100.0
        val calmarRatio = if (maxDd > 0.1) totalReturnPct / maxDd else if (totalReturnPct > 0.0) totalReturnPct else 0.0

        val sampleCount = max(simulatedPnlsUsd.size, max(closedReturns.size, tickReturns.size))

        return PortfolioRiskMetrics(
            totalEquityUsd = totalEquity,
            cashBalanceUsd = account.cashBalance,
            unrealizedPnlUsd = unrealizedPnl,
            realizedPnlUsd = account.realizedPnl,
            marginUsedUsd = marginUsed,
            marginUtilizationPct = marginUtilPct,
            var95Usd = var95Usd,
            var95Pct = var95Pct,
            var99Usd = var99Usd,
            var99Pct = var99Pct,
            cvar95Usd = es95Usd,
            expectedShortfall95Pct = es95Pct,
            expectedShortfall99Usd = es99Usd,
            expectedShortfall99Pct = es99Pct,
            portfolioSharpe = portfolioSharpe,
            portfolioSortino = portfolioSortino,
            calmarRatio = calmarRatio,
            annualizedVolatilityPct = annualizedVolatilityPct,
            portfolioMaxDrawdownPct = maxDd,
            riskSampleCount = sampleCount,
            riskMethodologyNote = sharpeSource,
            simulatedPnlHistogram = histogramPoints,
            cryptoExposurePct = if (openPositions.isEmpty()) 0.0 else (cryptoNotional / totalNotional) * 100.0,
            forexExposurePct = if (openPositions.isEmpty()) 0.0 else (forexNotional / totalNotional) * 100.0,
            stocksExposurePct = if (openPositions.isEmpty()) 0.0 else (stocksNotional / totalNotional) * 100.0,
            qlibRiskParityWeights = riskParityWeights
        )
    }

    private fun extractDailyScaledReturns(candles: List<Candle>): List<Double> {
        if (candles.size < 12) return emptyList()
        val window = candles.takeLast(52)
        val intervalMs = (window.last().timestampMs - window[window.size - 2].timestampMs)
            .coerceAtLeast(60_000L)
        val barsPerDay = (86_400_000.0 / intervalMs).coerceIn(1.0, 96.0)
        // Scale intraday bar volatility cleanly toward 1-day horizon
        val horizonScale = sqrt(barsPerDay).coerceIn(1.0, 6.0)
        val returns = ArrayList<Double>(window.size - 1)
        for (k in 1 until window.size) {
            val prev = max(window[k - 1].close, 1e-8)
            val r = ((window[k].close - prev) / prev).coerceIn(-0.12, 0.12)
            returns.add(r * horizonScale)
        }
        return returns
    }

    private fun computeAnnualizedSharpe(
        returns: List<Double>,
        rfPerPeriod: Double,
        periodsPerYear: Double
    ): Double {
        if (returns.size < 2) return 0.0
        val excess = returns.map { it - rfPerPeriod }
        val mean = excess.average()
        val variance = excess.sumOf { (it - mean) * (it - mean) } / excess.size
        val std = sqrt(variance)
        return if (std > 1e-8) ((mean / std) * sqrt(periodsPerYear)).coerceIn(-10.0, 12.0) else 0.0
    }

    private fun computeAnnualizedSortino(
        returns: List<Double>,
        rfPerPeriod: Double,
        periodsPerYear: Double
    ): Double {
        if (returns.size < 2) return 0.0
        val excess = returns.map { it - rfPerPeriod }
        val mean = excess.average()
        val downsideSq = excess.sumOf { r ->
            val neg = min(0.0, r)
            neg * neg
        } / excess.size
        val downsideStd = sqrt(downsideSq)
        return when {
            downsideStd > 1e-8 -> ((mean / downsideStd) * sqrt(periodsPerYear)).coerceIn(-12.0, 15.0)
            mean > 0.0 -> 4.0
            else -> 0.0
        }
    }

    private fun computeMaxDrawdownPct(equityCurve: List<Double>): Double {
        if (equityCurve.size < 2) return 0.0
        var peak = equityCurve.first()
        var maxDd = 0.0
        for (eq in equityCurve) {
            if (eq > peak) peak = eq
            if (peak > 0.0) {
                val dd = ((peak - eq) / peak) * 100.0
                if (dd > maxDd) maxDd = dd
            }
        }
        return maxDd
    }

    fun kellyFractionPct(winRatePct: Double, rewardToRisk: Double): Double {
        val p = (winRatePct / 100.0).coerceIn(0.05, 0.95)
        val b = rewardToRisk.coerceIn(0.2, 10.0)
        val rawKelly = p - ((1.0 - p) / b)
        // Half-Kelly institutional sizing capped between 1% and 20%
        return (rawKelly * 0.5 * 100.0).coerceIn(1.0, 20.0)
    }

    fun formatSignedCurrency(value: Double): String {
        val sign = if (value >= 0) "+" else "-"
        return "$sign$${String.format(java.util.Locale.US, "%,.2f", abs(value))}"
    }
}
