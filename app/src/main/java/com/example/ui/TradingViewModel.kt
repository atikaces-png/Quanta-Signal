package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiTradingRepository
import com.example.data.ForexFactoryRepository
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.TradingFirestoreRepository
import com.example.engine.QuantBacktestEngine
import com.example.engine.RiskAnalyticsEngine
import com.example.engine.SignalScannerEngine
import com.example.model.AgentAnalysisReport
import com.example.model.AssetClass
import com.example.model.BacktestResult
import com.example.model.BacktestRunOutput
import com.example.model.BotStrategy
import com.example.model.Candle
import com.example.model.CandleSignalMarker
import com.example.model.EconomicNewsEvent
import com.example.model.IndicatorSnapshot
import com.example.model.InstrumentSpec
import com.example.model.MarketQuote
import com.example.model.OrderBookLevel
import com.example.model.PairNewsContext
import com.example.model.PaperAccount
import com.example.model.PortfolioRiskMetrics
import com.example.model.Position
import com.example.model.ScannerProgress
import com.example.model.SignalScanRecord
import com.example.model.StrategyEngine
import com.example.model.Timeframe
import com.example.model.TradeOrder
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val TAG = "TradingViewModel"

sealed interface AiTaskState<out T> {
    data object Idle : AiTaskState<Nothing>
    data object Loading : AiTaskState<Nothing>
    data class Success<T>(val data: T) : AiTaskState<T>
    data class Error(val message: String) : AiTaskState<Nothing>
}

data class TerminalUiState(
    val selectedAssetFilter: AssetClass? = null,
    val selectedSymbol: String = "BTC/USDT",
    val selectedTimeframe: Timeframe = Timeframe.M15,
    val quotes: Map<String, MarketQuote> = emptyMap(),
    val candles: List<Candle> = emptyList(),
    val indicators: IndicatorSnapshot = IndicatorSnapshot(),
    val bids: List<OrderBookLevel> = emptyList(),
    val asks: List<OrderBookLevel> = emptyList(),
    val isChartLoading: Boolean = true,
    val showEmaOverlay: Boolean = true,
    val showBollingerOverlay: Boolean = false,
    val showVolumeOverlay: Boolean = true,
    val signalMarkers: List<CandleSignalMarker> = emptyList(),
    val economicEvents: List<EconomicNewsEvent> = emptyList(),
    val newsFeedStatus: String = "Syncing Forex Factory...",
    val activePairNews: PairNewsContext = PairNewsContext(),
    val latestChartScanSummary: SignalScanRecord? = null,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val lastBacktestOutput: BacktestRunOutput? = null,
    val isBacktesting: Boolean = false
)

