package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class StrategyEngine(val displayName: String, val badge: String) {
    NAUTILUS("Nautilus Trader", "NAUTILUS"),
    FREQTRADE("Freqtrade", "FREQTRADE"),
    JESSE("Jesse AI", "JESSE"),
    QLIB("Microsoft Qlib", "QLIB"),
    BACKTESTING_PY("Backtesting.py", "BT.PY"),
    OB_RETEST("Order Block Retest (SMC)", "SMC OB");

    companion object {
        fun fromRaw(raw: String): StrategyEngine =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NAUTILUS
    }
}

@Keep
@IgnoreExtraProperties
data class PaperAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cashBalance: Double = 100_000.0,
    val initialCapital: Double = 100_000.0,
    val realizedPnl: Double = 0.0,
    val maxDailyDrawdownPct: Double = 10.0,
    val defaultRiskPerTradePct: Double = 2.0,
    val killSwitchEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Position(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val assetClass: String = AssetClass.CRYPTO.name,
    val side: String = "LONG",
    val quantity: Double = 0.0,
    val entryPrice: Double = 0.0,
    val leverage: Double = 1.0,
    val stopLoss: Double? = null,
    val takeProfit: Double? = null,
    val trailingStopPct: Double? = null,
    val peakPrice: Double? = null,
    val strategyName: String = "Manual",
    val status: String = "OPEN",
    val exitPrice: Double? = null,
    val realizedPnl: Double? = null,
    val closeReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun unrealizedPnl(currentPrice: Double): Double {
        if (status != "OPEN" || currentPrice <= 0.0 || entryPrice <= 0.0) return 0.0
        val diff = if (side == "LONG") (currentPrice - entryPrice) else (entryPrice - currentPrice)
        return diff * quantity
    }

    fun notionalUsd(currentPrice: Double): Double = quantity * currentPrice

    fun marginUsedUsd(): Double = (quantity * entryPrice) / leverage.coerceAtLeast(1.0)
}

