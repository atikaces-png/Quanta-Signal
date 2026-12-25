package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DealingRangeZone
import com.example.model.LiquidityPool
import com.example.model.LiquidityPoolType
import com.example.model.OrderBlockGrade
import com.example.model.OrderBlockScanHit
import com.example.model.OrderBlockSnapshot
import com.example.model.OrderBlockStatus
import com.example.model.OrderBlockType
import com.example.model.OrderBlockZone
import com.example.model.Timeframe
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted
import java.util.Locale
import kotlin.math.abs

private enum class ObTabFilter(val label: String) {
    ALL("All"),
    BULLISH("Bullish OB"),
    BEARISH("Bearish OB"),
    LIQUIDITY("Liquidity")
}

private enum class ObScannerDirFilter(val label: String) {
    ALL("ALL"),
    BULL("BULL"),
    BEAR("BEAR")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrderBlockLiquidityCard(
    snapshot: OrderBlockSnapshot?,
    htfSnapshots: Map<Timeframe, OrderBlockSnapshot> = emptyMap(),
    isHtfLoading: Boolean = false,
    scannerResults: List<OrderBlockScanHit>,
    isScanning: Boolean,
    scanProgress: String = "",
    selectedTimeframeLabel: String,
    priceDecimals: Int,
    onScanUniverse: (scanAllTimeframes: Boolean) -> Unit,
    onScanCurrentPairAllTfs: () -> Unit = {},
    onSelectTimeframe: (Timeframe) -> Unit = {},
    onTradeZone: (zone: OrderBlockZone, targetTakeProfit: Double?) -> Unit,
    onAlertZone: (zone: OrderBlockZone) -> Unit,
    onSelectScannedPair: (symbol: String, timeframeLabel: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(ObTabFilter.ALL) }
    var scannerExpanded by remember { mutableStateOf(false) }
    var scannerDir by remember { mutableStateOf(ObScannerDirFilter.ALL) }
    var scanAllTimeframes by remember { mutableStateOf(true) }

    val bias = snapshot?.marketBias ?: "RANGE"
    val biasColor = when (bias) {
        "BULLISH" -> SignalEmerald
        "BEARISH" -> BearishCrimson
        else -> QuantGold
    }

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("order_block_liquidity_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Header: Title, Bias, Non-Repainting Pill, Universe Scan Trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = null,
                            tint = SignalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Order Block & Liquidity",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                lineHeight = 20.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ObPill(text = bias, color = biasColor)
                        ObPill(text = "CLOSED-BAR", color = SignalCyan)
                        val fvgCount = snapshot?.fairValueGaps?.count { !it.filled } ?: 0
                        if (fvgCount > 0) {
                            ObPill(text = "$fvgCount FVG", color = QuantGold)
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        scannerExpanded = true
                        onScanUniverse(scanAllTimeframes)
                    },
                    enabled = !isScanning,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = SignalCyan.copy(alpha = 0.08f),
                        contentColor = SignalCyan
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ob_scan_universe_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            color = SignalCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Radar,
                            contentDescription = "Scan universe for Order Blocks",
                            tint = SignalCyan,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (isScanning) "Scanning" else if (scanAllTimeframes) "Scan 1m–1d" else "Scan TF",
                        color = SignalCyan,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 1b. Higher-Timeframe (1H & 4H) OB Bias Confluence Strip
            HtfBiasStrip(
                htfSnapshots = htfSnapshots,
                isLoading = isHtfLoading,
                activeBias = bias,
                onSelectTimeframe = onSelectTimeframe
            )

            // 2. Dealing Range Bar (Discount / Equilibrium / Premium)
            if (snapshot != null && snapshot.rangeHigh > snapshot.rangeLow) {
                DealingRangeBar(snapshot = snapshot, priceDecimals = priceDecimals)
            }

            // 3. Compact Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ObTabFilter.entries.forEach { tab ->
                    val count = when (tab) {
                        ObTabFilter.ALL -> (snapshot?.orderBlocks?.count { it.isActive } ?: 0) +
                            (snapshot?.liquidityPools?.size ?: 0)
                        ObTabFilter.BULLISH -> snapshot?.activeBullishObs?.size ?: 0
                        ObTabFilter.BEARISH -> snapshot?.activeBearishObs?.size ?: 0
                        ObTabFilter.LIQUIDITY -> snapshot?.liquidityPools?.size ?: 0
                    }
                    FilterChip(
                        selected = selectedFilter == tab,
                        onClick = { selectedFilter = tab },
                        label = {
                            Text(
                                text = "${tab.label} ($count)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = PlusJakartaFontFamily,
                                    fontWeight = if (selectedFilter == tab) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedFilter == tab,
                            borderColor = ObsidianBorder,
                            selectedBorderColor = SignalCyan.copy(alpha = 0.65f)
                        ),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ObsidianSurface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = SignalCyan.copy(alpha = 0.16f),
                            selectedLabelColor = SignalCyan
                        ),
                        modifier = Modifier.testTag("ob_filter_${tab.name.lowercase(Locale.US)}")
                    )
                }
            }

