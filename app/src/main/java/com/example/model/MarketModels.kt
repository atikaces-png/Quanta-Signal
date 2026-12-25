package com.example.model

enum class AssetClass(val label: String) {
    CRYPTO("Crypto"),
    FOREX("Forex"),
    STOCKS("Stocks");

    companion object {
        fun fromRaw(raw: String): AssetClass =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CRYPTO
    }
}

enum class Timeframe(
    val label: String,
    val binanceInterval: String,
    val yahooInterval: String,
    val yahooRange: String,
    val intervalMs: Long
) {
    M1("1m", "1m", "1m", "1d", 60_000L),
    M5("5m", "5m", "5m", "5d", 300_000L),
    M10("10m", "5m", "5m", "5d", 600_000L),
    M15("15m", "15m", "15m", "5d", 900_000L),
    H1("1h", "1h", "1h", "1mo", 3_600_000L),
    H4("4h", "4h", "1h", "3mo", 14_400_000L),
    D1("1d", "1d", "1d", "6mo", 86_400_000L);

    companion object {
        val signalTimeframes: List<Timeframe> = listOf(M1, M5, M10, M15, H1, H4, D1)
        val htfBiasTimeframes: List<Timeframe> = listOf(H1, H4)

        fun fromLabel(label: String): Timeframe =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: M15
    }
}

data class InstrumentSpec(
    val symbol: String,
    val displayName: String,
    val assetClass: AssetClass,
    val binanceSymbol: String? = null,
    val coinbaseProduct: String? = null,
    val forexBase: String? = null,
    val forexQuote: String? = null,
    val yahooSymbol: String? = null,
    val priceDecimals: Int = 2,
    val defaultSpreadBps: Double = 2.0
)

data class Candle(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

data class MarketQuote(
    val symbol: String,
    val displayName: String,
    val assetClass: AssetClass,
    val price: Double,
    val change24hPct: Double,
    val high24h: Double,
    val low24h: Double,
    val volume24h: Double,
    val spreadBps: Double,
    val feedSource: String,
    val isLiveFeed: Boolean,
    val latencyMs: Long,
    val lastUpdatedMs: Long,
    val priceDecimals: Int = 2
)

data class IndicatorSnapshot(
    val ema9: List<Double?> = emptyList(),
    val ema21: List<Double?> = emptyList(),
    val sma50: List<Double?> = emptyList(),
    val bbUpper: List<Double?> = emptyList(),
    val bbMiddle: List<Double?> = emptyList(),
    val bbLower: List<Double?> = emptyList(),
    val rsi14: List<Double?> = emptyList(),
    val macdLine: List<Double?> = emptyList(),
    val macdSignal: List<Double?> = emptyList(),
    val atr14: Double = 0.0,
    val latestRsi: Double = 50.0,
    val latestMacdHistogram: Double = 0.0,
    val trendBias: String = "NEUTRAL"
)

data class OrderBookLevel(
    val price: Double,
    val size: Double,
    val cumulative: Double,
    val isBid: Boolean
)

data class OrderBookSnapshot(
    val symbol: String = "",
    val bids: List<OrderBookLevel> = emptyList(),
    val asks: List<OrderBookLevel> = emptyList(),
    val bestBid: Double = 0.0,
    val bestAsk: Double = 0.0,
    val midPrice: Double = 0.0,
    val spreadAbs: Double = 0.0,
    val spreadBps: Double = 0.0,
    val totalBidLiquidityUsd: Double = 0.0,
    val totalAskLiquidityUsd: Double = 0.0,
    val imbalancePct: Double = 50.0,
    val feedSource: String = "ECN DEPTH",
    val isLiveExchangeBook: Boolean = false,
    val latencyMs: Long = 0L,
    val lastUpdatedMs: Long = 0L
)

data class CandleSignalMarker(
    val candleIndex: Int,
    val timestampMs: Long,
    val side: String, // "BUY" or "SELL"
    val price: Double,
    val confluenceScore: Int
)

enum class NewsImpactLevel(val label: String) {
    HIGH("HIGH"),
    MEDIUM("MEDIUM"),
    LOW("LOW"),
    CALM("CALM");

    companion object {
        fun fromRaw(raw: String): NewsImpactLevel = when (raw.trim().uppercase()) {
            "HIGH" -> HIGH
            "MEDIUM", "MED" -> MEDIUM
            "LOW" -> LOW
            else -> CALM
        }
    }
}

data class EconomicNewsEvent(
    val title: String,
    val currency: String,
    val timestampMs: Long,
    val formattedTime: String,
    val impact: NewsImpactLevel,
    val forecast: String = "",
    val previous: String = ""
)

data class PairNewsContext(
    val impactLevel: NewsImpactLevel = NewsImpactLevel.CALM,
    val headline: String = "No imminent high-impact news",
    val cautionNote: String = "News Clear",
    val relevantEvents: List<EconomicNewsEvent> = emptyList()
)