@Keep
@IgnoreExtraProperties
data class TradeOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val assetClass: String = AssetClass.CRYPTO.name,
    val side: String = "BUY",
    val orderType: String = "MARKET",
    val quantity: Double = 0.0,
    val limitPrice: Double? = null,
    val fillPrice: Double? = null,
    val stopLoss: Double? = null,
    val takeProfit: Double? = null,
    val strategyName: String = "Manual",
    val leverage: Double = 1.0,
    val status: String = "FILLED",
    val source: String = "MANUAL",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BotStrategy(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val engine: String = StrategyEngine.NAUTILUS.name,
    val symbol: String = "BTC/USDT",
    val timeframe: String = "15m",
    val fastPeriod: Long = 9L,
    val slowPeriod: Long = 21L,
    val rsiBuyThreshold: Double = 32.0,
    val rsiSellThreshold: Double = 70.0,
    val stopLossPct: Double = 2.0,
    val takeProfitPct: Double = 4.5,
    val riskPerTradePct: Double = 5.0,
    val active: Boolean = false,
    val lastSharpe: Double? = null,
    val lastReturnPct: Double? = null,
    val lastWinRatePct: Double? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BacktestResult(
    @DocumentId val id: String = "",
    val userId: String = "",
    val strategyName: String = "",
    val engine: String = StrategyEngine.NAUTILUS.name,
    val symbol: String = "BTC/USDT",
    val timeframe: String = "15m",
    val totalReturnPct: Double = 0.0,
    val sharpeRatio: Double = 0.0,
    val sortinoRatio: Double = 0.0,
    val maxDrawdownPct: Double = 0.0,
    val winRatePct: Double = 0.0,
    val profitFactor: Double = 0.0,
    val totalTrades: Long = 0L,
    val equityCurveSummary: List<Double> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class BacktestTradeLog(
    val timestampMs: Long,
    val side: String,
    val entryPrice: Double,
    val exitPrice: Double,
    val pnlPct: Double,
    val exitReason: String
)

data class BacktestRunOutput(
    val result: BacktestResult,
    val trades: List<BacktestTradeLog>,
    val finalEquityUsd: Double,
    val calmarRatio: Double
)

data class AgentAnalysisReport(
    val symbol: String,
    val verdict: String,
    val confidencePct: Int,
    val suggestedEntry: Double,
    val suggestedStopLoss: Double,
    val suggestedTakeProfit: Double,
    val kellyAllocationPct: Double,
    val technicalAgentBrief: String,
    val quantFactorAgentBrief: String,
    val riskManagerBrief: String,
    val bullVsBearDebate: String = "",
    val newsImpactBrief: String = "",
    val dayTraderSetupBrief: String = "",
    val aiTraderPeerReview: String = "",
    val executionThesis: String,
    val modelUsed: String
)

data class PortfolioRiskMetrics(
    val totalEquityUsd: Double = 100_000.0,
    val cashBalanceUsd: Double = 100_000.0,
    val unrealizedPnlUsd: Double = 0.0,
    val realizedPnlUsd: Double = 0.0,
    val marginUsedUsd: Double = 0.0,
    val marginUtilizationPct: Double = 0.0,
    val var95Usd: Double = 0.0,
    val var95Pct: Double = 0.0,
    val var99Usd: Double = 0.0,
    val var99Pct: Double = 0.0,
    val cvar95Usd: Double = 0.0,
    val expectedShortfall95Pct: Double = 0.0,
    val expectedShortfall99Usd: Double = 0.0,
    val expectedShortfall99Pct: Double = 0.0,
    val portfolioSharpe: Double = 0.0,
    val portfolioSortino: Double = 0.0,
    val calmarRatio: Double = 0.0,
    val annualizedVolatilityPct: Double = 0.0,
    val portfolioMaxDrawdownPct: Double = 0.0,
    val riskSampleCount: Int = 0,
    val riskMethodologyNote: String = "Live Historical + Parametric Telemetry",
    val simulatedPnlHistogram: List<Double> = emptyList(),
    val cryptoExposurePct: Double = 0.0,
    val forexExposurePct: Double = 0.0,
    val stocksExposurePct: Double = 0.0,
    val qlibRiskParityWeights: Map<String, Double> = emptyMap()
)

@Keep
@IgnoreExtraProperties
data class SignalScanRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val assetClass: String = AssetClass.FOREX.name,
    val timeframe: String = "5m",
    val signal: String = "NEUTRAL", // BUY, SELL, NEUTRAL
    val confidencePct: Long = 0L,
    val confluenceCount: Long = 0L,
    val backtestAccuracyPct: Double = 0.0,
    val totalSignalsTested: Long = 0L,
    val winningSignals: Long = 0L,
    val entryPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit: Double = 0.0,
    val sharpeRatio: Double = 0.0,
    val profitFactor: Double = 0.0,
    val nautilusVote: String = "HOLD",
    val freqtradeVote: String = "HOLD",
    val jesseVote: String = "HOLD",
    val qlibVote: String = "HOLD",
    val backtestingPyVote: String = "HOLD",
    val dayTraderVote: String = "HOLD",
    val tradingAgentsVote: String = "HOLD",
    val aiTraderVote: String = "HOLD",
    val tradingBotVote: String = "HOLD",
    val xTechnicalVote: String = "HOLD",
    val mlForexVote: String = "HOLD",
    val mlForecastUpPct: Double = 50.0,
    val timeMachineWinProbPct: Double = 0.0,
    val newsImpactLevel: String = "CALM",
    val newsHeadline: String = "",
    val equityCurveSummary: List<Double> = emptyList(),
    val qualified90Pct: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ScannerProgress(
    val scanning: Boolean = false,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val currentLabel: String = ""
)

fun serverTimestampOrNow(): FieldValue = FieldValue.serverTimestamp()
