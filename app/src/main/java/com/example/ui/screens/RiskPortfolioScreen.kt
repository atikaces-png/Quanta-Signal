package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.MarketCatalog
import com.example.data.TradeJournalEntry
import com.example.data.TradeJournalRepository
import com.example.engine.RiskAnalyticsEngine
import com.example.model.MarketQuote
import com.example.model.PaperAccount
import com.example.model.PortfolioRiskMetrics
import com.example.model.Position
import com.example.model.TradeOrder
import com.example.notifications.AlertHistoryItem
import com.example.notifications.AlertPreferences
import com.example.notifications.PriceAlertCondition
import com.example.notifications.PriceAlertRule
import com.example.ui.components.AboutDeveloperCard
import com.example.engine.DailyGuardrailSettings
import com.example.engine.DailyGuardrailStatus
import com.example.ui.components.CreatePriceAlertDialog
import com.example.ui.components.DailyGuardrailControlCard
import com.example.ui.components.EditPendingOrderDialog
import com.example.ui.components.EditPositionProtectionDialog
import com.example.ui.components.PositionQuickActionsRow
import com.example.ui.components.PriceAlertsAndHistorySection
import com.example.ui.components.TradeJournalEditDialog
import com.example.ui.components.TradeJournalTagStatsStrip
import com.example.ui.components.TradePerformanceCard
import com.example.ui.components.formatPrice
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
fun RiskPortfolioScreen(
    account: PaperAccount,
    riskMetrics: PortfolioRiskMetrics,
    positions: List<Position>,
    orders: List<TradeOrder>,
    quotes: Map<String, MarketQuote>,
    onClosePosition: (Position) -> Unit,
    onMoveToBreakeven: (Position) -> Unit = {},
    onPartialClose: (Position, Double) -> Unit = { _, _ -> },
    onCancelOrder: (String) -> Unit,
    onUpdateRiskControls: (maxDrawdownPct: Double, riskPerTradePct: Double, killSwitch: Boolean) -> Unit,
    onResetAccount: () -> Unit,
    onSignOut: () -> Unit,
    onUpdatePositionProtection: (Position, Double?, Double?, Double?) -> Unit = { _, _, _, _ -> },
    onUpdatePendingOrder: (TradeOrder, Double, Double, Double?, Double?) -> Unit = { _, _, _, _, _ -> },
    alertPrefs: AlertPreferences = AlertPreferences(),
    onToggleExecutionAlerts: (Boolean) -> Unit = {},
    onToggleBotSignalAlerts: (Boolean) -> Unit = {},
    onToggleObRetestAlerts: (Boolean) -> Unit = {},
    onToggleLiquiditySweepAlerts: (Boolean) -> Unit = {},
    priceAlerts: List<PriceAlertRule> = emptyList(),
    alertHistory: List<AlertHistoryItem> = emptyList(),
    onCreatePriceAlert: (symbol: String, condition: PriceAlertCondition, targetPrice: Double, note: String) -> Unit = { _, _, _, _ -> },
    onTogglePriceAlert: (String, Boolean) -> Unit = { _, _ -> },
    onDeletePriceAlert: (String) -> Unit = {},
    onClearAlertHistory: () -> Unit = {},
    guardrailStatus: DailyGuardrailStatus = DailyGuardrailStatus(),
    guardrailSettings: DailyGuardrailSettings = DailyGuardrailSettings(),
    onUpdateGuardrailSettings: (DailyGuardrailSettings) -> Unit = {}
) {
    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                NotificationManagerCompat.from(context).areNotificationsEnabled()
            }
        )
    }
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    var showResetDialog by remember { mutableStateOf(false) }
    var showCreateAlertDialog by remember { mutableStateOf(false) }
    var useConfidence99 by remember { mutableStateOf(false) }
    var showRiskParity by remember { mutableStateOf(false) }
    var editingPosition by remember { mutableStateOf<Position?>(null) }
    var editingOrder by remember { mutableStateOf<TradeOrder?>(null) }
    var maxDdSlider by remember(account.maxDailyDrawdownPct) { mutableDoubleStateOf(account.maxDailyDrawdownPct) }
    var riskTradeSlider by remember(account.defaultRiskPerTradePct) { mutableDoubleStateOf(account.defaultRiskPerTradePct) }

    val openPositions = remember(positions) { positions.filter { it.status == "OPEN" } }
    val pendingOrders = remember(orders) { orders.filter { it.status == "PENDING" } }
    val allClosedPositions = remember(positions) { positions.filter { it.status == "CLOSED" } }
    val closedPositions = remember(allClosedPositions) { allClosedPositions.take(20) }
    val journalRepo = remember(context) { TradeJournalRepository(context) }
    var journalEntries by remember { mutableStateOf(journalRepo.loadEntries()) }
    var journalingPosition by remember { mutableStateOf<Position?>(null) }
    val tagStats = remember(allClosedPositions, journalEntries) {
        TradeJournalRepository.computeTagStats(allClosedPositions, journalEntries)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Portfolio Equity & Margin Summary
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("TOTAL PAPER EQUITY", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text(
                                text = "$${String.format(Locale.US, "%,.2f", riskMetrics.totalEquityUsd)}",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        OutlinedButton(
                            onClick = { showResetDialog = true },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reset $100k")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RiskStatChip("CASH", "$${String.format(Locale.US, "%,.0f", riskMetrics.cashBalanceUsd)}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        RiskStatChip(
                            "UNREALIZED",
                            RiskAnalyticsEngine.formatSignedCurrency(riskMetrics.unrealizedPnlUsd),
                            if (riskMetrics.unrealizedPnlUsd >= 0) SignalEmerald else BearishCrimson,
                            Modifier.weight(1f)
                        )
                        RiskStatChip(
                            "REALIZED",
                            RiskAnalyticsEngine.formatSignedCurrency(riskMetrics.realizedPnlUsd),
                            if (riskMetrics.realizedPnlUsd >= 0) SignalEmerald else BearishCrimson,
                            Modifier.weight(1f)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Margin Utilization", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text(
                                "${String.format(Locale.US, "%.1f", riskMetrics.marginUtilizationPct)}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalCyan
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (riskMetrics.marginUtilizationPct / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = if (riskMetrics.marginUtilizationPct > 70.0) BearishCrimson else SignalCyan,
                            trackColor = ObsidianSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }

                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.65f))

                    // Quick Live Risk Summary Strip inside Portfolio Overview
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val sharpeColor = when {
                            riskMetrics.portfolioSharpe >= 1.5 -> SignalEmerald
                            riskMetrics.portfolioSharpe >= 0.0 -> SignalCyan
                            else -> BearishCrimson
                        }
                        RiskStatChip(
                            label = "VaR (95%)",
                            value = "-$${String.format(Locale.US, "%,.0f", riskMetrics.var95Usd)}",
                            color = QuantGold,
                            modifier = Modifier.weight(1f)
                        )
                        RiskStatChip(
                            label = "EXP SHORTFALL",
                            value = "-$${String.format(Locale.US, "%,.0f", riskMetrics.cvar95Usd)}",
                            color = BearishCrimson,
                            modifier = Modifier.weight(1f)
                        )
                        RiskStatChip(
                            label = "SHARPE",
                            value = String.format(Locale.US, "%.2f", riskMetrics.portfolioSharpe),
                            color = sharpeColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 1b. Trade Performance Analytics & Closed-Trade Equity Curve
        item {
            TradePerformanceCard(
                positions = positions,
                initialCapitalUsd = account.initialCapital,
                liveUnrealizedPnlUsd = riskMetrics.unrealizedPnlUsd
            )
        }

        // 2. Live Advanced Risk Analytics (Value at Risk, Expected Shortfall, Sharpe & Tail Risk Chart)
        item {
            val activeVarUsd = if (useConfidence99) riskMetrics.var99Usd else riskMetrics.var95Usd
            val activeVarPct = if (useConfidence99) riskMetrics.var99Pct else riskMetrics.var95Pct
            val activeEsUsd = if (useConfidence99) riskMetrics.expectedShortfall99Usd else riskMetrics.cvar95Usd
            val activeEsPct = if (useConfidence99) riskMetrics.expectedShortfall99Pct else riskMetrics.expectedShortfall95Pct
            val confLabel = if (useConfidence99) "99%" else "95%"
            val sharpeTier = when {
                riskMetrics.portfolioSharpe >= 2.0 -> "Institutional"
                riskMetrics.portfolioSharpe >= 1.0 -> "Strong"
                riskMetrics.portfolioSharpe >= 0.0 -> "Moderate"
                else -> "Negative"
            }
            val sharpeColor = when {
                riskMetrics.portfolioSharpe >= 1.5 -> SignalEmerald
                riskMetrics.portfolioSharpe >= 0.0 -> SignalCyan
                else -> BearishCrimson
            }

            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("advanced_risk_metrics_card")
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    val isWideCard = maxWidth >= 500.dp

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Header Row with weight(1f) so badge never clips or collapses
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = SignalCyan.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.3f)),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Analytics,
                                            contentDescription = null,
                                            tint = SignalCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Live Advanced Risk Analytics",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontSize = 17.sp,
                                            lineHeight = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.2).sp
                                        ),
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = riskMetrics.riskMethodologyNote,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = PlusJakartaFontFamily,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp
                                        ),
                                        color = TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                color = SignalEmerald.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(SignalEmerald, CircleShape)
                                    )
                                    Text(
                                        text = "LIVE",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = SignalEmerald
                                    )
                                }
                            }
                        }

                        // Confidence Horizon Segmented Toggle (prevents chip text wrapping)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "TAIL CONFIDENCE HORIZON (1-DAY)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = PlusJakartaFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.7.sp
                                ),
                                color = TextMuted
                            )
                            Surface(
                                color = ObsidianCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ConfidenceSegmentButton(
                                        label = "95% Confidence",
                                        selected = !useConfidence99,
                                        accent = SignalCyan,
                                        onClick = { useConfidence99 = false },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("risk_conf_95")
                                    )
                                    ConfidenceSegmentButton(
                                        label = "99% Extreme Tail",
                                        selected = useConfidence99,
                                        accent = BearishCrimson,
                                        onClick = { useConfidence99 = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("risk_conf_99")
                                    )
                                }
                            }
                        }

                        // Primary Advanced Risk Metrics (Adaptive 2+1 on phones, 3-up on wide screens)
                        if (isWideCard) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AdvancedRiskHeroTile(
                                    title = "VALUE AT RISK ($confLabel)",
                                    primaryValue = "-$${String.format(Locale.US, "%,.0f", activeVarUsd)}",
                                    subValue = "${String.format(Locale.US, "%.2f", activeVarPct)}% of equity",
                                    accent = QuantGold,
                                    modifier = Modifier.weight(1f)
                                )
                                AdvancedRiskHeroTile(
                                    title = "EXPECTED SHORTFALL",
                                    primaryValue = "-$${String.format(Locale.US, "%,.0f", activeEsUsd)}",
                                    subValue = "${String.format(Locale.US, "%.2f", activeEsPct)}% ES tail",
                                    accent = BearishCrimson,
                                    modifier = Modifier.weight(1f)
                                )
                                AdvancedRiskHeroTile(
                                    title = "SHARPE RATIO",
                                    primaryValue = String.format(Locale.US, "%.2f", riskMetrics.portfolioSharpe),
                                    subValue = sharpeTier,
                                    accent = sharpeColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AdvancedRiskHeroTile(
                                        title = "VALUE AT RISK ($confLabel)",
                                        primaryValue = "-$${String.format(Locale.US, "%,.0f", activeVarUsd)}",
                                        subValue = "${String.format(Locale.US, "%.2f", activeVarPct)}% of equity",
                                        accent = QuantGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdvancedRiskHeroTile(
                                        title = "EXPECTED SHORTFALL",
                                        primaryValue = "-$${String.format(Locale.US, "%,.0f", activeEsUsd)}",
                                        subValue = "${String.format(Locale.US, "%.2f", activeEsPct)}% ES tail",
                                        accent = BearishCrimson,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                SharpeHighlightBanner(
                                    sharpeValue = riskMetrics.portfolioSharpe,
                                    tierLabel = sharpeTier,
                                    accent = sharpeColor
                                )
                            }
                        }

                        // Secondary Institutional Metrics (Adaptive 2x2 on phones, 4-up on wide screens)
                        if (isWideCard) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RiskStatChip(
                                    label = "SORTINO",
                                    value = String.format(Locale.US, "%.2f", riskMetrics.portfolioSortino),
                                    color = SignalCyan,
                                    modifier = Modifier.weight(1f)
                                )
                                RiskStatChip(
                                    label = "ANN. VOLATILITY",
                                    value = "${String.format(Locale.US, "%.1f", riskMetrics.annualizedVolatilityPct)}%",
                                    color = QuantGold,
                                    modifier = Modifier.weight(1f)
                                )
                                RiskStatChip(
                                    label = "MAX DRAWDOWN",
                                    value = "${String.format(Locale.US, "%.1f", riskMetrics.portfolioMaxDrawdownPct)}%",
                                    color = BearishCrimson,
                                    modifier = Modifier.weight(1f)
                                )
                                RiskStatChip(
                                    label = "CALMAR RATIO",
                                    value = String.format(Locale.US, "%.2f", riskMetrics.calmarRatio),
                                    color = SignalEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RiskStatChip(
                                        label = "SORTINO RATIO",
                                        value = String.format(Locale.US, "%.2f", riskMetrics.portfolioSortino),
                                        color = SignalCyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                    RiskStatChip(
                                        label = "ANN. VOLATILITY",
                                        value = "${String.format(Locale.US, "%.1f", riskMetrics.annualizedVolatilityPct)}%",
                                        color = QuantGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RiskStatChip(
                                        label = "MAX DRAWDOWN",
                                        value = "${String.format(Locale.US, "%.1f", riskMetrics.portfolioMaxDrawdownPct)}%",
                                        color = BearishCrimson,
                                        modifier = Modifier.weight(1f)
                                    )
                                    RiskStatChip(
                                        label = "CALMAR RATIO",
                                        value = String.format(Locale.US, "%.2f", riskMetrics.calmarRatio),
                                        color = SignalEmerald,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // Live Tail Distribution & VaR / Expected Shortfall Chart
                        if (riskMetrics.simulatedPnlHistogram.isNotEmpty()) {
                            TailRiskDistributionChart(
                                sortedPnls = riskMetrics.simulatedPnlHistogram,
                                varThresholdUsd = activeVarUsd,
                                esTailUsd = activeEsUsd,
                                confLabel = confLabel
                            )
                        } else {
                            Surface(
                                color = ObsidianCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Open a paper position to stream live 1-day tail P&L distribution and VaR/ES exposure.",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = PlusJakartaFontFamily,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    ),
                                    color = TextMuted,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Qlib Risk-Parity Portfolio Optimizer (Collapsible to keep Portfolio compact)
        item {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showRiskParity = !showRiskParity }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Microsoft Qlib Risk-Parity Weights",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${riskMetrics.qlibRiskParityWeights.size} inverse-volatility risk budgets",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        Icon(
                            imageVector = if (showRiskParity) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showRiskParity) "Collapse risk parity weights" else "Expand risk parity weights",
                            tint = SignalEmerald
                        )
                    }
                    AnimatedVisibility(visible = showRiskParity) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.5f))
                            riskMetrics.qlibRiskParityWeights.forEach { (sym, weightPct) ->
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(sym, style = MaterialTheme.typography.labelMedium)
                                        Text(
                                            "${String.format(Locale.US, "%.1f", weightPct)}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SignalEmerald
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (weightPct / 100.0).toFloat().coerceIn(0f, 1f) },
                                        color = SignalEmerald,
                                        trackColor = ObsidianCard,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3b. Compact Execution & Bot Alerts Control Card
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alerts_settings_card")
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = if (hasNotifPermission) SignalCyan else QuantGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Execution & Bot Alerts",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (hasNotifPermission) "System notifications enabled" else "Allow notifications for SL/TP & Limit fills",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }

                        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            OutlinedButton(
                                onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("enable_notifications_button")
                            ) {
                                Text("Enable", color = QuantGold, style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            Surface(
                                color = if (hasNotifPermission) SignalEmerald.copy(alpha = 0.14f) else QuantGold.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (hasNotifPermission) "ACTIVE" else "OFF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasNotifPermission) SignalEmerald else QuantGold,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SL / TP & Limit Triggers", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("Notify when automated orders fill or close", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = alertPrefs.executionAlertsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onToggleExecutionAlerts(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianVoid,
                                checkedTrackColor = SignalCyan
                            ),
                            modifier = Modifier.testTag("toggle_execution_alerts")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Active Bot Signals (Alert-Only)", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("Notify with 1-tap trade confirmation", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = alertPrefs.botSignalAlertsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onToggleBotSignalAlerts(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianVoid,
                                checkedTrackColor = QuantGold
                            ),
                            modifier = Modifier.testTag("toggle_bot_alerts")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Order Block Retest Alerts", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("Notify when price enters A+ or A Order Blocks", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = alertPrefs.obRetestAlertsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onToggleObRetestAlerts(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianVoid,
                                checkedTrackColor = SignalEmerald
                            ),
                            modifier = Modifier.testTag("toggle_ob_retest_alerts")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("BSL / SSL Liquidity Sweep Alerts", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text("Notify on fresh swing liquidity pool sweeps", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = alertPrefs.liquiditySweepAlertsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                onToggleLiquiditySweepAlerts(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianVoid,
                                checkedTrackColor = QuantGold
                            ),
                            modifier = Modifier.testTag("toggle_liq_sweep_alerts")
                        )
                    }

                    PriceAlertsAndHistorySection(
                        priceAlerts = priceAlerts,
                        alertHistory = alertHistory,
                        spotPrices = remember(quotes) { quotes.mapValues { it.value.price } },
                        onAddAlertClick = { showCreateAlertDialog = true },
                        onTogglePriceAlert = onTogglePriceAlert,
                        onDeletePriceAlert = onDeletePriceAlert,
                        onClearAlertHistory = onClearAlertHistory
                    )
                }
            }
        }

        // 4. Risk Circuit Breakers & Kill-Switch
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    if (account.killSwitchEnabled) BearishCrimson else ObsidianBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(
                                Icons.Filled.Shield,
                                contentDescription = null,
                                tint = if (account.killSwitchEnabled) BearishCrimson else SignalEmerald
                            )
                            Column {
                                Text("Emergency Trading Kill-Switch", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (account.killSwitchEnabled) "Order execution halted" else "Paper execution armed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (account.killSwitchEnabled) BearishCrimson else SignalEmerald
                                )
                            }
                        }
                        Switch(
                            checked = account.killSwitchEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateRiskControls(maxDdSlider, riskTradeSlider, enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianVoid,
                                checkedTrackColor = BearishCrimson
                            )
                        )
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Max Daily Drawdown Guard", style = MaterialTheme.typography.bodySmall)
                        Text("${String.format(Locale.US, "%.1f", maxDdSlider)}%", style = MaterialTheme.typography.labelMedium, color = QuantGold)
                    }
                    Slider(
                        value = maxDdSlider.toFloat(),
                        onValueChange = { maxDdSlider = it.toDouble() },
                        onValueChangeFinished = {
                            onUpdateRiskControls(maxDdSlider, riskTradeSlider, account.killSwitchEnabled)
                        },
                        valueRange = 2f..30f,
                        colors = SliderDefaults.colors(thumbColor = QuantGold, activeTrackColor = QuantGold)
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Default Risk Per Trade", style = MaterialTheme.typography.bodySmall)
                        Text("${String.format(Locale.US, "%.1f", riskTradeSlider)}%", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    }
                    Slider(
                        value = riskTradeSlider.toFloat(),
                        onValueChange = { riskTradeSlider = it.toDouble() },
                        onValueChangeFinished = {
                            onUpdateRiskControls(maxDdSlider, riskTradeSlider, account.killSwitchEnabled)
                        },
                        valueRange = 0.5f..15f,
                        colors = SliderDefaults.colors(thumbColor = SignalCyan, activeTrackColor = SignalCyan)
                    )
                }
            }
        }

        // 4b. Daily Risk Guardrails (Daily Loss Limit, Max Trades Cap, Max Open Positions)
        item {
            DailyGuardrailControlCard(
                status = guardrailStatus,
                settings = guardrailSettings,
                onUpdateSettings = onUpdateGuardrailSettings
            )
        }

        // 5. Open Paper Positions
        item {
            Text(
                text = "Open Positions (${openPositions.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (openPositions.isEmpty()) {
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No open paper positions. Execute a BUY or SELL from the Terminal or AI Desk.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(openPositions, key = { it.id }) { pos ->
                val spec = remember(pos.symbol) { MarketCatalog.find(pos.symbol) }
                val dec = spec.priceDecimals
                val markPrice = quotes[pos.symbol]?.price?.takeIf { it > 0.0 } ?: pos.entryPrice
                val pnl = pos.unrealizedPnl(markPrice)
                val pnlColor = if (pnl >= 0.0) SignalEmerald else BearishCrimson
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(pos.symbol, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Surface(
                                        color = (if (pos.side == "LONG") SignalEmerald else BearishCrimson).copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${pos.side} ${pos.leverage.toInt()}x",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pos.side == "LONG") SignalEmerald else BearishCrimson,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Qty ${String.format(Locale.US, "%.4f", pos.quantity)} @ ${formatPrice(pos.entryPrice, dec)} → ${formatPrice(markPrice, dec)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = RiskAnalyticsEngine.formatSignedCurrency(pnl),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = pnlColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = pos.strategyName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }

                        // Automated SL / TP / Trailing Stop Status Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val slLabel = pos.stopLoss?.let {
                                val dist = ((it - markPrice) / markPrice.coerceAtLeast(1e-8)) * 100.0
                                "SL ${formatPrice(it, dec)} (${String.format(Locale.US, "%+.1f", dist)}%)"
                            } ?: "SL Off"
                            val tpLabel = pos.takeProfit?.let {
                                val dist = ((it - markPrice) / markPrice.coerceAtLeast(1e-8)) * 100.0
                                "TP ${formatPrice(it, dec)} (${String.format(Locale.US, "%+.1f", dist)}%)"
                            } ?: "TP Off"

                            PortfolioPillBadge(
                                text = slLabel,
                                color = if (pos.stopLoss != null) BearishCrimson else TextMuted
                            )
                            PortfolioPillBadge(
                                text = tpLabel,
                                color = if (pos.takeProfit != null) SignalEmerald else TextMuted
                            )
                            if (pos.trailingStopPct != null) {
                                PortfolioPillBadge(
                                    text = "Trail ${String.format(Locale.US, "%.1f", pos.trailingStopPct)}%",
                                    color = QuantGold
                                )
                            }
                        }

                        PositionQuickActionsRow(
                            position = pos,
                            markPrice = markPrice,
                            tagPrefix = "risk",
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
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_sltp_${pos.id}")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit SL/TP", color = SignalCyan)
                            }
                            Button(
                                onClick = { onClosePosition(pos) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ObsidianSurface,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("close_position_${pos.id}")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Close")
                            }
                        }
                    }
                }
            }
        }

        // 6. Pending Limit & Stop Orders
        if (pendingOrders.isNotEmpty()) {
            item {
                Text("Pending Limit & Stop Orders (${pendingOrders.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(pendingOrders, key = { it.id }) { ord ->
                val spec = remember(ord.symbol) { MarketCatalog.find(ord.symbol) }
                val dec = spec.priceDecimals
                val spot = quotes[ord.symbol]?.price ?: 0.0
                val trigger = ord.limitPrice ?: spot
                val distPct = if (spot > 0.0 && trigger > 0.0) abs(trigger - spot) / spot * 100.0 else 0.0
                val sideColor = if (ord.side == "BUY") SignalEmerald else BearishCrimson

                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.38f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    color = (if (ord.orderType == "LIMIT") SignalCyan else QuantGold).copy(alpha = 0.16f),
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
                                    text = "${ord.symbol} @ ${if (trigger > 0.0) formatPrice(trigger, dec) else "--"}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = sideColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (spot > 0.0) {
                                Text(
                                    text = "${String.format(Locale.US, "%.2f", distPct)}% away",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PortfolioPillBadge(
                                text = "Qty ${String.format(Locale.US, "%.4f", ord.quantity)} (${ord.leverage.toInt()}x)",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (ord.stopLoss != null) {
                                PortfolioPillBadge(
                                    text = "Auto SL ${formatPrice(ord.stopLoss, dec)}",
                                    color = BearishCrimson
                                )
                            }
                            if (ord.takeProfit != null) {
                                PortfolioPillBadge(
                                    text = "Auto TP ${formatPrice(ord.takeProfit, dec)}",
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
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_pending_order_${ord.id}")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, tint = QuantGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit Order", color = QuantGold)
                            }
                            TextButton(
                                onClick = { onCancelOrder(ord.id) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_pending_order_${ord.id}")
                            ) {
                                Text("Cancel", color = BearishCrimson)
                            }
                        }
                    }
                }
            }
        }

        // 7. Recent Closed Trades + Journal Setup Tags + CSV Export
        if (closedPositions.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Closed Trade Ledger", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Net of fees & slip • ${allClosedPositions.size} closed",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val csv = TradeJournalRepository.buildCsv(allClosedPositions, journalEntries)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "QuantSignal Closed Trades CSV")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export Trade History CSV"))
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("export_trades_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FileDownload,
                                contentDescription = "Export closed trades CSV",
                                tint = SignalCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", color = SignalCyan, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (tagStats.isNotEmpty()) {
                        TradeJournalTagStatsStrip(stats = tagStats)
                    }
                }
            }
            items(closedPositions, key = { it.id }) { closed ->
                val spec = remember(closed.symbol) { MarketCatalog.find(closed.symbol) }
                val dec = spec.priceDecimals
                val rpnl = closed.realizedPnl ?: 0.0
                val journal = journalEntries[closed.id]
                val reasonColor = when (closed.closeReason) {
                    "TAKE_PROFIT" -> SignalEmerald
                    "STOP_LOSS" -> BearishCrimson
                    "TRAILING_STOP" -> QuantGold
                    else -> TextMuted
                }
                val reasonLabel = when (closed.closeReason) {
                    "TAKE_PROFIT" -> "AUTO TP"
                    "STOP_LOSS" -> "AUTO SL"
                    "TRAILING_STOP" -> "TRAIL SL"
                    else -> "MANUAL"
                }
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${closed.symbol} (${closed.side})", style = MaterialTheme.typography.titleSmall)
                                    PortfolioPillBadge(text = reasonLabel, color = reasonColor)
                                }
                                Text(
                                    text = "Entry ${formatPrice(closed.entryPrice, dec)} → Exit ${formatPrice(closed.exitPrice ?: closed.entryPrice, dec)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = RiskAnalyticsEngine.formatSignedCurrency(rpnl),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = if (rpnl >= 0.0) SignalEmerald else BearishCrimson,
                                    fontWeight = FontWeight.Bold
                                )
                                androidx.compose.material3.IconButton(
                                    onClick = { journalingPosition = closed },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("journal_edit_${closed.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.EditNote,
                                        contentDescription = "Edit trade journal tags and note",
                                        tint = if (journal != null && (journal.tags.isNotEmpty() || journal.note.isNotBlank())) SignalCyan else TextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (journal != null && (journal.tags.isNotEmpty() || journal.note.isNotBlank())) {
                            if (journal.tags.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    journal.tags.forEach { tag ->
                                        PortfolioPillBadge(text = tag, color = SignalCyan)
                                    }
                                }
                            }
                            if (journal.note.isNotBlank()) {
                                Text(
                                    text = journal.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. About Section (Build Version, Developer, Profile Picture & GitHub)
        item {
            AboutDeveloperCard()
        }

        // 9. Account Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                border = BorderStroke(1.dp, BearishCrimson.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = BearishCrimson, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", color = BearishCrimson)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    journalingPosition?.let { pos ->
        TradeJournalEditDialog(
            position = pos,
            existing = journalEntries[pos.id],
            onDismiss = { journalingPosition = null },
            onSave = { updated ->
                journalEntries = journalRepo.saveEntry(updated)
                journalingPosition = null
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = ObsidianCard,
            title = { Text("Reset Paper Portfolio?") },
            text = { Text("This closes all open paper positions and resets cash balance back to $100,000.00.") },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        onResetAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald, contentColor = ObsidianVoid)
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    editingPosition?.let { pos ->
        val mark = quotes[pos.symbol]?.price ?: pos.entryPrice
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
        val spot = quotes[ord.symbol]?.price ?: 0.0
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

    if (showCreateAlertDialog) {
        val spotMap = remember(quotes) { quotes.mapValues { it.value.price } }
        CreatePriceAlertDialog(
            initialSymbol = "BTC/USDT",
            spotPrices = spotMap,
            onDismiss = { showCreateAlertDialog = false },
            onCreate = { sym, cond, target, note ->
                onCreatePriceAlert(sym, cond, target, note)
                showCreateAlertDialog = false
            }
        )
    }
}

@Composable
private fun PortfolioPillBadge(
    text: String,
    color: Color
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

@Composable
private fun ConfidenceSegmentButton(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) accent else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SharpeHighlightBanner(
    sharpeValue: Double,
    tierLabel: String,
    accent: Color
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "SHARPE RATIO (ANNUALIZED)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp
                    ),
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Excess return per unit of volatility (vs 4.25% Rf)",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(Locale.US, "%.2f", sharpeValue),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 22.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = accent,
                    maxLines = 1
                )
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = tierLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = PlusJakartaFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RiskStatChip(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp
                ),
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdvancedRiskHeroTile(
    title: String,
    primaryValue: String,
    subValue: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp
                ),
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = primaryValue,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subValue,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TailRiskDistributionChart(
    sortedPnls: List<Double>,
    varThresholdUsd: Double,
    esTailUsd: Double,
    confLabel: String
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Simulated 1D P&L & Tail Risk ($confLabel)",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${sortedPnls.size} Scenarios",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = TextMuted
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                val maxAbs = sortedPnls.maxOfOrNull { kotlin.math.abs(it) }?.coerceAtLeast(1.0) ?: 1.0
                val midY = size.height / 2f
                val barCount = sortedPnls.size.coerceAtLeast(1)
                val stepW = size.width / barCount
                val barW = (stepW * 0.72f).coerceAtLeast(2f)

                // Zero P&L baseline
                drawLine(
                    color = ObsidianBorder,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.dp.toPx()
                )

                sortedPnls.forEachIndexed { idx, pnl ->
                    val frac = (kotlin.math.abs(pnl) / maxAbs).toFloat().coerceIn(0.05f, 0.92f)
                    val barH = frac * (midY - 4.dp.toPx())
                    val x = idx * stepW + (stepW - barW) / 2f
                    val topY = if (pnl >= 0.0) midY - barH else midY
                    val color = when {
                        pnl <= -esTailUsd -> BearishCrimson
                        pnl <= -varThresholdUsd -> QuantGold
                        pnl < 0.0 -> BearishCrimson.copy(alpha = 0.55f)
                        else -> SignalEmerald.copy(alpha = 0.85f)
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(x, topY),
                        size = Size(barW, barH)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TailLegendDot("ES (-$${String.format(Locale.US, "%,.0f", esTailUsd)})", BearishCrimson)
                TailLegendDot("VaR (-$${String.format(Locale.US, "%,.0f", varThresholdUsd)})", QuantGold)
                TailLegendDot("Upside", SignalEmerald)
            }
        }
    }
}

@Composable
private fun TailLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(4.dp))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = PlusJakartaFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            color = TextMuted
        )
    }
}
