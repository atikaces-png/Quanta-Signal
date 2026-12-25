package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MarketCatalog
import com.example.data.formatTimeLabel
import com.example.notifications.AlertHistoryItem
import com.example.notifications.AlertHistoryType
import com.example.notifications.PriceAlertCondition
import com.example.notifications.PriceAlertRule
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted

@Composable
fun PriceAlertsAndHistorySection(
    priceAlerts: List<PriceAlertRule>,
    alertHistory: List<AlertHistoryItem>,
    spotPrices: Map<String, Double>,
    onAddAlertClick: () -> Unit,
    onTogglePriceAlert: (String, Boolean) -> Unit,
    onDeletePriceAlert: (String) -> Unit,
    onClearAlertHistory: () -> Unit
) {
    var expandAlerts by remember { mutableStateOf(priceAlerts.isNotEmpty()) }
    var expandHistory by remember { mutableStateOf(false) }

    val armedCount = remember(priceAlerts) { priceAlerts.count { it.enabled } }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.5f))

        // Collapsible Custom Price Alerts header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { expandAlerts = !expandAlerts }
                .padding(vertical = 4.dp),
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
                    tint = if (armedCount > 0) QuantGold else TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Custom Price Alerts ($armedCount armed)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            OutlinedButton(
                onClick = onAddAlertClick,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.6f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("add_price_alert_portfolio_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = QuantGold,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Add", color = QuantGold, style = MaterialTheme.typography.labelLarge)
            }
            Icon(
                imageVector = if (expandAlerts) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expandAlerts) "Collapse price alerts" else "Expand price alerts",
                tint = TextMuted,
                modifier = Modifier.padding(start = 6.dp)
            )
        }

        AnimatedVisibility(visible = expandAlerts) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (priceAlerts.isEmpty()) {
                    Text(
                        text = "No custom price alerts yet. Tap Add or the bell icon on the Trade chart.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    priceAlerts.forEach { rule ->
                        val spec = remember(rule.symbol) { MarketCatalog.find(rule.symbol) }
                        val spot = spotPrices[rule.symbol]
                        val condColor = if (rule.condition == PriceAlertCondition.ABOVE) SignalEmerald else BearishCrimson
                        val triggered = rule.triggeredAtMs != null && !rule.enabled
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (rule.enabled) condColor.copy(alpha = 0.4f) else ObsidianBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = rule.symbol,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Surface(
                                            color = condColor.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "${rule.condition.shortLabel} ${formatPrice(rule.targetPrice, spec.priceDecimals)}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = condColor,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (triggered) {
                                            Surface(
                                                color = SignalCyan.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "FIRED",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 9.sp
                                                    ),
                                                    color = SignalCyan,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    val meta = buildString {
                                        if (spot != null && spot > 0.0) {
                                            append("Spot ${formatPrice(spot, spec.priceDecimals)}")
                                        }
                                        if (rule.note.isNotBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(rule.note)
                                        }
                                    }
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = rule.enabled,
                                        onCheckedChange = { onTogglePriceAlert(rule.id, it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = ObsidianVoid,
                                            checkedTrackColor = condColor
                                        )
                                    )
                                    IconButton(
                                        onClick = { onDeletePriceAlert(rule.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete price alert",
                                            tint = TextMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.5f))

        // Collapsible Alert History Log header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { expandHistory = !expandHistory }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = SignalCyan,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Alert History Log (${alertHistory.size})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (alertHistory.isNotEmpty() && expandHistory) {
                TextButton(
                    onClick = onClearAlertHistory,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("clear_alert_history_button")
                ) {
                    Text("Clear", color = BearishCrimson, style = MaterialTheme.typography.labelLarge)
                }
            }
            Icon(
                imageVector = if (expandHistory) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expandHistory) "Collapse alert history" else "Expand alert history",
                tint = TextMuted
            )
        }

        AnimatedVisibility(visible = expandHistory) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (alertHistory.isEmpty()) {
                    Text(
                        text = "Triggered price alerts, limit fills, SL/TP exits, OB retests, liquidity sweeps, and bot signals will appear here.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    alertHistory.take(15).forEach { item ->
                        val badgeColor = when (item.type) {
                            AlertHistoryType.PRICE_ALERT -> QuantGold
                            AlertHistoryType.ORDER_FILL -> SignalCyan
                            AlertHistoryType.ORDER_EXIT -> SignalEmerald
                            AlertHistoryType.BOT_SIGNAL -> QuantGold
                            AlertHistoryType.SMC_OB -> SignalEmerald
                            AlertHistoryType.SMC_SWEEP -> QuantGold
                        }
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            modifier = Modifier.fillMaxWidth()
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
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            color = badgeColor.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(5.dp)
                                        ) {
                                            Text(
                                                text = item.type.label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontFeatureSettings = "tnum",
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = formatTimeLabel(item.timestampMs),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = TextMuted
                                    )
                                }
                                if (item.detail.isNotBlank()) {
                                    Text(
                                        text = item.detail,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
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
        }
    }
}
