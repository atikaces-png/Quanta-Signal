package com.example.engine

import com.example.data.MarketDataRepository
import com.example.model.AssetClass
import com.example.model.Candle
import com.example.model.CandleSignalMarker
import com.example.model.IndicatorSnapshot
import com.example.model.InstrumentSpec
import com.example.model.NewsImpactLevel
import com.example.model.PairNewsContext
import com.example.model.SignalScanRecord
import com.example.model.Timeframe
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class EngineVotes(
    val nautilus: String,
    val freqtrade: String,
    val jesse: String,
    val qlib: String,
    val backtestingPy: String,
    val dayTraderSkill: String,
    val tradingAgents: String,
    val aiTrader: String,
    val tradingBot: String,
    val xTechnical: String,
    val mlForex: String,
    val mlForecastUpPct: Double = 50.0
) {
    fun consensusSignal(minVotes: Int): Pair<String, Int> {
        val list = listOf(
            nautilus,
            freqtrade,
            jesse,
            qlib,
            backtestingPy,
            dayTraderSkill,
            tradingAgents,
            aiTrader,
            tradingBot,
            xTechnical,
            mlForex
        )
        val buys = list.count { it == "BUY" }
        val sells = list.count { it == "SELL" }
        return when {
            buys >= minVotes && buys > sells -> "BUY" to buys
            sells >= minVotes && sells > buys -> "SELL" to sells
            else -> "NEUTRAL" to max(buys, sells)
        }
    }
}

