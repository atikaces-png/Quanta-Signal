package com.example.engine

import com.example.model.Candle
import com.example.model.DealingRangeZone
import com.example.model.FairValueGap
import com.example.model.InstrumentSpec
import com.example.model.LiquidityPool
import com.example.model.LiquidityPoolType
import com.example.model.OrderBlockGrade
import com.example.model.OrderBlockScanHit
import com.example.model.OrderBlockSnapshot
import com.example.model.OrderBlockStatus
import com.example.model.OrderBlockType
import com.example.model.OrderBlockZone
import com.example.model.StructureBreakEvent
import com.example.model.StructureBreakType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Non-repainting Smart Money Concepts (SMC) Order Block & Liquidity engine.
 * Detection runs strictly on closed candles (excluding the currently forming bar),
 * matching institutional OB methodology while updating live distance & range status.
 */
object OrderBlockEngine {

    fun analyze(
        spec: InstrumentSpec,
        timeframeLabel: String,
        candles: List<Candle>,
        livePrice: Double? = null
    ): OrderBlockSnapshot {
        if (candles.size < 20) {
            val spot = livePrice?.takeIf { it > 0.0 } ?: candles.lastOrNull()?.close ?: 0.0
            return OrderBlockSnapshot(
                symbol = spec.symbol,
                timeframeLabel = timeframeLabel,
                priceDecimals = spec.priceDecimals,
                currentPrice = spot
            )
        }

        // Strict non-repainting basis: exclude the forming rightmost candle from detection
        val closed = if (candles.size > 24) candles.dropLast(1) else candles
        val spot = livePrice?.takeIf { it > 0.0 } ?: candles.last().close
        val atrSeries = computeAtrSeries(closed, period = 14)
        val volAvgSeries = computeSmaVolume(closed, period = 20)
        val latestAtr = max(atrSeries.lastOrNull() ?: 0.0, spot * 0.001)

        // 1. Fractal Swing Highs / Lows (left=2, right=2)
        val swingHighs = mutableListOf<Pair<Int, Double>>()
        val swingLows = mutableListOf<Pair<Int, Double>>()
        for (i in 2 until closed.size - 2) {
            val c = closed[i]
            val isHigh = c.high > closed[i - 1].high && c.high >= closed[i - 2].high &&
                c.high > closed[i + 1].high && c.high >= closed[i + 2].high
            val isLow = c.low < closed[i - 1].low && c.low <= closed[i - 2].low &&
                c.low < closed[i + 1].low && c.low <= closed[i + 2].low
            if (isHigh) swingHighs.add(i to c.high)
            if (isLow) swingLows.add(i to c.low)
        }

        // 2. Structure Breaks (BOS / CHoCH)
        val structureBreaks = detectStructureBreaks(closed, swingHighs, swingLows)

        // 3. Fair Value Gaps (3-candle imbalances)
        val fairValueGaps = detectFairValueGaps(closed, atrSeries)

        // 4. Institutional Order Blocks (last opposing candle before displacement)
        val orderBlocks = detectOrderBlocks(
            symbol = spec.symbol,
            closed = closed,
            atrSeries = atrSeries,
            volAvgSeries = volAvgSeries,
            fvgs = fairValueGaps,
            structureBreaks = structureBreaks,
            spotPrice = spot
        )

        // 5. Liquidity Pools (clustered Equal Highs = BSL, Equal Lows = SSL)
        val liquidityPools = detectLiquidityPools(
            symbol = spec.symbol,
            closed = closed,
            swingHighs = swingHighs,
            swingLows = swingLows,
            atr = latestAtr,
            spotPrice = spot
        )

        // 6. Dealing Range & Premium / Discount Equilibrium
        val lookback = closed.takeLast(min(closed.size, 64))
        val rangeHigh = lookback.maxOf { it.high }
        val rangeLow = lookback.minOf { it.low }
        val eqPrice = (rangeHigh + rangeLow) * 0.5
        val rangeSpan = max(rangeHigh - rangeLow, 1e-8)
        val rangePosPct = (((spot - rangeLow) / rangeSpan) * 100.0).coerceIn(0.0, 100.0)
        val priceZone = when {
            rangePosPct >= 55.0 -> DealingRangeZone.PREMIUM
            rangePosPct <= 45.0 -> DealingRangeZone.DISCOUNT
            else -> DealingRangeZone.EQUILIBRIUM
        }

        // 7. Overall Structural Bias
        val marketBias = deriveMarketBias(structureBreaks, orderBlocks, closed)

        return OrderBlockSnapshot(
            symbol = spec.symbol,
            timeframeLabel = timeframeLabel,
            priceDecimals = spec.priceDecimals,
            currentPrice = spot,
            marketBias = marketBias,
            rangeHigh = rangeHigh,
            rangeLow = rangeLow,
            equilibriumPrice = eqPrice,
            rangePositionPct = rangePosPct,
            priceZone = priceZone,
            orderBlocks = orderBlocks,
            fairValueGaps = fairValueGaps,
            liquidityPools = liquidityPools,
            structureBreaks = structureBreaks.takeLast(8),
            closedCandleCount = closed.size
        )
    }

