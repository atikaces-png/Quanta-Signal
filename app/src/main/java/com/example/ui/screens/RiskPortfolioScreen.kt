package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.RiskAnalyticsEngine
import com.example.model.MarketQuote
import com.example.model.PaperAccount
import com.example.model.PortfolioRiskMetrics
import com.example.model.Position
import com.example.model.TradeOrder
import com.example.ui.components.AboutDeveloperCard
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
fun RiskPortfolioScreen(
    account: PaperAccount,
    riskMetrics: PortfolioRiskMetrics,
    positions: List<Position>,
    orders: List<TradeOrder>,
    quotes: Map<String, MarketQuote>,
    onClosePosition: (Position) -> Unit,
    onCancelOrder: (String) -> Unit,
    onUpdateRiskControls: (maxDrawdownPct: Double, riskPerTradePct: Double, killSwitch: Boolean) -> Unit,
    onResetAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var useConfidence99 by remember { mutableStateOf(false) }
    var maxDdSlider by remember(account.maxDailyDrawdownPct) { mutableDoubleStateOf(account.maxDailyDrawdownPct) }
    var riskTradeSlider by remember(account.defaultRiskPerTradePct) { mutableDoubleStateOf(account.defaultRiskPerTradePct) }

    val openPositions = remember(positions) { positions.filter { it.status == "OPEN" } }
    val pendingOrders = remember(orders) { orders.filter { it.status == "PENDING" } }
    val closedPositions = remember(positions) { positions.filter { it.status == "CLOSED" }.take(12) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                            label = "95% VaR (1D)",
                            value = "-$${String.format(Locale.US, "%,.0f", riskMetrics.var95Usd)}",
                            color = QuantGold,
                            modifier = Modifier.weight(1f)
                        )
                        RiskStatChip(
                            label = "EXP. SHORTFALL",
                            value = "-$${String.format(Locale.US, "%,.0f", riskMetrics.cvar95Usd)}",
                            color = BearishCrimson,
                            modifier = Modifier.weight(1f)
                        )
                        RiskStatChip(
                            label = "SHARPE RATIO",
                            value = String.format(Locale.US, "%.2f", riskMetrics.portfolioSharpe),
                            color = sharpeColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Advanced Live Risk Telemetry (Value at Risk, Expected Shortfall, Sharpe & Tail Risk Chart)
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
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                imageVector = Icons.Filled.Analytics,
                                contentDescription = null,
                                tint = SignalCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Live Advanced Risk Analytics",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = riskMetrics.riskMethodologyNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }

                        Surface(
                            color = SignalEmerald.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalEmerald,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Confidence Horizon Selector (95% vs 99%)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tail Confidence:",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                        FilterChip(
                            selected = !useConfidence99,
                            onClick = { useConfidence99 = false },
                            label = { Text("95% Confidence") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalCyan.copy(alpha = 0.18f),
                                selectedLabelColor = SignalCyan
                            ),
                            modifier = Modifier.testTag("risk_conf_95")
                        )
                        FilterChip(
                            selected = useConfidence99,
                            onClick = { useConfidence99 = true },
                            label = { Text("99% Extreme") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BearishCrimson.copy(alpha = 0.18f),
                                selectedLabelColor = BearishCrimson
                            ),
                            modifier = Modifier.testTag("risk_conf_99")
                        )
                    }

                    // Primary Advanced Risk Tiles: Value at Risk (VaR), Expected Shortfall (ES), Sharpe Ratio
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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

                    // Secondary Institutional Risk Row: Sortino, Ann. Volatility, Max Drawdown, Calmar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RiskStatChip(
                            "SORTINO",
                            String.format(Locale.US, "%.2f", riskMetrics.portfolioSortino),
                            SignalCyan,
                            Modifier.weight(1f)
                        )
                        RiskStatChip(
                            "ANN. VOL",
                            "${String.format(Locale.US, "%.1f", riskMetrics.annualizedVolatilityPct)}%",
                            QuantGold,
                            Modifier.weight(1f)
                        )
                        RiskStatChip(
                            "MAX DD",
                            "${String.format(Locale.US, "%.1f", riskMetrics.portfolioMaxDrawdownPct)}%",
                            BearishCrimson,
                            Modifier.weight(1f)
                        )
                        RiskStatChip(
                            "CALMAR",
                            String.format(Locale.US, "%.2f", riskMetrics.calmarRatio),
                            SignalEmerald,
                            Modifier.weight(1f)
                        )
                    }

                    // Live Tail Distribution & VaR / Expected Shortfall Chart
                    if (riskMetrics.simulatedPnlHistogram.isNotEmpty()) {
                        TailRiskDistributionChart(
                            sortedPnls = riskMetrics.simulatedPnlHistogram,
                            varThresholdUsd = activeVarUsd,
                            esTailUsd = activeEsUsd,
                            confLabel = confLabel
                        )
                    }
                }
            }
        }

        // 3. Qlib Risk-Parity Portfolio Optimizer
        item {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Microsoft Qlib Risk-Parity Weights", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Inverse-volatility optimal target allocation across multi-asset risk budgets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    riskMetrics.qlibRiskParityWeights.forEach { (sym, weightPct) ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(sym, style = MaterialTheme.typography.labelMedium)
                                Text("${String.format(Locale.US, "%.1f", weightPct)}%", style = MaterialTheme.typography.labelMedium, color = SignalEmerald)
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
                val markPrice = quotes[pos.symbol]?.price ?: pos.entryPrice
                val pnl = pos.unrealizedPnl(markPrice)
                val pnlColor = if (pnl >= 0.0) SignalEmerald else BearishCrimson
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                text = "Qty ${String.format(Locale.US, "%.4f", pos.quantity)} @ ${String.format(Locale.US, "%.2f", pos.entryPrice)} → ${String.format(Locale.US, "%.2f", markPrice)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${RiskAnalyticsEngine.formatSignedCurrency(pnl)} • ${pos.strategyName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = pnlColor,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = { onClosePosition(pos) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ObsidianSurface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("close_position_${pos.id}")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Close")
                        }
                    }
                }
            }
        }

        // 6. Pending Limit Orders
        if (pendingOrders.isNotEmpty()) {
            item {
                Text("Pending Limit Orders (${pendingOrders.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(pendingOrders, key = { it.id }) { ord ->
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${ord.side} ${ord.symbol} @ ${ord.limitPrice ?: "--"}", style = MaterialTheme.typography.titleSmall)
                            Text("Qty ${String.format(Locale.US, "%.4f", ord.quantity)} • ${ord.orderType}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        TextButton(onClick = { onCancelOrder(ord.id) }) {
                            Text("Cancel", color = BearishCrimson)
                        }
                    }
                }
            }
        }

        // 7. Recent Closed Trades
        if (closedPositions.isNotEmpty()) {
            item {
                Text("Closed Trade Ledger", style = MaterialTheme.typography.titleMedium)
            }
            items(closedPositions, key = { it.id }) { closed ->
                val rpnl = closed.realizedPnl ?: 0.0
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${closed.symbol} (${closed.side})", style = MaterialTheme.typography.titleSmall)
                            Text("Entry ${String.format(Locale.US, "%.2f", closed.entryPrice)} → Exit ${String.format(Locale.US, "%.2f", closed.exitPrice ?: closed.entryPrice)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Text(
                            text = RiskAnalyticsEngine.formatSignedCurrency(rpnl),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (rpnl >= 0.0) SignalEmerald else BearishCrimson
                        )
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
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1)
            Text(value, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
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
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1)
            Text(primaryValue, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(subValue, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
                    text = "Simulated 1D P&L & Tail Risk ($confLabel VaR / ES)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TailLegendDot("ES Tail", BearishCrimson)
                TailLegendDot("VaR Zone", QuantGold)
                TailLegendDot("Upside", SignalEmerald)
            }
        }
    }
}

@Composable
private fun TailLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(4.dp))
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}
