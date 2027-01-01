package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrackChanges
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
import androidx.compose.material3.TextButton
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
import com.example.data.formatTimeLabel
import com.example.engine.MarketRegime
import com.example.engine.MarketRegimeEngine
import com.example.model.NewsImpactLevel
import com.example.model.ScannerProgress
import com.example.model.SignalScanRecord
import com.example.model.Timeframe
import com.example.ui.TerminalUiState
import com.example.ui.components.ForexFactoryCalendarSheet
import com.example.ui.components.SignalResultGraphicalCard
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

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    TRENDING("Trending"),
    RANGING("Ranging"),
    QUALIFIED_90("90%+ Pass"),
    BUY_ONLY("BUY"),
    SELL_ONLY("SELL")
}

@Composable
fun SignalsScannerScreen(
    uiState: TerminalUiState,
    scannerProgress: ScannerProgress,
    activeScanResult: SignalScanRecord?,
    latestScanBatch: List<SignalScanRecord>,
    signalHistory: List<SignalScanRecord>,
    onScanAllPairs: (List<Timeframe>) -> Unit,
    onScanCurrentSymbol: (String, List<Timeframe>) -> Unit,
    onSelectScanResult: (SignalScanRecord) -> Unit,
    onDeleteHistoryScan: (String) -> Unit,
    onExecuteSignalOrder: (SignalScanRecord) -> Unit,
    onRefreshNews: () -> Unit = {}
) {
    var selectedTfFilter by remember { mutableStateOf<Timeframe?>(null) }
    var historyFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showFfCalendarSheet by remember { mutableStateOf(false) }

    val targetTimeframes = remember(selectedTfFilter) {
        if (selectedTfFilter == null) Timeframe.signalTimeframes else listOf(selectedTfFilter!!)
    }

    val activeRegimeSnapshot = remember(uiState.candles) {
        MarketRegimeEngine.detectFromCandles(uiState.candles)
    }

    val filteredHistory = remember(signalHistory, historyFilter) {
        when (historyFilter) {
            HistoryFilter.ALL -> signalHistory
            HistoryFilter.TRENDING -> signalHistory.filter { MarketRegimeEngine.classifyFromScanRecord(it) == MarketRegime.TRENDING }
            HistoryFilter.RANGING -> signalHistory.filter { MarketRegimeEngine.classifyFromScanRecord(it) == MarketRegime.RANGING }
            HistoryFilter.QUALIFIED_90 -> signalHistory.filter { it.qualified90Pct }
            HistoryFilter.BUY_ONLY -> signalHistory.filter { it.signal == "BUY" }
            HistoryFilter.SELL_ONLY -> signalHistory.filter { it.signal == "SELL" }
        }
    }

    val importantNews = remember(uiState.economicEvents) {
        uiState.economicEvents.filter {
            it.impact == NewsImpactLevel.HIGH || it.impact == NewsImpactLevel.MEDIUM
        }.take(12)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Clean 7-Repo Multi-Timeframe Scanner Control Card
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TrackChanges,
                            contentDescription = null,
                            tint = SignalEmerald,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "11-Repo Signal Scanner",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "1m–1d • AI-Trader • Trading-Bot • xtechnical • ML-Forex • Time Machine • Forex Factory",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedTfFilter == null,
                            onClick = { selectedTfFilter = null },
                            label = { Text("All (1m–1d)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalEmerald.copy(alpha = 0.18f),
                                selectedLabelColor = SignalEmerald
                            ),
                            modifier = Modifier.testTag("scanner_tf_all")
                        )
                        Timeframe.signalTimeframes.forEach { tf ->
                            FilterChip(
                                selected = selectedTfFilter == tf,
                                onClick = { selectedTfFilter = tf },
                                label = { Text(tf.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SignalCyan.copy(alpha = 0.18f),
                                    selectedLabelColor = SignalCyan
                                ),
                                modifier = Modifier.testTag("scanner_tf_${tf.label}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onScanAllPairs(targetTimeframes) },
                            enabled = !scannerProgress.scanning,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalEmerald,
                                contentColor = ObsidianVoid
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.35f)
                                .height(48.dp)
                                .testTag("scan_all_pairs_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (scannerProgress.scanning) "Scanning..." else "Scan All Pairs",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = { onScanCurrentSymbol(uiState.selectedSymbol, targetTimeframes) },
                            enabled = !scannerProgress.scanning,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("scan_current_pair_button")
                        ) {
                            Text(text = uiState.selectedSymbol, color = SignalCyan, maxLines = 1)
                        }
                    }

                    if (scannerProgress.scanning) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val frac = if (scannerProgress.totalCount > 0) {
                                scannerProgress.completedCount.toFloat() / scannerProgress.totalCount.toFloat()
                            } else 0f
                            LinearProgressIndicator(
                                progress = { frac.coerceIn(0f, 1f) },
                                color = SignalEmerald,
                                trackColor = ObsidianSurface,
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                            Text(
                                text = "${scannerProgress.completedCount} / ${scannerProgress.totalCount} • ${scannerProgress.currentLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalCyan
                            )
                        }
                    }
                }
            }
        }

        // 2. Forex Factory Live Economic News Impact Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            imageVector = Icons.Filled.Newspaper,
                            contentDescription = null,
                            tint = QuantGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Forex Factory News Impact",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { showFfCalendarSheet = true },
                            modifier = Modifier.testTag("signals_open_ff_calendar_button")
                        ) {
                            Text("Calendar", color = QuantGold)
                        }
                        IconButton(onClick = onRefreshNews) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh Forex Factory calendar",
                                tint = SignalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (importantNews.isEmpty()) {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.newsFeedStatus,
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
                        items(importantNews) { ev ->
                            val impColor = if (ev.impact == NewsImpactLevel.HIGH) BearishCrimson else QuantGold
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, impColor.copy(alpha = 0.45f)),
                                modifier = Modifier.width(210.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = impColor.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "${ev.currency} • ${ev.impact.label}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = impColor,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = ev.formattedTime,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }
                                    Text(
                                        text = ev.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    if (ev.forecast.isNotBlank() || ev.previous.isNotBlank()) {
                                        Text(
                                            text = "Fcst ${ev.forecast.ifBlank { "-" }} • Prev ${ev.previous.ifBlank { "-" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SignalCyan,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Featured Graphical Result Card
        val displayedRecord = activeScanResult ?: signalHistory.firstOrNull()
        if (displayedRecord != null) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                    Text("Signal & Backtest Result", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            item {
                if (activeRegimeSnapshot != null) {
                    val regColor = when (activeRegimeSnapshot.regime) {
                        MarketRegime.TRENDING -> SignalEmerald
                        MarketRegime.RANGING -> QuantGold
                        MarketRegime.TRANSITION -> SignalCyan
                    }
                    Surface(
                        color = ObsidianCard,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, regColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .testTag("signals_live_regime_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${uiState.selectedSymbol} (${uiState.selectedTimeframe.label}) • ${activeRegimeSnapshot.regime.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = regColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "ADX ${String.format(Locale.US, "%.0f", activeRegimeSnapshot.adx)} • ER ${String.format(Locale.US, "%.2f", activeRegimeSnapshot.efficiencyRatio)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = TextMuted
                                )
                            }
                            Text(
                                text = "${activeRegimeSnapshot.favoredEnginesHint} — ${activeRegimeSnapshot.summary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                SignalResultGraphicalCard(
                    record = displayedRecord,
                    regime = if (displayedRecord.symbol == uiState.selectedSymbol && displayedRecord.timeframe == uiState.selectedTimeframe.label) {
                        activeRegimeSnapshot?.regime
                    } else null,
                    onExecutePaperSignal = onExecuteSignalOrder
                )
            }
        } else {
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Ready to Scan Currency & Crypto Pairs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Tap 'Scan All Pairs' to backtest 1m, 5m, 10m, and 15m candles across all pairs with 11 quantitative repo skills, ML Forex forecasting, Time Machine odds, and live Forex Factory news risk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 4. Latest Scan Matrix Quick Switcher
        if (latestScanBatch.size > 1) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Latest Scan Matrix (${latestScanBatch.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(latestScanBatch) { rec ->
                            val isSelected = rec == displayedRecord
                            val sigColor = when (rec.signal) {
                                "BUY" -> SignalEmerald
                                "SELL" -> BearishCrimson
                                else -> QuantGold
                            }
                            Surface(
                                color = if (isSelected) ObsidianCard else ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) sigColor else ObsidianBorder
                                ),
                                modifier = Modifier
                                    .clickable { onSelectScanResult(rec) }
                                    .testTag("batch_chip_${rec.symbol}_${rec.timeframe}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(rec.symbol, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text(rec.timeframe, style = MaterialTheme.typography.labelSmall, color = SignalCyan)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(rec.signal, style = MaterialTheme.typography.labelSmall, color = sigColor, fontWeight = FontWeight.Bold)
                                        Text("${String.format(Locale.US, "%.1f", rec.backtestAccuracyPct)}%", style = MaterialTheme.typography.labelSmall, color = if (rec.qualified90Pct) SignalEmerald else TextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Saved History List
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = QuantGold, modifier = Modifier.size(18.dp))
                    Text("Saved History (${signalHistory.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryFilter.entries.forEach { hf ->
                        FilterChip(
                            selected = historyFilter == hf,
                            onClick = { historyFilter = hf },
                            label = { Text(hf.label) }
                        )
                    }
                }
            }
        }

        if (filteredHistory.isEmpty()) {
            item {
                Text(
                    text = "No saved signals match this filter yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(filteredHistory, key = { it.id.ifBlank { "${it.symbol}_${it.timeframe}_${it.createdAt?.seconds ?: 0L}" } }) { rec ->
                val spec = MarketCatalog.find(rec.symbol)
                val sigColor = when (rec.signal) {
                    "BUY" -> SignalEmerald
                    "SELL" -> BearishCrimson
                    else -> QuantGold
                }
                val isSelected = displayedRecord?.id?.isNotBlank() == true && displayedRecord.id == rec.id

                Surface(
                    color = if (isSelected) ObsidianCard else ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) SignalCyan else ObsidianBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectScanResult(rec) }
                        .testTag("history_scan_row_${rec.symbol}_${rec.timeframe}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(rec.symbol, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Surface(color = ObsidianCard, shape = RoundedCornerShape(6.dp)) {
                                    Text(rec.timeframe, style = MaterialTheme.typography.labelSmall, color = SignalCyan, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                                Surface(color = sigColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                    Text(rec.signal, style = MaterialTheme.typography.labelSmall, color = sigColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                }
                                val rowRegime = MarketRegimeEngine.classifyFromScanRecord(rec)
                                val rowRegColor = when (rowRegime) {
                                    MarketRegime.TRENDING -> SignalEmerald
                                    MarketRegime.RANGING -> QuantGold
                                    MarketRegime.TRANSITION -> SignalCyan
                                }
                                Surface(color = rowRegColor.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                    Text(rowRegime.shortLabel, style = MaterialTheme.typography.labelSmall, color = rowRegColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                                if (rec.qualified90Pct) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = "90% Qualified", tint = SignalEmerald, modifier = Modifier.size(14.dp))
                                }
                            }
                            val tsMs = rec.createdAt?.toDate()?.time
                            val timeStr = if (tsMs != null) formatTimeLabel(tsMs) else "Saved"
                            Text(
                                text = "Win ${String.format(Locale.US, "%.1f", rec.backtestAccuracyPct)}% • TM ${String.format(Locale.US, "%.0f", rec.timeMachineWinProbPct)}% • ML ${String.format(Locale.US, "%.0f", rec.mlForecastUpPct)}% • FF ${rec.newsImpactLevel} • $timeStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (rec.id.isNotBlank()) {
                            IconButton(
                                onClick = { onDeleteHistoryScan(rec.id) },
                                modifier = Modifier.size(48.dp).testTag("delete_scan_${rec.id}")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete scan history", tint = TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFfCalendarSheet) {
        ForexFactoryCalendarSheet(
            events = uiState.economicEvents,
            feedStatus = uiState.newsFeedStatus,
            activeSpec = MarketCatalog.find(uiState.selectedSymbol),
            onRefresh = onRefreshNews,
            onDismiss = { showFfCalendarSheet = false }
        )
    }
}