    /**
     * Recomputes distance % and range equilibrium using a fresh live spot tick without repainting zones.
     */
    fun refreshLiveDistances(snapshot: OrderBlockSnapshot, livePrice: Double): OrderBlockSnapshot {
        if (livePrice <= 0.0 || snapshot.orderBlocks.isEmpty() && snapshot.liquidityPools.isEmpty()) {
            return snapshot
        }
        val rangeSpan = max(snapshot.rangeHigh - snapshot.rangeLow, 1e-8)
        val rangePosPct = (((livePrice - snapshot.rangeLow) / rangeSpan) * 100.0).coerceIn(0.0, 100.0)
        val priceZone = when {
            rangePosPct >= 55.0 -> DealingRangeZone.PREMIUM
            rangePosPct <= 45.0 -> DealingRangeZone.DISCOUNT
            else -> DealingRangeZone.EQUILIBRIUM
        }
        val updatedObs = snapshot.orderBlocks.map { ob ->
            val refEdge = if (ob.type == OrderBlockType.BULLISH) ob.zoneHigh else ob.zoneLow
            val distPct = ((refEdge - livePrice) / livePrice) * 100.0
            ob.copy(distancePct = distPct)
        }
        val updatedPools = snapshot.liquidityPools.map { lp ->
            lp.copy(distancePct = ((lp.price - livePrice) / livePrice) * 100.0)
        }
        return snapshot.copy(
            currentPrice = livePrice,
            rangePositionPct = rangePosPct,
            priceZone = priceZone,
            orderBlocks = updatedObs,
            liquidityPools = updatedPools
        )
    }

    fun toScanHit(spec: InstrumentSpec, snapshot: OrderBlockSnapshot): OrderBlockScanHit? {
        val active = snapshot.orderBlocks.filter { it.isActive }
        val topOb = active.sortedWith(
            compareByDescending<OrderBlockZone> { it.status == OrderBlockStatus.UNMITIGATED }
                .thenByDescending { it.scorePct }
                .thenBy { abs(it.distancePct) }
        ).firstOrNull() ?: return null

        val targetLiq = if (topOb.type == OrderBlockType.BULLISH) {
            snapshot.nearestBsl?.price ?: snapshot.rangeHigh.takeIf { it > topOb.suggestedEntry }
        } else {
            snapshot.nearestSsl?.price ?: snapshot.rangeLow.takeIf { it < topOb.suggestedEntry }
        }

        return OrderBlockScanHit(
            symbol = spec.symbol,
            assetClass = spec.assetClass,
            priceDecimals = spec.priceDecimals,
            timeframeLabel = snapshot.timeframeLabel,
            currentPrice = snapshot.currentPrice,
            marketBias = snapshot.marketBias,
            topOrderBlock = topOb,
            targetLiquidityPrice = targetLiq,
            openFvgCount = snapshot.fairValueGaps.count { !it.filled },
            activeLiquidityCount = snapshot.liquidityPools.count { !it.swept }
        )
    }

