package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import com.example.data.MarketCatalog
import com.example.engine.MarketSessionEngine
import com.example.engine.RiskAnalyticsEngine
import com.example.model.AssetClass
import com.example.model.MarketQuote
import com.example.model.NewsImpactLevel
import com.example.model.OrderBlockType
import com.example.model.PortfolioRiskMetrics
import com.example.model.Position
import com.example.model.Timeframe
import com.example.model.TradeOrder
import com.example.notifications.PriceAlertCondition
import com.example.notifications.PriceAlertRule
import com.example.ui.TerminalUiState
import com.example.engine.DailyGuardrailStatus
import com.example.ui.components.CreatePriceAlertDialog
import com.example.ui.components.DailyGuardrailCompactBanner
import com.example.ui.components.EditPendingOrderDialog
import com.example.ui.components.EditPositionProtectionDialog
import com.example.ui.components.ForexFactoryCalendarSheet
import com.example.ui.components.InteractiveCandlestickChart
import com.example.ui.components.OrderBlockLiquidityCard
import com.example.ui.components.OrderBookDepthCard
import com.example.ui.components.OrderTicketSheet
import com.example.ui.components.PositionQuickActionsRow
import com.example.ui.components.SessionKillzoneSheet
import com.example.ui.components.formatPrice
import kotlinx.coroutines.delay
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.abs

