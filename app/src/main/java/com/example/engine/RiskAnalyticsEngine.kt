package com.example.engine

import com.example.model.AssetClass
import com.example.model.BacktestResult
import com.example.model.MarketQuote
import com.example.model.PaperAccount
import com.example.model.PortfolioRiskMetrics
import com.example.model.Position
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

object RiskAnalyticsEngine {
    fun computeRiskMetrics(
        account: PaperAccount,
        positions: List<Position>,
        quotes: Map<String, MarketQuote>,
        backtests: List<BacktestResult>
    ): PortfolioRiskMetrics {
        val openPositions = positions.filter { it.status == "OPEN" }
        var unrealizedPnl = 0.0
        var marginUsed = 0.0
        var cryptoNotional = 0.0
        var forexNotional = 0.0
        var stocksNotional = 0.0
        var portfolioDailyVolSquared = 0.0

        val positionVolWeights = mutableMapOf<String, Double>()

        for (pos in openPositions) {
            val livePrice = quotes[pos.symbol]?.price ?: pos.entryPrice
            unrealizedPnl += pos.unrealizedPnl(livePrice)
            marginUsed += pos.marginUsedUsd()

            val notional = pos.notionalUsd(livePrice)
            val assetClass = AssetClass.fromRaw(pos.assetClass)
            val dailyVol = when (assetClass) {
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
            val posStdUsd = notional * dailyVol
            portfolioDailyVolSquared += posStdUsd * posStdUsd
            // Inverse-volatility weight input for Qlib Risk Parity
            positionVolWeights[pos.symbol] = 1.0 / dailyVol
        }

        val totalNotional = max(cryptoNotional + forexNotional + stocksNotional, 1.0)
        val totalEquity = account.cashBalance + marginUsed + unrealizedPnl
        val marginUtilPct = if (totalEquity > 0.0) (marginUsed / totalEquity) * 100.0 else 0.0

        val portfolioDailyStd = sqrt(portfolioDailyVolSquared)
        val var95 = 1.645 * portfolioDailyStd
        val cvar95 = 2.063 * portfolioDailyStd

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

        val closedTrades = positions.filter { it.status == "CLOSED" && it.realizedPnl != null }
        val closedReturns = closedTrades.map { (it.realizedPnl ?: 0.0) / max(account.initialCapital, 1.0) }
        val portfolioSharpe = when {
            closedReturns.size >= 2 -> {
                val mean = closedReturns.average()
                val std = sqrt(closedReturns.sumOf { (it - mean) * (it - mean) } / closedReturns.size)
                if (std > 1e-8) (mean / std) * sqrt(252.0) else 0.0
            }
            backtests.isNotEmpty() -> backtests.first().sharpeRatio
            else -> 0.0
        }

        val drawdownFromInitial = if (account.initialCapital > 0.0 && totalEquity < account.initialCapital) {
            ((account.initialCapital - totalEquity) / account.initialCapital) * 100.0
        } else 0.0
        val maxDd = max(drawdownFromInitial, backtests.maxOfOrNull { it.maxDrawdownPct } ?: 0.0)

        return PortfolioRiskMetrics(
            totalEquityUsd = totalEquity,
            cashBalanceUsd = account.cashBalance,
            unrealizedPnlUsd = unrealizedPnl,
            realizedPnlUsd = account.realizedPnl,
            marginUsedUsd = marginUsed,
            marginUtilizationPct = marginUtilPct,
            var95Usd = var95,
            cvar95Usd = cvar95,
            portfolioSharpe = portfolioSharpe,
            portfolioMaxDrawdownPct = maxDd,
            cryptoExposurePct = if (openPositions.isEmpty()) 0.0 else (cryptoNotional / totalNotional) * 100.0,
            forexExposurePct = if (openPositions.isEmpty()) 0.0 else (forexNotional / totalNotional) * 100.0,
            stocksExposurePct = if (openPositions.isEmpty()) 0.0 else (stocksNotional / totalNotional) * 100.0,
            qlibRiskParityWeights = riskParityWeights
        )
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
