package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.AiTradingRepository
import com.example.data.MarketDataRepository
import com.example.data.TradingFirestoreRepository
import com.example.engine.QuantBacktestEngine
import com.example.firebase.configureAppCheck
import com.example.notifications.AlertsRepository
import com.example.notifications.TradeNotificationManager
import com.example.ui.TradingViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.AboutAppDialog
import com.example.ui.screens.AiAndBotsScreen
import com.example.ui.screens.MarketsTerminalScreen
import com.example.ui.screens.RiskPortfolioScreen
import com.example.ui.screens.SignalsScannerScreen
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.QuantSignalTheme
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TextMuted
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mandatory App Check wiring with launch intent before setContent / ViewModels
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            QuantSignalTheme {
                AppNavigation()
            }
        }
    }
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private enum class TerminalTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TERMINAL("terminal", "Trade", Icons.Filled.CandlestickChart, Icons.Outlined.CandlestickChart),
    SIGNALS("signals", "Signals", Icons.Filled.TrackChanges, Icons.Outlined.TrackChanges),
    AI_BOTS("ai_bots", "AI & Bots", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    RISK("risk", "Portfolio", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet)
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            QuantSignalTerminalShell(currentUserId = user.uid)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuantSignalTerminalShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: TradingViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val marketRepo = MarketDataRepository()
                TradingViewModel(
                    firestoreRepo = TradingFirestoreRepository(db),
                    marketRepo = marketRepo,
                    aiRepo = AiTradingRepository(),
                    backtestEngine = QuantBacktestEngine(marketRepo),
                    currentUserId = currentUserId,
                    notificationManager = TradeNotificationManager(app),
                    alertsRepository = AlertsRepository(app)
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val account by viewModel.accountState.collectAsStateWithLifecycle()
    val positions by viewModel.positionsState.collectAsStateWithLifecycle()
    val orders by viewModel.ordersState.collectAsStateWithLifecycle()
    val strategies by viewModel.strategiesState.collectAsStateWithLifecycle()
    val backtests by viewModel.backtestsState.collectAsStateWithLifecycle()
    val riskMetrics by viewModel.riskMetricsState.collectAsStateWithLifecycle()
    val agentReportState by viewModel.agentReportState.collectAsStateWithLifecycle()
    val aiStrategyDraftState by viewModel.aiStrategyDraftState.collectAsStateWithLifecycle()
    val copilotState by viewModel.copilotState.collectAsStateWithLifecycle()
    val signalHistory by viewModel.signalScansState.collectAsStateWithLifecycle()
    val scannerProgress by viewModel.scannerProgress.collectAsStateWithLifecycle()
    val activeScanResult by viewModel.activeScanResult.collectAsStateWithLifecycle()
    val latestScanBatch by viewModel.latestScanBatch.collectAsStateWithLifecycle()
    val alertPrefs by viewModel.alertPrefs.collectAsStateWithLifecycle()
    val pendingBotAlerts by viewModel.pendingBotAlerts.collectAsStateWithLifecycle()
    val priceAlerts by viewModel.priceAlerts.collectAsStateWithLifecycle()
    val alertHistory by viewModel.alertHistory.collectAsStateWithLifecycle()
    val favoriteSymbols by viewModel.favoriteSymbols.collectAsStateWithLifecycle()
    val guardrailSettings by viewModel.guardrailSettings.collectAsStateWithLifecycle()
    val dailyGuardrailStatus by viewModel.dailyGuardrailStatus.collectAsStateWithLifecycle()

    var showAboutDialog by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TerminalTab.TERMINAL.route

    val navigateToTab: (TerminalTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = ObsidianVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianVoid,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "QUANTSIGNAL",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = SignalEmerald.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "PAPER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SignalEmerald,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        val openCount = positions.count { it.status == "OPEN" }
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Text(
                                text = "$openCount OPEN",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (openCount > 0) SignalEmerald else TextMuted,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        IconButton(
                            onClick = { showAboutDialog = true },
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(48.dp)
                                .testTag("top_about_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = stringResource(R.string.about_app_cd),
                                tint = TextMuted
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp
                    ) {
                        TerminalTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SignalEmerald,
                                    selectedTextColor = SignalEmerald,
                                    indicatorColor = SignalEmerald.copy(alpha = 0.14f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        TerminalTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SignalEmerald,
                                    selectedTextColor = SignalEmerald,
                                    indicatorColor = SignalEmerald.copy(alpha = 0.14f),
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val activeBanner = uiState.errorMessage ?: uiState.statusBanner
                    val isErrorBanner = uiState.errorMessage != null
                    if (activeBanner != null) {
                        Surface(
                            color = if (isErrorBanner) MaterialTheme.colorScheme.errorContainer else SignalEmerald.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isErrorBanner) BearishCrimson else SignalEmerald.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = activeBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isErrorBanner) MaterialTheme.colorScheme.onErrorContainer else SignalEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                val topBotAlert = pendingBotAlerts.firstOrNull()
                                if (!isErrorBanner && topBotAlert != null && activeBanner.startsWith("Bot Alert:")) {
                                    TextButton(
                                        onClick = { viewModel.confirmBotSignalAlert(topBotAlert) },
                                        modifier = Modifier.testTag("banner_confirm_bot_alert")
                                    ) {
                                        Text(
                                            text = "Confirm",
                                            color = SignalEmerald,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = viewModel::clearBanner,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Dismiss notification",
                                        tint = if (isErrorBanner) MaterialTheme.colorScheme.onErrorContainer else SignalEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = TerminalTab.TERMINAL.route,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(TerminalTab.TERMINAL.route) {
                                MarketsTerminalScreen(
                                    uiState = uiState,
                                    riskMetrics = riskMetrics,
                                    positions = positions,
                                    orders = orders,
                                    onSelectAssetFilter = viewModel::setAssetFilter,
                                    onSelectInstrument = viewModel::selectInstrument,
                                    onToggleEma = viewModel::toggleEmaOverlay,
                                    onToggleBollinger = viewModel::toggleBollingerOverlay,
                                    onToggleVolume = viewModel::toggleVolumeOverlay,
                                    onRefreshMarket = viewModel::refreshAllQuotes,
                                    onSubmitOrder = { sym, side, type, qty, limit, lev, sl, tp, trailPct ->
                                        viewModel.submitPaperOrder(
                                            symbol = sym,
                                            side = side,
                                            orderType = type,
                                            quantity = qty,
                                            limitPrice = limit,
                                            leverage = lev,
                                            stopLoss = sl,
                                            takeProfit = tp,
                                            trailingStopPct = trailPct
                                        )
                                    },
                                    onUpdatePositionProtection = viewModel::updatePositionProtection,
                                    onUpdatePendingOrder = viewModel::updatePendingOrder,
                                    onClosePosition = viewModel::closeOpenPosition,
                                    onMoveToBreakeven = viewModel::movePositionToBreakeven,
                                    onPartialClose = viewModel::partialClosePosition,
                                    onCancelOrder = viewModel::cancelOrder,
                                    onOpenAiAgents = { navigateToTab(TerminalTab.AI_BOTS) },
                                    onOpenSignals = { navigateToTab(TerminalTab.SIGNALS) },
                                    onRefreshOrderBook = viewModel::refreshOrderBookNow,
                                    favoriteSymbols = favoriteSymbols,
                                    onToggleFavorite = viewModel::toggleFavoriteSymbol,
                                    priceAlerts = priceAlerts,
                                    onCreatePriceAlert = viewModel::addPriceAlert,
                                    onToggleOrderBlocks = viewModel::toggleOrderBlocksOverlay,
                                    onToggleFvg = viewModel::toggleFvgOverlay,
                                    onToggleLiquidity = viewModel::toggleLiquidityOverlay,
                                    onToggleEquilibrium = viewModel::toggleEquilibriumOverlay,
                                    onToggleSignals = viewModel::toggleSignalsOverlay,
                                    onToggleKillzones = viewModel::toggleKillzonesOverlay,
                                    onToggleAsianRange = viewModel::toggleAsianRangeOverlay,
                                    onToggleKeyLevels = viewModel::toggleKeyLevelsOverlay,
                                    onOpenRiskTab = { navigateToTab(TerminalTab.RISK) },
                                    guardrailStatus = dailyGuardrailStatus,
                                    onRefreshNews = { viewModel.refreshForexFactoryNews(forceRefresh = true) },
                                    onScanOrderBlocks = { allTfs -> viewModel.scanOrderBlocksUniverse(scanAllTimeframes = allTfs) },
                                    onScanOrderBlocksActivePairAllTfs = viewModel::scanOrderBlocksCurrentPairAllTimeframes,
                                    defaultRiskPct = account.defaultRiskPerTradePct
                                )
                            }
                            composable(TerminalTab.SIGNALS.route) {
                                SignalsScannerScreen(
                                    uiState = uiState,
                                    scannerProgress = scannerProgress,
                                    activeScanResult = activeScanResult,
                                    latestScanBatch = latestScanBatch,
                                    signalHistory = signalHistory,
                                    onScanAllPairs = { tfs -> viewModel.scanAllCurrencyPairs(timeframes = tfs) },
                                    onScanCurrentSymbol = { sym, tfs -> viewModel.scanSinglePair(sym, tfs) },
                                    onSelectScanResult = viewModel::selectHistoryScan,
                                    onDeleteHistoryScan = viewModel::deleteHistoryScan,
                                    onExecuteSignalOrder = viewModel::executeSignalOrder,
                                    onRefreshNews = { viewModel.refreshForexFactoryNews(forceRefresh = true) }
                                )
                            }
                            composable(TerminalTab.AI_BOTS.route) {
                                AiAndBotsScreen(
                                    uiState = uiState,
                                    agentReportState = agentReportState,
                                    copilotState = copilotState,
                                    strategies = strategies,
                                    backtests = backtests,
                                    aiStrategyDraftState = aiStrategyDraftState,
                                    onRunMultiAgentAnalysis = viewModel::runMultiAgentAnalysis,
                                    onExecuteAiSignal = viewModel::executeAiAgentSignal,
                                    onAskCopilot = viewModel::askQuantCopilot,
                                    onSynthesizeStrategy = viewModel::generateStrategyFromNaturalLanguage,
                                    onSaveStrategy = viewModel::saveStrategy,
                                    onToggleBotActive = viewModel::toggleBotActive,
                                    onDeleteStrategy = viewModel::deleteBotStrategy,
                                    onRunBacktest = { strat -> viewModel.runBacktest(strat, saveToCloud = true) },
                                    pendingBotAlerts = pendingBotAlerts,
                                    onConfirmBotAlert = viewModel::confirmBotSignalAlert,
                                    onDismissBotAlert = viewModel::dismissBotSignalAlert
                                )
                            }
                            composable(TerminalTab.RISK.route) {
                                RiskPortfolioScreen(
                                    account = account,
                                    riskMetrics = riskMetrics,
                                    positions = positions,
                                    orders = orders,
                                    quotes = uiState.quotes,
                                    onClosePosition = viewModel::closeOpenPosition,
                                    onMoveToBreakeven = viewModel::movePositionToBreakeven,
                                    onPartialClose = viewModel::partialClosePosition,
                                    onCancelOrder = viewModel::cancelOrder,
                                    onUpdateRiskControls = viewModel::updateRiskControls,
                                    onResetAccount = viewModel::resetPaperPortfolio,
                                    onSignOut = {
                                        signOutUser(credentialManager, scope)
                                    },
                                    onUpdatePositionProtection = viewModel::updatePositionProtection,
                                    onUpdatePendingOrder = viewModel::updatePendingOrder,
                                    alertPrefs = alertPrefs,
                                    onToggleExecutionAlerts = viewModel::setExecutionAlertsEnabled,
                                    onToggleBotSignalAlerts = viewModel::setBotSignalAlertsEnabled,
                                    onToggleObRetestAlerts = viewModel::setObRetestAlertsEnabled,
                                    onToggleLiquiditySweepAlerts = viewModel::setLiquiditySweepAlertsEnabled,
                                    priceAlerts = priceAlerts,
                                    alertHistory = alertHistory,
                                    onCreatePriceAlert = viewModel::addPriceAlert,
                                    onTogglePriceAlert = viewModel::togglePriceAlert,
                                    onDeletePriceAlert = viewModel::deletePriceAlert,
                                    onClearAlertHistory = viewModel::clearAlertHistory,
                                    guardrailStatus = dailyGuardrailStatus,
                                    guardrailSettings = guardrailSettings,
                                    onUpdateGuardrailSettings = viewModel::updateGuardrailSettings
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAboutDialog) {
        AboutAppDialog(onDismiss = { showAboutDialog = false })
    }
}