@Composable
fun MarketsTerminalScreen(
    uiState: TerminalUiState,
    riskMetrics: PortfolioRiskMetrics,
    positions: List<Position> = emptyList(),
    orders: List<TradeOrder> = emptyList(),
    onSelectAssetFilter: (AssetClass?) -> Unit,
    onSelectInstrument: (String, Timeframe) -> Unit,
    onToggleEma: () -> Unit,
    onToggleBollinger: () -> Unit,
    onToggleVolume: () -> Unit,
    onRefreshMarket: () -> Unit,
    onSubmitOrder: (
        symbol: String,
        side: String,
        orderType: String,
        quantity: Double,
        limitPrice: Double?,
        leverage: Double,
        stopLoss: Double?,
        takeProfit: Double?,
        trailingStopPct: Double?
    ) -> Unit,
    onUpdatePositionProtection: (Position, Double?, Double?, Double?) -> Unit = { _, _, _, _ -> },
    onUpdatePendingOrder: (TradeOrder, Double, Double, Double?, Double?) -> Unit = { _, _, _, _, _ -> },
    onClosePosition: (Position) -> Unit = {},
    onMoveToBreakeven: (Position) -> Unit = {},
    onPartialClose: (Position, Double) -> Unit = { _, _ -> },
    onCancelOrder: (String) -> Unit = {},
    onOpenAiAgents: () -> Unit,
    onOpenSignals: () -> Unit = {},
    onRefreshOrderBook: () -> Unit = {},
    favoriteSymbols: Set<String> = emptySet(),
    onToggleFavorite: (String) -> Unit = {},
    priceAlerts: List<PriceAlertRule> = emptyList(),
    onCreatePriceAlert: (symbol: String, condition: PriceAlertCondition, targetPrice: Double, note: String) -> Unit = { _, _, _, _ -> },
    onToggleOrderBlocks: () -> Unit = {},
    onToggleFvg: () -> Unit = {},
    onToggleLiquidity: () -> Unit = {},
    onToggleEquilibrium: () -> Unit = {},
    onToggleSignals: () -> Unit = {},
    onToggleKillzones: () -> Unit = {},
    onToggleAsianRange: () -> Unit = {},
    onToggleKeyLevels: () -> Unit = {},
    onOpenRiskTab: () -> Unit = {},
    guardrailStatus: DailyGuardrailStatus? = null,
    onRefreshNews: () -> Unit = {},
    onScanOrderBlocks: (scanAllTimeframes: Boolean) -> Unit = {},
    onScanOrderBlocksActivePairAllTfs: () -> Unit = {},
    defaultRiskPct: Double = 1.0
) {
    var orderSheetPrefill by remember { mutableStateOf<OrderTicketPrefill?>(null) }
    var editingPosition by remember { mutableStateOf<Position?>(null) }
    var editingOrder by remember { mutableStateOf<TradeOrder?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var showPriceAlertDialog by remember { mutableStateOf(false) }
    var showLayersMenu by remember { mutableStateOf(false) }
    var showFfCalendarSheet by remember { mutableStateOf(false) }
    var showSessionSheet by remember { mutableStateOf(false) }
    var sessionClockTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            sessionClockTickMs = System.currentTimeMillis()
        }
    }
    val sessionStatus = remember(sessionClockTickMs) {
        MarketSessionEngine.evaluateNow(sessionClockTickMs)
    }

    val filteredSpecs = remember(uiState.selectedAssetFilter, favoritesOnly, favoriteSymbols, searchQuery) {
        val base = when {
            favoritesOnly -> MarketCatalog.instruments.filter { it.symbol in favoriteSymbols }
            uiState.selectedAssetFilter == null -> MarketCatalog.instruments
            else -> MarketCatalog.instruments.filter { it.assetClass == uiState.selectedAssetFilter }
        }
        val q = searchQuery.trim().lowercase(Locale.US)
        val matched = if (q.isEmpty()) base else base.filter {
            it.symbol.lowercase(Locale.US).contains(q) || it.displayName.lowercase(Locale.US).contains(q)
        }
        // Keep pinned favorites sorted ahead of non-favorites for rapid switching
        matched.sortedByDescending { it.symbol in favoriteSymbols }
    }
    val selectedSpec = MarketCatalog.find(uiState.selectedSymbol)
    val activePairAlertCount = remember(priceAlerts, selectedSpec.symbol) {
        priceAlerts.count { it.enabled && it.symbol == selectedSpec.symbol }
    }
    val isSelectedFavorite = selectedSpec.symbol in favoriteSymbols
    val activeQuote = uiState.quotes[selectedSpec.symbol] ?: MarketQuote(
        symbol = selectedSpec.symbol,
        displayName = selectedSpec.displayName,
        assetClass = selectedSpec.assetClass,
        price = uiState.candles.lastOrNull()?.close ?: 0.0,
        change24hPct = 0.0,
        high24h = 0.0,
        low24h = 0.0,
        volume24h = 0.0,
        spreadBps = selectedSpec.defaultSpreadBps,
        feedSource = "CONNECTING",
        isLiveFeed = false,
        latencyMs = 0L,
        lastUpdatedMs = System.currentTimeMillis(),
        priceDecimals = selectedSpec.priceDecimals
    )
    val symbolOpenPositions = remember(positions, activeQuote.symbol) {
        positions.filter { it.status == "OPEN" && it.symbol == activeQuote.symbol }
    }
    val symbolPendingOrders = remember(orders, activeQuote.symbol) {
        orders.filter { it.status == "PENDING" && it.symbol == activeQuote.symbol }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        // 1. Clean Top Portfolio & Live Feed Bar
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PAPER EQUITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "$${String.format(Locale.US, "%,.2f", riskMetrics.totalEquityUsd)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val netPnl = riskMetrics.unrealizedPnlUsd + riskMetrics.realizedPnlUsd
                            Text(
                                text = RiskAnalyticsEngine.formatSignedCurrency(netPnl),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (netPnl >= 0.0) SignalEmerald else BearishCrimson
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = if (activeQuote.isLiveFeed) SignalEmerald.copy(alpha = 0.14f) else QuantGold.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, (if (activeQuote.isLiveFeed) SignalEmerald else QuantGold).copy(alpha = 0.3f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(if (activeQuote.isLiveFeed) SignalEmerald else QuantGold, CircleShape)
                                )
                                Text(
                                    text = if (activeQuote.isLiveFeed) "LIVE • ${activeQuote.latencyMs}ms" else activeQuote.feedSource,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (activeQuote.isLiveFeed) SignalEmerald else QuantGold
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefreshMarket,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("refresh_market_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh live market feeds",
                                tint = SignalCyan
                            )
                        }
                    }
                }
            }
        }

        // 2. Pair Search + Pinned Favorites + Asset Category Chips + Scrollable Pair Watchlist
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = favoritesOnly,
                            onClick = { favoritesOnly = !favoritesOnly },
                            label = { Text("★ Pinned (${favoriteSymbols.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = QuantGold.copy(alpha = 0.18f),
                                selectedLabelColor = QuantGold
                            ),
                            modifier = Modifier.testTag("filter_favorites_chip")
                        )
                        FilterChip(
                            selected = !favoritesOnly && uiState.selectedAssetFilter == null,
                            onClick = {
                                favoritesOnly = false
                                onSelectAssetFilter(null)
                            },
                            label = { Text("All") }
                        )
                        AssetClass.entries.forEach { ac ->
                            FilterChip(
                                selected = !favoritesOnly && uiState.selectedAssetFilter == ac,
                                onClick = {
                                    favoritesOnly = false
                                    onSelectAssetFilter(ac)
                                },
                                label = { Text(ac.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SignalEmerald.copy(alpha = 0.18f),
                                    selectedLabelColor = SignalEmerald
                                )
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) searchQuery = ""
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_pair_search_button")
                    ) {
                        Icon(
                            imageVector = if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Search trading pairs",
                            tint = if (showSearchBar || searchQuery.isNotBlank()) SignalCyan else TextMuted
                        )
                    }
                }

                AnimatedVisibility(visible = showSearchBar) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search symbol or name (e.g. BTC, EUR, NVDA)...") },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = SignalCyan)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = TextMuted)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalCyan,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianCard,
                            unfocusedContainerColor = ObsidianCard
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pair_search_input")
                    )
                }

                if (filteredSpecs.isEmpty()) {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (favoritesOnly) "No pinned pairs yet. Tap the star icon next to any pair to pin it." else "No pairs match \"$searchQuery\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(filteredSpecs, key = { it.symbol }) { spec ->
                            val quote = uiState.quotes[spec.symbol]
                            val isSelected = spec.symbol == uiState.selectedSymbol
                            val isFav = spec.symbol in favoriteSymbols
                            val pct = quote?.change24hPct ?: 0.0
                            val pctColor = if (pct >= 0.0) SignalEmerald else BearishCrimson

                            Surface(
                                color = if (isSelected) ObsidianCard else ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) SignalEmerald else ObsidianBorder
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { onSelectInstrument(spec.symbol, uiState.selectedTimeframe) }
                                    .testTag("ticker_card_${spec.symbol}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (isFav) {
                                            Icon(
                                                imageVector = Icons.Filled.Star,
                                                contentDescription = "Pinned favorite",
                                                tint = QuantGold,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        Text(
                                            text = spec.symbol,
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = SpaceGroteskFontFamily),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = if (quote != null && quote.price > 0) formatPrice(quote.price, spec.priceDecimals) else "--",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${if (pct >= 0) "+" else ""}${String.format(Locale.US, "%.2f", pct)}%",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = pctColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Spot Price, Quick Actions (Pin Favorite & Set Price Alert) & Timeframes
        item {
            val isUp = activeQuote.change24hPct >= 0.0
            val trendColor = if (isUp) SignalEmerald else BearishCrimson
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeQuote.symbol} • ${activeQuote.displayName}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = PlusJakartaFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (activeQuote.price > 0.0) formatPrice(activeQuote.price, activeQuote.priceDecimals) else "Loading...",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onToggleFavorite(selectedSpec.symbol) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("toggle_favorite_button")
                            ) {
                                Icon(
                                    imageVector = if (isSelectedFavorite) Icons.Filled.Star else Icons.Filled.StarOutline,
                                    contentDescription = if (isSelectedFavorite) "Unpin favorite pair" else "Pin pair to favorites",
                                    tint = if (isSelectedFavorite) QuantGold else TextMuted
                                )
                            }
                            IconButton(
                                onClick = { showPriceAlertDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("open_price_alert_button")
                            ) {
                                Icon(
                                    imageVector = if (activePairAlertCount > 0) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsNone,
                                    contentDescription = "Set price alert for ${selectedSpec.symbol}",
                                    tint = if (activePairAlertCount > 0) QuantGold else SignalCyan
                                )
                            }
                        }
                        Surface(
                            color = trendColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isUp) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                                    contentDescription = null,
                                    tint = trendColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${if (isUp) "+" else ""}${String.format(Locale.US, "%.2f", activeQuote.change24hPct)}%",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = trendColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Timeframe.entries.forEach { tf ->
                            FilterChip(
                                selected = uiState.selectedTimeframe == tf,
                                onClick = { onSelectInstrument(uiState.selectedSymbol, tf) },
                                label = { Text(tf.label.uppercase()) }
                            )
                        }
                    }

                    val activeLayersCount = listOf(
                        uiState.showEmaOverlay,
                        uiState.showBollingerOverlay,
                        uiState.showVolumeOverlay,
                        uiState.showOrderBlocksOverlay,
                        uiState.showFvgOverlay,
                        uiState.showLiquidityOverlay,
                        uiState.showEquilibriumOverlay,
                        uiState.showSignalsOverlay,
                        uiState.showKillzonesOverlay,
                        uiState.showAsianRangeOverlay,
                        uiState.showKeyLevelsOverlay
                    ).count { it }

                    Box {
                        FilterChip(
                            selected = showLayersMenu || activeLayersCount > 0,
                            onClick = { showLayersMenu = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Layers,
                                    contentDescription = "Chart overlay layers",
                                    tint = SignalCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Layers ($activeLayersCount)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalCyan.copy(alpha = 0.16f),
                                selectedLabelColor = SignalCyan
                            ),
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .testTag("chart_layers_menu_button")
                        )

                        DropdownMenu(
                            expanded = showLayersMenu,
                            onDismissRequest = { showLayersMenu = false },
                            containerColor = ObsidianCard
                        ) {
                            val items = listOf(
                                Triple("Order Blocks (OB)", uiState.showOrderBlocksOverlay, onToggleOrderBlocks),
                                Triple("Fair Value Gaps (FVG)", uiState.showFvgOverlay, onToggleFvg),
                                Triple("BSL / SSL Liquidity", uiState.showLiquidityOverlay, onToggleLiquidity),
                                Triple("EQ 50% Midline", uiState.showEquilibriumOverlay, onToggleEquilibrium),
                                Triple("SMC Killzones (Sessions)", uiState.showKillzonesOverlay, onToggleKillzones),
                                Triple("Asian H/L Liquidity", uiState.showAsianRangeOverlay, onToggleAsianRange),
                                Triple("PDH / PDL & PWH / PWL", uiState.showKeyLevelsOverlay, onToggleKeyLevels),
                                Triple("BUY / SELL Signals", uiState.showSignalsOverlay, onToggleSignals),
                                Triple("EMA 9 / 21", uiState.showEmaOverlay, onToggleEma),
                                Triple("Bollinger Bands (20,2)", uiState.showBollingerOverlay, onToggleBollinger),
                                Triple("Volume Bars", uiState.showVolumeOverlay, onToggleVolume)
                            )
                            items.forEach { (title, enabled, toggle) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = title,
                                            color = if (enabled) MaterialTheme.colorScheme.onSurface else TextMuted,
                                            fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    },
                                    trailingIcon = {
                                        if (enabled) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Enabled",
                                                tint = SignalEmerald,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    onClick = toggle,
                                    modifier = Modifier.testTag("layer_toggle_${title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Candlestick Chart with BUY/SELL Markers, OB/FVG/Liquidity, SL/TP/Limit Overlays, Pan & Zoom
        item {
            InteractiveCandlestickChart(
                candles = uiState.candles,
                indicators = uiState.indicators,
                priceDecimals = activeQuote.priceDecimals,
                showEma = uiState.showEmaOverlay,
                showBollinger = uiState.showBollingerOverlay,
                showVolume = uiState.showVolumeOverlay,
                isLoading = uiState.isChartLoading,
                signalMarkers = uiState.signalMarkers,
                instrumentKey = "${uiState.selectedSymbol}_${uiState.selectedTimeframe.name}",
                activePositions = symbolOpenPositions,
                pendingOrders = symbolPendingOrders,
                showOrderBlocks = uiState.showOrderBlocksOverlay,
                showFvg = uiState.showFvgOverlay,
                showLiquidity = uiState.showLiquidityOverlay,
                showEquilibrium = uiState.showEquilibriumOverlay,
                showSignals = uiState.showSignalsOverlay,
                showKillzones = uiState.showKillzonesOverlay,
                showAsianRange = uiState.showAsianRangeOverlay,
                showKeyLevels = uiState.showKeyLevelsOverlay,
                keyLiquidityLevels = uiState.keyLiquidityLevels,
                timeframe = uiState.selectedTimeframe,
                orderBlockSnapshot = uiState.orderBlockSnapshot
            )
        }

        // 5. Unified Quick Decision Strip: 7-Skill Signal + Day-Trader Time Machine + Forex Factory News
        item {
            val summary = uiState.latestChartScanSummary
            val pairNews = uiState.activePairNews
            val sigColor = when (summary?.signal) {
                "BUY" -> SignalEmerald
                "SELL" -> BearishCrimson
                else -> QuantGold
            }
            val newsColor = when (pairNews.impactLevel) {
                NewsImpactLevel.HIGH -> BearishCrimson
                NewsImpactLevel.MEDIUM -> QuantGold
                NewsImpactLevel.LOW -> SignalCyan
                NewsImpactLevel.CALM -> SignalEmerald
            }

            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = sigColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = summary?.let { "${it.signal} ${it.confluenceCount}/11" } ?: "ANALYZING",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold
                                ),
                                color = sigColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showFfCalendarSheet = true }
                                .testTag("ff_news_calendar_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = newsColor.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, newsColor.copy(alpha = 0.42f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Newspaper,
                                        contentDescription = "Open Forex Factory calendar",
                                        tint = newsColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "FF ${pairNews.impactLevel.label}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = newsColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.ChevronRight,
                                        contentDescription = null,
                                        tint = newsColor.copy(alpha = 0.8f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Live SMC Session / Killzone Pill Row
                    val kzAccent = sessionStatus.activeSession?.accent ?: sessionStatus.nextSession.accent
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (sessionStatus.isKillzoneActive) kzAccent.copy(alpha = 0.55f) else ObsidianBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showSessionSheet = true }
                            .testTag("live_session_pill_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(
                                            if (sessionStatus.isKillzoneActive) kzAccent else TextMuted,
                                            CircleShape
                                        )
                                )
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = kzAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (sessionStatus.isKillzoneActive) {
                                        "${sessionStatus.activeSession!!.label} • ${sessionStatus.countdownLabel}"
                                    } else {
                                        "Next: ${sessionStatus.nextSession.shortLabel} ${sessionStatus.countdownLabel}"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (sessionStatus.isKillzoneActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = sessionStatus.utcTimeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 10.sp
                                    ),
                                    color = TextMuted,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Open killzone schedule",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    if (summary != null) {
                        Text(
                            text = "Win ${String.format(Locale.US, "%.0f", summary.backtestAccuracyPct)}% • TM ${String.format(Locale.US, "%.0f", summary.timeMachineWinProbPct)}% • ML ${String.format(Locale.US, "%.0f", summary.mlForecastUpPct)}%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Medium
                            ),
                            color = SignalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = pairNews.cautionNote + if (pairNews.headline.isNotBlank()) " — ${pairNews.headline}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenSignals,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.TrackChanges, contentDescription = null, tint = SignalEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("All Signals", color = SignalEmerald)
                        }
                        OutlinedButton(
                            onClick = onOpenAiAgents,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ask_ai_agents_shortcut")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("AI Agents", color = SignalCyan)
                        }
                    }
                }
            }
        }

        // 6. Daily Risk Guardrails Compact Banner + Instant Trade Execution Buttons
        if (guardrailStatus != null) {
            item {
                DailyGuardrailCompactBanner(
                    status = guardrailStatus,
                    onOpenRiskTab = onOpenRiskTab
                )
            }
        }
        item {
            val summary = uiState.latestChartScanSummary
            val (buyPct, sellPct) = remember(summary) {
                if (summary == null) {
                    null to null
                } else {
                    val votes = listOf(
                        summary.nautilusVote,
                        summary.freqtradeVote,
                        summary.jesseVote,
                        summary.qlibVote,
                        summary.backtestingPyVote,
                        summary.dayTraderVote,
                        summary.tradingAgentsVote,
                        summary.aiTraderVote,
                        summary.tradingBotVote,
                        summary.xTechnicalVote,
                        summary.mlForexVote
                    )
                    val buyVotes = votes.count { it == "BUY" }
                    val sellVotes = votes.count { it == "SELL" }
                    val total = buyVotes + sellVotes
                    val computedBuy = if (total > 0) {
                        ((buyVotes.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                    } else {
                        summary.mlForecastUpPct.toInt().coerceIn(0, 100)
                    }
                    computedBuy to (100 - computedBuy)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { orderSheetPrefill = OrderTicketPrefill(side = "BUY") },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalEmerald,
                        contentColor = ObsidianVoid
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("buy_long_button")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (buyPct != null) "BUY $buyPct%" else "BUY / LONG",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        if (buyPct != null) {
                            Text(
                                text = "LONG",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = ObsidianVoid.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
                Button(
                    onClick = { orderSheetPrefill = OrderTicketPrefill(side = "SELL") },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BearishCrimson,
                        contentColor = ObsidianVoid
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("sell_short_button")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (sellPct != null) "SELL $sellPct%" else "SELL / SHORT",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        if (sellPct != null) {
                            Text(
                                text = "SHORT",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = ObsidianVoid.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }
        }

        // 6b. Active Automated SL/TP & Pending Limit/Stop Orders for Current Symbol
        if (symbolOpenPositions.isNotEmpty() || symbolPendingOrders.isNotEmpty()) {
            item {
                val spot = activeQuote.price
                val dec = activeQuote.priceDecimals
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("terminal_automation_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = SignalCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Active Automation • ${activeQuote.symbol}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "${symbolOpenPositions.size} Pos • ${symbolPendingOrders.size} Orders",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }

                        symbolOpenPositions.forEach { pos ->
                            val mark = if (spot > 0.0) spot else pos.entryPrice
                            val pnl = pos.unrealizedPnl(mark)
                            val pnlColor = if (pnl >= 0.0) SignalEmerald else BearishCrimson
                            val sideColor = if (pos.side == "LONG") SignalEmerald else BearishCrimson

                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = sideColor.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "${pos.side} ${pos.leverage.toInt()}x",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = sideColor,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "Entry ${formatPrice(pos.entryPrice, dec)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = RiskAnalyticsEngine.formatSignedCurrency(pnl),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = pnlColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val slText = pos.stopLoss?.let {
                                            val distPct = ((it - mark) / mark.coerceAtLeast(1e-8)) * 100.0
                                            "SL ${formatPrice(it, dec)} (${String.format(Locale.US, "%+.1f", distPct)}%)"
                                        } ?: "SL Off"
                                        val tpText = pos.takeProfit?.let {
                                            val distPct = ((it - mark) / mark.coerceAtLeast(1e-8)) * 100.0
                                            "TP ${formatPrice(it, dec)} (${String.format(Locale.US, "%+.1f", distPct)}%)"
                                        } ?: "TP Off"

                                        AutomationBadge(
                                            text = slText,
                                            color = if (pos.stopLoss != null) BearishCrimson else TextMuted
                                        )
                                        AutomationBadge(
                                            text = tpText,
                                            color = if (pos.takeProfit != null) SignalEmerald else TextMuted
                                        )
                                        if (pos.trailingStopPct != null) {
                                            AutomationBadge(
                                                text = "Trail ${String.format(Locale.US, "%.1f", pos.trailingStopPct)}%",
                                                color = QuantGold
                                            )
                                        }
                                    }

                                    PositionQuickActionsRow(
                                        position = pos,
                                        markPrice = mark,
                                        tagPrefix = "terminal",
                                        onMoveToBreakeven = { onMoveToBreakeven(pos) },
                                        onPartialClose = { frac -> onPartialClose(pos, frac) }
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { editingPosition = pos },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.5f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("terminal_edit_sltp_${pos.id}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Edit SL/TP", color = SignalCyan)
                                        }
                                        OutlinedButton(
                                            onClick = { onClosePosition(pos) },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, BearishCrimson.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("terminal_close_pos_${pos.id}")
                                        ) {
                                            Icon(Icons.Filled.Close, contentDescription = null, tint = BearishCrimson, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Close", color = BearishCrimson)
                                        }
                                    }
                                }
                            }
                        }

                        if (symbolOpenPositions.isNotEmpty() && symbolPendingOrders.isNotEmpty()) {
                            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f))
                        }

                        symbolPendingOrders.forEach { ord ->
                            val trig = ord.limitPrice ?: spot
                            val distPct = if (spot > 0.0) abs(trig - spot) / spot * 100.0 else 0.0
                            val sideColor = if (ord.side == "BUY") SignalEmerald else BearishCrimson

                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = QuantGold.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "${ord.orderType} ${ord.side}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (ord.orderType == "LIMIT") SignalCyan else QuantGold,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "@ ${formatPrice(trig, dec)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = sideColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = "${String.format(Locale.US, "%.2f", distPct)}% away",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AutomationBadge(
                                            text = "Qty ${String.format(Locale.US, "%.4f", ord.quantity)}",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (ord.stopLoss != null) {
                                            AutomationBadge(
                                                text = "SL ${formatPrice(ord.stopLoss, dec)}",
                                                color = BearishCrimson
                                            )
                                        }
                                        if (ord.takeProfit != null) {
                                            AutomationBadge(
                                                text = "TP ${formatPrice(ord.takeProfit, dec)}",
                                                color = SignalEmerald
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { editingOrder = ord },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.55f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("terminal_modify_order_${ord.id}")
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, tint = QuantGold, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Modify Order", color = QuantGold)
                                        }
                                        TextButton(
                                            onClick = { onCancelOrder(ord.id) },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("terminal_cancel_order_${ord.id}")
                                        ) {
                                            Text("Cancel", color = BearishCrimson)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6c. Actual Order Block & Liquidity Engine (Non-Repainting Closed-Bar + HTF Bias + 1m–1d Scanner)
        item {
            OrderBlockLiquidityCard(
                snapshot = uiState.orderBlockSnapshot,
                htfSnapshots = uiState.htfObSnapshots,
                isHtfLoading = uiState.isHtfObLoading,
                scannerResults = uiState.obScannerResults,
                isScanning = uiState.isScanningOrderBlocks,
                scanProgress = uiState.obScanProgress,
                selectedTimeframeLabel = uiState.selectedTimeframe.label,
                priceDecimals = activeQuote.priceDecimals,
                onScanUniverse = onScanOrderBlocks,
                onScanCurrentPairAllTfs = onScanOrderBlocksActivePairAllTfs,
                onSelectTimeframe = { tf -> onSelectInstrument(uiState.selectedSymbol, tf) },
                onTradeZone = { zone, targetTp ->
                    val isBull = zone.type == OrderBlockType.BULLISH
                    val entry = zone.suggestedEntry
                    val sl = zone.suggestedStopLoss
                    val risk = abs(entry - sl).coerceAtLeast(entry * 0.002)
                    val tp = if (targetTp != null && ((isBull && targetTp > entry) || (!isBull && targetTp < entry))) {
                        targetTp
                    } else {
                        if (isBull) entry + risk * 2.0 else (entry - risk * 2.0).coerceAtLeast(1e-8)
                    }
                    orderSheetPrefill = OrderTicketPrefill(
                        side = if (isBull) "BUY" else "SELL",
                        orderType = "LIMIT",
                        limitPrice = entry,
                        stopLoss = sl,
                        takeProfit = tp
                    )
                },
                onAlertZone = { zone ->
                    val spot = activeQuote.price
                    val entry = zone.suggestedEntry
                    val cond = if (entry >= spot) PriceAlertCondition.ABOVE else PriceAlertCondition.BELOW
                    onCreatePriceAlert(
                        activeQuote.symbol,
                        cond,
                        entry,
                        "${zone.type.shortLabel} ${zone.grade.label} Entry"
                    )
                },
                onSelectScannedPair = { scannedSymbol, tfLabel ->
                    onSelectInstrument(scannedSymbol, Timeframe.fromLabel(tfLabel))
                }
            )
        }

        // 7. Real-Time Order Book Depth Visualization & Liquidity Map (Top Crypto & Forex Pairs)
        item {
            OrderBookDepthCard(
                snapshot = uiState.orderBookSnapshot,
                selectedSymbol = uiState.selectedSymbol,
                priceDecimals = activeQuote.priceDecimals,
                onSelectPair = { pairSymbol -> onSelectInstrument(pairSymbol, uiState.selectedTimeframe) },
                onRefreshDepth = onRefreshOrderBook
            )
        }
        }
    }

    val activePrefill = orderSheetPrefill
    if (activePrefill != null && activeQuote.price > 0.0) {
        val summary = uiState.latestChartScanSummary
        val (buyBiasPct, sellBiasPct) = remember(summary) {
            if (summary == null) {
                null to null
            } else {
                val votes = listOf(
                    summary.nautilusVote,
                    summary.freqtradeVote,
                    summary.jesseVote,
                    summary.qlibVote,
                    summary.backtestingPyVote,
                    summary.dayTraderVote,
                    summary.tradingAgentsVote,
                    summary.aiTraderVote,
                    summary.tradingBotVote,
                    summary.xTechnicalVote,
                    summary.mlForexVote
                )
                val buyVotes = votes.count { it == "BUY" }
                val sellVotes = votes.count { it == "SELL" }
                val total = buyVotes + sellVotes
                val computedBuy = if (total > 0) {
                    ((buyVotes.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                } else {
                    summary.mlForecastUpPct.toInt().coerceIn(0, 100)
                }
                computedBuy to (100 - computedBuy)
            }
        }
        OrderTicketSheet(
            quote = activeQuote,
            initialSide = activePrefill.side,
            cashBalance = riskMetrics.cashBalanceUsd,
            accountEquity = riskMetrics.totalEquityUsd,
            defaultRiskPct = defaultRiskPct,
            initialOrderType = activePrefill.orderType,
            initialLimitPrice = activePrefill.limitPrice,
            initialStopLoss = activePrefill.stopLoss,
            initialTakeProfit = activePrefill.takeProfit,
            buyBiasPct = buyBiasPct,
            sellBiasPct = sellBiasPct,
            guardrailStatus = guardrailStatus,
            onDismiss = { orderSheetPrefill = null },
            onSubmitOrder = { side, orderType, qty, limitPrice, lev, sl, tp, trailingStopPct ->
                onSubmitOrder(activeQuote.symbol, side, orderType, qty, limitPrice, lev, sl, tp, trailingStopPct)
                orderSheetPrefill = null
            }
        )
    }

    editingPosition?.let { pos ->
        val mark = uiState.quotes[pos.symbol]?.price ?: pos.entryPrice
        EditPositionProtectionDialog(
            position = pos,
            markPrice = mark,
            onDismiss = { editingPosition = null },
            onSave = { sl, tp, trail ->
                onUpdatePositionProtection(pos, sl, tp, trail)
                editingPosition = null
            }
        )
    }

    editingOrder?.let { ord ->
        val spot = uiState.quotes[ord.symbol]?.price ?: 0.0
        EditPendingOrderDialog(
            order = ord,
            spotPrice = spot,
            onDismiss = { editingOrder = null },
            onSave = { newLimit, newQty, newSl, newTp ->
                onUpdatePendingOrder(ord, newLimit, newQty, newSl, newTp)
                editingOrder = null
            }
        )
    }

    if (showPriceAlertDialog) {
        val spotMap = remember(uiState.quotes) {
            uiState.quotes.mapValues { it.value.price }
        }
        CreatePriceAlertDialog(
            initialSymbol = selectedSpec.symbol,
            spotPrices = spotMap,
            onDismiss = { showPriceAlertDialog = false },
            onCreate = { sym, cond, target, note ->
                onCreatePriceAlert(sym, cond, target, note)
                showPriceAlertDialog = false
            }
        )
    }

    if (showFfCalendarSheet) {
        ForexFactoryCalendarSheet(
            events = uiState.economicEvents,
            feedStatus = uiState.newsFeedStatus,
            activeSpec = selectedSpec,
            onRefresh = onRefreshNews,
            onDismiss = { showFfCalendarSheet = false }
        )
    }

    if (showSessionSheet) {
        SessionKillzoneSheet(
            sessionStatus = sessionStatus,
            showKillzonesOverlay = uiState.showKillzonesOverlay,
            onToggleKillzonesOverlay = onToggleKillzones,
            onDismiss = { showSessionSheet = false }
        )
    }
}

@Composable
private fun AutomationBadge(
    text: String,
    color: androidx.compose.ui.graphics.Color
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

private data class OrderTicketPrefill(
    val side: String,
    val orderType: String = "MARKET",
    val limitPrice: Double? = null,
    val stopLoss: Double? = null,
    val takeProfit: Double? = null
)
