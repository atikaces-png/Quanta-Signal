package com.example.engine

import com.example.data.MarketDataRepository
import com.example.model.BacktestResult
import com.example.model.BacktestRunOutput
import com.example.model.BacktestTradeLog
import com.example.model.BotStrategy
import com.example.model.Candle
import com.example.model.StrategyEngine
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class QuantBacktestEngine(
    private val marketDataRepository: MarketDataRepository = MarketDataRepository()
) {
    fun runBacktest(
        userId: String,
        strategy: BotStrategy,
        candles: List<Candle>,
        initialCapital: Double = 100_000.0
    ): BacktestRunOutput {
        if (candles.size < 25) {
            return BacktestRunOutput(
                result = BacktestResult(
                    userId = userId,
                    strategyName = strategy.name,
                    engine = strategy.engine,
                    symbol = strategy.symbol,
                    timeframe = strategy.timeframe,
                    equityCurveSummary = listOf(initialCapital)
                ),
                trades = emptyList(),
                finalEquityUsd = initialCapital,
                calmarRatio = 0.0
            )
        }

        val engineType = StrategyEngine.fromRaw(strategy.engine)
        val closes = candles.map { it.close }
        val fastPeriod = strategy.fastPeriod.toInt().coerceIn(2, 60)
        val slowPeriod = strategy.slowPeriod.toInt().coerceIn(fastPeriod + 2, 120)
        val fastEma = ema(closes, fastPeriod)
        val slowEma = ema(closes, slowPeriod)
        val indicators = marketDataRepository.computeIndicators(candles)
        val rsi = indicators.rsi14
        val bbLower = indicators.bbLower
        val bbUpper = indicators.bbUpper

        var equity = initialCapital
        var peakEquity = initialCapital
        var maxDrawdownPct = 0.0
        var inPosition = false
        var entryPrice = 0.0
        var positionSide = "LONG"
        var positionSizeUsd = 0.0

        val commissionBps = 5.0 / 10_000.0
        val slippageBps = 2.0 / 10_000.0
        val trades = mutableListOf<BacktestTradeLog>()
        val equityHistory = mutableListOf<Double>()
        val barReturns = mutableListOf<Double>()

        val warmup = max(21, slowPeriod)
        for (i in warmup until candles.size) {
            val bar = candles[i]
            val prevEquity = equity

            if (inPosition) {
                val rawPnlPct = if (positionSide == "LONG") {
                    ((bar.close - entryPrice) / entryPrice) * 100.0
                } else {
                    ((entryPrice - bar.close) / entryPrice) * 100.0
                }

                val hitStop = rawPnlPct <= -strategy.stopLossPct
                val hitTake = rawPnlPct >= strategy.takeProfitPct
                val signalExit = evaluateExitSignal(
                    engineType = engineType,
                    side = positionSide,
                    i = i,
                    candles = candles,
                    fastEma = fastEma,
                    slowEma = slowEma,
                    rsi = rsi,
                    bbUpper = bbUpper,
                    strategy = strategy
                )

                if (hitStop || hitTake || signalExit || i == candles.lastIndex) {
                    val exitReason = when {
                        hitStop -> "Stop-Loss"
                        hitTake -> "Take-Profit"
                        i == candles.lastIndex -> "End-of-Window"
                        else -> "Signal Exit"
                    }
                    val execExit = if (positionSide == "LONG") {
                        bar.close * (1.0 - slippageBps)
                    } else {
                        bar.close * (1.0 + slippageBps)
                    }
                    val netReturnFrac = if (positionSide == "LONG") {
                        ((execExit - entryPrice) / entryPrice) - commissionBps * 2.0
                    } else {
                        ((entryPrice - execExit) / entryPrice) - commissionBps * 2.0
                    }
                    equity += positionSizeUsd * netReturnFrac
                    trades.add(
                        BacktestTradeLog(
                            timestampMs = bar.timestampMs,
                            side = positionSide,
                            entryPrice = entryPrice,
                            exitPrice = execExit,
                            pnlPct = netReturnFrac * 100.0,
                            exitReason = exitReason
                        )
                    )
                    inPosition = false
                    positionSizeUsd = 0.0
                }
            } else {
                val entryDirection = evaluateEntrySignal(
                    engineType = engineType,
                    i = i,
                    candles = candles,
                    fastEma = fastEma,
                    slowEma = slowEma,
                    rsi = rsi,
                    bbLower = bbLower,
                    bbUpper = bbUpper,
                    strategy = strategy
                )
                if (entryDirection != null && i < candles.lastIndex) {
                    positionSide = entryDirection
                    entryPrice = if (entryDirection == "LONG") {
                        bar.close * (1.0 + slippageBps)
                    } else {
                        bar.close * (1.0 - slippageBps)
                    }
                    val allocFrac = (strategy.riskPerTradePct / 100.0).coerceIn(0.02, 0.95)
                    positionSizeUsd = equity * allocFrac
                    inPosition = true
                }
            }

            peakEquity = max(peakEquity, equity)
            val dd = if (peakEquity > 0.0) ((peakEquity - equity) / peakEquity) * 100.0 else 0.0
            maxDrawdownPct = max(maxDrawdownPct, dd)
            equityHistory.add(equity)
            if (prevEquity > 0.0) {
                barReturns.add((equity - prevEquity) / prevEquity)
            }
        }

        val totalReturnPct = ((equity - initialCapital) / initialCapital) * 100.0
        val winTrades = trades.filter { it.pnlPct > 0.0 }
        val lossTrades = trades.filter { it.pnlPct <= 0.0 }
        val winRatePct = if (trades.isNotEmpty()) (winTrades.size.toDouble() / trades.size) * 100.0 else 0.0
        val grossProfit = winTrades.sumOf { it.pnlPct }
        val grossLoss = lossTrades.sumOf { kotlin.math.abs(it.pnlPct) }
        val profitFactor = when {
            grossLoss > 0.0 -> grossProfit / grossLoss
            grossProfit > 0.0 -> 3.5
            else -> 0.0
        }

        val meanRet = if (barReturns.isNotEmpty()) barReturns.average() else 0.0
        val stdRet = if (barReturns.size > 1) {
            sqrt(barReturns.sumOf { (it - meanRet) * (it - meanRet) } / barReturns.size)
        } else 0.0
        val downsideStd = if (barReturns.size > 1) {
            val negs = barReturns.filter { it < 0.0 }
            if (negs.isNotEmpty()) sqrt(negs.sumOf { it * it } / barReturns.size) else 0.0
        } else 0.0

        val annFactor = sqrt(252.0)
        val sharpe = if (stdRet > 1e-9) (meanRet / stdRet) * annFactor else 0.0
        val sortino = if (downsideStd > 1e-9) (meanRet / downsideStd) * annFactor else sharpe
        val calmar = if (maxDrawdownPct > 0.1) totalReturnPct / maxDrawdownPct else totalReturnPct

        val downsampledCurve = downsampleCurve(equityHistory, 45)
        val result = BacktestResult(
            userId = userId,
            strategyName = strategy.name,
            engine = strategy.engine,
            symbol = strategy.symbol,
            timeframe = strategy.timeframe,
            totalReturnPct = totalReturnPct,
            sharpeRatio = sharpe,
            sortinoRatio = sortino,
            maxDrawdownPct = maxDrawdownPct,
            winRatePct = winRatePct,
            profitFactor = profitFactor,
            totalTrades = trades.size.toLong(),
            equityCurveSummary = downsampledCurve
        )

        return BacktestRunOutput(
            result = result,
            trades = trades,
            finalEquityUsd = equity,
            calmarRatio = calmar
        )
    }

    private fun evaluateEntrySignal(
        engineType: StrategyEngine,
        i: Int,
        candles: List<Candle>,
        fastEma: List<Double?>,
        slowEma: List<Double?>,
        rsi: List<Double?>,
        bbLower: List<Double?>,
        bbUpper: List<Double?>,
        strategy: BotStrategy
    ): String? {
        val fCur = fastEma.getOrNull(i) ?: return null
        val sCur = slowEma.getOrNull(i) ?: return null
        val fPrev = fastEma.getOrNull(i - 1) ?: return null
        val sPrev = slowEma.getOrNull(i - 1) ?: return null
        val rsiVal = rsi.getOrNull(i) ?: 50.0
        val close = candles[i].close

        return when (engineType) {
            StrategyEngine.NAUTILUS -> {
                if (fPrev <= sPrev && fCur > sCur) "LONG"
                else if (fPrev >= sPrev && fCur < sCur) "SHORT"
                else null
            }
            StrategyEngine.FREQTRADE -> {
                val lowBand = bbLower.getOrNull(i) ?: close
                val highBand = bbUpper.getOrNull(i) ?: close
                if (rsiVal <= strategy.rsiBuyThreshold || close <= lowBand) "LONG"
                else if (rsiVal >= strategy.rsiSellThreshold || close >= highBand) "SHORT"
                else null
            }
            StrategyEngine.JESSE -> {
                val window = candles.subList(max(0, i - 14), i)
                val highBreak = window.maxOf { it.high }
                val lowBreak = window.minOf { it.low }
                if (close > highBreak) "LONG"
                else if (close < lowBreak) "SHORT"
                else null
            }
            StrategyEngine.QLIB -> {
                // Multi-factor Z-score combining trend momentum + RSI mean-reversion factor
                val momentumFactor = (fCur - sCur) / max(sCur, 1e-6)
                val meanRevFactor = (50.0 - rsiVal) / 50.0
                val alphaScore = momentumFactor * 12.0 + meanRevFactor * 0.45
                if (alphaScore > 0.22) "LONG"
                else if (alphaScore < -0.22) "SHORT"
                else null
            }
            StrategyEngine.BACKTESTING_PY -> {
                if (fCur > sCur && rsiVal in 45.0..strategy.rsiSellThreshold) "LONG"
                else if (fCur < sCur && rsiVal in strategy.rsiBuyThreshold..55.0) "SHORT"
                else null
            }
        }
    }

    private fun evaluateExitSignal(
        engineType: StrategyEngine,
        side: String,
        i: Int,
        candles: List<Candle>,
        fastEma: List<Double?>,
        slowEma: List<Double?>,
        rsi: List<Double?>,
        bbUpper: List<Double?>,
        strategy: BotStrategy
    ): Boolean {
        val fCur = fastEma.getOrNull(i) ?: return false
        val sCur = slowEma.getOrNull(i) ?: return false
        val rsiVal = rsi.getOrNull(i) ?: 50.0
        val close = candles[i].close

        return when (engineType) {
            StrategyEngine.NAUTILUS, StrategyEngine.BACKTESTING_PY ->
                (side == "LONG" && fCur < sCur) || (side == "SHORT" && fCur > sCur)
            StrategyEngine.FREQTRADE ->
                (side == "LONG" && (rsiVal >= strategy.rsiSellThreshold || close >= (bbUpper.getOrNull(i) ?: Double.MAX_VALUE))) ||
                    (side == "SHORT" && rsiVal <= strategy.rsiBuyThreshold)
            StrategyEngine.JESSE ->
                (side == "LONG" && close < candles.getOrNull(i - 1)?.low ?: close) && fCur < sCur
            StrategyEngine.QLIB ->
                (side == "LONG" && fCur < sCur && rsiVal > 62.0) ||
                    (side == "SHORT" && fCur > sCur && rsiVal < 38.0)
        }
    }

    private fun ema(values: List<Double>, period: Int): List<Double?> {
        val out = MutableList<Double?>(values.size) { null }
        if (values.size < period || period <= 0) return out
        val k = 2.0 / (period + 1.0)
        var current = values.take(period).average()
        out[period - 1] = current
        for (i in period until values.size) {
            current = values[i] * k + current * (1.0 - k)
            out[i] = current
        }
        return out
    }

    private fun downsampleCurve(points: List<Double>, maxPoints: Int): List<Double> {
        if (points.size <= maxPoints) return points
        val out = ArrayList<Double>(maxPoints)
        val step = (points.size - 1).toDouble() / (maxPoints - 1)
        for (i in 0 until maxPoints) {
            val idx = min((i * step).toInt(), points.lastIndex)
            out.add(points[idx])
        }
        return out
    }
}
