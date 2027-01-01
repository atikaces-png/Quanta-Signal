package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiTradingRepository
import com.example.data.ForexFactoryRepository
import com.example.data.MarketCatalog
import com.example.data.MarketDataRepository
import com.example.data.TradingFirestoreRepository
import com.example.engine.DailyGuardrailSettings
import com.example.engine.DailyGuardrailStatus
import com.example.engine.DailyRiskGuardrailEngine
import com.example.engine.KeyLiquidityLevels
import com.example.engine.MarketSessionEngine
import com.example.engine.OrderBlockEngine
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
import com.example.model.OrderBlockGrade
import com.example.model.OrderBlockScanHit
import com.example.model.OrderBlockSnapshot
import com.example.model.OrderBlockStatus
import com.example.model.OrderBlockType
import com.example.model.OrderBookLevel
import com.example.model.OrderBookSnapshot
import com.example.model.PairNewsContext
import com.example.model.PaperAccount
import com.example.model.PortfolioRiskMetrics
import com.example.model.Position
import com.example.model.ScannerProgress
import com.example.model.SignalScanRecord
import com.example.model.StrategyEngine
import com.example.model.Timeframe
import com.example.model.TradeOrder
import com.example.notifications.AlertHistoryItem
import com.example.notifications.AlertHistoryType
import com.example.notifications.AlertPreferences
import com.example.notifications.AlertsRepository
import com.example.notifications.PriceAlertCondition
import com.example.notifications.PriceAlertRule
import com.example.notifications.TradeNotificationManager
import com.example.ui.components.formatPrice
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

data class BotSignalAlert(
    val id: String,
    val strategyId: String,
    val strategyName: String,
    val engineBadge: String,
    val symbol: String,
    val timeframe: String,
    val side: String, // "BUY" or "SELL"
    val triggerPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val riskPerTradePct: Double,
    val detectedAtMs: Long = System.currentTimeMillis()
)

