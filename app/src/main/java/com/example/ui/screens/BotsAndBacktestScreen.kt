package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import com.example.data.MarketCatalog
import com.example.model.BacktestResult
import com.example.model.BotStrategy
import com.example.model.StrategyEngine
import com.example.ui.AiTaskState
import com.example.ui.BotSignalAlert
import com.example.ui.TerminalUiState
import com.example.ui.components.EquityCurveChart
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

@Composable
fun BotsAndBacktestScreen(
    uiState: TerminalUiState,
    strategies: List<BotStrategy>,
    backtests: List<BacktestResult>,
    aiStrategyDraftState: AiTaskState<BotStrategy>,
    onSynthesizeStrategy: (String) -> Unit,
    onSaveStrategy: (BotStrategy) -> Unit,
    onToggleBotActive: (BotStrategy) -> Unit,
    onDeleteStrategy: (String) -> Unit,
    onRunBacktest: (BotStrategy) -> Unit,
    pendingBotAlerts: List<BotSignalAlert> = emptyList(),
    onConfirmBotAlert: (BotSignalAlert) -> Unit = {},
    onDismissBotAlert: (String) -> Unit = {}
) {
    var ideaPrompt by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Pending Active Bot Signal Alerts (Alert-Only with 1-Tap Confirm)
        if (pendingBotAlerts.isNotEmpty()) {
            item {
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pending_bot_alerts_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = QuantGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Bot Signal Confirmations (${pendingBotAlerts.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Alert-only mode • tap Confirm to place paper trade",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }

                        pendingBotAlerts.forEach { alert ->
                            val spec = MarketCatalog.find(alert.symbol)
                            val sideColor = if (alert.side == "BUY") SignalEmerald else BearishCrimson
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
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
                                                    text = alert.side,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = sideColor,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "${alert.symbol} (${alert.timeframe})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = "@ ${formatPrice(alert.triggerPrice, spec.priceDecimals)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SignalCyan
                                        )
                                    }
                                    Text(
                                        text = "${alert.strategyName} (${alert.engineBadge}) • SL ${formatPrice(alert.stopLoss, spec.priceDecimals)} • TP ${formatPrice(alert.takeProfit, spec.priceDecimals)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onConfirmBotAlert(alert) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = sideColor,
                                                contentColor = ObsidianVoid
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("confirm_bot_alert_${alert.id}")
                                        ) {
                                            Text("Confirm ${alert.side}", fontWeight = FontWeight.Bold)
                                        }
                                        TextButton(
                                            onClick = { onDismissBotAlert(alert.id) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("dismiss_bot_alert_${alert.id}")
                                        ) {
                                            Text("Dismiss", color = TextMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1. AI Strategy Architect (Nautilus / Freqtrade / Jesse / Qlib / Backtesting.py)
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = QuantGold.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.35f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = QuantGold, modifier = Modifier.size(19.dp))
                            }
                        }
                        Text(
                            text = "AI Bot Strategy Architect",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Text(
                        text = "Describe an algorithmic strategy for ${uiState.selectedSymbol} (${uiState.selectedTimeframe.label}). Gemini compiles it into an executable Nautilus, Freqtrade, Jesse, or Qlib bot.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = ideaPrompt,
                        onValueChange = { ideaPrompt = it },
                        placeholder = { Text("e.g. Momentum EMA crossover with 1.8% stop loss and RSI < 34 filter") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("strategy_idea_input")
                    )
                    Button(
                        onClick = { onSynthesizeStrategy(ideaPrompt) },
                        enabled = ideaPrompt.isNotBlank() && aiStrategyDraftState !is AiTaskState.Loading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = QuantGold,
                            contentColor = ObsidianVoid
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("synthesize_strategy_button")
                    ) {
                        if (aiStrategyDraftState is AiTaskState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianVoid, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Compiling Bot Spec...", fontWeight = FontWeight.Bold)
                        } else {
                            Text("Synthesize Quantitative Bot", fontWeight = FontWeight.Bold)
                        }
                    }

                    when (aiStrategyDraftState) {
                        is AiTaskState.Success -> {
                            val draft = aiStrategyDraftState.data
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${draft.name} (${StrategyEngine.fromRaw(draft.engine).displayName})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SignalEmerald
                                    )
                                    Text(
                                        text = "EMA ${draft.fastPeriod}/${draft.slowPeriod} • RSI ${draft.rsiBuyThreshold.toInt()}-${draft.rsiSellThreshold.toInt()} • SL ${draft.stopLossPct}% / TP ${draft.takeProfitPct}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SignalCyan
                                    )
                                    if (!draft.notes.isNullOrBlank()) {
                                        Text(
                                            text = draft.notes,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { onRunBacktest(draft) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Backtest")
                                        }
                                        Button(
                                            onClick = { onSaveStrategy(draft) },
                                            colors = ButtonDefaults.buttonColors(containerColor = SignalEmerald, contentColor = ObsidianVoid),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save Bot")
                                        }
                                    }
                                }
                            }
                        }
                        is AiTaskState.Error -> {
                            Text(
                                text = aiStrategyDraftState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = BearishCrimson
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }

        // 1b. 1-Tap SMC Order Block Retest Bot Preset
        item {
            val smcPreset = remember(uiState.selectedSymbol, uiState.selectedTimeframe) {
                BotStrategy(
                    userId = "",
                    name = "SMC OB Retest ${uiState.selectedSymbol}",
                    engine = StrategyEngine.OB_RETEST.name,
                    symbol = uiState.selectedSymbol,
                    timeframe = uiState.selectedTimeframe.label,
                    fastPeriod = 9L,
                    slowPeriod = 21L,
                    rsiBuyThreshold = 35.0,
                    rsiSellThreshold = 65.0,
                    stopLossPct = 1.8,
                    takeProfitPct = 4.2,
                    riskPerTradePct = 5.0,
                    active = true,
                    notes = "Trades non-repainting A+/A/B Order Block retests and BSL/SSL liquidity sweep reclaims."
                )
            }
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smc_ob_preset_card")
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SMC Order Block Retest Bot",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${uiState.selectedSymbol} (${uiState.selectedTimeframe.label}) • A+/A/B OB retests & BSL/SSL sweeps (alert-only)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = SignalEmerald.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "SMC OB",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = SignalEmerald,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onRunBacktest(smcPreset) },
                            border = BorderStroke(1.dp, SignalCyan),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("backtest_smc_ob_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = SignalCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Backtest OB", color = SignalCyan)
                        }
                        Button(
                            onClick = { onSaveStrategy(smcPreset) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalEmerald,
                                contentColor = ObsidianVoid
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("save_smc_ob_bot_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Save OB Bot")
                        }
                    }
                }
            }
        }

        // 2. Live Institutional Backtest Lab Results
        item {
            val activeOutput = uiState.lastBacktestOutput
            val latestSaved = backtests.firstOrNull()
            val curvePoints = activeOutput?.result?.equityCurveSummary ?: latestSaved?.equityCurveSummary ?: emptyList()
            val summary = activeOutput?.result ?: latestSaved

            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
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
                        Column {
                            Text(
                                text = "Nautilus & Backtesting.py Lab",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = summary?.let { "${it.strategyName} • ${it.symbol} (${it.timeframe})" }
                                    ?: "Select any strategy below to run event-driven backtest",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalCyan
                            )
                        }
                        if (uiState.isBacktesting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = SignalEmerald, strokeWidth = 2.dp)
                        }
                    }

                    EquityCurveChart(points = curvePoints)

                    if (summary != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "RETURN",
                                value = "${if (summary.totalReturnPct >= 0) "+" else ""}${String.format(Locale.US, "%.2f", summary.totalReturnPct)}%",
                                color = if (summary.totalReturnPct >= 0) SignalEmerald else BearishCrimson,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "SHARPE",
                                value = String.format(Locale.US, "%.2f", summary.sharpeRatio),
                                color = SignalCyan,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "MAX DD",
                                value = "-${String.format(Locale.US, "%.2f", summary.maxDrawdownPct)}%",
                                color = BearishCrimson,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricTile(
                                label = "WIN RATE",
                                value = "${String.format(Locale.US, "%.1f", summary.winRatePct)}%",
                                color = SignalEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "PROFIT FACTOR",
                                value = String.format(Locale.US, "%.2f", summary.profitFactor),
                                color = QuantGold,
                                modifier = Modifier.weight(1f)
                            )
                            MetricTile(
                                label = "TRADES",
                                value = "${summary.totalTrades}",
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 3. Saved Automated Trading Bots
        item {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = "Automated Strategy Fleet (${strategies.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Active bots send alert notifications with 1-tap trade confirmation.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }

        if (strategies.isEmpty()) {
            item {
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No bots saved yet. Use the AI Bot Strategy Architect above to synthesize one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(strategies, key = { it.id }) { strat ->
                val engine = StrategyEngine.fromRaw(strat.engine)
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (strat.active) SignalEmerald.copy(alpha = 0.6f) else ObsidianBorder
                    ),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = SignalCyan.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = engine.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SignalCyan,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "${strat.symbol} • ${strat.timeframe}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strat.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Switch(
                                checked = strat.active,
                                onCheckedChange = { onToggleBotActive(strat) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ObsidianVoid,
                                    checkedTrackColor = SignalEmerald
                                )
                            )
                        }

                        Text(
                            text = "EMA ${strat.fastPeriod}/${strat.slowPeriod} • RSI ${strat.rsiBuyThreshold.toInt()}/${strat.rsiSellThreshold.toInt()} • SL ${strat.stopLossPct}% / TP ${strat.takeProfitPct}% • Risk ${strat.riskPerTradePct}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (strat.lastReturnPct != null && strat.lastSharpe != null) {
                            Text(
                                text = "Last Backtest: ${if (strat.lastReturnPct >= 0) "+" else ""}${String.format(Locale.US, "%.2f", strat.lastReturnPct)}% | Sharpe ${String.format(Locale.US, "%.2f", strat.lastSharpe)} | Win ${String.format(Locale.US, "%.1f", strat.lastWinRatePct ?: 0.0)}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (strat.lastReturnPct >= 0) SignalEmerald else BearishCrimson
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onRunBacktest(strat) },
                                enabled = !uiState.isBacktesting,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("run_backtest_${strat.id}")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Run Backtest")
                            }
                            IconButton(
                                onClick = { onDeleteStrategy(strat.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete strategy ${strat.name}",
                                    tint = TextMuted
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
private fun MetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 0.5.sp
                ),
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                ),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