    private fun detectStructureBreaks(
        closed: List<Candle>,
        swingHighs: List<Pair<Int, Double>>,
        swingLows: List<Pair<Int, Double>>
    ): List<StructureBreakEvent> {
        val events = mutableListOf<StructureBreakEvent>()
        var lastBrokenHighIdx = -1
        var lastBrokenLowIdx = -1
        var currentTrend = 0 // 1 bull, -1 bear

        var shPtr = 0
        var slPtr = 0
        var refHigh: Pair<Int, Double>? = null
        var refLow: Pair<Int, Double>? = null

        for (i in 4 until closed.size) {
            while (shPtr < swingHighs.size && swingHighs[shPtr].first < i - 1) {
                refHigh = swingHighs[shPtr]
                shPtr++
            }
            while (slPtr < swingLows.size && swingLows[slPtr].first < i - 1) {
                refLow = swingLows[slPtr]
                slPtr++
            }

            val close = closed[i].close
            val rh = refHigh
            if (rh != null && rh.first != lastBrokenHighIdx && close > rh.second) {
                val type = if (currentTrend == -1) StructureBreakType.CHOCH_BULL else StructureBreakType.BOS_BULL
                events.add(StructureBreakEvent(type, i, rh.second, closed[i].timestampMs))
                lastBrokenHighIdx = rh.first
                currentTrend = 1
            }

            val rl = refLow
            if (rl != null && rl.first != lastBrokenLowIdx && close < rl.second) {
                val type = if (currentTrend == 1) StructureBreakType.CHOCH_BEAR else StructureBreakType.BOS_BEAR
                events.add(StructureBreakEvent(type, i, rl.second, closed[i].timestampMs))
                lastBrokenLowIdx = rl.first
                currentTrend = -1
            }
        }
        return events
    }

    private fun detectFairValueGaps(
        closed: List<Candle>,
        atrSeries: List<Double>
    ): List<FairValueGap> {
        val gaps = mutableListOf<FairValueGap>()
        val startIdx = max(2, closed.size - 80)
        for (i in startIdx until closed.size) {
            val c0 = closed[i - 2]
            val c2 = closed[i]
            val atr = max(atrSeries.getOrElse(i) { 0.0 }, c2.close * 0.0005)
            val minGap = atr * 0.22

            // Bullish FVG: candle[i-2].high < candle[i].low
            if (c2.low - c0.high >= minGap) {
                val gapLow = c0.high
                val gapHigh = c2.low
                var filled = false
                for (j in i + 1 until closed.size) {
                    if (closed[j].low <= gapLow) {
                        filled = true
                        break
                    }
                }
                gaps.add(
                    FairValueGap(
                        id = "fvg_bull_$i",
                        type = OrderBlockType.BULLISH,
                        candleIndex = i - 1,
                        timestampMs = closed[i - 1].timestampMs,
                        gapHigh = gapHigh,
                        gapLow = gapLow,
                        filled = filled
                    )
                )
            }

            // Bearish FVG: candle[i-2].low > candle[i].high
            if (c0.low - c2.high >= minGap) {
                val gapHigh = c0.low
                val gapLow = c2.high
                var filled = false
                for (j in i + 1 until closed.size) {
                    if (closed[j].high >= gapHigh) {
                        filled = true
                        break
                    }
                }
                gaps.add(
                    FairValueGap(
                        id = "fvg_bear_$i",
                        type = OrderBlockType.BEARISH,
                        candleIndex = i - 1,
                        timestampMs = closed[i - 1].timestampMs,
                        gapHigh = gapHigh,
                        gapLow = gapLow,
                        filled = filled
                    )
                )
            }
        }
        return gaps.filter { !it.filled }.takeLast(6)
    }