            // 4. Order Blocks List
            if (snapshot == null || (snapshot.orderBlocks.isEmpty() && snapshot.liquidityPools.isEmpty())) {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Analyzing closed candles for institutional Order Blocks, FVGs, and BSL/SSL liquidity pools...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                val obsToShow = when (selectedFilter) {
                    ObTabFilter.ALL -> snapshot.orderBlocks.filter { it.isActive }.take(4)
                    ObTabFilter.BULLISH -> snapshot.orderBlocks.filter { it.type == OrderBlockType.BULLISH }.take(5)
                    ObTabFilter.BEARISH -> snapshot.orderBlocks.filter { it.type == OrderBlockType.BEARISH }.take(5)
                    ObTabFilter.LIQUIDITY -> emptyList()
                }
                val poolsToShow = when (selectedFilter) {
                    ObTabFilter.ALL -> snapshot.liquidityPools.take(4)
                    ObTabFilter.LIQUIDITY -> snapshot.liquidityPools
                    else -> emptyList()
                }

                if (selectedFilter != ObTabFilter.LIQUIDITY) {
                    if (obsToShow.isEmpty()) {
                        Text(
                            text = "No matching Order Blocks on closed $selectedTimeframeLabel candles yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            obsToShow.forEach { ob ->
                                val suggestedTp = if (ob.type == OrderBlockType.BULLISH) {
                                    snapshot.nearestBsl?.price ?: snapshot.rangeHigh.takeIf { it > ob.suggestedEntry }
                                } else {
                                    snapshot.nearestSsl?.price ?: snapshot.rangeLow.takeIf { it < ob.suggestedEntry }
                                }
                                OrderBlockRow(
                                    zone = ob,
                                    priceDecimals = priceDecimals,
                                    onTrade = { onTradeZone(ob, suggestedTp) },
                                    onAlert = { onAlertZone(ob) }
                                )
                            }
                        }
                    }
                }

