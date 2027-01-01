package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MarketCatalog
import com.example.engine.MarketRegime
import com.example.engine.MarketRegimeEngine
import com.example.model.SignalScanRecord
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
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
fun SignalResultGraphicalCard(
    record: SignalScanRecord,
    onExecutePaperSignal: (SignalScanRecord) -> Unit,
    regime: MarketRegime? = null,
    modifier: Modifier = Modifier
) {
    val activeRegime = regime ?: MarketRegimeEngine.classifyFromScanRecord(record)
    var showSkillBreakdown by remember(record.symbol, record.timeframe) { mutableStateOf(true) }
    val spec = MarketCatalog.find(record.symbol)
    val signalColor = when (record.signal) {
        "BUY" -> SignalEmerald
        "SELL" -> BearishCrimson
        else -> QuantGold
    }
    val accuracyColor = when {
        record.backtestAccuracyPct >= 90.0 -> SignalEmerald
        record.backtestAccuracyPct >= 75.0 -> SignalCyan
        else -> QuantGold
    }
    val newsColor = when (record.newsImpactLevel) {
        "HIGH" -> BearishCrimson
        "MEDIUM" -> QuantGold
        "LOW" -> SignalCyan
        else -> SignalEmerald
    }

    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, signalColor.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("signal_graphical_result_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Clean Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = record.symbol,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Text(
                                text = record.timeframe.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalCyan,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            color = signalColor.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (record.signal == "SELL") Icons.Filled.TrendingDown else Icons.Filled.TrendingUp,
                                    contentDescription = null,
                                    tint = signalColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = record.signal,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = signalColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        text = "${record.confluenceCount}/11 Skills Agree • ${record.confidencePct}% Confidence",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    color = if (record.qualified90Pct) SignalEmerald.copy(alpha = 0.16f) else QuantGold.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (record.qualified90Pct) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "90% Backtest Target Qualified",
                                tint = SignalEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = if (record.qualified90Pct) "90%+ PASS" else "${String.format(Locale.US, "%.0f", record.backtestAccuracyPct)}% WIN",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (record.qualified90Pct) SignalEmerald else QuantGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 2. Forex Factory News Impact Alert Strip
            Surface(
                color = newsColor.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, newsColor.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Newspaper,
                        contentDescription = null,
                        tint = newsColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "FF ${record.newsImpactLevel}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = newsColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = record.newsHeadline.ifBlank { "No high-impact calendar events nearby" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 3. Graphical Accuracy Ring Gauge + Day-Trader Time Machine + Win/Loss Visual Bar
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(94.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val accuracyPct = record.backtestAccuracyPct.toFloat().coerceIn(0f, 100f)
                        Canvas(modifier = Modifier.size(94.dp)) {
                            val strokeW = 10.dp.toPx()
                            val inset = strokeW / 2f
                            val arcSize = Size(size.width - strokeW, size.height - strokeW)
                            drawArc(
                                color = ObsidianBorder,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = Color.White.copy(alpha = 0.25f),
                                startAngle = -90f + 324f - 2f,
                                sweepAngle = 4f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeW + 2f)
                            )
                            drawArc(
                                color = accuracyColor,
                                startAngle = -90f,
                                sweepAngle = (accuracyPct / 100f) * 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${String.format(Locale.US, "%.1f", record.backtestAccuracyPct)}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = accuracyColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "OOS • NET",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val total = record.totalSignalsTested.coerceAtLeast(1L)
                        val wins = record.winningSignals.coerceIn(0L, total)
                        val losses = (total - wins).coerceAtLeast(0L)
                        val winFraction = (wins.toFloat() / total.toFloat()).coerceIn(0f, 1f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Wins: $wins", style = MaterialTheme.typography.labelMedium, color = SignalEmerald)
                            Text("Loss: $losses / $total", style = MaterialTheme.typography.labelMedium, color = BearishCrimson)
                        }

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .background(BearishCrimson.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        ) {
                            drawRoundRect(
                                color = SignalEmerald,
                                size = Size(size.width * winFraction, size.height)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricMini("Time Machine", "${String.format(Locale.US, "%.0f", record.timeMachineWinProbPct)}%", SignalCyan)
                            MetricMini("ML Up%", "${String.format(Locale.US, "%.0f", record.mlForecastUpPct)}%", QuantGold)
                            MetricMini("Sharpe", String.format(Locale.US, "%.2f", record.sharpeRatio), SignalEmerald)
                            MetricMini("PF", String.format(Locale.US, "%.2f", record.profitFactor), QuantGold)
                        }
                    }
                }
            }

            // 4. Collapsible 7 GitHub Repo Skills Breakdown (Clean & Convenient)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSkillBreakdown = !showSkillBreakdown }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "11 GitHub Repo Skill Consensus",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = if (showSkillBreakdown) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = "Toggle skill votes",
                    tint = SignalCyan,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = showSkillBreakdown) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val regimeAccent = when (activeRegime) {
                        MarketRegime.TRENDING -> SignalEmerald
                        MarketRegime.RANGING -> QuantGold
                        MarketRegime.TRANSITION -> SignalCyan
                    }
                    Surface(
                        color = regimeAccent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, regimeAccent.copy(alpha = 0.38f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "REGIME: ${activeRegime.label}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = regimeAccent
                            )
                            Text(
                                text = "Favor: ${activeRegime.favoredFamily}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    val fitTrend = activeRegime == MarketRegime.TRENDING
                    val fitRev = activeRegime == MarketRegime.RANGING
                    val fitHybrid = activeRegime == MarketRegime.TRANSITION

                    EngineVoteBar("Nautilus Trader (EMA Structure)", record.nautilusVote, isRegimeFit = fitTrend)
                    EngineVoteBar("Freqtrade (RSI + BB • Contrarian)", record.freqtradeVote, isRegimeFit = fitRev, fitColor = QuantGold)
                    EngineVoteBar("Jesse AI (Donchian + Volume)", record.jesseVote, isRegimeFit = fitTrend)
                    EngineVoteBar("Microsoft Qlib (Alpha158 Z-Score)", record.qlibVote, isRegimeFit = fitHybrid, fitColor = SignalCyan)
                    EngineVoteBar("Backtesting.py (MACD Momentum)", record.backtestingPyVote, isRegimeFit = fitTrend)
                    EngineVoteBar("Day-Trader-Skill (ORB + VWAP)", record.dayTraderVote, isRegimeFit = fitHybrid, fitColor = SignalCyan)
                    EngineVoteBar("TradingAgents (Bull vs Bear Debate)", record.tradingAgentsVote)
                    EngineVoteBar("HKUDS/AI-Trader (Peer-Review Ensemble)", record.aiTraderVote)
                    EngineVoteBar("raidastauras/Trading-Bot (Cost-Gated ML)", record.tradingBotVote)
                    EngineVoteBar("LimiNode/xtechnical (AMA + WMA + StdDev)", record.xTechnicalVote)
                    EngineVoteBar("hayatoy/ml-forex (60-Bar Boosted Tree)", record.mlForexVote)
                }
            }

            // 5. Backtest Equity Curve Graph
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val eqPoints = record.equityCurveSummary
                val startEq = eqPoints.firstOrNull() ?: 100_000.0
                val endEq = eqPoints.lastOrNull() ?: startEq
                val netRetPct = if (startEq > 0.0) ((endEq - startEq) / startEq) * 100.0 else 0.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Backtest Equity Curve (${record.timeframe})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${if (netRetPct >= 0) "+" else ""}${String.format(Locale.US, "%.2f", netRetPct)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (netRetPct >= 0) SignalEmerald else BearishCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
                EquityCurveChart(points = eqPoints)
            }

            // 6. Entry / SL / TP Targets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LevelBox("ENTRY", formatPrice(record.entryPrice, spec.priceDecimals), SignalCyan, Modifier.weight(1f))
                LevelBox("STOP LOSS", formatPrice(record.stopLoss, spec.priceDecimals), BearishCrimson, Modifier.weight(1f))
                LevelBox("TAKE PROFIT", formatPrice(record.takeProfit, spec.priceDecimals), SignalEmerald, Modifier.weight(1f))
            }

            // 7. 1-Tap Paper Order Execution CTA
            if (record.signal == "BUY" || record.signal == "SELL") {
                Button(
                    onClick = { onExecutePaperSignal(record) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = signalColor,
                        contentColor = ObsidianVoid
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("execute_scanned_signal_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Execute ${record.signal} Paper Trade",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun EngineVoteBar(
    label: String,
    vote: String,
    isRegimeFit: Boolean = false,
    fitColor: androidx.compose.ui.graphics.Color = SignalEmerald
) {
    val color = when (vote) {
        "BUY" -> SignalEmerald
        "SELL" -> BearishCrimson
        else -> TextMuted
    }
    val progress = when (vote) {
        "BUY", "SELL" -> 1.0f
        else -> 0.32f
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isRegimeFit) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isRegimeFit) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isRegimeFit) {
                    Surface(
                        color = fitColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "FIT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = fitColor,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Surface(
                color = color.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = vote,
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            color = color.copy(alpha = 0.85f),
            trackColor = ObsidianCard,
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
        )
    }
}

@Composable
private fun MetricMini(label: String, value: String, color: Color) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LevelBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(ObsidianCard, RoundedCornerShape(10.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.Bold)
    }
}
