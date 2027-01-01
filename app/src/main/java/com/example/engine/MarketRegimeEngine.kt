package com.example.engine

import com.example.model.Candle
import com.example.model.SignalScanRecord
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

enum class MarketRegime(
    val label: String,
    val shortLabel: String,
    val favoredFamily: String
) {
    TRENDING(
        label = "TRENDING",
        shortLabel = "TREND",
        favoredFamily = "Trend Bots"
    ),
    RANGING(
        label = "RANGING",
        shortLabel = "RANGE",
        favoredFamily = "Freqtrade (Reversion)"
    ),
    TRANSITION(
        label = "TRANSITION",
        shortLabel = "MIXED",
        favoredFamily = "SMC / Hybrid"
    )
}

data class MarketRegimeSnapshot(
    val regime: MarketRegime,
    val adx: Double,
    val efficiencyRatio: Double,
    val bbWidthPct: Double,
    val favoredEnginesHint: String,
    val summary: String
)

object MarketRegimeEngine {

    fun detectFromCandles(candles: List<Candle>): MarketRegimeSnapshot? {
        if (candles.size < 22) return null

        val adx = computeAdx(candles, period = 14)
        val er = computeEfficiencyRatio(candles, period = 14)
        val bbWidthPct = computeBbWidthPct(candles, period = 20)

        val regime = when {
            adx >= 25.0 || (adx >= 20.0 && er >= 0.40) -> MarketRegime.TRENDING
            adx < 20.0 && er < 0.36 -> MarketRegime.RANGING
            else -> MarketRegime.TRANSITION
        }

        val (hint, summary) = when (regime) {
            MarketRegime.TRENDING -> {
                "Favor Nautilus, Jesse AI & Backtesting.py" to
                    "ADX ${String.format(Locale.US, "%.0f", adx)} confirms directional momentum. Contrarian Freqtrade signals may fire early against the trend."
            }
            MarketRegime.RANGING -> {
                "Favor Freqtrade (RSI + BB Reversion)" to
                    "Low ADX (${String.format(Locale.US, "%.0f", adx)}) & choppy efficiency (${String.format(Locale.US, "%.2f", er)}). Mean-reversion fades outperform breakouts."
            }
            MarketRegime.TRANSITION -> {
                "Favor SMC OB Retest & Qlib Hybrid" to
                    "Market is shifting between range and trend (ADX ${String.format(Locale.US, "%.0f", adx)}). Wait for clean confirmation or liquidity sweep."
            }
        }

        return MarketRegimeSnapshot(
            regime = regime,
            adx = adx,
            efficiencyRatio = er,
            bbWidthPct = bbWidthPct,
            favoredEnginesHint = hint,
            summary = summary
        )
    }

    fun classifyFromScanRecord(record: SignalScanRecord): MarketRegime {
        val trendVotes = listOf(record.nautilusVote, record.jesseVote, record.backtestingPyVote)
        val buyTrend = trendVotes.count { it == "BUY" }
        val sellTrend = trendVotes.count { it == "SELL" }
        val alignedTrend = (buyTrend >= 2 && sellTrend == 0) || (sellTrend >= 2 && buyTrend == 0)
        val trendDir = if (buyTrend > sellTrend) "BUY" else if (sellTrend > buyTrend) "SELL" else "HOLD"
        val freqOpposes = record.freqtradeVote != "HOLD" && trendDir != "HOLD" && record.freqtradeVote != trendDir

        return when {
            alignedTrend && !freqOpposes -> MarketRegime.TRENDING
            (buyTrend == 0 && sellTrend == 0) || (freqOpposes && (buyTrend + sellTrend) <= 2) -> MarketRegime.RANGING
            else -> MarketRegime.TRANSITION
        }
    }

    private fun computeAdx(candles: List<Candle>, period: Int): Double {
        if (candles.size < period + 2) return 18.0
        val start = max(1, candles.size - period * 2)
        val trList = mutableListOf<Double>()
        val plusDmList = mutableListOf<Double>()
        val minusDmList = mutableListOf<Double>()

        for (i in start until candles.size) {
            val cur = candles[i]
            val prev = candles[i - 1]
            val upMove = cur.high - prev.high
            val downMove = prev.low - cur.low
            val plusDm = if (upMove > downMove && upMove > 0.0) upMove else 0.0
            val minusDm = if (downMove > upMove && downMove > 0.0) downMove else 0.0
            val tr = maxOf(
                cur.high - cur.low,
                abs(cur.high - prev.close),
                abs(cur.low - prev.close)
            )
            trList.add(tr)
            plusDmList.add(plusDm)
            minusDmList.add(minusDm)
        }

        if (trList.size < period) return 18.0
        var smoothTr = trList.take(period).sum()
        var smoothPlus = plusDmList.take(period).sum()
        var smoothMinus = minusDmList.take(period).sum()
        val dxValues = mutableListOf<Double>()

        for (i in period until trList.size) {
            smoothTr = smoothTr - (smoothTr / period) + trList[i]
            smoothPlus = smoothPlus - (smoothPlus / period) + plusDmList[i]
            smoothMinus = smoothMinus - (smoothMinus / period) + minusDmList[i]
            if (smoothTr > 1e-12) {
                val plusDi = (smoothPlus / smoothTr) * 100.0
                val minusDi = (smoothMinus / smoothTr) * 100.0
                val diSum = plusDi + minusDi
                if (diSum > 1e-9) {
                    dxValues.add((abs(plusDi - minusDi) / diSum) * 100.0)
                }
            }
        }
        return if (dxValues.isNotEmpty()) dxValues.takeLast(period).average() else 18.0
    }

    private fun computeEfficiencyRatio(candles: List<Candle>, period: Int): Double {
        if (candles.size < period + 1) return 0.3
        val slice = candles.takeLast(period + 1)
        val direction = abs(slice.last().close - slice.first().close)
        var volatility = 0.0
        for (i in 1 until slice.size) {
            volatility += abs(slice[i].close - slice[i - 1].close)
        }
        return if (volatility > 1e-12) (direction / volatility).coerceIn(0.0, 1.0) else 0.0
    }

    private fun computeBbWidthPct(candles: List<Candle>, period: Int): Double {
        if (candles.size < period) return 0.0
        val closes = candles.takeLast(period).map { it.close }
        val mean = closes.average()
        if (mean <= 1e-12) return 0.0
        val variance = closes.sumOf { (it - mean) * (it - mean) } / closes.size
        val std = sqrt(variance)
        return ((std * 4.0) / mean) * 100.0
    }
}
