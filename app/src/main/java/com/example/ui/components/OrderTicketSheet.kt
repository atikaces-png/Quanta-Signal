package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.AssetClass
import com.example.model.MarketQuote
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderTicketSheet(
    quote: MarketQuote,
    initialSide: String,
    cashBalance: Double,
    onDismiss: () -> Unit,
    onSubmitOrder: (
        side: String,
        orderType: String,
        quantity: Double,
        limitPrice: Double?,
        leverage: Double,
        stopLoss: Double?,
        takeProfit: Double?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var side by remember(initialSide) { mutableStateOf(initialSide) }
    var orderType by remember { mutableStateOf("MARKET") }
    var notionalInput by remember { mutableStateOf("2500") }
    var limitPriceInput by remember(quote.price) {
        mutableStateOf(String.format(Locale.US, "%.${quote.priceDecimals}f", quote.price))
    }
    var stopLossInput by remember { mutableStateOf("") }
    var takeProfitInput by remember { mutableStateOf("") }
    val maxLev = if (quote.assetClass == AssetClass.STOCKS) 2.0 else 10.0
    var leverage by remember { mutableDoubleStateOf(1.0) }

    val notionalUsd = notionalInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val refPrice = if (orderType == "MARKET") quote.price else (limitPriceInput.toDoubleOrNull() ?: quote.price)
    val quantity = if (refPrice > 0.0) notionalUsd / refPrice else 0.0
    val marginRequired = notionalUsd / leverage

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Paper Order Ticket • ${quote.symbol}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Spot: $${formatPrice(quote.price, quote.priceDecimals)} • Cash: $${String.format(Locale.US, "%,.2f", cashBalance)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Side Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf("BUY" to "BUY / LONG", "SELL" to "SELL / SHORT").forEach { (key, label) ->
                    val selected = side == key
                    val activeColor = if (key == "BUY") SignalEmerald else BearishCrimson
                    Button(
                        onClick = { side = key },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) activeColor else ObsidianCard,
                            contentColor = if (selected) ObsidianVoid else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("order_side_$key")
                    ) {
                        Text(label, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Order Type
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("MARKET", "LIMIT").forEach { type ->
                    FilterChip(
                        selected = orderType == type,
                        onClick = { orderType = type },
                        label = { Text(type) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalCyan.copy(alpha = 0.2f),
                            selectedLabelColor = SignalCyan
                        )
                    )
                }
            }

            if (orderType == "LIMIT") {
                OutlinedTextField(
                    value = limitPriceInput,
                    onValueChange = { limitPriceInput = it },
                    label = { Text("Limit Execution Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = notionalInput,
                onValueChange = { notionalInput = it },
                label = { Text("Position Size (USD Notional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_notional_input")
            )

            // Quick Allocation Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(5, 10, 25, 50).forEach { pct ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            val targetUsd = ((cashBalance * leverage) * (pct / 100.0)).coerceAtLeast(100.0)
                            notionalInput = String.format(Locale.US, "%.0f", targetUsd)
                        },
                        label = { Text("${pct}%") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Leverage Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Leverage", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${leverage.roundToInt()}x",
                        style = MaterialTheme.typography.labelLarge,
                        color = SignalCyan
                    )
                }
                Slider(
                    value = leverage.toFloat(),
                    onValueChange = { leverage = it.roundToInt().toDouble().coerceIn(1.0, maxLev) },
                    valueRange = 1f..maxLev.toFloat(),
                    steps = (maxLev.toInt() - 2).coerceAtLeast(0),
                    colors = SliderDefaults.colors(thumbColor = SignalCyan, activeTrackColor = SignalCyan)
                )
            }

            // Stop-Loss & Take-Profit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = stopLossInput,
                    onValueChange = { stopLossInput = it },
                    label = { Text("Stop-Loss (Opt)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = takeProfitInput,
                    onValueChange = { takeProfitInput = it },
                    label = { Text("Take-Profit (Opt)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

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
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Estimated Units", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(String.format(Locale.US, "%.5f", quantity), style = MaterialTheme.typography.labelMedium)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Margin Required", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "$${String.format(Locale.US, "%,.2f", marginRequired)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (marginRequired > cashBalance) BearishCrimson else SignalEmerald
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (quantity > 0.0) {
                        onSubmitOrder(
                            side,
                            orderType,
                            quantity,
                            limitPriceInput.toDoubleOrNull(),
                            leverage,
                            stopLossInput.toDoubleOrNull(),
                            takeProfitInput.toDoubleOrNull()
                        )
                    }
                },
                enabled = quantity > 0.0 && marginRequired <= cashBalance,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (side == "BUY") SignalEmerald else BearishCrimson,
                    contentColor = ObsidianVoid
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_paper_order_button")
            ) {
                Text(
                    text = if (orderType == "MARKET") "Execute Paper $side" else "Place Limit $side",
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