    private fun detectOrderBlocks(
        symbol: String,
        closed: List<Candle>,
        atrSeries: List<Double>,
        volAvgSeries: List<Double>,
        fvgs: List<FairValueGap>,
        structureBreaks: List<StructureBreakEvent>,
        spotPrice: Double
    ): List<OrderBlockZone> {
        val detected = mutableListOf<OrderBlockZone>()
        val startIdx = max(3, closed.size - 90)
        var lastBullIdx = -10
        var lastBearIdx = -10

        for (i in startIdx until closed.size - 2) {
            val origin = closed[i]
            val atr = max(atrSeries.getOrElse(i) { 0.0 }, origin.close * 0.001)
            val avgVol = max(volAvgSeries.getOrElse(i) { 1.0 }, 1.0)
            val impulse1 = closed[i + 1]
            val impulse2 = closed[i + 2]

            // Bullish Order Block: last bearish candle before strong upward displacement
            if (origin.close < origin.open && i - lastBullIdx >= 4) {
                val pushHigh = max(impulse1.high, impulse2.high)
                val pushClose = max(impulse1.close, impulse2.close)
                val displacement = pushClose - origin.low
                val dispAtr = displacement / atr
                val strongPush = dispAtr >= 1.6 && pushClose > origin.high
                if (strongPush) {
                    val zoneLow = min(origin.low, impulse1.low.takeIf { it < origin.low } ?: origin.low)
                    val zoneHigh = origin.high
                    val volRatio = (max(origin.volume, impulse1.volume) / avgVol).coerceIn(0.4, 6.0)
                    val hasFvg = fvgs.any { it.type == OrderBlockType.BULLISH && it.candleIndex in i..(i + 3) }
                    val brokeStruct = structureBreaks.any {
                        (it.type == StructureBreakType.BOS_BULL || it.type == StructureBreakType.CHOCH_BULL) &&
                            it.candleIndex in (i + 1)..(i + 4)
                    }
                    val status = evaluateObStatus(closed, i + 2, zoneLow, zoneHigh, OrderBlockType.BULLISH)
                    val score = scoreOrderBlock(dispAtr, volRatio, hasFvg, brokeStruct, status)
                    val grade = gradeFromScore(score)
                    val distPct = ((zoneHigh - spotPrice) / max(spotPrice, 1e-8)) * 100.0
                    val slBuffer = max((zoneHigh - zoneLow) * 0.15, atr * 0.15)
                    detected.add(
                        OrderBlockZone(
                            id = "${symbol}_bull_$i",
                            type = OrderBlockType.BULLISH,
                            status = status,
                            grade = grade,
                            scorePct = score,
                            originCandleIndex = i,
                            originTimestampMs = origin.timestampMs,
                            zoneHigh = zoneHigh,
                            zoneLow = zoneLow,
                            midPrice = (zoneHigh + zoneLow) * 0.5,
                            volumeRatio = volRatio,
                            displacementAtr = dispAtr,
                            hasFvgConfluence = hasFvg,
                            brokeStructure = brokeStruct,
                            distancePct = distPct,
                            suggestedEntry = zoneHigh,
                            suggestedStopLoss = (zoneLow - slBuffer).coerceAtLeast(1e-8)
                        )
                    )
                    lastBullIdx = i
                }
            }

            // Bearish Order Block: last bullish candle before strong downward displacement
            if (origin.close > origin.open && i - lastBearIdx >= 4) {
                val pushClose = min(impulse1.close, impulse2.close)
                val displacement = origin.high - pushClose
                val dispAtr = displacement / atr
                val strongPush = dispAtr >= 1.6 && pushClose < origin.low
                if (strongPush) {
                    val zoneHigh = max(origin.high, impulse1.high.takeIf { it > origin.high } ?: origin.high)
                    val zoneLow = origin.low
                    val volRatio = (max(origin.volume, impulse1.volume) / avgVol).coerceIn(0.4, 6.0)
                    val hasFvg = fvgs.any { it.type == OrderBlockType.BEARISH && it.candleIndex in i..(i + 3) }
                    val brokeStruct = structureBreaks.any {
                        (it.type == StructureBreakType.BOS_BEAR || it.type == StructureBreakType.CHOCH_BEAR) &&
                            it.candleIndex in (i + 1)..(i + 4)
                    }
                    val status = evaluateObStatus(closed, i + 2, zoneLow, zoneHigh, OrderBlockType.BEARISH)
                    val score = scoreOrderBlock(dispAtr, volRatio, hasFvg, brokeStruct, status)
                    val grade = gradeFromScore(score)
                    val distPct = ((zoneLow - spotPrice) / max(spotPrice, 1e-8)) * 100.0
                    val slBuffer = max((zoneHigh - zoneLow) * 0.15, atr * 0.15)
                    detected.add(
                        OrderBlockZone(
                            id = "${symbol}_bear_$i",
                            type = OrderBlockType.BEARISH,
                            status = status,
                            grade = grade,
                            scorePct = score,
                            originCandleIndex = i,
                            originTimestampMs = origin.timestampMs,
                            zoneHigh = zoneHigh,
                            zoneLow = zoneLow,
                            midPrice = (zoneHigh + zoneLow) * 0.5,
                            volumeRatio = volRatio,
                            displacementAtr = dispAtr,
                            hasFvgConfluence = hasFvg,
                            brokeStructure = brokeStruct,
                            distancePct = distPct,
                            suggestedEntry = zoneLow,
                            suggestedStopLoss = zoneHigh + slBuffer
                        )
                    )
                    lastBearIdx = i
                }
            }
        }

        // Prioritize active (unmitigated/tested) high-grade zones, plus keep at most 1 recent breaker for context
        val activeObs = detected.filter { it.isActive }
            .sortedWith(
                compareByDescending<OrderBlockZone> { it.status == OrderBlockStatus.UNMITIGATED }
                    .thenByDescending { it.scorePct }
                    .thenBy { abs(it.distancePct) }
            )
            .take(8)
        val recentBreakers = detected.filter { it.status == OrderBlockStatus.BREAKER }
            .sortedByDescending { it.originCandleIndex }
            .take(2)

        return (activeObs + recentBreakers)
            .sortedWith(compareByDescending<OrderBlockZone> { it.isActive }.thenByDescending { it.scorePct })
    }