class TradingViewModel(
    private val firestoreRepo: TradingFirestoreRepository,
    private val marketRepo: MarketDataRepository,
    private val aiRepo: AiTradingRepository,
    private val backtestEngine: QuantBacktestEngine,
    val currentUserId: String,
    private val signalScannerEngine: SignalScannerEngine = SignalScannerEngine(marketRepo),
    private val forexFactoryRepo: ForexFactoryRepository = ForexFactoryRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(TerminalUiState())
    val uiState: StateFlow<TerminalUiState> = _uiState.asStateFlow()

    private val _agentReportState = MutableStateFlow<AiTaskState<AgentAnalysisReport>>(AiTaskState.Idle)
    val agentReportState: StateFlow<AiTaskState<AgentAnalysisReport>> = _agentReportState.asStateFlow()

    private val _aiStrategyDraftState = MutableStateFlow<AiTaskState<BotStrategy>>(AiTaskState.Idle)
    val aiStrategyDraftState: StateFlow<AiTaskState<BotStrategy>> = _aiStrategyDraftState.asStateFlow()

    private val _copilotState = MutableStateFlow<AiTaskState<String>>(AiTaskState.Idle)
    val copilotState: StateFlow<AiTaskState<String>> = _copilotState.asStateFlow()

    private val _scannerProgress = MutableStateFlow(ScannerProgress())
    val scannerProgress: StateFlow<ScannerProgress> = _scannerProgress.asStateFlow()

    private val _activeScanResult = MutableStateFlow<SignalScanRecord?>(null)
    val activeScanResult: StateFlow<SignalScanRecord?> = _activeScanResult.asStateFlow()

    private val _latestScanBatch = MutableStateFlow<List<SignalScanRecord>>(emptyList())
    val latestScanBatch: StateFlow<List<SignalScanRecord>> = _latestScanBatch.asStateFlow()

    private val _candleCache = MutableStateFlow<Map<String, List<Candle>>>(emptyMap())
    private val _equitySeries = MutableStateFlow<List<Double>>(emptyList())

    val accountState: StateFlow<PaperAccount> = firestoreRepo.observeAccount(currentUserId)
        .catch { error ->
            unwrapAndLog(error, "account")
            emit(PaperAccount(userId = currentUserId))
        }
        .combine(MutableStateFlow(Unit)) { acc, _ -> acc ?: PaperAccount(userId = currentUserId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PaperAccount(userId = currentUserId))

    val positionsState: StateFlow<List<Position>> = firestoreRepo.observePositions(currentUserId)
        .catch { error ->
            unwrapAndLog(error, "positions")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val ordersState: StateFlow<List<TradeOrder>> = firestoreRepo.observeOrders(currentUserId)
        .catch { error ->
            unwrapAndLog(error, "orders")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val strategiesState: StateFlow<List<BotStrategy>> = firestoreRepo.observeStrategies(currentUserId)
        .catch { error ->
            unwrapAndLog(error, "strategies")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val backtestsState: StateFlow<List<BacktestResult>> = firestoreRepo.observeBacktests(currentUserId)
        .catch { error ->
            unwrapAndLog(error, "backtests")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val signalScansState: StateFlow<List<SignalScanRecord>> = firestoreRepo.observeSignalScans(currentUserId)
        .catch { error ->
            unwrapAndLog(error, "signal_scans")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private data class AccountTelemetryInputs(
        val account: PaperAccount,
        val positions: List<Position>,
        val quotes: Map<String, MarketQuote>
    )

    private data class MarketTelemetryInputs(
        val backtests: List<BacktestResult>,
        val candleCache: Map<String, List<Candle>>,
        val equityHistory: List<Double>
    )

    val riskMetricsState: StateFlow<PortfolioRiskMetrics> = combine(
        combine(accountState, positionsState, _uiState) { acc, pos, terminal ->
            AccountTelemetryInputs(acc, pos, terminal.quotes)
        },
        combine(backtestsState, _candleCache, _equitySeries) { bt, candles, eqHist ->
            MarketTelemetryInputs(bt, candles, eqHist)
        }
    ) { acctInputs, mktInputs ->
        RiskAnalyticsEngine.computeRiskMetrics(
            account = acctInputs.account,
            positions = acctInputs.positions,
            quotes = acctInputs.quotes,
            backtests = mktInputs.backtests,
            candleCache = mktInputs.candleCache,
            liveEquityHistory = mktInputs.equityHistory
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        PortfolioRiskMetrics()
    )

    private var tickerStreamJob: Job? = null
    private var lastBotEvalMs: Long = 0L

    init {
        viewModelScope.launch {
            firestoreRepo.ensureAccountInitialized().onFailure { e ->
                _uiState.update { it.copy(errorMessage = e.localizedMessage ?: "Failed to initialize account") }
            }
        }
        refreshAllQuotes()
        refreshForexFactoryNews(forceRefresh = false)
        selectInstrument("BTC/USDT", Timeframe.M15)
        startPeriodicMarketRefresh()
    }

    fun refreshForexFactoryNews(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            val feed = forexFactoryRepo.fetchWeeklyCalendar(forceRefresh = forceRefresh)
            _uiState.update { state ->
                val spec = MarketCatalog.find(state.selectedSymbol)
                val pairNews = forexFactoryRepo.evaluatePairNewsImpact(spec, feed.events)
                state.copy(
                    economicEvents = feed.events,
                    newsFeedStatus = feed.statusNote,
                    activePairNews = pairNews
                )
            }
        }
    }

    private fun unwrapAndLog(error: Throwable, streamName: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val msg = (firestoreError ?: error).localizedMessage ?: "Failed to load $streamName"
        Log.w(TAG, "Stream error ($streamName): $msg", firestoreError ?: error)
        _uiState.update { it.copy(errorMessage = msg) }
    }

    fun setAssetFilter(assetClass: AssetClass?) {
        _uiState.update { it.copy(selectedAssetFilter = assetClass) }
    }

    fun toggleEmaOverlay() {
        _uiState.update { it.copy(showEmaOverlay = !it.showEmaOverlay) }
    }

    fun toggleBollingerOverlay() {
        _uiState.update { it.copy(showBollingerOverlay = !it.showBollingerOverlay) }
    }

    fun toggleVolumeOverlay() {
        _uiState.update { it.copy(showVolumeOverlay = !it.showVolumeOverlay) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null, errorMessage = null) }
    }

    fun refreshAllQuotes() {
        viewModelScope.launch {
            try {
                val map = marketRepo.fetchMarketOverview(MarketCatalog.instruments)
                _uiState.update { state ->
                    val merged = state.quotes.toMutableMap()
                    merged.putAll(map)
                    state.copy(quotes = merged)
                }
                recordLiveEquitySample()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Quote refresh warning: ${e.message}")
            }
        }
    }

    fun selectInstrument(symbol: String, timeframe: Timeframe = _uiState.value.selectedTimeframe) {
        val spec = MarketCatalog.find(symbol)
        _uiState.update {
            it.copy(
                selectedSymbol = spec.symbol,
                selectedTimeframe = timeframe,
                isChartLoading = true
            )
        }
        viewModelScope.launch {
            try {
                val feed = marketRepo.fetchCandlesAndQuote(spec, timeframe)
                val (bids, asks) = marketRepo.buildSimulatedOrderBook(
                    midPrice = feed.quote.price,
                    atr = feed.indicators.atr14,
                    spreadBps = feed.quote.spreadBps
                )
                val markers = signalScannerEngine.computeChartSignalMarkers(feed.candles, feed.indicators)
                val pairNews = forexFactoryRepo.evaluatePairNewsImpact(spec, _uiState.value.economicEvents)
                val liveSummary = signalScannerEngine.evaluateAndBacktestPair(
                    userId = currentUserId,
                    spec = spec,
                    timeframe = timeframe,
                    candles = feed.candles,
                    newsContext = pairNews
                )
                _candleCache.update { it + (spec.symbol to feed.candles) }
                _uiState.update { state ->
                    val updatedQuotes = state.quotes.toMutableMap()
                    updatedQuotes[spec.symbol] = feed.quote
                    state.copy(
                        quotes = updatedQuotes,
                        candles = feed.candles,
                        indicators = feed.indicators,
                        bids = bids,
                        asks = asks,
                        signalMarkers = markers,
                        activePairNews = pairNews,
                        latestChartScanSummary = liveSummary,
                        isChartLoading = false
                    )
                }
                recordLiveEquitySample()
                startRealtimeTicker(spec.symbol)
                evaluateAutomatedTriggers(spec.symbol, feed.quote.price)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed loading candles for $symbol", e)
                _uiState.update {
                    it.copy(
                        isChartLoading = false,
                        errorMessage = "Market feed error: ${e.localizedMessage ?: "unavailable"}"
                    )
                }
            }
        }
    }

    private fun startRealtimeTicker(symbol: String) {
        tickerStreamJob?.cancel()
        val spec = MarketCatalog.find(symbol)
        if (spec.assetClass != AssetClass.CRYPTO) return
        tickerStreamJob = viewModelScope.launch {
            marketRepo.streamCryptoTicker(spec).collect { livePrice ->
                applyLiveTick(spec.symbol, livePrice)
            }
        }
    }

    private fun startPeriodicMarketRefresh() {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                refreshAllQuotes()
                val cur = _uiState.value
                val spec = MarketCatalog.find(cur.selectedSymbol)
                if (spec.assetClass != AssetClass.CRYPTO) {
                    try {
                        val feed = marketRepo.fetchCandlesAndQuote(spec, cur.selectedTimeframe)
                        val (bids, asks) = marketRepo.buildSimulatedOrderBook(
                            feed.quote.price,
                            feed.indicators.atr14,
                            feed.quote.spreadBps
                        )
                        val markers = signalScannerEngine.computeChartSignalMarkers(feed.candles, feed.indicators)
                        val pairNews = forexFactoryRepo.evaluatePairNewsImpact(spec, _uiState.value.economicEvents)
                        _candleCache.update { it + (spec.symbol to feed.candles) }
                        _uiState.update { state ->
                            val updatedQuotes = state.quotes.toMutableMap()
                            updatedQuotes[spec.symbol] = feed.quote
                            state.copy(
                                quotes = updatedQuotes,
                                candles = feed.candles,
                                indicators = feed.indicators,
                                bids = bids,
                                asks = asks,
                                signalMarkers = markers,
                                activePairNews = pairNews
                            )
                        }
                        recordLiveEquitySample()
                        evaluateAutomatedTriggers(spec.symbol, feed.quote.price)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun applyLiveTick(symbol: String, livePrice: Double) {
        _uiState.update { state ->
            val currentQuote = state.quotes[symbol] ?: return@update state
            val updatedQuote = currentQuote.copy(
                price = livePrice,
                high24h = maxOf(currentQuote.high24h, livePrice),
                low24h = minOf(currentQuote.low24h, livePrice),
                lastUpdatedMs = System.currentTimeMillis()
            )
            val updatedQuotes = state.quotes.toMutableMap()
            updatedQuotes[symbol] = updatedQuote

            val updatedCandles = if (state.selectedSymbol == symbol && state.candles.isNotEmpty()) {
                val last = state.candles.last()
                val updatedLast = last.copy(
                    close = livePrice,
                    high = maxOf(last.high, livePrice),
                    low = minOf(last.low, livePrice)
                )
                state.candles.dropLast(1) + updatedLast
            } else state.candles

            val (bids, asks) = if (state.selectedSymbol == symbol) {
                marketRepo.buildSimulatedOrderBook(livePrice, state.indicators.atr14, updatedQuote.spreadBps)
            } else state.bids to state.asks

            state.copy(
                quotes = updatedQuotes,
                candles = updatedCandles,
                bids = bids,
                asks = asks
            )
        }
        recordLiveEquitySample()
        evaluateAutomatedTriggers(symbol, livePrice)
    }

    private fun recordLiveEquitySample() {
        val acct = accountState.value
        val posList = positionsState.value
        val quotesMap = _uiState.value.quotes
        var margin = 0.0
        var unrealized = 0.0
        for (pos in posList) {
            if (pos.status == "OPEN") {
                val p = quotesMap[pos.symbol]?.price?.takeIf { it > 0.0 } ?: pos.entryPrice
                margin += pos.marginUsedUsd()
                unrealized += pos.unrealizedPnl(p)
            }
        }
        val eq = (acct.cashBalance + margin + unrealized).coerceAtLeast(0.0)
        _equitySeries.update { prev ->
            val last = prev.lastOrNull()
            if (last == null || abs(eq - last) > 0.01) {
                (prev + eq).takeLast(120)
            } else {
                prev
            }
        }
    }

    private fun evaluateAutomatedTriggers(symbol: String, livePrice: Double) {
        val now = System.currentTimeMillis()
        if (now - lastBotEvalMs < 10_000L) return
        lastBotEvalMs = now

        viewModelScope.launch {
            // 1. Auto-fill triggered limit orders
            for (order in ordersState.value) {
                if (order.status == "PENDING" && order.symbol == symbol && order.limitPrice != null) {
                    val triggered = (order.side == "BUY" && livePrice <= order.limitPrice) ||
                        (order.side == "SELL" && livePrice >= order.limitPrice)
                    if (triggered) {
                        firestoreRepo.fillPendingOrder(order, livePrice)
                    }
                }
            }

            // 2. Auto-trigger Stop-Loss / Take-Profit on open positions
            for (pos in positionsState.value) {
                if (pos.status == "OPEN" && pos.symbol == symbol) {
                    val hitSl = pos.stopLoss != null && (
                        (pos.side == "LONG" && livePrice <= pos.stopLoss) ||
                            (pos.side == "SHORT" && livePrice >= pos.stopLoss)
                        )
                    val hitTp = pos.takeProfit != null && (
                        (pos.side == "LONG" && livePrice >= pos.takeProfit) ||
                            (pos.side == "SHORT" && livePrice <= pos.takeProfit)
                        )
                    if (hitSl || hitTp) {
                        firestoreRepo.closePosition(pos, livePrice).onSuccess { pnl ->
                            val tag = if (hitTp) "Take-Profit" else "Stop-Loss"
                            _uiState.update {
                                it.copy(
                                    statusBanner = "$tag triggered on ${pos.symbol}: ${RiskAnalyticsEngine.formatSignedCurrency(pnl)}"
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun submitPaperOrder(
        symbol: String,
        side: String,
        orderType: String,
        quantity: Double,
        limitPrice: Double?,
        leverage: Double,
        stopLoss: Double?,
        takeProfit: Double?,
        strategyName: String = "Manual",
        source: String = "MANUAL"
    ) {
        val spec = MarketCatalog.find(symbol)
        val spotPrice = _uiState.value.quotes[spec.symbol]?.price
            ?: _uiState.value.candles.lastOrNull()?.close
            ?: 0.0
        if (spotPrice <= 0.0) {
            _uiState.update { it.copy(errorMessage = "Waiting for live price quote before order execution.") }
            return
        }

        viewModelScope.launch {
            firestoreRepo.executePaperOrder(
                symbol = spec.symbol,
                assetClass = spec.assetClass,
                side = side,
                orderType = orderType,
                quantity = quantity,
                executionPrice = spotPrice,
                limitPrice = limitPrice,
                leverage = leverage,
                stopLoss = stopLoss,
                takeProfit = takeProfit,
                strategyName = strategyName,
                source = source
            ).onSuccess {
                _uiState.update {
                    it.copy(statusBanner = "$orderType $side order submitted for ${spec.symbol}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Order rejected")
                }
            }
        }
    }

    fun closeOpenPosition(position: Position) {
        val livePrice = _uiState.value.quotes[position.symbol]?.price ?: position.entryPrice
        viewModelScope.launch {
            firestoreRepo.closePosition(position, livePrice).onSuccess { pnl ->
                _uiState.update {
                    it.copy(statusBanner = "Closed ${position.symbol}: ${RiskAnalyticsEngine.formatSignedCurrency(pnl)}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Failed to close position")
                }
            }
        }
    }

    fun cancelOrder(orderId: String) {
        viewModelScope.launch {
            firestoreRepo.cancelPendingOrder(orderId).onSuccess {
                _uiState.update { it.copy(statusBanner = "Pending order cancelled") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Cancel failed") }
            }
        }
    }

    fun runMultiAgentAnalysis() {
        val state = _uiState.value
        val quote = state.quotes[state.selectedSymbol]
        if (quote == null || state.candles.isEmpty()) {
            _agentReportState.value = AiTaskState.Error("Market data still loading. Try again in a moment.")
            return
        }
        viewModelScope.launch {
            _agentReportState.value = AiTaskState.Loading
            try {
                val report = aiRepo.analyzeMarketMultiAgent(
                    quote = quote,
                    candles = state.candles,
                    indicators = state.indicators,
                    riskMetrics = riskMetricsState.value,
                    newsContext = state.activePairNews,
                    timeMachineProbPct = state.latestChartScanSummary?.timeMachineWinProbPct ?: 50.0,
                    mlForecastUpPct = state.latestChartScanSummary?.mlForecastUpPct ?: 50.0
                )
                _agentReportState.value = AiTaskState.Success(report)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI TradingAgents analysis failed", e)
                _agentReportState.value = AiTaskState.Error(
                    e.localizedMessage ?: "Multi-agent analysis failed."
                )
            }
        }
    }

    fun executeAiAgentSignal(report: AgentAnalysisReport) {
        if (report.verdict == "HOLD") {
            _uiState.update { it.copy(statusBanner = "AI Agents recommend HOLD — no trade placed.") }
            return
        }
        val side = if (report.verdict.contains("BUY")) "BUY" else "SELL"
        val equity = riskMetricsState.value.totalEquityUsd.coerceAtLeast(1000.0)
        val allocUsd = equity * (report.kellyAllocationPct / 100.0)
        val price = report.suggestedEntry.coerceAtLeast(0.0001)
        val qty = allocUsd / price
        submitPaperOrder(
            symbol = report.symbol,
            side = side,
            orderType = "MARKET",
            quantity = qty,
            limitPrice = null,
            leverage = 1.0,
            stopLoss = report.suggestedStopLoss.takeIf { it > 0.0 },
            takeProfit = report.suggestedTakeProfit.takeIf { it > 0.0 },
            strategyName = "AI TradingAgents",
            source = "AI_AGENT"
        )
    }

    fun generateStrategyFromNaturalLanguage(ideaPrompt: String) {
        if (ideaPrompt.isBlank()) return
        val state = _uiState.value
        viewModelScope.launch {
            _aiStrategyDraftState.value = AiTaskState.Loading
            try {
                val draft = aiRepo.generateBotStrategyFromPrompt(
                    userId = currentUserId,
                    symbol = state.selectedSymbol,
                    timeframe = state.selectedTimeframe.label,
                    userIdea = ideaPrompt.trim()
                )
                _aiStrategyDraftState.value = AiTaskState.Success(draft)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Strategy synthesis failed", e)
                _aiStrategyDraftState.value = AiTaskState.Error(
                    e.localizedMessage ?: "Strategy synthesis failed."
                )
            }
        }
    }

    fun saveStrategy(strategy: BotStrategy) {
        viewModelScope.launch {
            firestoreRepo.saveStrategy(strategy).onSuccess {
                _uiState.update { it.copy(statusBanner = "Saved strategy '${strategy.name}'") }
                _aiStrategyDraftState.value = AiTaskState.Idle
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Save failed") }
            }
        }
    }

    fun toggleBotActive(strategy: BotStrategy) {
        val nextActive = !strategy.active
        viewModelScope.launch {
            firestoreRepo.toggleStrategyActive(strategy.id, nextActive).onSuccess {
                _uiState.update {
                    it.copy(
                        statusBanner = "${strategy.name} ${if (nextActive) "activated for live paper signals" else "paused"}"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Toggle failed") }
            }
        }
    }

    fun deleteBotStrategy(strategyId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteStrategy(strategyId).onSuccess {
                _uiState.update { it.copy(statusBanner = "Strategy removed") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Delete failed") }
            }
        }
    }

    fun runBacktest(strategy: BotStrategy, saveToCloud: Boolean = true) {
        val spec = MarketCatalog.find(strategy.symbol)
        val tf = Timeframe.fromLabel(strategy.timeframe)
        viewModelScope.launch {
            _uiState.update { it.copy(isBacktesting = true) }
            try {
                val feed = if (strategy.symbol == _uiState.value.selectedSymbol &&
                    tf == _uiState.value.selectedTimeframe &&
                    _uiState.value.candles.size >= 30
                ) {
                    _uiState.value.candles
                } else {
                    marketRepo.fetchCandlesAndQuote(spec, tf).candles
                }
                val output = backtestEngine.runBacktest(
                    userId = currentUserId,
                    strategy = strategy,
                    candles = feed,
                    initialCapital = accountState.value.initialCapital
                )
                _uiState.update {
                    it.copy(
                        isBacktesting = false,
                        lastBacktestOutput = output,
                        statusBanner = "Backtest complete: ${String.format("%.2f", output.result.totalReturnPct)}% return (${output.result.totalTrades} trades)"
                    )
                }
                if (saveToCloud) {
                    firestoreRepo.saveBacktestResult(
                        result = output.result,
                        strategyIdToUpdate = strategy.id.takeIf { it.isNotBlank() }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Backtest failed", e)
                _uiState.update {
                    it.copy(
                        isBacktesting = false,
                        errorMessage = e.localizedMessage ?: "Backtest failed"
                    )
                }
            }
        }
    }

    fun askQuantCopilot(question: String) {
        if (question.isBlank()) return
        val state = _uiState.value
        val quote = state.quotes[state.selectedSymbol]
        if (quote == null) {
            _copilotState.value = AiTaskState.Error("Market quote unavailable yet.")
            return
        }
        viewModelScope.launch {
            _copilotState.value = AiTaskState.Loading
            try {
                aiRepo.streamQuantDeskBrief(
                    question = question.trim(),
                    quote = quote,
                    indicators = state.indicators,
                    riskMetrics = riskMetricsState.value
                ).collect { answer ->
                    if (answer.isNotBlank()) {
                        _copilotState.value = AiTaskState.Success(answer)
                    } else {
                        _copilotState.value = AiTaskState.Error("Copilot returned an empty response.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quant Copilot error", e)
                _copilotState.value = AiTaskState.Error(e.localizedMessage ?: "Copilot request failed.")
            }
        }
    }

    fun updateRiskControls(maxDrawdownPct: Double, riskPerTradePct: Double, killSwitch: Boolean) {
        viewModelScope.launch {
            firestoreRepo.updateRiskSettings(maxDrawdownPct, riskPerTradePct, killSwitch)
                .onSuccess {
                    _uiState.update { it.copy(statusBanner = "Risk controls synced to Firestore") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Update failed") }
                }
        }
    }

    fun resetPaperPortfolio() {
        viewModelScope.launch {
            firestoreRepo.resetPaperAccount(100_000.0)
                .onSuccess {
                    _uiState.update { it.copy(statusBanner = "Paper portfolio reset to $100,000.00") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Reset failed") }
                }
        }
    }

    fun scanAllCurrencyPairs(
        timeframes: List<Timeframe> = Timeframe.signalTimeframes,
        pairsScope: List<InstrumentSpec> = MarketCatalog.allCurrencyAndCryptoPairs
    ) {
        if (_scannerProgress.value.scanning) return
        val activeTfs = timeframes.ifEmpty { Timeframe.signalTimeframes }
        val tasks = pairsScope.flatMap { spec -> activeTfs.map { tf -> spec to tf } }
        if (tasks.isEmpty()) return

        viewModelScope.launch {
            _scannerProgress.value = ScannerProgress(
                scanning = true,
                completedCount = 0,
                totalCount = tasks.size,
                currentLabel = "Scanning 11 skills & Forex Factory..."
            )
            try {
                val ffFeed = forexFactoryRepo.fetchWeeklyCalendar(forceRefresh = false)
                _uiState.update {
                    it.copy(
                        economicEvents = ffFeed.events,
                        newsFeedStatus = ffFeed.statusNote
                    )
                }
                val results = mutableListOf<SignalScanRecord>()
                var doneCount = 0
                for (chunk in tasks.chunked(3)) {
                    val chunkResults = coroutineScope {
                        chunk.map { (spec, tf) ->
                            async {
                                try {
                                    val feed = marketRepo.fetchCandlesAndQuote(spec, tf)
                                    _candleCache.update { it + (spec.symbol to feed.candles) }
                                    val newsCtx = forexFactoryRepo.evaluatePairNewsImpact(spec, ffFeed.events)
                                    val record = signalScannerEngine.evaluateAndBacktestPair(
                                        userId = currentUserId,
                                        spec = spec,
                                        timeframe = tf,
                                        candles = feed.candles,
                                        newsContext = newsCtx,
                                        targetAccuracyPct = 90.0
                                    )
                                    spec to record
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.w(TAG, "Scan skipped for ${spec.symbol} ${tf.label}: ${e.message}")
                                    null
                                }
                            }
                        }.awaitAll()
                    }
                    chunkResults.filterNotNull().forEach { (spec, record) ->
                        results.add(record)
                        _scannerProgress.update {
                            it.copy(currentLabel = "${spec.symbol} (${record.timeframe}) • ${String.format("%.1f", record.backtestAccuracyPct)}%")
                        }
                    }
                    doneCount += chunk.size
                    _scannerProgress.update {
                        it.copy(completedCount = doneCount.coerceAtMost(tasks.size))
                    }
                }

                val sorted = results.sortedWith(
                    compareByDescending<SignalScanRecord> { it.qualified90Pct }
                        .thenByDescending { it.signal != "NEUTRAL" }
                        .thenByDescending { it.backtestAccuracyPct }
                        .thenByDescending { it.confluenceCount }
                        .thenByDescending { it.confidencePct }
                )
                val topBatch = sorted.take(20)
                _latestScanBatch.value = topBatch
                _activeScanResult.value = topBatch.firstOrNull()

                if (topBatch.isNotEmpty()) {
                    firestoreRepo.saveSignalScans(topBatch).onFailure { err ->
                        Log.w(TAG, "Failed saving scan history: ${err.message}")
                    }
                    val qualifiedCount = topBatch.count { it.qualified90Pct }
                    _uiState.update {
                        it.copy(
                            statusBanner = "Scan complete: $qualifiedCount signals reached ≥90% backtest accuracy across ${topBatch.size} scans"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(errorMessage = "Scanner could not retrieve candle feeds. Check connection.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Signal scanner error", e)
                _uiState.update {
                    it.copy(errorMessage = e.localizedMessage ?: "Signal scanner failed")
                }
            } finally {
                _scannerProgress.value = ScannerProgress(
                    scanning = false,
                    completedCount = tasks.size,
                    totalCount = tasks.size,
                    currentLabel = ""
                )
            }
        }
    }

    fun scanSinglePair(
        symbol: String,
        timeframes: List<Timeframe> = Timeframe.signalTimeframes
    ) {
        val spec = MarketCatalog.find(symbol)
        scanAllCurrencyPairs(timeframes = timeframes, pairsScope = listOf(spec))
    }

    fun selectHistoryScan(record: SignalScanRecord) {
        _activeScanResult.value = record
    }

    fun deleteHistoryScan(scanId: String) {
        if (scanId.isBlank()) return
        viewModelScope.launch {
            firestoreRepo.deleteSignalScan(scanId).onSuccess {
                if (_activeScanResult.value?.id == scanId) {
                    _activeScanResult.value = null
                }
                _uiState.update { it.copy(statusBanner = "Signal history entry deleted") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Delete failed") }
            }
        }
    }

    fun executeSignalOrder(record: SignalScanRecord) {
        if (record.signal != "BUY" && record.signal != "SELL") {
            _uiState.update { it.copy(statusBanner = "NEUTRAL consensus — wait for confirmed BUY or SELL trigger.") }
            return
        }
        val spec = MarketCatalog.find(record.symbol)
        val spotPrice = _uiState.value.quotes[spec.symbol]?.price?.takeIf { it > 0.0 }
            ?: record.entryPrice.coerceAtLeast(0.0001)
        val equity = riskMetricsState.value.totalEquityUsd.coerceAtLeast(1000.0)
        val riskPct = accountState.value.defaultRiskPerTradePct.coerceIn(0.5, 10.0)
        val notionalUsd = (equity * (riskPct / 100.0) * 2.0).coerceIn(250.0, equity * 0.25)
        val quantity = notionalUsd / spotPrice

        viewModelScope.launch {
            firestoreRepo.executePaperOrder(
                symbol = spec.symbol,
                assetClass = spec.assetClass,
                side = record.signal,
                orderType = "MARKET",
                quantity = quantity,
                executionPrice = spotPrice,
                limitPrice = null,
                leverage = 1.0,
                stopLoss = record.stopLoss.takeIf { it > 0.0 },
                takeProfit = record.takeProfit.takeIf { it > 0.0 },
                strategyName = "11-Repo Scanner (${record.timeframe})",
                source = "BOT"
            ).onSuccess {
                _uiState.update {
                    it.copy(statusBanner = "Executed ${record.signal} paper trade on ${spec.symbol} (${record.timeframe})")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Order execution failed")
                }
            }
        }
    }
}