data class TerminalUiState(
    val selectedAssetFilter: AssetClass? = null,
    val selectedSymbol: String = "BTC/USDT",
    val selectedTimeframe: Timeframe = Timeframe.M15,
    val quotes: Map<String, MarketQuote> = emptyMap(),
    val candles: List<Candle> = emptyList(),
    val indicators: IndicatorSnapshot = IndicatorSnapshot(),
    val bids: List<OrderBookLevel> = emptyList(),
    val asks: List<OrderBookLevel> = emptyList(),
    val orderBookSnapshot: OrderBookSnapshot = OrderBookSnapshot(),
    val isChartLoading: Boolean = true,
    val showEmaOverlay: Boolean = true,
    val showBollingerOverlay: Boolean = false,
    val showVolumeOverlay: Boolean = true,
    val showOrderBlocksOverlay: Boolean = true,
    val showFvgOverlay: Boolean = true,
    val showLiquidityOverlay: Boolean = true,
    val showEquilibriumOverlay: Boolean = true,
    val showSignalsOverlay: Boolean = true,
    val showKillzonesOverlay: Boolean = true,
    val showAsianRangeOverlay: Boolean = true,
    val showKeyLevelsOverlay: Boolean = true,
    val keyLiquidityLevels: KeyLiquidityLevels? = null,
    val orderBlockSnapshot: OrderBlockSnapshot? = null,
    val htfObSnapshots: Map<Timeframe, OrderBlockSnapshot> = emptyMap(),
    val isHtfObLoading: Boolean = false,
    val obScannerResults: List<OrderBlockScanHit> = emptyList(),
    val isScanningOrderBlocks: Boolean = false,
    val obScanProgress: String = "",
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
    private val forexFactoryRepo: ForexFactoryRepository = ForexFactoryRepository(),
    private val notificationManager: TradeNotificationManager? = null,
    private val alertsRepository: AlertsRepository? = null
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

    private val _alertPrefs = MutableStateFlow(notificationManager?.loadPreferences() ?: AlertPreferences())
    val alertPrefs: StateFlow<AlertPreferences> = _alertPrefs.asStateFlow()

    private val _pendingBotAlerts = MutableStateFlow<List<BotSignalAlert>>(emptyList())
    val pendingBotAlerts: StateFlow<List<BotSignalAlert>> = _pendingBotAlerts.asStateFlow()

    private val _priceAlerts = MutableStateFlow(alertsRepository?.loadPriceAlerts() ?: emptyList())
    val priceAlerts: StateFlow<List<PriceAlertRule>> = _priceAlerts.asStateFlow()

    private val _alertHistory = MutableStateFlow(alertsRepository?.loadAlertHistory() ?: emptyList())
    val alertHistory: StateFlow<List<AlertHistoryItem>> = _alertHistory.asStateFlow()

    private val _favoriteSymbols = MutableStateFlow(
        alertsRepository?.loadFavoriteSymbols() ?: AlertsRepository.DEFAULT_FAVORITES
    )
    val favoriteSymbols: StateFlow<Set<String>> = _favoriteSymbols.asStateFlow()

    private val _guardrailSettings = MutableStateFlow(
        alertsRepository?.loadDailyGuardrailSettings() ?: DailyGuardrailSettings()
    )
    val guardrailSettings: StateFlow<DailyGuardrailSettings> = _guardrailSettings.asStateFlow()

    private val lastBotAlertKeyMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val lastSmcAlertKeyMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val lastBotScanRunMs = java.util.concurrent.atomic.AtomicLong(0L)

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

    val dailyGuardrailStatus: StateFlow<DailyGuardrailStatus> = combine(
        accountState,
        riskMetricsState,
        positionsState,
        ordersState,
        guardrailSettings
    ) { account, metrics, positions, orders, settings ->
        DailyRiskGuardrailEngine.evaluate(
            account = account,
            riskMetrics = metrics,
            positions = positions,
            orders = orders,
            settings = settings
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        DailyGuardrailStatus()
    )

    private var tickerStreamJob: Job? = null
    private var orderBookStreamJob: Job? = null
    private val lastSymbolTriggerCheckMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val inFlightTriggerIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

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

    fun toggleOrderBlocksOverlay() {
        _uiState.update { it.copy(showOrderBlocksOverlay = !it.showOrderBlocksOverlay) }
    }

    fun toggleFvgOverlay() {
        _uiState.update { it.copy(showFvgOverlay = !it.showFvgOverlay) }
    }

    fun toggleLiquidityOverlay() {
        _uiState.update { it.copy(showLiquidityOverlay = !it.showLiquidityOverlay) }
    }

    fun toggleEquilibriumOverlay() {
        _uiState.update { it.copy(showEquilibriumOverlay = !it.showEquilibriumOverlay) }
    }

    fun toggleSignalsOverlay() {
        _uiState.update { it.copy(showSignalsOverlay = !it.showSignalsOverlay) }
    }

    fun toggleKillzonesOverlay() {
        _uiState.update { it.copy(showKillzonesOverlay = !it.showKillzonesOverlay) }
    }

    fun toggleAsianRangeOverlay() {
        _uiState.update { it.copy(showAsianRangeOverlay = !it.showAsianRangeOverlay) }
    }

    fun toggleKeyLevelsOverlay() {
        _uiState.update { it.copy(showKeyLevelsOverlay = !it.showKeyLevelsOverlay) }
    }

    fun updateGuardrailSettings(settings: DailyGuardrailSettings) {
        val sanitized = settings.copy(
            maxDailyTrades = settings.maxDailyTrades.coerceIn(1, 50),
            maxOpenPositions = settings.maxOpenPositions.coerceIn(1, 25)
        )
        _guardrailSettings.value = sanitized
        alertsRepository?.saveDailyGuardrailSettings(sanitized)
    }

    fun scanOrderBlocksUniverse(
        pairsScope: List<InstrumentSpec> = MarketCatalog.allCurrencyAndCryptoPairs,
        scanAllTimeframes: Boolean = false
    ) {
        if (_uiState.value.isScanningOrderBlocks) return
        val targetTimeframes = if (scanAllTimeframes) {
            Timeframe.signalTimeframes // 1m, 5m, 10m, 15m, 1h, 4h, 1d
        } else {
            listOf(_uiState.value.selectedTimeframe)
        }
        val tasks = pairsScope.flatMap { spec -> targetTimeframes.map { tf -> spec to tf } }
        if (tasks.isEmpty()) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningOrderBlocks = true,
                    obScanProgress = if (scanAllTimeframes) "Scanning 1m→1d (0/${tasks.size})..." else "Scanning ${targetTimeframes.first().label.uppercase()}..."
                )
            }
            try {
                val hits = mutableListOf<OrderBlockScanHit>()
                var completed = 0
                for (chunk in tasks.chunked(4)) {
                    val chunkHits = coroutineScope {
                        chunk.map { (spec, tf) ->
                            async {
                                try {
                                    val cached = if (
                                        spec.symbol == _uiState.value.selectedSymbol &&
                                        tf == _uiState.value.selectedTimeframe &&
                                        _uiState.value.candles.size >= 30
                                    ) {
                                        _uiState.value.candles
                                    } else {
                                        val feed = marketRepo.fetchCandlesAndQuote(spec, tf)
                                        _candleCache.update { it + (spec.symbol to feed.candles) }
                                        feed.candles
                                    }
                                    val spot = _uiState.value.quotes[spec.symbol]?.price ?: cached.lastOrNull()?.close
                                    val snap = OrderBlockEngine.analyze(spec, tf.label, cached, spot)
                                    OrderBlockEngine.toScanHit(spec, snap)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.w(TAG, "OB scan skipped for ${spec.symbol} ${tf.label}: ${e.message}")
                                    null
                                }
                            }
                        }.awaitAll()
                    }
                    completed += chunk.size
                    hits.addAll(chunkHits.filterNotNull())
                    val lastHit = chunkHits.filterNotNull().lastOrNull()
                    _uiState.update {
                        it.copy(
                            obScanProgress = if (lastHit != null) {
                                "${lastHit.symbol} ${lastHit.timeframeLabel.uppercase()} ($completed/${tasks.size})"
                            } else {
                                "Scanning ($completed/${tasks.size})..."
                            }
                        )
                    }
                }
                val ranked = hits.sortedWith(
                    compareByDescending<OrderBlockScanHit> { it.topOrderBlock.status == OrderBlockStatus.UNMITIGATED }
                        .thenByDescending { it.topOrderBlock.scorePct }
                        .thenBy { abs(it.topOrderBlock.distancePct) }
                )
                val scopeDesc = if (scanAllTimeframes) "1m–1d" else targetTimeframes.first().label.uppercase()
                _uiState.update {
                    it.copy(
                        obScannerResults = ranked,
                        isScanningOrderBlocks = false,
                        obScanProgress = "",
                        statusBanner = if (ranked.isNotEmpty()) {
                            "OB Scanner ranked ${ranked.size} active setups ($scopeDesc)"
                        } else {
                            "No active Order Blocks found across $scopeDesc."
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "OB universe scan failed", e)
                _uiState.update {
                    it.copy(
                        isScanningOrderBlocks = false,
                        obScanProgress = "",
                        errorMessage = e.localizedMessage ?: "Order Block scan failed"
                    )
                }
            }
        }
    }

    fun scanOrderBlocksCurrentPairAllTimeframes() {
        val spec = MarketCatalog.find(_uiState.value.selectedSymbol)
        scanOrderBlocksUniverse(pairsScope = listOf(spec), scanAllTimeframes = true)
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
                evaluateAllOpenTriggers()
                evaluateAllPriceAlerts()
                evaluateActiveBotSignals()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Quote refresh warning: ${e.message}")
            }
        }
    }

    fun setExecutionAlertsEnabled(enabled: Boolean) {
        notificationManager?.setExecutionAlertsEnabled(enabled)
        _alertPrefs.update { it.copy(executionAlertsEnabled = enabled) }
    }

    fun setBotSignalAlertsEnabled(enabled: Boolean) {
        notificationManager?.setBotSignalAlertsEnabled(enabled)
        _alertPrefs.update { it.copy(botSignalAlertsEnabled = enabled) }
    }

    fun setObRetestAlertsEnabled(enabled: Boolean) {
        notificationManager?.setObRetestAlertsEnabled(enabled)
        _alertPrefs.update { it.copy(obRetestAlertsEnabled = enabled) }
    }

    fun setLiquiditySweepAlertsEnabled(enabled: Boolean) {
        notificationManager?.setLiquiditySweepAlertsEnabled(enabled)
        _alertPrefs.update { it.copy(liquiditySweepAlertsEnabled = enabled) }
    }

    fun confirmBotSignalAlert(alert: BotSignalAlert) {
        val spec = MarketCatalog.find(alert.symbol)
        val spotPrice = _uiState.value.quotes[spec.symbol]?.price?.takeIf { it > 0.0 }
            ?: alert.triggerPrice.coerceAtLeast(0.0001)
        val equity = riskMetricsState.value.totalEquityUsd.coerceAtLeast(1000.0)
        val riskPct = alert.riskPerTradePct.coerceIn(0.5, 15.0)
        val notionalUsd = (equity * (riskPct / 100.0) * 2.0).coerceIn(250.0, equity * 0.30)
        val quantity = notionalUsd / spotPrice

        _pendingBotAlerts.update { list -> list.filterNot { it.id == alert.id } }
        submitPaperOrder(
            symbol = spec.symbol,
            side = alert.side,
            orderType = "MARKET",
            quantity = quantity,
            limitPrice = null,
            leverage = 1.0,
            stopLoss = alert.stopLoss.takeIf { it > 0.0 },
            takeProfit = alert.takeProfit.takeIf { it > 0.0 },
            strategyName = alert.strategyName,
            source = "BOT"
        )
    }

    fun dismissBotSignalAlert(alertId: String) {
        _pendingBotAlerts.update { list -> list.filterNot { it.id == alertId } }
    }

    fun toggleFavoriteSymbol(symbol: String) {
        _favoriteSymbols.update { current ->
            val next = if (symbol in current) current - symbol else current + symbol
            alertsRepository?.saveFavoriteSymbols(next)
            next
        }
    }

    fun addPriceAlert(
        symbol: String,
        condition: PriceAlertCondition,
        targetPrice: Double,
        note: String = ""
    ) {
        if (targetPrice <= 0.0) return
        val spec = MarketCatalog.find(symbol)
        val rule = PriceAlertRule(
            symbol = spec.symbol,
            condition = condition,
            targetPrice = targetPrice,
            note = note.trim()
        )
        _priceAlerts.update { current ->
            val next = (listOf(rule) + current).take(50)
            alertsRepository?.savePriceAlerts(next)
            next
        }
        val priceStr = formatPrice(targetPrice, spec.priceDecimals)
        _uiState.update {
            it.copy(statusBanner = "Price alert armed: ${spec.symbol} ${condition.shortLabel} $priceStr")
        }
    }

    fun togglePriceAlert(alertId: String, enabled: Boolean) {
        _priceAlerts.update { current ->
            val next = current.map { rule ->
                if (rule.id == alertId) {
                    rule.copy(enabled = enabled, triggeredAtMs = if (enabled) null else rule.triggeredAtMs)
                } else rule
            }
            alertsRepository?.savePriceAlerts(next)
            next
        }
    }

    fun deletePriceAlert(alertId: String) {
        _priceAlerts.update { current ->
            val next = current.filterNot { it.id == alertId }
            alertsRepository?.savePriceAlerts(next)
            next
        }
    }

    fun clearAlertHistory() {
        _alertHistory.value = emptyList()
        alertsRepository?.saveAlertHistory(emptyList())
    }

    private fun appendAlertHistory(
        type: AlertHistoryType,
        symbol: String,
        title: String,
        detail: String
    ) {
        val entry = AlertHistoryItem(
            type = type,
            symbol = symbol,
            title = title,
            detail = detail,
            timestampMs = System.currentTimeMillis()
        )
        _alertHistory.update { current ->
            val next = (listOf(entry) + current).take(100)
            alertsRepository?.saveAlertHistory(next)
            next
        }
    }

    private fun evaluateAllPriceAlerts() {
        val quotesMap = _uiState.value.quotes
        val activeSymbols = _priceAlerts.value.filter { it.enabled }.map { it.symbol }.toSet()
        for (sym in activeSymbols) {
            val price = quotesMap[sym]?.price ?: continue
            if (price > 0.0) {
                evaluatePriceAlertsForSymbol(sym, price)
            }
        }
    }

    private fun evaluatePriceAlertsForSymbol(symbol: String, livePrice: Double) {
        if (livePrice <= 0.0) return
        val triggeredRules = mutableListOf<PriceAlertRule>()
        val now = System.currentTimeMillis()
        _priceAlerts.update { current ->
            var changed = false
            val updated = current.map { rule ->
                if (!rule.enabled || rule.symbol != symbol) {
                    rule
                } else {
                    val crossed = when (rule.condition) {
                        PriceAlertCondition.ABOVE -> livePrice >= rule.targetPrice
                        PriceAlertCondition.BELOW -> livePrice <= rule.targetPrice
                    }
                    if (crossed) {
                        changed = true
                        triggeredRules.add(rule)
                        rule.copy(enabled = false, triggeredAtMs = now)
                    } else rule
                }
            }
            if (changed) {
                alertsRepository?.savePriceAlerts(updated)
                updated
            } else current
        }

        if (triggeredRules.isNotEmpty()) {
            val spec = MarketCatalog.find(symbol)
            val liveStr = formatPrice(livePrice, spec.priceDecimals)
            triggeredRules.forEach { rule ->
                val targetStr = formatPrice(rule.targetPrice, spec.priceDecimals)
                val noteSuffix = if (rule.note.isNotBlank()) " • ${rule.note}" else ""
                val title = "Price Alert • ${rule.symbol} ${rule.condition.shortLabel} $targetStr"
                val detail = "Spot reached $liveStr$noteSuffix"
                _uiState.update { it.copy(statusBanner = "$title (now $liveStr)") }
                notificationManager?.notifyPriceAlert(title = title, body = detail)
                appendAlertHistory(
                    type = AlertHistoryType.PRICE_ALERT,
                    symbol = rule.symbol,
                    title = title,
                    detail = detail
                )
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
                val depthSnapshot = marketRepo.fetchRealTimeOrderBook(
                    spec = spec,
                    fallbackMidPrice = feed.quote.price,
                    atr = feed.indicators.atr14,
                    spreadBps = feed.quote.spreadBps
                )
                val markers = signalScannerEngine.computeChartSignalMarkers(feed.candles, feed.indicators)
                val pairNews = forexFactoryRepo.evaluatePairNewsImpact(spec, _uiState.value.economicEvents)
                val obSnapshot = OrderBlockEngine.analyze(
                    spec = spec,
                    timeframeLabel = timeframe.label,
                    candles = feed.candles,
                    livePrice = feed.quote.price
                )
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
                        bids = depthSnapshot.bids,
                        asks = depthSnapshot.asks,
                        orderBookSnapshot = depthSnapshot,
                        orderBlockSnapshot = obSnapshot,
                        signalMarkers = markers,
                        activePairNews = pairNews,
                        latestChartScanSummary = liveSummary,
                        isChartLoading = false
                    )
                }
                recordLiveEquitySample()
                startRealtimeTicker(spec.symbol)
                startOrderBookStream(spec.symbol)
                evaluateAutomatedTriggers(spec.symbol, feed.quote.price)
                evaluateSmcAlertsForSnapshot(spec.symbol, obSnapshot)
                fetchHtfOrderBlockBias(spec, timeframe, obSnapshot, feed.quote.price)
                fetchKeyLiquidityLevels(spec, timeframe, feed.candles, feed.quote.price)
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

    private fun fetchHtfOrderBlockBias(
        spec: InstrumentSpec,
        activeTimeframe: Timeframe,
        activeObSnapshot: OrderBlockSnapshot,
        livePrice: Double
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isHtfObLoading = true) }
            try {
                val results = mutableMapOf<Timeframe, OrderBlockSnapshot>()
                coroutineScope {
                    Timeframe.htfBiasTimeframes.map { htf ->
                        async {
                            val snap = if (htf == activeTimeframe) {
                                activeObSnapshot
                            } else {
                                try {
                                    val feed = marketRepo.fetchCandlesAndQuote(spec, htf)
                                    OrderBlockEngine.analyze(spec, htf.label, feed.candles, livePrice)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    null
                                }
                            }
                            if (snap != null) htf to snap else null
                        }
                    }.awaitAll().filterNotNull().forEach { (tf, snap) ->
                        results[tf] = snap
                    }
                }
                _uiState.update { state ->
                    if (state.selectedSymbol == spec.symbol) {
                        state.copy(htfObSnapshots = results, isHtfObLoading = false)
                    } else state
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isHtfObLoading = false) }
            }
        }
    }

    private fun fetchKeyLiquidityLevels(
        spec: InstrumentSpec,
        activeTimeframe: Timeframe,
        intradayCandles: List<Candle>,
        livePrice: Double
    ) {
        viewModelScope.launch {
            try {
                val dailyCandles = if (activeTimeframe == Timeframe.D1) {
                    intradayCandles
                } else {
                    marketRepo.fetchCandlesAndQuote(spec, Timeframe.D1).candles
                }
                val levels = MarketSessionEngine.computeKeyLiquidityLevels(
                    dailyCandles = dailyCandles,
                    livePrice = livePrice,
                    intradayCandles = intradayCandles
                )
                _uiState.update { state ->
                    if (state.selectedSymbol == spec.symbol) {
                        state.copy(keyLiquidityLevels = levels)
                    } else state
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing levels null if D1 history temporarily unavailable
            }
        }
    }

    fun refreshOrderBookNow() {
        val sym = _uiState.value.selectedSymbol
        val spec = MarketCatalog.find(sym)
        viewModelScope.launch {
            try {
                val cur = _uiState.value
                val refPrice = cur.quotes[spec.symbol]?.price ?: cur.candles.lastOrNull()?.close ?: 0.0
                val spreadBps = cur.quotes[spec.symbol]?.spreadBps ?: spec.defaultSpreadBps
                val snapshot = marketRepo.fetchRealTimeOrderBook(
                    spec = spec,
                    fallbackMidPrice = refPrice,
                    atr = cur.indicators.atr14,
                    spreadBps = spreadBps
                )
                _uiState.update { state ->
                    if (state.selectedSymbol == spec.symbol) {
                        state.copy(
                            bids = snapshot.bids,
                            asks = snapshot.asks,
                            orderBookSnapshot = snapshot
                        )
                    } else state
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Order book refresh error for $sym: ${e.message}")
            }
        }
    }

    private fun startOrderBookStream(symbol: String) {
        orderBookStreamJob?.cancel()
        val spec = MarketCatalog.find(symbol)
        orderBookStreamJob = viewModelScope.launch {
            while (isActive) {
                delay(2_500L)
                try {
                    val cur = _uiState.value
                    if (cur.selectedSymbol != spec.symbol) break
                    val refPrice = cur.quotes[spec.symbol]?.price ?: cur.candles.lastOrNull()?.close ?: 0.0
                    val spreadBps = cur.quotes[spec.symbol]?.spreadBps ?: spec.defaultSpreadBps
                    val snapshot = marketRepo.fetchRealTimeOrderBook(
                        spec = spec,
                        fallbackMidPrice = refPrice,
                        atr = cur.indicators.atr14,
                        spreadBps = spreadBps
                    )
                    _uiState.update { state ->
                        if (state.selectedSymbol == spec.symbol && snapshot.bids.isNotEmpty()) {
                            state.copy(
                                bids = snapshot.bids,
                                asks = snapshot.asks,
                                orderBookSnapshot = snapshot
                            )
                        } else state
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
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
                        val obSnapshot = OrderBlockEngine.analyze(
                            spec = spec,
                            timeframeLabel = cur.selectedTimeframe.label,
                            candles = feed.candles,
                            livePrice = feed.quote.price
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
                                orderBlockSnapshot = obSnapshot,
                                signalMarkers = markers,
                                activePairNews = pairNews
                            )
                        }
                        recordLiveEquitySample()
                        evaluateAutomatedTriggers(spec.symbol, feed.quote.price)
                        evaluateSmcAlertsForSnapshot(spec.symbol, obSnapshot)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun applyLiveTick(symbol: String, livePrice: Double) {
        var refreshedObSnapshot: OrderBlockSnapshot? = null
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

            val keepLiveExchangeDepth = state.orderBookSnapshot.isLiveExchangeBook &&
                state.orderBookSnapshot.symbol == symbol &&
                (System.currentTimeMillis() - state.orderBookSnapshot.lastUpdatedMs) < 4_500L

            val updatedSnapshot = if (state.selectedSymbol == symbol && !keepLiveExchangeDepth) {
                marketRepo.buildOrderBookSnapshotFromLadder(
                    symbol = symbol,
                    midPrice = livePrice,
                    atr = state.indicators.atr14,
                    spreadBps = updatedQuote.spreadBps,
                    feedSource = if (updatedQuote.isLiveFeed) "LIVE ECN L2" else "SIMULATED L2",
                    isLiveExchangeBook = updatedQuote.isLiveFeed
                )
            } else {
                state.orderBookSnapshot
            }

            val updatedObSnapshot = if (state.selectedSymbol == symbol && state.orderBlockSnapshot != null) {
                OrderBlockEngine.refreshLiveDistances(state.orderBlockSnapshot, livePrice).also {
                    refreshedObSnapshot = it
                }
            } else {
                state.orderBlockSnapshot
            }
            val updatedHtfSnapshots = if (state.selectedSymbol == symbol && state.htfObSnapshots.isNotEmpty()) {
                state.htfObSnapshots.mapValues { (_, snap) ->
                    OrderBlockEngine.refreshLiveDistances(snap, livePrice)
                }
            } else {
                state.htfObSnapshots
            }

            val updatedKeyLevels = if (state.selectedSymbol == symbol && state.keyLiquidityLevels != null) {
                MarketSessionEngine.refreshKeyLevelSweeps(state.keyLiquidityLevels, livePrice)
            } else {
                state.keyLiquidityLevels
            }

            state.copy(
                quotes = updatedQuotes,
                candles = updatedCandles,
                bids = if (state.selectedSymbol == symbol) updatedSnapshot.bids else state.bids,
                asks = if (state.selectedSymbol == symbol) updatedSnapshot.asks else state.asks,
                orderBookSnapshot = updatedSnapshot,
                orderBlockSnapshot = updatedObSnapshot,
                htfObSnapshots = updatedHtfSnapshots,
                keyLiquidityLevels = updatedKeyLevels
            )
        }
        recordLiveEquitySample()
        evaluateAutomatedTriggers(symbol, livePrice)
        evaluatePriceAlertsForSymbol(symbol, livePrice)
        refreshedObSnapshot?.let { evaluateSmcAlertsForSnapshot(symbol, it) }
    }

    private fun evaluateSmcAlertsForSnapshot(symbol: String, snapshot: OrderBlockSnapshot) {
        val prefs = _alertPrefs.value
        val spot = snapshot.currentPrice
        if (spot <= 0.0) return
        val now = System.currentTimeMillis()
        val decimals = snapshot.priceDecimals

        if (prefs.obRetestAlertsEnabled && snapshot.orderBlocks.isNotEmpty()) {
            val retestedOb = snapshot.orderBlocks.firstOrNull { ob ->
                ob.isActive &&
                    (ob.grade == OrderBlockGrade.A_PLUS || ob.grade == OrderBlockGrade.A) &&
                    if (ob.type == OrderBlockType.BULLISH) {
                        spot >= ob.zoneLow && spot <= ob.zoneHigh * 1.002
                    } else {
                        spot >= ob.zoneLow * 0.998 && spot <= ob.zoneHigh
                    }
            }
            if (retestedOb != null) {
                val key = "ob_${symbol}_${snapshot.timeframeLabel}_${retestedOb.id}"
                val lastAt = lastSmcAlertKeyMs[key] ?: 0L
                if (now - lastAt >= 15L * 60_000L) {
                    lastSmcAlertKeyMs[key] = now
                    val sideLabel = if (retestedOb.type == OrderBlockType.BULLISH) "Bullish" else "Bearish"
                    val title = "${retestedOb.grade.label} $sideLabel OB Retest • $symbol"
                    val detail = "${snapshot.timeframeLabel} @ ${formatPrice(spot, decimals)} inside ${formatPrice(retestedOb.zoneLow, decimals)}–${formatPrice(retestedOb.zoneHigh, decimals)} (${retestedOb.status.label})"
                    notificationManager?.notifySmcAlert(title = title, body = detail, isSweep = false)
                    appendAlertHistory(
                        type = AlertHistoryType.SMC_OB,
                        symbol = symbol,
                        title = title,
                        detail = detail
                    )
                    _uiState.update { it.copy(statusBanner = title) }
                }
            }
        }

        if (prefs.liquiditySweepAlertsEnabled && snapshot.liquidityPools.isNotEmpty() && snapshot.closedCandleCount > 0) {
            val recentSweep = snapshot.liquidityPools.firstOrNull { pool ->
                pool.swept &&
                    pool.sweptCandleIndex != null &&
                    pool.sweptCandleIndex >= snapshot.closedCandleCount - 3
            }
            if (recentSweep != null) {
                val key = "sweep_${symbol}_${snapshot.timeframeLabel}_${recentSweep.id}"
                val lastAt = lastSmcAlertKeyMs[key] ?: 0L
                if (now - lastAt >= 30L * 60_000L) {
                    lastSmcAlertKeyMs[key] = now
                    val title = "${recentSweep.type.shortLabel} Liquidity Sweep • $symbol"
                    val detail = "${snapshot.timeframeLabel} swept ${formatPrice(recentSweep.price, decimals)} (${recentSweep.touches}x touches) • Spot ${formatPrice(spot, decimals)}"
                    notificationManager?.notifySmcAlert(title = title, body = detail, isSweep = true)
                    appendAlertHistory(
                        type = AlertHistoryType.SMC_SWEEP,
                        symbol = symbol,
                        title = title,
                        detail = detail
                    )
                    _uiState.update { it.copy(statusBanner = title) }
                }
            }
        }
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

    private fun evaluateAllOpenTriggers() {
        val quotesMap = _uiState.value.quotes
        val activeSymbols = buildSet {
            ordersState.value.filter { it.status == "PENDING" }.forEach { add(it.symbol) }
            positionsState.value.filter { it.status == "OPEN" }.forEach { add(it.symbol) }
        }
        for (sym in activeSymbols) {
            val livePrice = quotesMap[sym]?.price ?: continue
            if (livePrice > 0.0) {
                evaluateAutomatedTriggers(sym, livePrice)
            }
        }
    }

    private fun evaluateAutomatedTriggers(symbol: String, livePrice: Double) {
        if (livePrice <= 0.0) return
        val now = System.currentTimeMillis()
        val prev = lastSymbolTriggerCheckMs[symbol] ?: 0L
        if (now - prev < 1_500L) return
        lastSymbolTriggerCheckMs[symbol] = now

        val spec = MarketCatalog.find(symbol)
        viewModelScope.launch {
            // 1. Auto-fill triggered PENDING LIMIT & STOP entry orders
            for (order in ordersState.value) {
                val triggerPrice = order.limitPrice ?: continue
                if (order.status != "PENDING" || order.symbol != symbol) continue
                val triggered = when (order.orderType) {
                    "STOP" -> (order.side == "BUY" && livePrice >= triggerPrice) ||
                        (order.side == "SELL" && livePrice <= triggerPrice)
                    else -> (order.side == "BUY" && livePrice <= triggerPrice) ||
                        (order.side == "SELL" && livePrice >= triggerPrice)
                }
                if (triggered) {
                    val lockKey = "ord_${order.id}"
                    if (inFlightTriggerIds.add(lockKey)) {
                        try {
                            firestoreRepo.fillPendingOrder(order, livePrice).onSuccess {
                                val priceStr = formatPrice(livePrice, spec.priceDecimals)
                                val msg = "${order.orderType} ${order.side} filled for ${order.symbol} @ $priceStr"
                                _uiState.update { it.copy(statusBanner = msg) }
                                val title = "${order.orderType} ${order.side} Filled • ${order.symbol}"
                                val body = "Executed qty ${String.format("%.4f", order.quantity)} @ $priceStr"
                                notificationManager?.notifyOrderExecution(title = title, body = body)
                                appendAlertHistory(
                                    type = AlertHistoryType.ORDER_FILL,
                                    symbol = order.symbol,
                                    title = title,
                                    detail = body
                                )
                            }
                        } finally {
                            inFlightTriggerIds.remove(lockKey)
                        }
                    }
                }
            }

            // 2. Trailing Stop Ratcheting + Automated Stop-Loss / Take-Profit exits
            for (pos in positionsState.value) {
                if (pos.status != "OPEN" || pos.symbol != symbol) continue

                var effectiveStopLoss = pos.stopLoss
                val trailPct = pos.trailingStopPct
                if (trailPct != null && trailPct > 0.0) {
                    val currentPeak = pos.peakPrice ?: pos.entryPrice
                    val isNewPeak = if (pos.side == "LONG") livePrice > currentPeak else livePrice < currentPeak
                    if (isNewPeak) {
                        val ratchetedSl = if (pos.side == "LONG") {
                            livePrice * (1.0 - trailPct / 100.0)
                        } else {
                            livePrice * (1.0 + trailPct / 100.0)
                        }
                        val tightensStop = effectiveStopLoss == null ||
                            (pos.side == "LONG" && ratchetedSl > effectiveStopLoss) ||
                            (pos.side == "SHORT" && ratchetedSl < effectiveStopLoss)
                        if (tightensStop) {
                            effectiveStopLoss = ratchetedSl
                            val trailLock = "trail_${pos.id}"
                            if (inFlightTriggerIds.add(trailLock)) {
                                try {
                                    firestoreRepo.syncTrailingStopWatermark(pos, livePrice, ratchetedSl)
                                } finally {
                                    inFlightTriggerIds.remove(trailLock)
                                }
                            }
                        }
                    }
                }

                val hitSl = effectiveStopLoss != null && (
                    (pos.side == "LONG" && livePrice <= effectiveStopLoss) ||
                        (pos.side == "SHORT" && livePrice >= effectiveStopLoss)
                    )
                val hitTp = pos.takeProfit != null && (
                    (pos.side == "LONG" && livePrice >= pos.takeProfit) ||
                        (pos.side == "SHORT" && livePrice <= pos.takeProfit)
                    )
                if (hitSl || hitTp) {
                    val reason = when {
                        hitTp -> "TAKE_PROFIT"
                        trailPct != null -> "TRAILING_STOP"
                        else -> "STOP_LOSS"
                    }
                    val lockKey = "pos_${pos.id}"
                    if (inFlightTriggerIds.add(lockKey)) {
                        try {
                            firestoreRepo.closePosition(pos, livePrice, closeReason = reason).onSuccess { pnl ->
                                val tag = when (reason) {
                                    "TAKE_PROFIT" -> "Take-Profit"
                                    "TRAILING_STOP" -> "Trailing Stop"
                                    else -> "Stop-Loss"
                                }
                                val pnlStr = RiskAnalyticsEngine.formatSignedCurrency(pnl)
                                val exitStr = formatPrice(livePrice, spec.priceDecimals)
                                _uiState.update {
                                    it.copy(
                                        statusBanner = "$tag triggered on ${pos.symbol}: $pnlStr"
                                    )
                                }
                                val title = "$tag Triggered • ${pos.symbol}"
                                val body = "${pos.side} closed @ $exitStr ($pnlStr net)"
                                notificationManager?.notifyOrderExecution(title = title, body = body)
                                appendAlertHistory(
                                    type = AlertHistoryType.ORDER_EXIT,
                                    symbol = pos.symbol,
                                    title = title,
                                    detail = body
                                )
                            }
                        } finally {
                            inFlightTriggerIds.remove(lockKey)
                        }
                    }
                }
            }
        }
    }

    private fun evaluateActiveBotSignals() {
        val activeBots = strategiesState.value.filter { it.active }
        if (activeBots.isEmpty()) return
        val now = System.currentTimeMillis()
        val lastRun = lastBotScanRunMs.get()
        if (now - lastRun < 30_000L) return
        if (!lastBotScanRunMs.compareAndSet(lastRun, now)) return

        viewModelScope.launch {
            for (bot in activeBots) {
                try {
                    val spec = MarketCatalog.find(bot.symbol)
                    val tf = Timeframe.fromLabel(bot.timeframe)
                    val candles = _candleCache.value[spec.symbol]?.takeIf { it.size >= 30 }
                        ?: marketRepo.fetchCandlesAndQuote(spec, tf).candles.also { fetched ->
                            _candleCache.update { it + (spec.symbol to fetched) }
                        }
                    val signalSide = backtestEngine.evaluateLatestEntrySignal(bot, candles) ?: continue
                    val orderSide = if (signalSide == "LONG") "BUY" else "SELL"
                    val cooldownKey = "${bot.id}_$orderSide"
                    val lastFired = lastBotAlertKeyMs[cooldownKey] ?: 0L
                    // 5-minute cooldown per bot + direction so alerts never spam
                    if (now - lastFired < 5 * 60_000L) continue
                    lastBotAlertKeyMs[cooldownKey] = now

                    val price = _uiState.value.quotes[spec.symbol]?.price?.takeIf { it > 0.0 }
                        ?: candles.lastOrNull()?.close ?: continue
                    val sl = if (orderSide == "BUY") {
                        price * (1.0 - bot.stopLossPct / 100.0)
                    } else {
                        price * (1.0 + bot.stopLossPct / 100.0)
                    }
                    val tp = if (orderSide == "BUY") {
                        price * (1.0 + bot.takeProfitPct / 100.0)
                    } else {
                        price * (1.0 - bot.takeProfitPct / 100.0)
                    }
                    val engineBadge = StrategyEngine.fromRaw(bot.engine).badge
                    val alert = BotSignalAlert(
                        id = "${bot.id}_$now",
                        strategyId = bot.id,
                        strategyName = bot.name,
                        engineBadge = engineBadge,
                        symbol = spec.symbol,
                        timeframe = bot.timeframe,
                        side = orderSide,
                        triggerPrice = price,
                        stopLoss = sl,
                        takeProfit = tp,
                        riskPerTradePct = bot.riskPerTradePct,
                        detectedAtMs = now
                    )
                    _pendingBotAlerts.update { existing ->
                        (listOf(alert) + existing.filterNot { it.strategyId == bot.id && it.side == orderSide }).take(8)
                    }
                    val priceStr = formatPrice(price, spec.priceDecimals)
                    _uiState.update {
                        it.copy(statusBanner = "Bot Alert: ${bot.name} → $orderSide ${spec.symbol} @ $priceStr (tap to confirm)")
                    }
                    val title = "Bot Signal • $orderSide ${spec.symbol}"
                    val body = "${bot.name} ($engineBadge) triggered @ $priceStr. Open QuantSignal to confirm."
                    notificationManager?.notifyBotSignal(title = title, body = body)
                    appendAlertHistory(
                        type = AlertHistoryType.BOT_SIGNAL,
                        symbol = spec.symbol,
                        title = title,
                        detail = body
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Bot alert eval skipped for ${bot.name}: ${e.message}")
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
        source: String = "MANUAL",
        trailingStopPct: Double? = null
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
                source = source,
                trailingStopPct = trailingStopPct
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

    fun updatePositionProtection(
        position: Position,
        stopLoss: Double?,
        takeProfit: Double?,
        trailingStopPct: Double?
    ) {
        val markPrice = _uiState.value.quotes[position.symbol]?.price ?: position.entryPrice
        viewModelScope.launch {
            firestoreRepo.updatePositionProtection(
                position = position,
                stopLoss = stopLoss,
                takeProfit = takeProfit,
                trailingStopPct = trailingStopPct,
                currentMarkPrice = markPrice
            ).onSuccess {
                _uiState.update {
                    it.copy(statusBanner = "Updated SL/TP protection for ${position.symbol}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Failed to update SL/TP")
                }
            }
        }
    }

    fun updatePendingOrder(
        order: TradeOrder,
        newLimitPrice: Double,
        newQuantity: Double,
        newStopLoss: Double?,
        newTakeProfit: Double?
    ) {
        viewModelScope.launch {
            firestoreRepo.updatePendingOrder(
                order = order,
                newLimitPrice = newLimitPrice,
                newQuantity = newQuantity,
                newStopLoss = newStopLoss,
                newTakeProfit = newTakeProfit
            ).onSuccess {
                _uiState.update {
                    it.copy(statusBanner = "Updated ${order.orderType} ${order.side} order on ${order.symbol}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Failed to update pending order")
                }
            }
        }
    }

    fun closeOpenPosition(position: Position) {
        val livePrice = _uiState.value.quotes[position.symbol]?.price ?: position.entryPrice
        viewModelScope.launch {
            firestoreRepo.closePosition(position, livePrice, closeReason = "MANUAL").onSuccess { pnl ->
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

    fun movePositionToBreakeven(position: Position) {
        val markPrice = _uiState.value.quotes[position.symbol]?.price ?: position.entryPrice
        val isLong = position.side == "LONG"
        val inProfit = if (isLong) markPrice > position.entryPrice else markPrice < position.entryPrice
        if (!inProfit) {
            _uiState.update {
                it.copy(
                    errorMessage = "${position.side} must be in profit to move SL to Breakeven"
                )
            }
            return
        }
        val spec = MarketCatalog.find(position.symbol)
        viewModelScope.launch {
            firestoreRepo.updatePositionProtection(
                position = position,
                stopLoss = position.entryPrice,
                takeProfit = position.takeProfit,
                trailingStopPct = null,
                currentMarkPrice = markPrice
            ).onSuccess {
                val msg = "SL moved to Breakeven @ ${formatPrice(position.entryPrice, spec.priceDecimals)} (${position.symbol})"
                _uiState.update { it.copy(statusBanner = msg) }
                appendAlertHistory(
                    type = AlertHistoryType.ORDER_EXIT,
                    symbol = position.symbol,
                    title = "Breakeven Locked • ${position.symbol}",
                    detail = msg
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Failed to move SL to Breakeven")
                }
            }
        }
    }

    fun partialClosePosition(position: Position, fraction: Double) {
        val livePrice = _uiState.value.quotes[position.symbol]?.price ?: position.entryPrice
        val pctLabel = "${(fraction * 100.0).toInt()}%"
        viewModelScope.launch {
            firestoreRepo.partialClosePosition(position, fraction, livePrice).onSuccess { pnl ->
                val title = "Closed $pctLabel of ${position.symbol}: ${RiskAnalyticsEngine.formatSignedCurrency(pnl)}"
                _uiState.update { it.copy(statusBanner = title) }
                notificationManager?.notifyOrderExecution(
                    title = "Partial Close ($pctLabel) • ${position.symbol}",
                    body = "Realized ${RiskAnalyticsEngine.formatSignedCurrency(pnl)} • Remaining size active"
                )
                appendAlertHistory(
                    type = AlertHistoryType.ORDER_EXIT,
                    symbol = position.symbol,
                    title = "Partial Close ($pctLabel) • ${position.symbol}",
                    detail = "Realized ${RiskAnalyticsEngine.formatSignedCurrency(pnl)}"
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Failed to partially close position")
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
