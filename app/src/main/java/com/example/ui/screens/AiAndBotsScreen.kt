package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AgentAnalysisReport
import com.example.model.BacktestResult
import com.example.model.BotStrategy
import com.example.ui.AiTaskState
import com.example.ui.BotSignalAlert
import com.example.ui.TerminalUiState
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.TextMuted

@Composable
fun AiAndBotsScreen(
    uiState: TerminalUiState,
    agentReportState: AiTaskState<AgentAnalysisReport>,
    copilotState: AiTaskState<String>,
    strategies: List<BotStrategy>,
    backtests: List<BacktestResult>,
    aiStrategyDraftState: AiTaskState<BotStrategy>,
    onRunMultiAgentAnalysis: () -> Unit,
    onExecuteAiSignal: (AgentAnalysisReport) -> Unit,
    onAskCopilot: (String) -> Unit,
    onSynthesizeStrategy: (String) -> Unit,
    onSaveStrategy: (BotStrategy) -> Unit,
    onToggleBotActive: (BotStrategy) -> Unit,
    onDeleteStrategy: (String) -> Unit,
    onRunBacktest: (BotStrategy) -> Unit,
    pendingBotAlerts: List<BotSignalAlert> = emptyList(),
    onConfirmBotAlert: (BotSignalAlert) -> Unit = {},
    onDismissBotAlert: (String) -> Unit = {}
) {
    var selectedMode by rememberSaveable { mutableIntStateOf(0) } // 0 = AI Agents, 1 = Automated Bots, 2 = Strategy Guide

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = ObsidianCard,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(
                    onClick = { selectedMode = 0 },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (selectedMode == 0) SignalCyan.copy(alpha = 0.2f) else ObsidianSurface,
                        contentColor = if (selectedMode == 0) SignalCyan else TextMuted
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("mode_ai_agents")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Agents",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selectedMode == 0) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = { selectedMode = 1 },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (selectedMode == 1) QuantGold.copy(alpha = 0.2f) else ObsidianSurface,
                        contentColor = if (selectedMode == 1) QuantGold else TextMuted
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .heightIn(min = 48.dp)
                        .testTag("mode_bot_lab")
                ) {
                    Icon(Icons.Filled.PrecisionManufacturing, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    val alertSuffix = if (pendingBotAlerts.isNotEmpty()) "!" else ""
                    Text(
                        text = "Bots (${strategies.size})$alertSuffix",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = if (selectedMode == 1) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = { selectedMode = 2 },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (selectedMode == 2) SignalCyan.copy(alpha = 0.2f) else ObsidianSurface,
                        contentColor = if (selectedMode == 2) SignalCyan else TextMuted
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("mode_strategy_guide")
                ) {
                    Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Guide",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selectedMode == 2) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        when (selectedMode) {
            0 -> AiTradingAgentsScreen(
                uiState = uiState,
                agentReportState = agentReportState,
                copilotState = copilotState,
                onRunMultiAgentAnalysis = onRunMultiAgentAnalysis,
                onExecuteAiSignal = onExecuteAiSignal,
                onAskCopilot = onAskCopilot
            )
            1 -> BotsAndBacktestScreen(
                uiState = uiState,
                strategies = strategies,
                backtests = backtests,
                aiStrategyDraftState = aiStrategyDraftState,
                onSynthesizeStrategy = onSynthesizeStrategy,
                onSaveStrategy = onSaveStrategy,
                onToggleBotActive = onToggleBotActive,
                onDeleteStrategy = onDeleteStrategy,
                onRunBacktest = onRunBacktest,
                pendingBotAlerts = pendingBotAlerts,
                onConfirmBotAlert = onConfirmBotAlert,
                onDismissBotAlert = onDismissBotAlert
            )
            else -> {
                val activeRegime = androidx.compose.runtime.remember(uiState.candles) {
                    com.example.engine.MarketRegimeEngine.detectFromCandles(uiState.candles)
                }
                StrategyGuideScreen(
                    activeSummary = uiState.latestChartScanSummary,
                    activeSymbol = uiState.selectedSymbol,
                    activeTimeframeLabel = uiState.selectedTimeframe.label,
                    activeRegime = activeRegime
                )
            }
        }
    }
}