                if (poolsToShow.isNotEmpty()) {
                    if (selectedFilter == ObTabFilter.ALL && obsToShow.isNotEmpty()) {
                        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f))
                    }
                    Text(
                        text = "LIQUIDITY POOLS (BSL / SSL)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            letterSpacing = 0.6.sp
                        ),
                        color = TextMuted
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        poolsToShow.forEach { pool ->
                            LiquidityPoolRow(pool = pool, priceDecimals = priceDecimals)
                        }
                    }
                }
            }

            // 5. Recent Structure Break Strip (BOS / CHoCH)
            val recentBreaks = snapshot?.structureBreaks?.takeLast(3)?.reversed().orEmpty()
            if (recentBreaks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STRUCTURE:",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = TextMuted
                    )
                    recentBreaks.forEach { br ->
                        val isBull = br.type.name.contains("BULL")
                        ObPill(
                            text = "${br.type.label} ${formatPrice(br.price, priceDecimals)}",
                            color = if (isBull) SignalEmerald else BearishCrimson
                        )
                    }
                }
            }

            // 6. Collapsible Live Multi-Pair / 1m–1d OB Scanner Rankings
            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { scannerExpanded = !scannerExpanded }
                    .testTag("ob_scanner_toggle_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.TrendingUp,
                        contentDescription = null,
                        tint = QuantGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Live OB Scanner (${scannerResults.size} setups)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = if (scannerExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (scannerExpanded) "Collapse scanner" else "Expand scanner",
                    tint = TextMuted
                )
            }

            AnimatedVisibility(visible = scannerExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Timeframe Scope + Direction Filters
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = scanAllTimeframes,
                            onClick = { scanAllTimeframes = true },
                            label = { Text("1m→1d", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalCyan.copy(alpha = 0.18f),
                                selectedLabelColor = SignalCyan
                            ),
                            modifier = Modifier.testTag("ob_scope_all_tfs")
                        )
                        FilterChip(
                            selected = !scanAllTimeframes,
                            onClick = { scanAllTimeframes = false },
                            label = { Text(selectedTimeframeLabel.uppercase(Locale.US), style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalCyan.copy(alpha = 0.18f),
                                selectedLabelColor = SignalCyan
                            ),
                            modifier = Modifier.testTag("ob_scope_active_tf")
                        )
                        ObScannerDirFilter.entries.forEach { f ->
                            FilterChip(
                                selected = scannerDir == f,
                                onClick = { scannerDir = f },
                                label = { Text(f.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = QuantGold.copy(alpha = 0.18f),
                                    selectedLabelColor = QuantGold
                                )
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onScanCurrentPairAllTfs,
                        enabled = !isScanning,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = QuantGold.copy(alpha = 0.08f),
                            contentColor = QuantGold
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("ob_scan_pair_all_tfs_button")
                    ) {
                        Text(
                            text = if (isScanning && scanProgress.isNotBlank()) scanProgress else "Scan Active Pair (1m → 1d Candles)",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = QuantGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val filteredHits = remember(scannerResults, scannerDir) {
                        when (scannerDir) {
                            ObScannerDirFilter.ALL -> scannerResults
                            ObScannerDirFilter.BULL -> scannerResults.filter { it.topOrderBlock.type == OrderBlockType.BULLISH }
                            ObScannerDirFilter.BEAR -> scannerResults.filter { it.topOrderBlock.type == OrderBlockType.BEARISH }
                        }
                    }

                    if (filteredHits.isEmpty()) {
                        Text(
                            text = if (isScanning) {
                                scanProgress.ifBlank { "Scanning live candles from 1m to 1d..." }
                            } else {
                                "Tap Scan 1m–1d to rank active institutional Order Blocks across Crypto & Forex pairs."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            filteredHits.take(12).forEach { hit ->
                                ScannerHitRow(
                                    hit = hit,
                                    onClick = { onSelectScannedPair(hit.symbol, hit.timeframeLabel) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HtfBiasStrip(
    htfSnapshots: Map<Timeframe, OrderBlockSnapshot>,
    isLoading: Boolean,
    activeBias: String,
    onSelectTimeframe: (Timeframe) -> Unit
) {
    val h1 = htfSnapshots[Timeframe.H1]
    val h4 = htfSnapshots[Timeframe.H4]
    val alignment = when {
        h1 == null || h4 == null -> if (isLoading) "SYNCING HTF..." else "HTF PENDING"
        h1.marketBias == "BULLISH" && h4.marketBias == "BULLISH" && activeBias == "BULLISH" -> "MTF BULL ALIGNED"
        h1.marketBias == "BEARISH" && h4.marketBias == "BEARISH" && activeBias == "BEARISH" -> "MTF BEAR ALIGNED"
        h1.marketBias == "BULLISH" && h4.marketBias == "BULLISH" -> "HTF BULLISH"
        h1.marketBias == "BEARISH" && h4.marketBias == "BEARISH" -> "HTF BEARISH"
        else -> "MIXED HTF"
    }
    val alignColor = when {
        alignment.contains("BULL") -> SignalEmerald
        alignment.contains("BEAR") -> BearishCrimson
        alignment.contains("MIXED") -> QuantGold
        else -> TextMuted
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("htf_ob_bias_strip")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HTF OB BIAS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        letterSpacing = 0.5.sp
                    ),
                    color = TextMuted
                )
                ObPill(text = alignment, color = alignColor)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Timeframe.htfBiasTimeframes.forEach { tf ->
                    val snap = htfSnapshots[tf]
                    val b = snap?.marketBias ?: if (isLoading) "..." else "--"
                    val bColor = when (b) {
                        "BULLISH" -> SignalEmerald
                        "BEARISH" -> BearishCrimson
                        "RANGE" -> QuantGold
                        else -> TextMuted
                    }
                    val nearestOb = when (b) {
                        "BULLISH" -> snap?.nearestBullishOb
                        "BEARISH" -> snap?.nearestBearishOb
                        else -> snap?.nearestBullishOb ?: snap?.nearestBearishOb
                    }
                    Surface(
                        color = ObsidianCard,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, bColor.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { onSelectTimeframe(tf) }
                            .testTag("htf_bias_${tf.label}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tf.label.uppercase(Locale.US),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = b,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = bColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Text(
                                text = if (snap != null) {
                                    val zoneShort = when (snap.priceZone) {
                                        DealingRangeZone.DISCOUNT -> "DISC"
                                        DealingRangeZone.PREMIUM -> "PREM"
                                        DealingRangeZone.EQUILIBRIUM -> "EQ"
                                    }
                                    val obTag = nearestOb?.let { "${it.grade.label} ${String.format(Locale.US, "%+.1f", it.distancePct)}%" } ?: "No OB"
                                    "$zoneShort ${snap.rangePositionPct.toInt()}% • $obTag"
                                } else {
                                    if (isLoading) "Loading..." else "Tap to load"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                    fontSize = 10.5.sp
                                ),
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DealingRangeBar(
    snapshot: OrderBlockSnapshot,
    priceDecimals: Int
) {
    val posFrac = (snapshot.rangePositionPct / 100.0).toFloat().coerceIn(0f, 1f)
    val zoneColor = when (snapshot.priceZone) {
        DealingRangeZone.DISCOUNT -> SignalEmerald
        DealingRangeZone.PREMIUM -> BearishCrimson
        DealingRangeZone.EQUILIBRIUM -> QuantGold
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "DISCOUNT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 0.5.sp
                        ),
                        color = SignalEmerald,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = formatPrice(snapshot.rangeLow, priceDecimals),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = SignalEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ObPill(
                        text = "${snapshot.priceZone.label} ${snapshot.rangePositionPct.toInt()}%",
                        color = zoneColor
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        text = "PREMIUM",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            letterSpacing = 0.5.sp
                        ),
                        color = BearishCrimson,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = formatPrice(snapshot.rangeHigh, priceDecimals),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = BearishCrimson,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ObsidianCard)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(7.dp)
                        .background(SignalEmerald.copy(alpha = 0.28f))
                        .align(Alignment.CenterStart)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(7.dp)
                        .background(BearishCrimson.copy(alpha = 0.28f))
                        .align(Alignment.CenterEnd)
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    if (posFrac > 0.01f) {
                        Spacer(modifier = Modifier.weight(posFrac))
                    }
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(7.dp)
                            .background(zoneColor, RoundedCornerShape(2.dp))
                    )
                    if (posFrac < 0.99f) {
                        Spacer(modifier = Modifier.weight((1f - posFrac).coerceAtLeast(0.01f)))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EQ 50%: ${formatPrice(snapshot.equilibriumPrice, priceDecimals)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontSize = 10.5.sp
                    ),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Spot: ${formatPrice(snapshot.currentPrice, priceDecimals)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderBlockRow(
    zone: OrderBlockZone,
    priceDecimals: Int,
    onTrade: () -> Unit,
    onAlert: () -> Unit
) {
    val isBull = zone.type == OrderBlockType.BULLISH
    val accent = when {
        zone.status == OrderBlockStatus.BREAKER -> QuantGold
        isBull -> SignalEmerald
        else -> BearishCrimson
    }
    val gradeColor = when (zone.grade) {
        OrderBlockGrade.A_PLUS -> SignalEmerald
        OrderBlockGrade.A -> SignalCyan
        OrderBlockGrade.B -> QuantGold
        OrderBlockGrade.C -> TextMuted
    }
    val statusColor = when (zone.status) {
        OrderBlockStatus.UNMITIGATED -> SignalEmerald
        OrderBlockStatus.TESTED -> SignalCyan
        OrderBlockStatus.BREAKER -> QuantGold
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ObPill(text = zone.type.shortLabel, color = accent)
                    ObPill(text = "${zone.grade.label} • ${zone.scorePct}%", color = gradeColor)
                    ObPill(text = zone.status.label, color = statusColor)
                }
                Text(
                    text = "${String.format(Locale.US, "%+.2f", zone.distancePct)}%",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = accent,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "${formatPrice(zone.zoneLow, priceDecimals)} – ${formatPrice(zone.zoneHigh, priceDecimals)}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (zone.hasFvgConfluence) {
                        ObPill(text = "FVG", color = QuantGold)
                    }
                    if (zone.brokeStructure) {
                        ObPill(text = "BOS", color = SignalCyan)
                    }
                    ObPill(
                        text = "VOL ${String.format(Locale.US, "%.1f", zone.volumeRatio)}x",
                        color = TextMuted
                    )
                    ObPill(
                        text = "SL ${formatPrice(zone.suggestedStopLoss, priceDecimals)}",
                        color = BearishCrimson
                    )
                }
            }

            if (zone.isActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onTrade,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = accent.copy(alpha = 0.12f),
                            contentColor = accent
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("ob_trade_${zone.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TrendingUp,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Trade Zone",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Surface(
                        color = QuantGold.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.45f))
                    ) {
                        IconButton(
                            onClick = onAlert,
                            modifier = Modifier.testTag("ob_alert_${zone.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsNone,
                                contentDescription = "Set alert at Order Block edge",
                                tint = QuantGold,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidityPoolRow(
    pool: LiquidityPool,
    priceDecimals: Int
) {
    val isBsl = pool.type == LiquidityPoolType.BSL
    val accent = when {
        pool.swept -> QuantGold
        isBsl -> BearishCrimson
        else -> SignalEmerald
    }
    val tag = if (pool.touches >= 2) {
        "${pool.touches}× ${if (isBsl) "EQH" else "EQL"}"
    } else {
        pool.type.shortLabel
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = formatPrice(pool.price, priceDecimals),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ObPill(text = pool.type.shortLabel, color = accent)
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${String.format(Locale.US, "%+.2f", pool.distancePct)}%",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (pool.swept) QuantGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                ObPill(
                    text = if (pool.swept) "SWEPT" else "ACTIVE",
                    color = if (pool.swept) QuantGold else SignalCyan
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannerHitRow(
    hit: OrderBlockScanHit,
    onClick: () -> Unit
) {
    val ob = hit.topOrderBlock
    val isBull = ob.type == OrderBlockType.BULLISH
    val accent = if (isBull) SignalEmerald else BearishCrimson

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag("ob_scan_hit_${hit.symbol}_${hit.timeframeLabel}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = hit.symbol,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    ObPill(text = ob.type.shortLabel, color = accent)
                    ObPill(text = "${ob.grade.label} ${ob.scorePct}%", color = SignalCyan)
                }
                Text(
                    text = "Entry ${formatPrice(ob.suggestedEntry, hit.priceDecimals)} • ${ob.status.label} • ${hit.openFvgCount} FVG",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontSize = 10.5.sp
                    ),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${String.format(Locale.US, "%.2f", abs(ob.distancePct))}%",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = accent,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = hit.timeframeLabel.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = TextMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun ObPill(
    text: String,
    color: Color
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                letterSpacing = 0.3.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
        )
    }
}