    private fun evaluateObStatus(
        closed: List<Candle>,
        afterIdx: Int,
        zoneLow: Double,
        zoneHigh: Double,
        type: OrderBlockType
    ): OrderBlockStatus {
        var tested = false
        for (j in (afterIdx + 1) until closed.size) {
            val c = closed[j]
            if (type == OrderBlockType.BULLISH) {
                if (c.close < zoneLow) return OrderBlockStatus.BREAKER
                if (c.low <= zoneHigh) tested = true
            } else {
                if (c.close > zoneHigh) return OrderBlockStatus.BREAKER
                if (c.high >= zoneLow) tested = true
            }
        }
        return if (tested) OrderBlockStatus.TESTED else OrderBlockStatus.UNMITIGATED
    }

    private fun scoreOrderBlock(
        dispAtr: Double,
        volRatio: Double,
        hasFvg: Boolean,
        brokeStruct: Boolean,
        status: OrderBlockStatus
    ): Int {
        var score = 40.0
        score += ((dispAtr - 1.4).coerceIn(0.0, 2.2) / 2.2) * 22.0
        score += ((volRatio - 0.8).coerceIn(0.0, 1.8) / 1.8) * 16.0
        if (hasFvg) score += 12.0
        if (brokeStruct) score += 14.0
        if (status == OrderBlockStatus.TESTED) score -= 7.0
        if (status == OrderBlockStatus.BREAKER) score -= 24.0
        return score.toInt().coerceIn(25, 99)
    }

    private fun gradeFromScore(score: Int): OrderBlockGrade = when {
        score >= 80 -> OrderBlockGrade.A_PLUS
        score >= 66 -> OrderBlockGrade.A
        score >= 52 -> OrderBlockGrade.B
        else -> OrderBlockGrade.C
    }

