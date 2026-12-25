package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketCatalog
import com.example.model.AgentAnalysisReport
import com.example.ui.AiTaskState
import com.example.ui.TerminalUiState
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
fun AiTradingAgentsScreen(
    uiState: TerminalUiState,
    agentReportState: AiTaskState<AgentAnalysisReport>,
    copilotState: AiTaskState<String>,
    onRunMultiAgentAnalysis: () -> Unit,
    onExecuteAiSignal: (AgentAnalysisReport) -> Unit,
    onAskCopilot: (String) -> Unit
) {
    var copilotInput by remember { mutableStateOf("") }
    val spec = MarketCatalog.find(uiState.selectedSymbol)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Multi-Agent Desk Header
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.4f)),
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
                            color = SignalCyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.3f)),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = SignalCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "TradingAgents & Hedge Fund Desk",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 17.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${uiState.selectedSymbol} (${uiState.selectedTimeframe.label}) • RSI ${String.format(Locale.US, "%.1f", uiState.indicators.latestRsi)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SignalEmerald
                            )
                        }
                    }

                    Text(
                        text = "Convenes our institutional AI committee (HKUDS/AI-Trader, TradingAgents Bull vs Bear, Qlib Alpha158, ML-Forex, Day-Trader ORB & Time Machine, and Forex Factory News Risk).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = onRunMultiAgentAnalysis,
                        enabled = agentReportState !is AiTaskState.Loading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalEmerald,
                            contentColor = ObsidianVoid
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("run_multi_agent_button")
                    ) {
                        if (agentReportState is AiTaskState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = ObsidianVoid,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Convening Agents...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Run Multi-Agent Consensus", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 2. Multi-Agent Report Output
        item {
            when (agentReportState) {
                is AiTaskState.Idle -> {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Psychology,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Ready to analyze ${uiState.selectedSymbol}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tap Run Multi-Agent Consensus to generate structured entry, stop-loss, take-profit, and Half-Kelly position sizing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is AiTaskState.Loading -> Unit

                is AiTaskState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = agentReportState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                is AiTaskState.Success -> {
                    val report = agentReportState.data
                    val verdictColor = when {
                        report.verdict.contains("BUY") -> SignalEmerald
                        report.verdict.contains("SELL") -> BearishCrimson
                        else -> QuantGold
                    }
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.55f)),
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
                                Surface(
                                    color = verdictColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "${report.verdict.replace('_', ' ')} • ${report.confidencePct}% CONF",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = verdictColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                                Text(
                                    text = "Model: ${report.modelUsed}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }

                            // Adaptive Price Targets Grid (2x2 on phones, 4-up on wide screens)
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                if (maxWidth >= 460.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        TargetBox("ENTRY", formatPrice(report.suggestedEntry, spec.priceDecimals), SignalCyan, Modifier.weight(1f))
                                        TargetBox("STOP-LOSS", formatPrice(report.suggestedStopLoss, spec.priceDecimals), BearishCrimson, Modifier.weight(1f))
                                        TargetBox("TAKE-PROFIT", formatPrice(report.suggestedTakeProfit, spec.priceDecimals), SignalEmerald, Modifier.weight(1f))
                                        TargetBox("KELLY SIZE", "${String.format(Locale.US, "%.1f", report.kellyAllocationPct)}%", QuantGold, Modifier.weight(1f))
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            TargetBox("ENTRY", formatPrice(report.suggestedEntry, spec.priceDecimals), SignalCyan, Modifier.weight(1f))
                                            TargetBox("STOP-LOSS", formatPrice(report.suggestedStopLoss, spec.priceDecimals), BearishCrimson, Modifier.weight(1f))
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            TargetBox("TAKE-PROFIT", formatPrice(report.suggestedTakeProfit, spec.priceDecimals), SignalEmerald, Modifier.weight(1f))
                                            TargetBox("KELLY SIZE", "${String.format(Locale.US, "%.1f", report.kellyAllocationPct)}%", QuantGold, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            Text(
                                text = report.executionThesis,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            AgentNoteCard(
                                icon = Icons.Filled.ShowChart,
                                title = "Technical Analyst Agent",
                                body = report.technicalAgentBrief,
                                accent = SignalCyan
                            )
                            AgentNoteCard(
                                icon = Icons.Filled.Psychology,
                                title = "Qlib Alpha158 Quant Agent",
                                body = report.quantFactorAgentBrief,
                                accent = SignalEmerald
                            )
                            AgentNoteCard(
                                icon = Icons.Filled.Shield,
                                title = "Risk Manager Agent",
                                body = report.riskManagerBrief,
                                accent = QuantGold
                            )
                            if (report.bullVsBearDebate.isNotBlank()) {
                                AgentNoteCard(
                                    icon = Icons.Filled.Forum,
                                    title = "TradingAgents Bull vs Bear Debate",
                                    body = report.bullVsBearDebate,
                                    accent = SignalCyan
                                )
                            }
                            if (report.dayTraderSetupBrief.isNotBlank()) {
                                AgentNoteCard(
                                    icon = Icons.Filled.Timeline,
                                    title = "Day-Trader-Skill (ORB & Time Machine)",
                                    body = report.dayTraderSetupBrief,
                                    accent = SignalEmerald
                                )
                            }
                            if (report.aiTraderPeerReview.isNotBlank()) {
                                AgentNoteCard(
                                    icon = Icons.Filled.AutoAwesome,
                                    title = "HKUDS/AI-Trader Peer-Review",
                                    body = report.aiTraderPeerReview,
                                    accent = SignalEmerald
                                )
                            }
                            if (report.newsImpactBrief.isNotBlank()) {
                                AgentNoteCard(
                                    icon = Icons.Filled.Newspaper,
                                    title = "Forex Factory News Impact",
                                    body = report.newsImpactBrief,
                                    accent = QuantGold
                                )
                            }

                            if (report.verdict != "HOLD") {
                                Button(
                                    onClick = { onExecuteAiSignal(report) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = verdictColor,
                                        contentColor = ObsidianVoid
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("execute_ai_signal_button")
                                ) {
                                    Text(
                                        text = "Execute Paper ${if (report.verdict.contains("BUY")) "LONG" else "SHORT"} (${String.format(Locale.US, "%.1f", report.kellyAllocationPct)}% Equity)",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. OpenBB / Quant Desk Copilot Q&A
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "OpenBB & Qlib Research Copilot",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Analyze current RSI & trend bias",
                            "Assess my portfolio VaR risk",
                            "Recommend a hedge strategy"
                        ).forEach { quick ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    copilotInput = quick
                                    onAskCopilot(quick)
                                },
                                label = { Text(quick) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = copilotInput,
                            onValueChange = { copilotInput = it },
                            placeholder = { Text("Ask Quant Copilot about ${uiState.selectedSymbol}...") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copilot_prompt_input")
                        )
                        IconButton(
                            onClick = {
                                if (copilotInput.isNotBlank()) {
                                    onAskCopilot(copilotInput)
                                }
                            },
                            enabled = copilotState !is AiTaskState.Loading,
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("copilot_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send prompt to Quant Copilot",
                                tint = SignalEmerald
                            )
                        }
                    }

                    when (copilotState) {
                        is AiTaskState.Idle -> Unit
                        is AiTaskState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = SignalCyan)
                                Text("Synthesizing quantitative brief...", style = MaterialTheme.typography.bodySmall, color = SignalCyan)
                            }
                        }
                        is AiTaskState.Error -> {
                            Text(
                                text = copilotState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = BearishCrimson
                            )
                        }
                        is AiTaskState.Success -> {
                            Surface(
                                color = ObsidianSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = copilotState.data,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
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
private fun TargetBox(
    label: String,
    value: String,
    accent: Color,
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
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AgentNoteCard(
    icon: ImageVector,
    title: String,
    body: String,
    accent: Color
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, color = accent)
            }
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
