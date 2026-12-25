package com.example.model

enum class OrderBlockType(val label: String, val shortLabel: String) {
    BULLISH("Bullish OB", "BULL OB"),
    BEARISH("Bearish OB", "BEAR OB")
}

enum class OrderBlockStatus(val label: String) {
    UNMITIGATED("FRESH"),
    TESTED("TESTED"),
    BREAKER("BREAKER")
}

enum class OrderBlockGrade(val label: String) {
    A_PLUS("A+"),
    A("A"),
    B("B"),
    C("C")
}

enum class LiquidityPoolType(val label: String, val shortLabel: String) {
    BSL("Buy-Side Liquidity", "BSL"),
    SSL("Sell-Side Liquidity", "SSL")
}

enum class StructureBreakType(val label: String) {
    BOS_BULL("BOS ↑"),
    BOS_BEAR("BOS ↓"),
    CHOCH_BULL("CHoCH ↑"),
    CHOCH_BEAR("CHoCH ↓")
}

enum class DealingRangeZone(val label: String) {
    DISCOUNT("DISCOUNT"),
    EQUILIBRIUM("EQUILIBRIUM"),
    PREMIUM("PREMIUM")
}

data class OrderBlockZone(
    val id: String,
    val type: OrderBlockType,
    val status: OrderBlockStatus,
    val grade: OrderBlockGrade,
    val scorePct: Int,
    val originCandleIndex: Int,
    val originTimestampMs: Long,
    val zoneHigh: Double,
    val zoneLow: Double,
    val midPrice: Double,
    val volumeRatio: Double,
    val displacementAtr: Double,
    val hasFvgConfluence: Boolean,
    val brokeStructure: Boolean,
    val distancePct: Double,
    val suggestedEntry: Double,
    val suggestedStopLoss: Double
) {
    val isActive: Boolean get() = status != OrderBlockStatus.BREAKER
}

data class FairValueGap(
    val id: String,
    val type: OrderBlockType,
    val candleIndex: Int,
    val timestampMs: Long,
    val gapHigh: Double,
    val gapLow: Double,
    val filled: Boolean
)

data class LiquidityPool(
    val id: String,
    val type: LiquidityPoolType,
    val price: Double,
    val touches: Int,
    val swept: Boolean,
    val sweptCandleIndex: Int? = null,
    val firstCandleIndex: Int,
    val lastCandleIndex: Int,
    val distancePct: Double
)

data class StructureBreakEvent(
    val type: StructureBreakType,
    val candleIndex: Int,
    val price: Double,
    val timestampMs: Long
)

data class OrderBlockSnapshot(
    val symbol: String = "",
    val timeframeLabel: String = "",
    val priceDecimals: Int = 2,
    val currentPrice: Double = 0.0,
    val marketBias: String = "RANGE", // BULLISH, BEARISH, RANGE
    val rangeHigh: Double = 0.0,
    val rangeLow: Double = 0.0,
    val equilibriumPrice: Double = 0.0,
    val rangePositionPct: Double = 50.0, // 0 = rangeLow, 100 = rangeHigh
    val priceZone: DealingRangeZone = DealingRangeZone.EQUILIBRIUM,
    val orderBlocks: List<OrderBlockZone> = emptyList(),
    val fairValueGaps: List<FairValueGap> = emptyList(),
    val liquidityPools: List<LiquidityPool> = emptyList(),
    val structureBreaks: List<StructureBreakEvent> = emptyList(),
    val closedCandleCount: Int = 0
) {
    val activeBullishObs: List<OrderBlockZone>
        get() = orderBlocks.filter { it.type == OrderBlockType.BULLISH && it.isActive }

    val activeBearishObs: List<OrderBlockZone>
        get() = orderBlocks.filter { it.type == OrderBlockType.BEARISH && it.isActive }

    val nearestBullishOb: OrderBlockZone?
        get() = activeBullishObs.minByOrNull { kotlin.math.abs(it.distancePct) }

    val nearestBearishOb: OrderBlockZone?
        get() = activeBearishObs.minByOrNull { kotlin.math.abs(it.distancePct) }

    val nearestBsl: LiquidityPool?
        get() = liquidityPools
            .filter { it.type == LiquidityPoolType.BSL && !it.swept && it.price >= currentPrice }
            .minByOrNull { it.price }

    val nearestSsl: LiquidityPool?
        get() = liquidityPools
            .filter { it.type == LiquidityPoolType.SSL && !it.swept && it.price <= currentPrice }
            .maxByOrNull { it.price }
}

data class OrderBlockScanHit(
    val symbol: String,
    val assetClass: AssetClass,
    val priceDecimals: Int,
    val timeframeLabel: String,
    val currentPrice: Double,
    val marketBias: String,
    val topOrderBlock: OrderBlockZone,
    val targetLiquidityPrice: Double?,
    val openFvgCount: Int,
    val activeLiquidityCount: Int
)