    private fun detectLiquidityPools(
        symbol: String,
        closed: List<Candle>,
        swingHighs: List<Pair<Int, Double>>,
        swingLows: List<Pair<Int, Double>>,
        atr: Double,
        spotPrice: Double
    ): List<LiquidityPool> {
        val tol = max(atr * 0.28, spotPrice * 0.0014)
        val pools = mutableListOf<LiquidityPool>()

        fun clusterSwings(swings: List<Pair<Int, Double>>, type: LiquidityPoolType) {
            val used = BooleanArray(swings.size)
            for (i in swings.indices) {
                if (used[i]) continue
                val basePrice = swings[i].second
                val members = mutableListOf(swings[i])
                used[i] = true
                for (j in i + 1 until swings.size) {
                    if (!used[j] && abs(swings[j].second - basePrice) <= tol) {
                        members.add(swings[j])
                        used[j] = true
                    }
                }
                // Cluster equal highs/lows (2+ touches) OR prominent most recent swing extreme
                val isRecentMajor = members.size == 1 && i >= swings.size - 2
                if (members.size >= 2 || isRecentMajor) {
                    val levelPrice = if (type == LiquidityPoolType.BSL) {
                        members.maxOf { it.second }
                    } else {
                        members.minOf { it.second }
                    }
                    val lastIdx = members.maxOf { it.first }
                    var swept = false
                    var sweptIdx: Int? = null
                    for (k in (lastIdx + 1) until closed.size) {
                        val c = closed[k]
                        val raided = if (type == LiquidityPoolType.BSL) c.high > levelPrice else c.low < levelPrice
                        if (raided) {
                            swept = true
                            sweptIdx = k
                            break
                        }
                    }
                    pools.add(
                        LiquidityPool(
                            id = "${symbol}_${type.name}_$lastIdx",
                            type = type,
                            price = levelPrice,
                            touches = members.size,
                            swept = swept,
                            sweptCandleIndex = sweptIdx,
                            firstCandleIndex = members.minOf { it.first },
                            lastCandleIndex = lastIdx,
                            distancePct = ((levelPrice - spotPrice) / max(spotPrice, 1e-8)) * 100.0
                        )
                    )
                }
            }
        }

        clusterSwings(swingHighs, LiquidityPoolType.BSL)
        clusterSwings(swingLows, LiquidityPoolType.SSL)

        val activeBsl = pools.filter { it.type == LiquidityPoolType.BSL && !it.swept }
            .sortedWith(compareByDescending<LiquidityPool> { it.touches }.thenBy { abs(it.distancePct) })
            .take(3)
        val activeSsl = pools.filter { it.type == LiquidityPoolType.SSL && !it.swept }
            .sortedWith(compareByDescending<LiquidityPool> { it.touches }.thenBy { abs(it.distancePct) })
            .take(3)
        val recentSwept = pools.filter { it.swept }
            .sortedByDescending { it.sweptCandleIndex ?: 0 }
            .take(2)

        return activeBsl + activeSsl + recentSwept
    }

    private fun deriveMarketBias(
        breaks: List<StructureBreakEvent>,
        obs: List<OrderBlockZone>,
        closed: List<Candle>
    ): String {
        val lastBreak = breaks.lastOrNull()
        if (lastBreak != null) {
            return when (lastBreak.type) {
                StructureBreakType.BOS_BULL, StructureBreakType.CHOCH_BULL -> "BULLISH"
                StructureBreakType.BOS_BEAR, StructureBreakType.CHOCH_BEAR -> "BEARISH"
            }
        }
        val bullScore = obs.filter { it.type == OrderBlockType.BULLISH && it.isActive }.sumOf { it.scorePct }
        val bearScore = obs.filter { it.type == OrderBlockType.BEARISH && it.isActive }.sumOf { it.scorePct }
        return when {
            bullScore > bearScore + 30 -> "BULLISH"
            bearScore > bullScore + 30 -> "BEARISH"
            closed.size >= 10 && closed.last().close > closed[closed.size - 10].close -> "BULLISH"
            else -> "RANGE"
        }
    }

    private fun computeAtrSeries(candles: List<Candle>, period: Int): List<Double> {
        if (candles.isEmpty()) return emptyList()
        val tr = DoubleArray(candles.size)
        tr[0] = max(candles[0].high - candles[0].low, 1e-8)
        for (i in 1 until candles.size) {
            val c = candles[i]
            val prevClose = candles[i - 1].close
            tr[i] = max(
                c.high - c.low,
                max(abs(c.high - prevClose), abs(c.low - prevClose))
            ).coerceAtLeast(1e-8)
        }
        val out = MutableList(candles.size) { tr[0] }
        var sum = 0.0
        for (i in candles.indices) {
            sum += tr[i]
            if (i >= period) sum -= tr[i - period]
            val denom = min(i + 1, period)
            out[i] = sum / denom
        }
        return out
    }

    private fun computeSmaVolume(candles: List<Candle>, period: Int): List<Double> {
        val out = MutableList(candles.size) { 1.0 }
        var sum = 0.0
        for (i in candles.indices) {
            sum += candles[i].volume.coerceAtLeast(0.0)
            if (i >= period) sum -= candles[i - period].volume.coerceAtLeast(0.0)
            val denom = min(i + 1, period)
            out[i] = (sum / denom).coerceAtLeast(1.0)
        }
        return out
    }
}
