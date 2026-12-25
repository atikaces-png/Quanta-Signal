package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.unit.sp
import com.example.data.MarketCatalog
import com.example.notifications.PriceAlertCondition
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
fun CreatePriceAlertDialog(
    initialSymbol: String,
    spotPrices: Map<String, Double>,
    onDismiss: () -> Unit,
    onCreate: (symbol: String, condition: PriceAlertCondition, targetPrice: Double, note: String) -> Unit
) {
    var selectedSymbol by remember(initialSymbol) { mutableStateOf(initialSymbol) }
    val spec = remember(selectedSymbol) { MarketCatalog.find(selectedSymbol) }
    val spot = spotPrices[spec.symbol] ?: 0.0
    var condition by remember { mutableStateOf(PriceAlertCondition.ABOVE) }
    var targetInput by remember(selectedSymbol, spot > 0.0) {
        val defaultTarget = if (spot > 0.0) spot * 1.01 else 0.0
        mutableStateOf(
            if (defaultTarget > 0.0) String.format(Locale.US, "%.${spec.priceDecimals}f", defaultTarget) else ""
        )
    }
    var noteInput by remember { mutableStateOf("") }

    val parsedTarget = targetInput.trim().toDoubleOrNull()
    val isValid = parsedTarget != null && parsedTarget > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Set Price Alert",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (spot > 0.0) {
                        "${spec.symbol} • Spot ${formatPrice(spot, spec.priceDecimals)}"
                    } else {
                        spec.symbol
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = SignalCyan
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MarketCatalog.instruments.take(10).forEach { inst ->
                        val active = inst.symbol == selectedSymbol
                        FilterChip(
                            selected = active,
                            onClick = { selectedSymbol = inst.symbol },
                            label = {
                                Text(
                                    text = inst.symbol,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalCyan.copy(alpha = 0.18f),
                                selectedLabelColor = SignalCyan
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PriceAlertCondition.entries.forEach { cond ->
                        val selected = condition == cond
                        val accent = if (cond == PriceAlertCondition.ABOVE) SignalEmerald else BearishCrimson
                        Surface(
                            color = if (selected) accent.copy(alpha = 0.18f) else ObsidianCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (selected) accent else ObsidianBorder),
                            onClick = { condition = cond },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("alert_cond_${cond.name}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${cond.shortLabel} ${if (cond == PriceAlertCondition.ABOVE) "Above" else "Below"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) accent else TextMuted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { targetInput = it },
                    label = { Text("Target Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = targetInput.isNotBlank() && !isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("price_alert_target_input")
                )

                if (spot > 0.0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(-2.0, -1.0, -0.5, 0.5, 1.0, 2.0, 5.0).forEach { pct ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    condition = if (pct >= 0.0) PriceAlertCondition.ABOVE else PriceAlertCondition.BELOW
                                    val price = spot * (1.0 + pct / 100.0)
                                    targetInput = String.format(Locale.US, "%.${spec.priceDecimals}f", price)
                                },
                                label = { Text("${if (pct > 0) "+" else ""}${pct}%") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it.take(80) },
                    label = { Text("Note (Optional)") },
                    placeholder = { Text("e.g. Breakout level, key support") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("price_alert_note_input")
                )

                Text(
                    text = "One-shot alert notifies and logs automatically to Alert History when price crosses your target.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedTarget != null && parsedTarget > 0.0) {
                        onCreate(spec.symbol, condition, parsedTarget, noteInput.trim())
                    }
                },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = QuantGold,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_price_alert_button")
            ) {
                Text("Create Alert", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = TextMuted)
            }
        }
    )
}
