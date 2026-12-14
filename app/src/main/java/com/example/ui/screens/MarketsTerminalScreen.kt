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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MarketCatalog
import com.example.engine.RiskAnalyticsEngine
import com.example.model.AssetClass
import com.example.model.MarketQuote
import com.example.model.NewsImpactLevel
import com.example.model.PortfolioRiskMetrics
import com.example.model.Timeframe
import com.example.ui.TerminalUiState
import com.example.ui.components.InteractiveCandlestickChart
import com.example.ui.components.OrderTicketSheet
import com.example.ui.components.formatPrice
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.TextMuted
import java.util.Locale

@Composable
fun MarketsTerminalScreen(
    uiState: TerminalUiState,
    riskMetrics: PortfolioRiskMetrics,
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
        takeProfit: Double?
    ) -> Unit,
    onOpenAiAgents: () -> Unit,
    onOpenSignals: () -> Unit = {}
) {
    var orderSheetSide by remember { mutableStateOf<String?>(null) }
    var showOrderBook by remember { mutableStateOf(false) }

    val filteredSpecs = remember(uiState.selectedAssetFilter) {
        if (uiState.selectedAssetFilter == null) MarketCatalog.instruments
        else MarketCatalog.instruments.filter { it.assetClass == uiState.selectedAssetFilter }
    }
    val selectedSpec = MarketCatalog.find(uiState.selectedSymbol)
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
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            val netPnl = riskMetrics.unrealizedPnlUsd + riskMetrics.realizedPnlUsd
                            Text(
                                text = RiskAnalyticsEngine.formatSignedCurrency(netPnl),
                                style = MaterialTheme.typography.labelMedium,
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
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (activeQuote.isLiveFeed) "LIVE • ${activeQuote.latencyMs}ms" else activeQuote.feedSource,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeQuote.isLiveFeed) SignalEmerald else QuantGold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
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

        // 2. Asset Category Chips + Scrollable Pair Watchlist
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedAssetFilter == null,
                        onClick = { onSelectAssetFilter(null) },
                        label = { Text("All") }
                    )
                    AssetClass.entries.forEach { ac ->
                        FilterChip(
                            selected = uiState.selectedAssetFilter == ac,
                            onClick = { onSelectAssetFilter(ac) },
                            label = { Text(ac.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalEmerald.copy(alpha = 0.18f),
                                selectedLabelColor = SignalEmerald
                            )
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(filteredSpecs, key = { it.symbol }) { spec ->
                        val quote = uiState.quotes[spec.symbol]
                        val isSelected = spec.symbol == uiState.selectedSymbol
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
                                .clickable { onSelectInstrument(spec.symbol, uiState.selectedTimeframe) }
                                .testTag("ticker_card_${spec.symbol}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = spec.symbol,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (quote != null && quote.price > 0) formatPrice(quote.price, spec.priceDecimals) else "--",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${if (pct >= 0) "+" else ""}${String.format(Locale.US, "%.2f", pct)}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = pctColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Spot Price & Quick Timeframes (1m, 5m, 10m, 15m, 1h...)
        item {
            val isUp = activeQuote.change24hPct >= 0.0
            val trendColor = if (isUp) SignalEmerald else BearishCrimson
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = activeQuote.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (activeQuote.price > 0.0) formatPrice(activeQuote.price, activeQuote.priceDecimals) else "Loading...",
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Surface(
                        color = trendColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                                style = MaterialTheme.typography.labelLarge,
                                color = trendColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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
                    Spacer(modifier = Modifier.width(6.dp))
                    FilterChip(selected = uiState.showEmaOverlay, onClick = onToggleEma, label = { Text("EMA") })
                    FilterChip(selected = uiState.showBollingerOverlay, onClick = onToggleBollinger, label = { Text("BB") })
                    FilterChip(selected = uiState.showVolumeOverlay, onClick = onToggleVolume, label = { Text("VOL") })
                }
            }
        }

        // 4. Candlestick Chart with BUY/SELL Markers, Move Back/Forward & Zoom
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
                instrumentKey = "${uiState.selectedSymbol}_${uiState.selectedTimeframe.name}"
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = sigColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = summary?.let { "${it.signal} ${it.confluenceCount}/11" } ?: "ANALYZING",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = sigColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                            if (summary != null) {
                                Text(
                                    text = "Win ${String.format(Locale.US, "%.0f", summary.backtestAccuracyPct)}% • TM ${String.format(Locale.US, "%.0f", summary.timeMachineWinProbPct)}% • ML ${String.format(Locale.US, "%.0f", summary.mlForecastUpPct)}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SignalCyan
                                )
                            }
                        }
                        Surface(
                            color = newsColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Newspaper,
                                    contentDescription = null,
                                    tint = newsColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "FF ${pairNews.impactLevel.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = newsColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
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
                                .height(42.dp)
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
                                .height(42.dp)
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

        // 6. Clean Instant Trade Execution Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { orderSheetSide = "BUY" },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalEmerald,
                        contentColor = ObsidianVoid
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("buy_long_button")
                ) {
                    Text("BUY / LONG", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { orderSheetSide = "SELL" },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BearishCrimson,
                        contentColor = ObsidianVoid
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("sell_short_button")
                ) {
                    Text("SELL / SHORT", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 7. Collapsible Order Book Depth (clean by default)
        item {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showOrderBook = !showOrderBook },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Order Book Depth", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Spread ${activeQuote.spreadBps} bps",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Icon(
                            imageVector = if (showOrderBook) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle order book",
                            tint = SignalCyan
                        )
                    }

                    AnimatedVisibility(visible = showOrderBook) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("BIDS", style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                                val maxBidCum = uiState.bids.maxOfOrNull { it.cumulative }?.coerceAtLeast(0.001) ?: 1.0
                                uiState.bids.forEach { lvl ->
                                    Column {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(formatPrice(lvl.price, activeQuote.priceDecimals), style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                                            Text(String.format(Locale.US, "%.2f", lvl.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        LinearProgressIndicator(
                                            progress = { (lvl.cumulative / maxBidCum).toFloat().coerceIn(0f, 1f) },
                                            color = SignalEmerald.copy(alpha = 0.45f),
                                            trackColor = ObsidianCard,
                                            modifier = Modifier.fillMaxWidth().height(3.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("ASKS", style = MaterialTheme.typography.labelSmall, color = BearishCrimson)
                                val maxAskCum = uiState.asks.maxOfOrNull { it.cumulative }?.coerceAtLeast(0.001) ?: 1.0
                                uiState.asks.forEach { lvl ->
                                    Column {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(formatPrice(lvl.price, activeQuote.priceDecimals), style = MaterialTheme.typography.labelSmall, color = BearishCrimson)
                                            Text(String.format(Locale.US, "%.2f", lvl.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        LinearProgressIndicator(
                                            progress = { (lvl.cumulative / maxAskCum).toFloat().coerceIn(0f, 1f) },
                                            color = BearishCrimson.copy(alpha = 0.45f),
                                            trackColor = ObsidianCard,
                                            modifier = Modifier.fillMaxWidth().height(3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    val activeSheetSide = orderSheetSide
    if (activeSheetSide != null && activeQuote.price > 0.0) {
        OrderTicketSheet(
            quote = activeQuote,
            initialSide = activeSheetSide,
            cashBalance = riskMetrics.cashBalanceUsd,
            onDismiss = { orderSheetSide = null },
            onSubmitOrder = { side, orderType, qty, limitPrice, lev, sl, tp ->
                onSubmitOrder(activeQuote.symbol, side, orderType, qty, limitPrice, lev, sl, tp)
                orderSheetSide = null
            }
        )
    }
}
