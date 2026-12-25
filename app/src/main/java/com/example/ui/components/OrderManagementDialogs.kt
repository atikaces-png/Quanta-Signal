package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.MarketCatalog
import com.example.model.Position
import com.example.model.TradeOrder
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
import kotlin.math.abs

@Composable
fun EditPositionProtectionDialog(
    position: Position,
    markPrice: Double,
    onDismiss: () -> Unit,
    onSave: (stopLoss: Double?, takeProfit: Double?, trailingStopPct: Double?) -> Unit
) {
    val spec = remember(position.symbol) { MarketCatalog.find(position.symbol) }
    val dec = spec.priceDecimals
    val refPrice = if (markPrice > 0.0) markPrice else position.entryPrice

    var slInput by remember(position.id) {
        mutableStateOf(position.stopLoss?.let { String.format(Locale.US, "%.${dec}f", it) } ?: "")
    }
    var tpInput by remember(position.id) {
        mutableStateOf(position.takeProfit?.let { String.format(Locale.US, "%.${dec}f", it) } ?: "")
    }
    var trailingPct by remember(position.id) { mutableStateOf(position.trailingStopPct) }

    val parsedSl = slInput.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val parsedTp = tpInput.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()

    val slInvalidText = slInput.isNotBlank() && (parsedSl == null || parsedSl <= 0.0)
    val tpInvalidText = tpInput.isNotBlank() && (parsedTp == null || parsedTp <= 0.0)
    val slDirectionError = parsedSl != null && (
        (position.side == "LONG" && parsedSl >= refPrice) ||
            (position.side == "SHORT" && parsedSl <= refPrice)
        )
    val tpDirectionError = parsedTp != null && (
        (position.side == "LONG" && parsedTp <= refPrice) ||
            (position.side == "SHORT" && parsedTp >= refPrice)
        )
    val hasError = slInvalidText || tpInvalidText || slDirectionError || tpDirectionError

    val slSign = if (position.side == "LONG") -1.0 else 1.0
    val tpSign = if (position.side == "LONG") 1.0 else -1.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Column {
                Text(
                    text = "Automate SL / TP • ${position.symbol}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${position.side} ${position.leverage.toInt()}x • Entry ${formatPrice(position.entryPrice, dec)} • Spot ${formatPrice(refPrice, dec)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = slInput,
                    onValueChange = { slInput = it },
                    label = { Text("Stop-Loss Price") },
                    placeholder = { Text("Leave blank to disable") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = slInvalidText || slDirectionError,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_sl_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1.0, 2.0, 5.0).forEach { pct ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                val target = refPrice * (1.0 + slSign * (pct / 100.0))
                                slInput = String.format(Locale.US, "%.${dec}f", target)
                            },
                            label = { Text("-${pct.toInt()}%") }
                        )
                    }
                    val canBreakEven = (position.side == "LONG" && refPrice > position.entryPrice) ||
                        (position.side == "SHORT" && refPrice < position.entryPrice)
                    if (canBreakEven) {
                        FilterChip(
                            selected = false,
                            onClick = {
                                slInput = String.format(Locale.US, "%.${dec}f", position.entryPrice)
                            },
                            label = { Text("Break-Even") },
                            colors = FilterChipDefaults.filterChipColors(labelColor = SignalCyan)
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { slInput = "" },
                        label = { Text("Clear") }
                    )
                }

                OutlinedTextField(
                    value = tpInput,
                    onValueChange = { tpInput = it },
                    label = { Text("Take-Profit Price") },
                    placeholder = { Text("Leave blank to disable") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = tpInvalidText || tpDirectionError,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_tp_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(2.0, 4.0, 8.0).forEach { pct ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                val target = refPrice * (1.0 + tpSign * (pct / 100.0))
                                tpInput = String.format(Locale.US, "%.${dec}f", target)
                            },
                            label = { Text("+${pct.toInt()}%") }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { tpInput = "" },
                        label = { Text("Clear") }
                    )
                }

                Text(
                    text = "Automated Trailing Stop (%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(null to "Off", 1.0 to "1%", 2.0 to "2%", 3.0 to "3%", 5.0 to "5%").forEach { (pct, label) ->
                        val selected = trailingPct == pct
                        FilterChip(
                            selected = selected,
                            onClick = {
                                trailingPct = pct
                                if (pct != null && slInput.isBlank()) {
                                    val autoSl = refPrice * (1.0 + slSign * (pct / 100.0))
                                    slInput = String.format(Locale.US, "%.${dec}f", autoSl)
                                }
                            },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = QuantGold.copy(alpha = 0.2f),
                                selectedLabelColor = QuantGold
                            )
                        )
                    }
                }

                // Live Risk / Reward Projection Card
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val riskUsd = parsedSl?.let { abs(position.entryPrice - it) * position.quantity }
                        val rewardUsd = parsedTp?.let { abs(it - position.entryPrice) * position.quantity }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Projected SL Risk", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text(
                                text = riskUsd?.let { "-$${String.format(Locale.US, "%,.2f", it)}" } ?: "Unbounded",
                                style = MaterialTheme.typography.labelSmall,
                                color = BearishCrimson,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Projected TP Target", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Text(
                                text = rewardUsd?.let { "+$${String.format(Locale.US, "%,.2f", it)}" } ?: "Open",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (riskUsd != null && rewardUsd != null && riskUsd > 0.0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Risk : Reward", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                Text(
                                    text = "1 : ${String.format(Locale.US, "%.2f", rewardUsd / riskUsd)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SignalCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (hasError) {
                    val errMsg = when {
                        slInvalidText || tpInvalidText -> "Enter valid positive numbers for SL/TP."
                        slDirectionError -> if (position.side == "LONG") {
                            "LONG Stop-Loss must be below current price (${formatPrice(refPrice, dec)})."
                        } else {
                            "SHORT Stop-Loss must be above current price (${formatPrice(refPrice, dec)})."
                        }
                        else -> if (position.side == "LONG") {
                            "LONG Take-Profit must be above current price (${formatPrice(refPrice, dec)})."
                        } else {
                            "SHORT Take-Profit must be below current price (${formatPrice(refPrice, dec)})."
                        }
                    }
                    Text(
                        text = errMsg,
                        style = MaterialTheme.typography.labelSmall,
                        color = BearishCrimson
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(parsedSl, parsedTp, trailingPct) },
                enabled = !hasError,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalEmerald,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier.testTag("save_position_protection_button")
            ) {
                Text("Save Automation", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun EditPendingOrderDialog(
    order: TradeOrder,
    spotPrice: Double,
    onDismiss: () -> Unit,
    onSave: (limitPrice: Double, quantity: Double, stopLoss: Double?, takeProfit: Double?) -> Unit
) {
    val spec = remember(order.symbol) { MarketCatalog.find(order.symbol) }
    val dec = spec.priceDecimals
    val basePrice = order.limitPrice ?: spotPrice

    var limitInput by remember(order.id) {
        mutableStateOf(String.format(Locale.US, "%.${dec}f", basePrice))
    }
    var qtyInput by remember(order.id) {
        mutableStateOf(String.format(Locale.US, "%.4f", order.quantity))
    }
    var slInput by remember(order.id) {
        mutableStateOf(order.stopLoss?.let { String.format(Locale.US, "%.${dec}f", it) } ?: "")
    }
    var tpInput by remember(order.id) {
        mutableStateOf(order.takeProfit?.let { String.format(Locale.US, "%.${dec}f", it) } ?: "")
    }

    val parsedLimit = limitInput.trim().toDoubleOrNull()
    val parsedQty = qtyInput.trim().toDoubleOrNull()
    val parsedSl = slInput.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val parsedTp = tpInput.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()

    val basicInvalid = parsedLimit == null || parsedLimit <= 0.0 || parsedQty == null || parsedQty <= 0.0 ||
        (slInput.isNotBlank() && (parsedSl == null || parsedSl <= 0.0)) ||
        (tpInput.isNotBlank() && (parsedTp == null || parsedTp <= 0.0))

    val refLimit = parsedLimit ?: basePrice
    val slDirErr = parsedSl != null && (
        (order.side == "BUY" && parsedSl >= refLimit) ||
            (order.side == "SELL" && parsedSl <= refLimit)
        )
    val tpDirErr = parsedTp != null && (
        (order.side == "BUY" && parsedTp <= refLimit) ||
            (order.side == "SELL" && parsedTp >= refLimit)
        )
    val hasError = basicInvalid || slDirErr || tpDirErr

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Column {
                Text(
                    text = "Modify ${order.orderType} ${order.side} • ${order.symbol}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (spotPrice > 0.0) {
                    Text(
                        text = "Live Spot: ${formatPrice(spotPrice, dec)} • ${order.leverage.toInt()}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = limitInput,
                    onValueChange = { limitInput = it },
                    label = { Text("${order.orderType} Trigger Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_order_limit_input")
                )

                if (spotPrice > 0.0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(-2.0, -1.0, 1.0, 2.0).forEach { pct ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val target = spotPrice * (1.0 + pct / 100.0)
                                    limitInput = String.format(Locale.US, "%.${dec}f", target)
                                },
                                label = { Text("${if (pct > 0) "+" else ""}${pct.toInt()}%") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = qtyInput,
                    onValueChange = { qtyInput = it },
                    label = { Text("Order Quantity (Units)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = slInput,
                        onValueChange = { slInput = it },
                        label = { Text("Auto SL (Opt)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = slDirErr,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tpInput,
                        onValueChange = { tpInput = it },
                        label = { Text("Auto TP (Opt)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = tpDirErr,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            val slMul = if (order.side == "BUY") 0.985 else 1.015
                            val tpMul = if (order.side == "BUY") 1.03 else 0.97
                            slInput = String.format(Locale.US, "%.${dec}f", refLimit * slMul)
                            tpInput = String.format(Locale.US, "%.${dec}f", refLimit * tpMul)
                        },
                        label = { Text("Auto 1:2 Brackets") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { slInput = ""; tpInput = "" },
                        label = { Text("Clear Brackets") }
                    )
                }

                if (hasError) {
                    Text(
                        text = when {
                            slDirErr -> "Stop-Loss must sit on the loss side of trigger price (${formatPrice(refLimit, dec)})."
                            tpDirErr -> "Take-Profit must sit on the profit side of trigger price (${formatPrice(refLimit, dec)})."
                            else -> "Enter valid positive trigger price and quantity."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = BearishCrimson
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedLimit != null && parsedQty != null) {
                        onSave(parsedLimit, parsedQty, parsedSl, parsedTp)
                    }
                },
                enabled = !hasError,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalCyan,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier.testTag("save_pending_order_button")
            ) {
                Text("Update Order", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