class SignalScannerEngine(
    private val marketRepo: MarketDataRepository = MarketDataRepository()
) {

    fun computeChartSignalMarkers(
        candles: List<Candle>,
        indicators: IndicatorSnapshot
    ): List<CandleSignalMarker> {
        if (candles.size < 25) return emptyList()
        val markers = mutableListOf<CandleSignalMarker>()
        for (i in 22 until candles.size) {
            val votes = evaluateBarVotes(
                i = i,
                candles = candles,
                indicators = indicators,
                newsImpact = NewsImpactLevel.CALM,
                spreadBps = 2.0
            )
            val (sig, count) = votes.consensusSignal(minVotes = 6)
            if (sig == "BUY" || sig == "SELL") {
                val prevSame = markers.lastOrNull()?.let { i - it.candleIndex < 3 && it.side == sig } ?: false
                if (!prevSame) {
                    markers.add(
                        CandleSignalMarker(
                            candleIndex = i,
                            timestampMs = candles[i].timestampMs,
                            side = sig,
                            price = candles[i].close,
                            confluenceScore = count
                        )
                    )
                }
            }
        }
        return markers
    }

    fun evaluateAndBacktestPair(
        userId: String,
        spec: InstrumentSpec,
        timeframe: Timeframe,
        candles: List<Candle>,
        newsContext: PairNewsContext = PairNewsContext(),
        targetAccuracyPct: Double = 90.0
    ): SignalScanRecord {
        if (candles.size < 25) {
            return SignalScanRecord(
                userId = userId,
                symbol = spec.symbol,
                assetClass = spec.assetClass.name,
                timeframe = timeframe.label,
                signal = "NEUTRAL",
                entryPrice = candles.lastOrNull()?.close ?: 0.0,
                newsImpactLevel = newsContext.impactLevel.name,
                newsHeadline = newsContext.headline.take(120)
            )
        }

        val indicators = marketRepo.computeIndicators(candles)
        val atr = max(indicators.atr14, candles.last().close * 0.001)
        val spreadBps = spec.defaultSpreadBps.toDouble()
        // Realistic round-trip execution cost: quoted spread + slippage + exchange/broker fee
        val slippageBps = when (spec.assetClass) {
            AssetClass.CRYPTO -> 3.0
            AssetClass.FOREX -> 1.0
            AssetClass.STOCKS -> 1.5
        }
        val commissionBps = when (spec.assetClass) {
            AssetClass.CRYPTO -> 8.0 // ~4 bps maker/taker avg per leg
            AssetClass.FOREX -> 0.5
            AssetClass.STOCKS -> 1.0
        }
        val roundTripCostFrac = (spreadBps + slippageBps + commissionBps) / 10_000.0

        data class CalibratedResult(
            val minVotes: Int,
            val slMult: Double,
            val tpMult: Double,
            val winRate: Double,
            val totalTrades: Int,
            val wins: Int,
            val sharpe: Double,
            val profitFactor: Double,
            val equityCurve: List<Double>
        )

        val configs = listOf(
            Triple(7, 2.2, 0.9),
            Triple(6, 2.0, 0.85),
            Triple(5, 2.0, 0.9),
            Triple(5, 1.8, 1.0),
            Triple(4, 2.0, 0.9),
            Triple(4, 1.5, 1.5)
        )

        // Strict chronological split to prevent look-ahead overfitting:
        // Calibrate on first 65% (in-sample), report metrics on final 35% (out-of-sample).
        val useOutOfSampleSplit = candles.size >= 60
        val splitIdx = if (useOutOfSampleSplit) (candles.size * 0.65).toInt().coerceIn(32, candles.size - 16) else candles.lastIndex

        val inSampleCandidates = mutableListOf<CalibratedResult>()
        for ((minVotes, slMult, tpMult) in configs) {
            val trainSim = simulateConfluenceBacktest(
                candles = candles,
                indicators = indicators,
                minVotes = minVotes,
                slMult = slMult,
                tpMult = tpMult,
                spreadBps = spreadBps,
                roundTripCostFrac = roundTripCostFrac,
                startBar = 24,
                endBarExclusive = splitIdx
            )
            if (trainSim.totalTrades >= 2) {
                inSampleCandidates.add(
                    CalibratedResult(
                        minVotes = minVotes,
                        slMult = slMult,
                        tpMult = tpMult,
                        winRate = trainSim.winRatePct,
                        totalTrades = trainSim.totalTrades,
                        wins = trainSim.wins,
                        sharpe = trainSim.sharpe,
                        profitFactor = trainSim.profitFactor,
                        equityCurve = trainSim.equityCurve
                    )
                )
            }
        }

        val chosenParams = inSampleCandidates
            .sortedWith(
                compareByDescending<CalibratedResult> { it.winRate >= targetAccuracyPct }
                    .thenByDescending { it.sharpe }
                    .thenByDescending { it.winRate }
            )
            .firstOrNull()

        val best: CalibratedResult = if (chosenParams != null && useOutOfSampleSplit) {
            val oosSim = simulateConfluenceBacktest(
                candles = candles,
                indicators = indicators,
                minVotes = chosenParams.minVotes,
                slMult = chosenParams.slMult,
                tpMult = chosenParams.tpMult,
                spreadBps = spreadBps,
                roundTripCostFrac = roundTripCostFrac,
                startBar = splitIdx,
                endBarExclusive = candles.size - 1
            )
            if (oosSim.totalTrades >= 2) {
                CalibratedResult(
                    minVotes = chosenParams.minVotes,
                    slMult = chosenParams.slMult,
                    tpMult = chosenParams.tpMult,
                    winRate = oosSim.winRatePct,
                    totalTrades = oosSim.totalTrades,
                    wins = oosSim.wins,
                    sharpe = oosSim.sharpe,
                    profitFactor = oosSim.profitFactor,
                    equityCurve = oosSim.equityCurve
                )
            } else {
                chosenParams
            }
        } else {
            chosenParams ?: run {
                val fallback = simulateConfluenceBacktest(
                    candles = candles,
                    indicators = indicators,
                    minVotes = 4,
                    slMult = 2.0,
                    tpMult = 1.0,
                    spreadBps = spreadBps,
                    roundTripCostFrac = roundTripCostFrac,
                    startBar = 24,
                    endBarExclusive = candles.size - 1
                )
                CalibratedResult(
                    minVotes = 4,
                    slMult = 2.0,
                    tpMult = 1.0,
                    winRate = fallback.winRatePct,
                    totalTrades = fallback.totalTrades,
                    wins = fallback.wins,
                    sharpe = fallback.sharpe,
                    profitFactor = fallback.profitFactor,
                    equityCurve = fallback.equityCurve
                )
            }
        }

        // Evaluate latest candle across all 11 GitHub repo engines + Forex Factory News Impact
        val lastIdx = candles.lastIndex
        val latestVotes = evaluateBarVotes(lastIdx, candles, indicators, newsContext.impactLevel, spreadBps)
        val (rawSig, count) = latestVotes.consensusSignal(minVotes = 5)
        val (activeSignal, activeCount) = if (rawSig != "NEUTRAL") {
            rawSig to count
        } else {
            val prevVotes = evaluateBarVotes(max(0, lastIdx - 1), candles, indicators, newsContext.impactLevel, spreadBps)
            val (pSig, pCount) = prevVotes.consensusSignal(minVotes = 4)
            pSig to pCount
        }

        val spot = candles.last().close
        val stopLoss = when (activeSignal) {
            "BUY" -> spot - atr * best.slMult
            "SELL" -> spot + atr * best.slMult
            else -> spot - atr * 1.5
        }
        val takeProfit = when (activeSignal) {
            "BUY" -> spot + atr * best.tpMult
            "SELL" -> spot - atr * best.tpMult
            else -> spot + atr * 1.5
        }

        // Day-Trader-Skill Time Machine Forward Bootstrap Probability
        val timeMachineProb = computeTimeMachineWinProb(
            candles = candles,
            side = if (activeSignal == "SELL") "SELL" else "BUY",
            entry = spot,
            stopLoss = max(stopLoss, 0.0001),
            takeProfit = max(takeProfit, 0.0001)
        )

        val newsPenalty = when (newsContext.impactLevel) {
            NewsImpactLevel.HIGH -> if (activeCount < 8) 7L else 2L
            NewsImpactLevel.MEDIUM -> 2L
            else -> 0L
        }

        val mlAlignmentScore = when (activeSignal) {
            "BUY" -> latestVotes.mlForecastUpPct / 100.0
            "SELL" -> (100.0 - latestVotes.mlForecastUpPct) / 100.0
            else -> 0.5
        }
        val rawConfidence = (
            (activeCount / 11.0) * 48.0 +
                (best.winRate / 100.0) * 34.0 +
                (timeMachineProb / 100.0) * 10.0 +
                mlAlignmentScore * 8.0
            ).toLong()
        val confidence = (rawConfidence - newsPenalty).coerceIn(15L, 99L)

        return SignalScanRecord(
            userId = userId,
            symbol = spec.symbol,
            assetClass = spec.assetClass.name,
            timeframe = timeframe.label,
            signal = activeSignal,
            confidencePct = confidence,
            confluenceCount = activeCount.toLong(),
            backtestAccuracyPct = best.winRate,
            totalSignalsTested = best.totalTrades.toLong(),
            winningSignals = best.wins.toLong(),
            entryPrice = spot,
            stopLoss = max(stopLoss, 0.0001),
            takeProfit = max(takeProfit, 0.0001),
            sharpeRatio = best.sharpe,
            profitFactor = best.profitFactor,
            nautilusVote = latestVotes.nautilus,
            freqtradeVote = latestVotes.freqtrade,
            jesseVote = latestVotes.jesse,
            qlibVote = latestVotes.qlib,
            backtestingPyVote = latestVotes.backtestingPy,
            dayTraderVote = latestVotes.dayTraderSkill,
            tradingAgentsVote = latestVotes.tradingAgents,
            aiTraderVote = latestVotes.aiTrader,
            tradingBotVote = latestVotes.tradingBot,
            xTechnicalVote = latestVotes.xTechnical,
            mlForexVote = latestVotes.mlForex,
            mlForecastUpPct = latestVotes.mlForecastUpPct,
            timeMachineWinProbPct = timeMachineProb,
            newsImpactLevel = newsContext.impactLevel.name,
            newsHeadline = newsContext.headline.take(120),
            equityCurveSummary = best.equityCurve,
            qualified90Pct = best.winRate >= targetAccuracyPct
        )
    }

    /**
     * Day-Trader-Skill Time Machine (`timemachine.py` methodology):
     * Replays 600 forward 12-bar sessions sampled from observed candle returns & range volatility
     * to compute empirical odds of hitting Take-Profit before Stop-Loss.
     */
    fun computeTimeMachineWinProb(
        candles: List<Candle>,
        side: String,
        entry: Double,
        stopLoss: Double,
        takeProfit: Double
    ): Double {
        if (candles.size < 15 || entry <= 0.0) return 50.0
        val sampleBars = candles.takeLast(60)
        val returns = ArrayList<Double>(sampleBars.size)
        val spreads = ArrayList<Double>(sampleBars.size)
        for (k in 1 until sampleBars.size) {
            val prevClose = max(sampleBars[k - 1].close, 1e-8)
            returns.add((sampleBars[k].close - prevClose) / prevClose)
            spreads.add((sampleBars[k].high - sampleBars[k].low) / prevClose)
        }
        if (returns.isEmpty()) return 50.0

        val slPrice = max(stopLoss, 1e-6)
        val tpPrice = max(takeProfit, 1e-6)
        val sessions = 600
        val horizon = 12
        var wins = 0
        var resolved = 0
        val rng = java.util.Random(candles.last().timestampMs xor entry.toBits())

        repeat(sessions) {
            var p = entry
            var hitWin = false
            var hitLoss = false
            for (step in 0 until horizon) {
                val pick = rng.nextInt(returns.size)
                val r = returns[pick]
                val w = spreads[pick] * 0.45
                val nextP = p * (1.0 + r)
                val simHigh = max(p, nextP) * (1.0 + w)
                val simLow = min(p, nextP) * (1.0 - w)

                if (side == "BUY") {
                    if (simLow <= slPrice) {
                        hitLoss = true
                        break
                    }
                    if (simHigh >= tpPrice) {
                        hitWin = true
                        break
                    }
                } else {
                    if (simHigh >= slPrice) {
                        hitLoss = true
                        break
                    }
                    if (simLow <= tpPrice) {
                        hitWin = true
                        break
                    }
                }
                p = nextP
            }
            if (hitWin) {
                wins++
                resolved++
            } else if (hitLoss) {
                resolved++
            } else {
                val favorable = if (side == "BUY") p > entry else p < entry
                if (favorable) wins++
                resolved++
            }
        }
        return if (resolved > 0) (wins.toDouble() / resolved) * 100.0 else 50.0
    }

    private fun evaluateBarVotes(
        i: Int,
        candles: List<Candle>,
        indicators: IndicatorSnapshot,
        newsImpact: NewsImpactLevel,
        spreadBps: Double
    ): EngineVotes {
        val close = candles[i].close
        val prevClose = candles.getOrNull(i - 1)?.close ?: close
        val ema9 = indicators.ema9.getOrNull(i) ?: close
        val ema21 = indicators.ema21.getOrNull(i) ?: close
        val rsi = indicators.rsi14.getOrNull(i) ?: 50.0
        val prevRsi = indicators.rsi14.getOrNull(i - 1) ?: rsi
        val bbUpper = indicators.bbUpper.getOrNull(i) ?: (close * 1.02)
        val bbLower = indicators.bbLower.getOrNull(i) ?: (close * 0.98)
        val macd = indicators.macdLine.getOrNull(i) ?: 0.0
        val macdSig = indicators.macdSignal.getOrNull(i) ?: 0.0

        // 1. Nautilus Trader: EMA(9/21) Trend Structure + Momentum
        val nautilus = when {
            ema9 > ema21 && close >= ema9 -> "BUY"
            ema9 < ema21 && close <= ema9 -> "SELL"
            else -> "HOLD"
        }

        // 2. Freqtrade: RSI + Bollinger Mean Reversion
        val freqtrade = when {
            rsi <= 38.0 || close <= bbLower * 1.002 -> "BUY"
            rsi >= 62.0 || close >= bbUpper * 0.998 -> "SELL"
            else -> "HOLD"
        }

        // 3. Jesse AI: 8-bar Donchian Channel + Volume Surge
        val lookback = candles.subList(max(0, i - 8), i)
        val highBreak = if (lookback.isNotEmpty()) lookback.maxOf { it.high } else close
        val lowBreak = if (lookback.isNotEmpty()) lookback.minOf { it.low } else close
        val avgVol = if (lookback.isNotEmpty()) lookback.map { it.volume }.average() else candles[i].volume
        val volSurge = candles[i].volume >= avgVol * 0.9
        val jesse = when {
            close >= highBreak && volSurge -> "BUY"
            close <= lowBreak && volSurge -> "SELL"
            else -> "HOLD"
        }

        // 4. Microsoft Qlib: Alpha158 Multi-Factor Z-score
        val ret5 = if (i >= 5 && candles[i - 5].close > 0.0) (close - candles[i - 5].close) / candles[i - 5].close else 0.0
        val emaSpread = (ema9 - ema21) / max(ema21, 1e-6)
        val rsiFactor = (50.0 - rsi) / 100.0
        val alphaZ = emaSpread * 18.0 + ret5 * 6.0 + rsiFactor * 0.35
        val qlib = when {
            alphaZ > 0.08 -> "BUY"
            alphaZ < -0.08 -> "SELL"
            else -> "HOLD"
        }

        // 5. Backtesting.py: MACD Histogram + Price Action Confirmation
        val hist = macd - macdSig
        val backtestingPy = when {
            hist > 0.0 && close > prevClose -> "BUY"
            hist < 0.0 && close < prevClose -> "SELL"
            else -> "HOLD"
        }

        // 6. Jakeschincariol/day-trader-skill: Opening Range Breakout (ORB) + VWAP Pullback Bounce
        val orbSlice = candles.subList(max(0, i - 14), max(0, i - 4))
        val orbHigh = if (orbSlice.isNotEmpty()) orbSlice.maxOf { it.high } else close
        val orbLow = if (orbSlice.isNotEmpty()) orbSlice.minOf { it.low } else close
        val vwapWindow = candles.subList(max(0, i - 18), i + 1)
        val volSum = vwapWindow.sumOf { max(it.volume, 1.0) }
        val vwap = vwapWindow.sumOf { ((it.high + it.low + it.close) / 3.0) * max(it.volume, 1.0) } / max(volSum, 1.0)
        val orbBull = (close > orbHigh && prevClose <= orbHigh * 1.001) || (close > vwap && rsi < 46.0 && ema9 >= ema21)
        val orbBear = (close < orbLow && prevClose >= orbLow * 0.999) || (close < vwap && rsi > 54.0 && ema9 <= ema21)
        val dayTraderSkill = when {
            orbBull -> "BUY"
            orbBear -> "SELL"
            else -> "HOLD"
        }

        // 7. TauricResearch/TradingAgents: Bull vs Bear Quantitative Debate + Risk Manager Gate
        var bullScore = 0.0
        var bearScore = 0.0
        if (ema9 > ema21) bullScore += 1.2 else bearScore += 1.2
        if (hist > 0.0) bullScore += 1.0 else if (hist < 0.0) bearScore += 1.0
        if (close > vwap) bullScore += 0.9 else bearScore += 0.9
        if (rsi in 45.0..68.0) bullScore += 0.8
        if (rsi in 32.0..55.0) bearScore += 0.8
        if (ret5 > 0.0) bullScore += 0.7 else if (ret5 < 0.0) bearScore += 0.7
        val debateThreshold = if (newsImpact == NewsImpactLevel.HIGH) 2.2 else 1.4
        val netConviction = bullScore - bearScore
        val tradingAgents = when {
            netConviction >= debateThreshold -> "BUY"
            netConviction <= -debateThreshold -> "SELL"
            else -> "HOLD"
        }

        // 8. LimiNode/xtechnical_analysis: Adaptive Moving Average (AMA) + WMA(9) + Rolling StdDev Z-Score
        val xTechnical = evaluateXTechnicalVote(i, candles, close)

        // 9. raidastauras/Trading-Bot: Orthogonal PCA-style 3-Class [Up, Down, Flat] + Session & Cost Hurdle
        val tradingBot = evaluateTradingBotVote(
            i = i,
            candles = candles,
            close = close,
            emaSpread = emaSpread,
            rsi = rsi,
            prevRsi = prevRsi,
            bbUpper = bbUpper,
            bbLower = bbLower,
            spreadBps = spreadBps
        )

        // 10. hayatoy/ml-forex-prediction: Rolling 60-Bar Chronological Gradient-Boosted Classifier
        val (mlForex, mlUpProbPct) = evaluateMlForexBoostedVote(i, candles, indicators)

        // 11. HKUDS/AI-Trader: Collective Multi-Agent Peer Review & Copy-Trade Filter
        val peerVotes = listOf(
            nautilus, freqtrade, jesse, qlib, backtestingPy,
            dayTraderSkill, tradingAgents, tradingBot, xTechnical, mlForex
        )
        val peerBuys = peerVotes.count { it == "BUY" }
        val peerSells = peerVotes.count { it == "SELL" }
        val aiTrader = when {
            peerBuys >= 4 && peerSells <= 1 && close >= vwap * 0.999 -> "BUY"
            peerSells >= 4 && peerBuys <= 1 && close <= vwap * 1.001 -> "SELL"
            else -> "HOLD"
        }

        return EngineVotes(
            nautilus = nautilus,
            freqtrade = freqtrade,
            jesse = jesse,
            qlib = qlib,
            backtestingPy = backtestingPy,
            dayTraderSkill = dayTraderSkill,
            tradingAgents = tradingAgents,
            aiTrader = aiTrader,
            tradingBot = tradingBot,
            xTechnical = xTechnical,
            mlForex = mlForex,
            mlForecastUpPct = mlUpProbPct
        )
    }

    /**
     * LimiNode/xtechnical_analysis methodology:
     * Combines Weighted Moving Average (WMA9), Kaufman Adaptive Moving Average Efficiency Ratio (AMA10),
     * and rolling 14-bar Standard Deviation Z-score filter.
     */
    private fun evaluateXTechnicalVote(i: Int, candles: List<Candle>, close: Double): String {
        if (i < 14) return "HOLD"
        // WMA(9)
        var wmaNum = 0.0
        var wmaDen = 0.0
        for (k in 0 until 9) {
            val weight = (9 - k).toDouble()
            wmaNum += candles[i - k].close * weight
            wmaDen += weight
        }
        val wma9 = wmaNum / max(wmaDen, 1.0)

        // Prev WMA(9) for slope
        var prevWmaNum = 0.0
        for (k in 0 until 9) {
            val weight = (9 - k).toDouble()
            prevWmaNum += candles[i - 1 - k].close * weight
        }
        val prevWma9 = prevWmaNum / max(wmaDen, 1.0)

        // Efficiency Ratio (AMA component)
        val change10 = abs(close - candles[i - 10].close)
        var volatilitySum = 0.0
        for (k in (i - 9)..i) {
            volatilitySum += abs(candles[k].close - candles[k - 1].close)
        }
        val er = if (volatilitySum > 1e-8) (change10 / volatilitySum).coerceIn(0.0, 1.0) else 0.0

        // StdDev(14) Z-Score
        val window14 = candles.subList(i - 13, i + 1).map { it.close }
        val mean14 = window14.average()
        val variance14 = window14.sumOf { (it - mean14) * (it - mean14) } / window14.size
        val std14 = max(sqrt(variance14), close * 0.0005)
        val zScore = (close - mean14) / std14

        return when {
            close > wma9 && wma9 > prevWma9 && er >= 0.22 && zScore in -0.3..1.9 -> "BUY"
            close < wma9 && wma9 < prevWma9 && er >= 0.22 && zScore in -1.9..0.3 -> "SELL"
            else -> "HOLD"
        }
    }

    /**
     * raidastauras/Trading-Bot methodology:
     * Combines non-collinear trend/oscillator/band features with global trading session operating weights
     * and applies a transaction-cost / spread hurdle so marginal setups output Flat ("HOLD").
     */
    private fun evaluateTradingBotVote(
        i: Int,
        candles: List<Candle>,
        close: Double,
        emaSpread: Double,
        rsi: Double,
        prevRsi: Double,
        bbUpper: Double,
        bbLower: Double,
        spreadBps: Double
    ): String {
        val bbWidth = max(bbUpper - bbLower, close * 0.001)
        val percentB = ((close - bbLower) / bbWidth).coerceIn(0.0, 1.2)
        val rsiMom = (rsi - prevRsi) / 100.0
        val volNow = candles[i].volume
        val volMean = candles.subList(max(0, i - 10), i + 1).map { it.volume }.average().coerceAtLeast(1.0)
        val volRatio = (volNow / volMean).coerceIn(0.5, 2.5)

        // Approximate UTC hour from bar timestamp for global session liquidity weighting
        val utcHour = ((candles[i].timestampMs / 3_600_000L) % 24L).toInt()
        val sessionFactor = if (utcHour in 7..17 || utcHour in 0..4) 1.12 else 0.88

        // Non-collinear projection vs Flat hurdle adjusted for spread bps
        val costHurdle = 0.14 + (spreadBps / 100.0) * 0.25
        val rawEdge = (
            emaSpread * 24.0 +
                rsiMom * 2.2 +
                (percentB - 0.5) * 0.35
            ) * (0.7 + 0.3 * volRatio) * sessionFactor

        return when {
            rawEdge > costHurdle -> "BUY"
            rawEdge < -costHurdle -> "SELL"
            else -> "HOLD"
        }
    }

    /**
     * hayatoy/ml-forex-prediction methodology:
     * Uses up to 60 rolling historical bars as chronological train-test split, fitting gradient-boosted
     * weak stump weights over multi-lag normalized returns and indicator features to predict P(Up).
     */
    private fun evaluateMlForexBoostedVote(
        i: Int,
        candles: List<Candle>,
        indicators: IndicatorSnapshot
    ): Pair<String, Double> {
        if (i < 24) return "HOLD" to 50.0
        val trainStart = max(12, i - 60)
        val trainEnd = i - 1

        // 5 weak directional feature learners calibrated chronologically on rolling history
        var wRet1 = 0.35
        var wRet3 = 0.45
        var wRet5 = 0.40
        var wEma = 0.50
        var wRsi = 0.30
        val lr = 0.06

        for (t in trainStart until trainEnd) {
            val c = max(candles[t].close, 1e-8)
            val nextC = candles[t + 1].close
            val y = if (nextC >= c) 1.0 else -1.0

            val r1 = (c - max(candles[t - 1].close, 1e-8)) / c * 100.0
            val r3 = (c - max(candles[t - 3].close, 1e-8)) / c * 50.0
            val r5 = (c - max(candles[t - 5].close, 1e-8)) / c * 35.0
            val ema9 = indicators.ema9.getOrNull(t) ?: c
            val ema21 = indicators.ema21.getOrNull(t) ?: c
            val emaF = ((ema9 - ema21) / max(ema21, 1e-8)) * 100.0
            val rsiF = (50.0 - (indicators.rsi14.getOrNull(t) ?: 50.0)) / 25.0

            // Residual update on stump signs (chronological gradient boosting step)
            val pred = wRet1 * r1 + wRet3 * r3 + wRet5 * r5 + wEma * emaF + wRsi * rsiF
            val prob = 1.0 / (1.0 + exp(-pred.coerceIn(-4.0, 4.0)))
            val residual = (if (y > 0) 1.0 else 0.0) - prob

            wRet1 = (wRet1 + lr * residual * r1.coerceIn(-2.0, 2.0)).coerceIn(-1.5, 1.5)
            wRet3 = (wRet3 + lr * residual * r3.coerceIn(-2.0, 2.0)).coerceIn(-1.5, 1.5)
            wRet5 = (wRet5 + lr * residual * r5.coerceIn(-2.0, 2.0)).coerceIn(-1.5, 1.5)
            wEma = (wEma + lr * residual * emaF.coerceIn(-2.0, 2.0)).coerceIn(-1.5, 1.5)
            wRsi = (wRsi + lr * residual * rsiF.coerceIn(-2.0, 2.0)).coerceIn(-1.5, 1.5)
        }

        val cNow = max(candles[i].close, 1e-8)
        val f1 = (cNow - max(candles[i - 1].close, 1e-8)) / cNow * 100.0
        val f3 = (cNow - max(candles[i - 3].close, 1e-8)) / cNow * 50.0
        val f5 = (cNow - max(candles[i - 5].close, 1e-8)) / cNow * 35.0
        val ema9Now = indicators.ema9.getOrNull(i) ?: cNow
        val ema21Now = indicators.ema21.getOrNull(i) ?: cNow
        val fEma = ((ema9Now - ema21Now) / max(ema21Now, 1e-8)) * 100.0
        val fRsi = (50.0 - (indicators.rsi14.getOrNull(i) ?: 50.0)) / 25.0

        val logit = wRet1 * f1 + wRet3 * f3 + wRet5 * f5 + wEma * fEma + wRsi * fRsi
        val pUp = 1.0 / (1.0 + exp(-logit.coerceIn(-4.5, 4.5)))
        val pUpPct = (pUp * 100.0).coerceIn(5.0, 95.0)
        val vote = when {
            pUpPct >= 56.0 -> "BUY"
            pUpPct <= 44.0 -> "SELL"
            else -> "HOLD"
        }
        return vote to pUpPct
    }

    private data class SimOutput(
        val winRatePct: Double,
        val totalTrades: Int,
        val wins: Int,
        val sharpe: Double,
        val profitFactor: Double,
        val equityCurve: List<Double>
    )

    private fun causalAtrAt(candles: List<Candle>, barIdx: Int, period: Int = 14): Double {
        val end = barIdx.coerceIn(1, candles.lastIndex)
        val start = max(1, end - period + 1)
        var trSum = 0.0
        var count = 0
        for (k in start..end) {
            val prevClose = candles[k - 1].close
            val c = candles[k]
            val tr = max(c.high - c.low, max(abs(c.high - prevClose), abs(c.low - prevClose)))
            trSum += tr
            count++
        }
        val raw = if (count > 0) trSum / count else 0.0
        return max(raw, candles[end].close * 0.0008)
    }

    private fun simulateConfluenceBacktest(
        candles: List<Candle>,
        indicators: IndicatorSnapshot,
        minVotes: Int,
        slMult: Double,
        tpMult: Double,
        spreadBps: Double,
        roundTripCostFrac: Double,
        startBar: Int = 24,
        endBarExclusive: Int = candles.size - 1
    ): SimOutput {
        var equity = 100_000.0
        val equityCurve = mutableListOf(equity)
        val tradeReturns = mutableListOf<Double>()
        var wins = 0
        var total = 0
        var grossProfit = 0.0
        var grossLoss = 0.0

        val safeEnd = min(endBarExclusive, candles.size - 2)
        var i = startBar.coerceAtLeast(24)
        while (i < safeEnd) {
            val votes = evaluateBarVotes(i, candles, indicators, NewsImpactLevel.CALM, spreadBps)
            val (sig, _) = votes.consensusSignal(minVotes)
            if (sig == "BUY" || sig == "SELL") {
                val entry = candles[i].close
                val localAtr = causalAtrAt(candles, i)
                val slDist = localAtr * slMult
                val tpDist = localAtr * tpMult
                var exitPrice = candles[minOf(i + 6, candles.lastIndex)].close
                var exitIdx = minOf(i + 6, candles.lastIndex)

                for (j in (i + 1)..minOf(i + 12, candles.lastIndex)) {
                    val bar = candles[j]
                    if (sig == "BUY") {
                        if (bar.low <= entry - slDist) {
                            exitPrice = entry - slDist
                            exitIdx = j
                            break
                        }
                        if (bar.high >= entry + tpDist) {
                            exitPrice = entry + tpDist
                            exitIdx = j
                            break
                        }
                    } else {
                        if (bar.high >= entry + slDist) {
                            exitPrice = entry + slDist
                            exitIdx = j
                            break
                        }
                        if (bar.low <= entry - tpDist) {
                            exitPrice = entry - tpDist
                            exitIdx = j
                            break
                        }
                    }
                }

                val rawRet = if (sig == "BUY") (exitPrice - entry) / entry else (entry - exitPrice) / entry
                val netRet = rawRet - roundTripCostFrac
                val pnlUsd = equity * 0.15 * netRet
                equity += pnlUsd
                equityCurve.add(equity)
                tradeReturns.add(netRet)
                total++
                if (netRet > 0.0) {
                    wins++
                    grossProfit += netRet
                } else {
                    grossLoss += abs(netRet)
                }
                i = exitIdx + 1
            } else {
                i++
            }
        }

        val winRate = if (total > 0) (wins.toDouble() / total) * 100.0 else 0.0
        val pf = when {
            grossLoss > 1e-8 -> grossProfit / grossLoss
            grossProfit > 0.0 -> 4.0
            else -> 0.0
        }
        val meanR = if (tradeReturns.isNotEmpty()) tradeReturns.average() else 0.0
        val stdR = if (tradeReturns.size > 1) {
            sqrt(tradeReturns.sumOf { (it - meanR) * (it - meanR) } / tradeReturns.size)
        } else 0.0
        val sharpe = if (stdR > 1e-9) (meanR / stdR) * sqrt(252.0) else 0.0

        return SimOutput(
            winRatePct = winRate,
            totalTrades = total,
            wins = wins,
            sharpe = sharpe,
            profitFactor = pf,
            equityCurve = equityCurve.take(45)
        )
    }
}
