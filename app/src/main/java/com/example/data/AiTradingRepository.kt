package com.example.data

import android.util.Log
import com.example.model.AgentAnalysisReport
import com.example.model.BotStrategy
import com.example.model.Candle
import com.example.model.IndicatorSnapshot
import com.example.model.MarketQuote
import com.example.model.PairNewsContext
import com.example.model.PortfolioRiskMetrics
import com.example.model.StrategyEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "AiTradingRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class AiTradingRepository {

    private val agentSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(
                values = listOf("STRONG_BUY", "BUY", "HOLD", "SELL", "STRONG_SELL"),
                description = "Institutional trading desk action signal"
            ),
            "confidencePct" to Schema.integer(description = "Confidence percentage 1 to 99"),
            "suggestedEntry" to Schema.double(description = "Recommended entry price"),
            "suggestedStopLoss" to Schema.double(description = "Hard stop-loss price"),
            "suggestedTakeProfit" to Schema.double(description = "Take-profit target price"),
            "kellyAllocationPct" to Schema.double(description = "Suggested half-Kelly capital allocation percent 1.0 to 20.0"),
            "technicalAgentBrief" to Schema.string(description = "TradingAgents Technical Analyst assessment in 2 concise sentences"),
            "quantFactorAgentBrief" to Schema.string(description = "Microsoft Qlib Alpha158 Quant Factor assessment in 2 concise sentences"),
            "riskManagerBrief" to Schema.string(description = "AI Hedge Fund Risk Manager VaR and drawdown assessment in 2 concise sentences"),
            "bullVsBearDebate" to Schema.string(description = "TradingAgents Bull vs Bear Researcher debate synthesis in 2 concise sentences"),
            "newsImpactBrief" to Schema.string(description = "Forex Factory macro calendar news impact and volatility warning in 1-2 concise sentences"),
            "dayTraderSetupBrief" to Schema.string(description = "day-trader-skill ORB/flag pattern & Time Machine probability assessment in 1-2 concise sentences"),
            "aiTraderPeerReview" to Schema.string(description = "HKUDS/AI-Trader collective peer-review and copy-trade conviction validation in 1-2 concise sentences"),
            "executionThesis" to Schema.string(description = "Portfolio Manager unified execution thesis")
        )
    )

    private val strategySchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Short descriptive strategy name under 45 chars"),
            "engine" to Schema.enumeration(
                values = listOf("NAUTILUS", "FREQTRADE", "JESSE", "QLIB", "BACKTESTING_PY"),
                description = "Best suited algorithmic framework"
            ),
            "fastPeriod" to Schema.integer(description = "Fast EMA period 2 to 50"),
            "slowPeriod" to Schema.integer(description = "Slow EMA period 8 to 120"),
            "rsiBuyThreshold" to Schema.double(description = "RSI buy threshold 15.0 to 50.0"),
            "rsiSellThreshold" to Schema.double(description = "RSI sell threshold 55.0 to 88.0"),
            "stopLossPct" to Schema.double(description = "Stop loss percent 0.5 to 15.0"),
            "takeProfitPct" to Schema.double(description = "Take profit percent 1.0 to 35.0"),
            "riskPerTradePct" to Schema.double(description = "Capital allocation percent per trade 1.0 to 25.0"),
            "notes" to Schema.string(description = "Concise quantitative rationale under 200 chars")
        )
    )

    private fun buildStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun buildTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryAgentModel by lazy {
        buildStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, agentSchema)
    }
    private val fallbackAgentModel by lazy {
        buildStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, agentSchema)
    }

    private val primaryStrategyModel by lazy {
        buildStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, strategySchema)
    }
    private val fallbackStrategyModel by lazy {
        buildStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, strategySchema)
    }

    private val primaryTextModel by lazy {
        buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }
    private val fallbackTextModel by lazy {
        buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    suspend fun analyzeMarketMultiAgent(
        quote: MarketQuote,
        candles: List<Candle>,
        indicators: IndicatorSnapshot,
        riskMetrics: PortfolioRiskMetrics,
        newsContext: PairNewsContext = PairNewsContext(),
        timeMachineProbPct: Double = 50.0,
        mlForecastUpPct: Double = 50.0
    ): AgentAnalysisReport {
        val recentCloses = candles.takeLast(12).joinToString(", ") {
            String.format(Locale.US, "%.4f", it.close)
        }
        val prompt = """
            You are an institutional quantitative trading committee combining HKUDS/AI-Trader, TauricResearch/TradingAgents, Jakeschincariol/day-trader-skill, raidastauras/Trading-Bot, LimiNode/xtechnical_analysis, hayatoy/ml-forex-prediction, AI-Hedge-Fund, and Microsoft Qlib Alpha158.
            Evaluate the live market snapshot and Forex Factory calendar below and emit a disciplined JSON decision.

            Instrument: ${quote.symbol} (${quote.displayName}) | Class: ${quote.assetClass.label}
            Spot Price: ${quote.price} | 24h Change: ${String.format(Locale.US, "%.2f", quote.change24hPct)}%
            24h High/Low: ${quote.high24h} / ${quote.low24h} | Spread: ${quote.spreadBps} bps
            Recent 12 Closes: [$recentCloses]
            Technical Indicators:
            - EMA9: ${indicators.ema9.lastOrNull() ?: quote.price}
            - EMA21: ${indicators.ema21.lastOrNull() ?: quote.price}
            - RSI(14): ${String.format(Locale.US, "%.2f", indicators.latestRsi)}
            - MACD Hist: ${String.format(Locale.US, "%.5f", indicators.latestMacdHistogram)}
            - ATR(14): ${String.format(Locale.US, "%.5f", indicators.atr14)}
            - Trend Bias: ${indicators.trendBias}

            Quantitative Skill Signals:
            - day-trader-skill Time Machine Forward Hit Odds: ${String.format(Locale.US, "%.1f", timeMachineProbPct)}%
            - hayatoy/ml-forex-prediction Gradient-Boosted P(Up): ${String.format(Locale.US, "%.1f", mlForecastUpPct)}%
            Forex Factory Economic News Impact:
            - Severity: ${newsContext.impactLevel.label}
            - Next Event: ${newsContext.headline}
            - Risk Window Note: ${newsContext.cautionNote}

            Paper Portfolio State:
            - Total Equity: $${String.format(Locale.US, "%.2f", riskMetrics.totalEquityUsd)}
            - Cash Balance: $${String.format(Locale.US, "%.2f", riskMetrics.cashBalanceUsd)}
            - Margin Utilization: ${String.format(Locale.US, "%.1f", riskMetrics.marginUtilizationPct)}%
            - 95% Daily VaR: $${String.format(Locale.US, "%.2f", riskMetrics.var95Usd)}

            Anchor suggestedEntry near ${quote.price}, and ensure suggestedStopLoss and suggestedTakeProfit respect ATR volatility, transaction spread cost, Forex Factory news risk, and realistic risk-reward (>= 1.5R).
        """.trimIndent()

        val (jsonString, usedModel) = runWithFallback(primaryAgentModel, fallbackAgentModel) { model, name ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString() to name
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI TradingAgents returned an empty response.")
        }

        val json = JSONObject(jsonString)
        return AgentAnalysisReport(
            symbol = quote.symbol,
            verdict = json.optString("verdict", "HOLD"),
            confidencePct = json.optInt("confidencePct", 65).coerceIn(1, 99),
            suggestedEntry = json.optDouble("suggestedEntry", quote.price).takeIf { it > 0.0 } ?: quote.price,
            suggestedStopLoss = json.optDouble("suggestedStopLoss", quote.price * 0.98),
            suggestedTakeProfit = json.optDouble("suggestedTakeProfit", quote.price * 1.04),
            kellyAllocationPct = json.optDouble("kellyAllocationPct", 5.0).coerceIn(1.0, 20.0),
            technicalAgentBrief = json.optString("technicalAgentBrief", ""),
            quantFactorAgentBrief = json.optString("quantFactorAgentBrief", ""),
            riskManagerBrief = json.optString("riskManagerBrief", ""),
            bullVsBearDebate = json.optString("bullVsBearDebate", ""),
            newsImpactBrief = json.optString("newsImpactBrief", ""),
            dayTraderSetupBrief = json.optString("dayTraderSetupBrief", ""),
            aiTraderPeerReview = json.optString("aiTraderPeerReview", ""),
            executionThesis = json.optString("executionThesis", ""),
            modelUsed = usedModel
        )
    }

    suspend fun generateBotStrategyFromPrompt(
        userId: String,
        symbol: String,
        timeframe: String,
        userIdea: String
    ): BotStrategy {
        val prompt = """
            You are a senior quantitative strategy architect fluent in Nautilus Trader, Freqtrade, Jesse, Backtesting.py, and Microsoft Qlib.
            Convert the trader's natural-language strategy specification into exact executable parameters in JSON.

            Target Symbol: $symbol | Timeframe: $timeframe
            Trader Specification: "$userIdea"

            Ensure slowPeriod >= fastPeriod + 3, rsiBuyThreshold < rsiSellThreshold, and realistic institutional stopLossPct / takeProfitPct.
        """.trimIndent()

        val jsonString = runWithFallback(primaryStrategyModel, fallbackStrategyModel) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI Strategy Architect returned an empty specification.")
        }

        val json = JSONObject(jsonString)
        val fast = json.optLong("fastPeriod", 9L).coerceIn(2L, 50L)
        val slow = json.optLong("slowPeriod", 21L).coerceIn(fast + 3L, 120L)
        val rsiBuy = json.optDouble("rsiBuyThreshold", 32.0).coerceIn(10.0, 55.0)
        val rsiSell = json.optDouble("rsiSellThreshold", 70.0).coerceIn(maxOf(rsiBuy + 10.0, 50.0), 92.0)

        return BotStrategy(
            userId = userId,
            name = json.optString("name", "AI Quant Strategy").take(75),
            engine = StrategyEngine.fromRaw(json.optString("engine", "NAUTILUS")).name,
            symbol = symbol,
            timeframe = timeframe,
            fastPeriod = fast,
            slowPeriod = slow,
            rsiBuyThreshold = rsiBuy,
            rsiSellThreshold = rsiSell,
            stopLossPct = json.optDouble("stopLossPct", 2.0).coerceIn(0.3, 25.0),
            takeProfitPct = json.optDouble("takeProfitPct", 4.5).coerceIn(0.5, 50.0),
            riskPerTradePct = json.optDouble("riskPerTradePct", 5.0).coerceIn(1.0, 30.0),
            active = false,
            notes = json.optString("notes", "").take(450).ifBlank { null }
        )
    }

    fun streamQuantDeskBrief(
        question: String,
        quote: MarketQuote,
        indicators: IndicatorSnapshot,
        riskMetrics: PortfolioRiskMetrics
    ): Flow<String> = flow {
        val prompt = """
            You are QuantSignal's institutional Quant Desk Copilot (combining OpenBB research, Qlib factor insights, and Nautilus risk telemetry).
            Answer concisely in plain institutional prose (max 120 words, no markdown tables).
            Live Context: ${quote.symbol} @ ${quote.price} (${String.format(Locale.US, "%.2f", quote.change24hPct)}%), RSI=${String.format(Locale.US, "%.1f", indicators.latestRsi)}, Trend=${indicators.trendBias}, Equity=$${String.format(Locale.US, "%.0f", riskMetrics.totalEquityUsd)}, 95% VaR=$${String.format(Locale.US, "%.0f", riskMetrics.var95Usd)}.
            Question: $question
        """.trimIndent()

        val buffer = StringBuilder()
        runWithFallback(primaryTextModel, fallbackTextModel) { model, _ ->
            buffer.clear()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
        }
        emit(buffer.toString())
    }
}
