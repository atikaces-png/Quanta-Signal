package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.DailyGuardrailSettings
import com.example.engine.DailyGuardrailStatus
import com.example.engine.GuardrailSeverity
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted
import java.util.Locale

private fun severityColor(severity: GuardrailSeverity): Color = when (severity) {
    GuardrailSeverity.ARMED -> SignalEmerald
    GuardrailSeverity.CAUTION -> QuantGold
    GuardrailSeverity.BREACHED -> BearishCrimson
    GuardrailSeverity.HALTED -> BearishCrimson
}

@Composable
fun DailyGuardrailCompactBanner(
    status: DailyGuardrailStatus,
    onOpenRiskTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (!status.enabled && !status.killSwitchActive) TextMuted else severityColor(status.severity)
    val badgeText = if (!status.enabled && !status.killSwitchActive) "OFF" else status.severity.label

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (status.anyBreached) BearishCrimson.copy(alpha = 0.58f)
            else if (status.severity == GuardrailSeverity.CAUTION) QuantGold.copy(alpha = 0.45f)
            else ObsidianBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenRiskTab)
            .testTag("terminal_daily_guardrail_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (status.anyBreached) Icons.Filled.Warning else Icons.Filled.Shield,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Daily Guardrails",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = accent,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Trades ${status.tradesTodayCount}/${status.maxDailyTrades} • Open ${status.openPositionsCount}/${status.maxOpenPositions}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontSize = 10.sp
                        ),
                        color = if (status.tradesLimitBreached || status.openPositionsBreached) BearishCrimson else TextMuted,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = "Manage daily guardrails",
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (status.enabled || status.killSwitchActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { status.dailyLossProgress },
                        color = if (status.dailyLossBreached) BearishCrimson else if (status.dailyLossProgress >= 0.7f) QuantGold else SignalEmerald,
                        trackColor = ObsidianSurface,
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = "Loss ${String.format(Locale.US, "%.2f", status.dailyLossPctUsed)}% / ${String.format(Locale.US, "%.1f", status.dailyLossLimitPct)}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontSize = 10.sp
                        ),
                        color = if (status.dailyLossBreached) BearishCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (status.reasons.isNotEmpty()) {
                Text(
                    text = status.reasons.first(),
                    style = MaterialTheme.typography.labelSmall,
                    color = BearishCrimson,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun DailyGuardrailControlCard(
    status: DailyGuardrailStatus,
    settings: DailyGuardrailSettings,
    onUpdateSettings: (DailyGuardrailSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (!settings.enabled && !status.killSwitchActive) TextMuted else severityColor(status.severity)

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (status.anyBreached) BearishCrimson.copy(alpha = 0.55f) else ObsidianBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("risk_daily_guardrails_card")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(accent, CircleShape)
                    )
                    Column {
                        Text(
                            text = "Daily Risk Guardrails",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Soft warning with manual override in Order Ticket",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = { onUpdateSettings(settings.copy(enabled = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianCard,
                        checkedTrackColor = SignalEmerald
                    ),
                    modifier = Modifier.testTag("guardrails_enable_switch")
                )
            }

            GuardrailMeterRow(
                label = "Daily Loss Used (UTC)",
                valueText = "${String.format(Locale.US, "%.2f", status.dailyLossPctUsed)}% / ${String.format(Locale.US, "%.1f", status.dailyLossLimitPct)}%",
                progress = status.dailyLossProgress,
                barColor = if (status.dailyLossBreached) BearishCrimson else if (status.dailyLossProgress >= 0.7f) QuantGold else SignalEmerald
            )

            GuardrailStepperRow(
                label = "Trades Today",
                count = status.tradesTodayCount,
                limit = settings.maxDailyTrades,
                progress = status.tradesProgress,
                breached = status.tradesLimitBreached,
                tagPrefix = "guardrail_max_trades",
                onDecrement = {
                    if (settings.maxDailyTrades > 1) {
                        onUpdateSettings(settings.copy(maxDailyTrades = settings.maxDailyTrades - 1))
                    }
                },
                onIncrement = {
                    if (settings.maxDailyTrades < 50) {
                        onUpdateSettings(settings.copy(maxDailyTrades = settings.maxDailyTrades + 1))
                    }
                }
            )

            GuardrailStepperRow(
                label = "Max Open Positions",
                count = status.openPositionsCount,
                limit = settings.maxOpenPositions,
                progress = status.openPositionsProgress,
                breached = status.openPositionsBreached,
                tagPrefix = "guardrail_max_open",
                onDecrement = {
                    if (settings.maxOpenPositions > 1) {
                        onUpdateSettings(settings.copy(maxOpenPositions = settings.maxOpenPositions - 1))
                    }
                },
                onIncrement = {
                    if (settings.maxOpenPositions < 25) {
                        onUpdateSettings(settings.copy(maxOpenPositions = settings.maxOpenPositions + 1))
                    }
                }
            )

            if (status.reasons.isNotEmpty()) {
                Surface(
                    color = BearishCrimson.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BearishCrimson.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        status.reasons.forEach { reason ->
                            Text(
                                text = "• $reason",
                                style = MaterialTheme.typography.labelSmall,
                                color = BearishCrimson
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardrailMeterRow(
    label: String,
    valueText: String,
    progress: Float,
    barColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                ),
                color = barColor
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            color = barColor,
            trackColor = ObsidianSurface,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun GuardrailStepperRow(
    label: String,
    count: Int,
    limit: Int,
    progress: Float,
    breached: Boolean,
    tagPrefix: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    val barColor = if (breached) BearishCrimson else if (progress >= 0.75f) QuantGold else SignalCyan
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$count / $limit",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = barColor
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("${tagPrefix}_dec")
                ) {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Remove,
                                contentDescription = "Decrease $label limit",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(2.dp))
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("${tagPrefix}_inc")
                ) {
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Increase $label limit",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            color = barColor,
            trackColor = ObsidianSurface,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}
