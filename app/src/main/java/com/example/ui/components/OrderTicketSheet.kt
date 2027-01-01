package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.engine.DailyGuardrailStatus
import com.example.engine.ExecutionCostModel
import com.example.model.AssetClass
import com.example.model.MarketQuote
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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderTicketSheet(
    quote: MarketQuote,
    initialSide: String,
    cashBalance: Double,
    accountEquity: Double = cashBalance,
    defaultRiskPct: Double = 1.0,
    initialOrderType: String = "MARKET",
    initialLimitPrice: Double? = null,
    initialStopLoss: Double? = null,
    initialTakeProfit: Double? = null,
    buyBiasPct: Int? = null,
    sellBiasPct: Int? = null,
    guardrailStatus: DailyGuardrailStatus? = null,
    onDismiss: () -> Unit,
    onSubmitOrder: (
        side: String,
        orderType: String,
        quantity: Double,
        limitPrice: Double?,
        leverage: Double,
        stopLoss: Double?,
        takeProfit: Double?,
        trailingStopPct: Double?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var side by remember(initialSide, initialLimitPrice) { mutableStateOf(initialSide) }
    var orderType by remember(initialOrderType, initialLimitPrice) { mutableStateOf(initialOrderType) }
    var notionalInput by remember { mutableStateOf("2500") }
    var limitPriceInput by remember(quote.symbol, initialLimitPrice) {
        val defaultPrice = initialLimitPrice ?: quote.price
        mutableStateOf(String.format(Locale.US, "%.${quote.priceDecimals}f", defaultPrice))
    }
    var stopLossInput by remember(quote.symbol, initialStopLoss) {
        mutableStateOf(
            initialStopLoss?.takeIf { it > 0.0 }
                ?.let { String.format(Locale.US, "%.${quote.priceDecimals}f", it) }
                ?: ""
        )
    }
    var takeProfitInput by remember(quote.symbol, initialTakeProfit) {
        mutableStateOf(
            initialTakeProfit?.takeIf { it > 0.0 }
                ?.let { String.format(Locale.US, "%.${quote.priceDecimals}f", it) }
                ?: ""
        )
    }
    var trailingStopPct by remember { mutableStateOf<Double?>(null) }
    val maxLev = if (quote.assetClass == AssetClass.STOCKS) 2.0 else 10.0
    var leverage by remember { mutableDoubleStateOf(1.0) }
    var selectedRiskPct by remember { mutableStateOf<Double?>(null) }
    var overrideGuardrail by remember { mutableStateOf(false) }
    val killSwitchActive = guardrailStatus?.killSwitchActive == true
    val guardrailBreached = guardrailStatus?.anyBreached == true && !killSwitchActive
    val blockedByGuardrail = killSwitchActive || (guardrailBreached && !overrideGuardrail)

    val effectiveEquity = accountEquity.coerceAtLeast(cashBalance).coerceAtLeast(0.0)
    val notionalUsd = notionalInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedTriggerPrice = limitPriceInput.trim().toDoubleOrNull()
    val refPrice = if (orderType == "MARKET") quote.price else (parsedTriggerPrice ?: quote.price)
    val quantity = if (refPrice > 0.0) notionalUsd / refPrice else 0.0
    val fillEstimate = remember(quote.assetClass, side, orderType, refPrice, quantity, quote.spreadBps) {
        ExecutionCostModel.estimateEntryFill(
            assetClass = quote.assetClass,
            side = side,
            orderType = orderType,
            rawPrice = refPrice.coerceAtLeast(1e-8),
            quantity = quantity,
            spreadBps = quote.spreadBps
        )
    }
    val estRoundTripUsd = remember(quote.assetClass, orderType, notionalUsd, quote.spreadBps) {
        ExecutionCostModel.estimateRoundTripCostUsd(
            assetClass = quote.assetClass,
            orderType = orderType,
            notionalUsd = notionalUsd,
            spreadBps = quote.spreadBps
        )
    }
    val marginRequired = (quantity * fillEstimate.fillPrice) / leverage
    val totalUpfrontUsd = marginRequired + fillEstimate.feeUsd

    val parsedSl = stopLossInput.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val parsedTp = takeProfitInput.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()
    val slInvalidText = stopLossInput.isNotBlank() && (parsedSl == null || parsedSl <= 0.0)
    val tpInvalidText = takeProfitInput.isNotBlank() && (parsedTp == null || parsedTp <= 0.0)
    val slDirectionError = parsedSl != null && refPrice > 0.0 && (
        (side == "BUY" && parsedSl >= refPrice) ||
            (side == "SELL" && parsedSl <= refPrice)
        )
    val tpDirectionError = parsedTp != null && refPrice > 0.0 && (
        (side == "BUY" && parsedTp <= refPrice) ||
            (side == "SELL" && parsedTp >= refPrice)
        )
    val triggerInvalid = orderType != "MARKET" && (parsedTriggerPrice == null || parsedTriggerPrice <= 0.0)
    val hasOrderError = triggerInvalid || slInvalidText || tpInvalidText || slDirectionError || tpDirectionError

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Order Ticket • ${quote.symbol}",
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
                listOf(
                    Triple("BUY", "BUY / LONG", buyBiasPct),
                    Triple("SELL", "SELL / SHORT", sellBiasPct)
                ).forEach { (key, label, pct) ->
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
                        Text(
                            text = if (pct != null) "$key $pct%" else label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Order Type (MARKET / LIMIT / STOP)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("MARKET", "LIMIT", "STOP").forEach { type ->
                    FilterChip(
                        selected = orderType == type,
                        onClick = { orderType = type },
                        label = { Text(type) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalCyan.copy(alpha = 0.2f),
                            selectedLabelColor = SignalCyan
                        ),
                        modifier = Modifier.testTag("order_type_$type")
                    )
                }
            }

            if (orderType != "MARKET") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = limitPriceInput,
                        onValueChange = { limitPriceInput = it },
                        label = { Text(if (orderType == "LIMIT") "Limit Trigger Price" else "Stop Breakout Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = triggerInvalid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("order_trigger_price_input")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(-2.0, -1.0, -0.5, 0.5, 1.0, 2.0).forEach { pct ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val target = quote.price * (1.0 + pct / 100.0)
                                    limitPriceInput = String.format(Locale.US, "%.${quote.priceDecimals}f", target)
                                },
                                label = { Text("${if (pct > 0) "+" else ""}$pct%") }
                            )
                        }
                    }
                    Text(
                        text = if (orderType == "LIMIT") {
                            "Auto-fills when spot reaches your limit price (favorable fill)."
                        } else {
                            "Auto-fills on momentum breakout through your stop-entry price."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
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

            // Quick Allocation Chips (% of Buying Power)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(5, 10, 25, 50).forEach { pct ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            selectedRiskPct = null
                            val targetUsd = ((cashBalance * leverage) * (pct / 100.0)).coerceAtLeast(100.0)
                            notionalInput = String.format(Locale.US, "%.0f", targetUsd)
                        },
                        label = { Text("${pct}%") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Risk-Based Position Sizing from Stop-Loss Distance
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val slValidForSizing = parsedSl != null && parsedSl > 0.0 && !slDirectionError && refPrice > 0.0
                val riskPresets = remember(defaultRiskPct) {
                    listOf(0.5, 1.0, 2.0, 3.0)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Risk % Size (from Stop-Loss)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (slValidForSizing) SignalEmerald else TextMuted
                    )
                    if (slValidForSizing && selectedRiskPct != null) {
                        Text(
                            text = "Target Risk: $${String.format(Locale.US, "%,.0f", effectiveEquity * (selectedRiskPct!! / 100.0))}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SignalEmerald
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    riskPresets.forEach { rPct ->
                        val isSelected = selectedRiskPct == rPct
                        FilterChip(
                            selected = isSelected,
                            enabled = slValidForSizing,
                            onClick = {
                                val slPrice = parsedSl ?: return@FilterChip
                                val riskPerUnit = abs(refPrice - slPrice)
                                if (riskPerUnit > 0.0 && refPrice > 0.0) {
                                    val riskDollars = effectiveEquity * (rPct / 100.0)
                                    val rawUnits = riskDollars / riskPerUnit
                                    val maxNotional = (cashBalance * leverage * 0.99).coerceAtLeast(0.0)
                                    val sizedNotional = (rawUnits * refPrice).coerceIn(10.0, maxNotional.coerceAtLeast(10.0))
                                    selectedRiskPct = rPct
                                    notionalInput = String.format(Locale.US, "%.0f", sizedNotional)
                                }
                            },
                            label = {
                                Text(
                                    text = "${if (rPct % 1.0 == 0.0) rPct.toInt() else rPct}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalEmerald.copy(alpha = 0.2f),
                                selectedLabelColor = SignalEmerald
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("order_risk_pct_${rPct}")
                        )
                    }
                }
                if (!slValidForSizing) {
                    Text(
                        text = "Enter a valid Stop-Loss below/above entry to auto-size by Risk %.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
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

            // Automated Stop-Loss & Take-Profit Brackets
            Text(
                text = "Automated SL / TP Exit Brackets",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val slSign = if (side == "BUY") -1.0 else 1.0
                val tpSign = if (side == "BUY") 1.0 else -1.0
                listOf(
                    Triple(1.0, 2.0, "1% / 2%"),
                    Triple(1.5, 3.0, "1.5% / 3%"),
                    Triple(2.0, 6.0, "2% / 6%")
                ).forEach { (slPct, tpPct, label) ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            if (refPrice > 0.0) {
                                stopLossInput = String.format(Locale.US, "%.${quote.priceDecimals}f", refPrice * (1.0 + slSign * slPct / 100.0))
                                takeProfitInput = String.format(Locale.US, "%.${quote.priceDecimals}f", refPrice * (1.0 + tpSign * tpPct / 100.0))
                            }
                        },
                        label = { Text(label) }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        stopLossInput = ""
                        takeProfitInput = ""
                        trailingStopPct = null
                    },
                    label = { Text("Clear") }
                )
            }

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
                    isError = slInvalidText || slDirectionError,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("order_sl_input")
                )
                OutlinedTextField(
                    value = takeProfitInput,
                    onValueChange = { takeProfitInput = it },
                    label = { Text("Take-Profit (Opt)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = tpInvalidText || tpDirectionError,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("order_tp_input")
                )
            }

            if (orderType == "MARKET") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trail SL:", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    listOf(null to "Off", 1.0 to "1%", 2.0 to "2%", 3.0 to "3%", 5.0 to "5%").forEach { (pct, label) ->
                        val selected = trailingStopPct == pct
                        FilterChip(
                            selected = selected,
                            onClick = { trailingStopPct = pct },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = QuantGold.copy(alpha = 0.2f),
                                selectedLabelColor = QuantGold
                            )
                        )
                    }
                }
            }

            if (hasOrderError) {
                val errText = when {
                    triggerInvalid -> "Enter a valid positive trigger price."
                    slInvalidText || tpInvalidText -> "Enter valid positive prices for Stop-Loss and Take-Profit."
                    slDirectionError -> if (side == "BUY") {
                        "Stop-Loss for BUY must be below ${formatPrice(refPrice, quote.priceDecimals)}."
                    } else {
                        "Stop-Loss for SELL must be above ${formatPrice(refPrice, quote.priceDecimals)}."
                    }
                    else -> if (side == "BUY") {
                        "Take-Profit for BUY must be above ${formatPrice(refPrice, quote.priceDecimals)}."
                    } else {
                        "Take-Profit for SELL must be below ${formatPrice(refPrice, quote.priceDecimals)}."
                    }
                }
                Text(
                    text = errText,
                    style = MaterialTheme.typography.labelSmall,
                    color = BearishCrimson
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
                        Text(
                            String.format(Locale.US, "%.5f", quantity),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontFeatureSettings = "tnum")
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val fillLabel = if (fillEstimate.isMaker) "Est. Fill (Maker, 0 slip)" else "Est. Fill (${String.format(Locale.US, "%.1f", fillEstimate.slippageBps)} bps slip)"
                        Text(fillLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatPrice(fillEstimate.fillPrice, quote.priceDecimals),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontFeatureSettings = "tnum"),
                            color = SignalCyan
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Est. Entry Fee (${String.format(Locale.US, "%.1f", fillEstimate.feeBps)} bps)", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Text(
                            "-$${String.format(Locale.US, "%,.2f", fillEstimate.feeUsd)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontFeatureSettings = "tnum"),
                            color = QuantGold
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Est. Round-Trip Cost", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        Text(
                            "~$${String.format(Locale.US, "%,.2f", estRoundTripUsd)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontFeatureSettings = "tnum"),
                            color = TextMuted
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Margin + Fee Required", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "$${String.format(Locale.US, "%,.2f", totalUpfrontUsd)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = SpaceGroteskFontFamily, fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
                            color = if (totalUpfrontUsd > cashBalance) BearishCrimson else SignalEmerald
                        )
                    }
                    if (parsedSl != null && refPrice > 0.0 && quantity > 0.0) {
                        val maxLoss = abs(fillEstimate.fillPrice - parsedSl) * quantity
                        val eqRiskPct = if (effectiveEquity > 0.0) (maxLoss / effectiveEquity) * 100.0 else 0.0
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Stop-Loss Risk (% Equity)", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            Text(
                                "-$${String.format(Locale.US, "%,.2f", maxLoss)} (${String.format(Locale.US, "%.2f", eqRiskPct)}%)",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontFeatureSettings = "tnum"),
                                color = BearishCrimson
                            )
                        }
                    }
                    if (parsedTp != null && refPrice > 0.0 && quantity > 0.0) {
                        val targetProfit = abs(parsedTp - fillEstimate.fillPrice) * quantity
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Automated Take-Profit", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            Text("+$${String.format(Locale.US, "%,.2f", targetProfit)}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontFeatureSettings = "tnum"), color = SignalEmerald)
                        }
                    }
                    if (parsedSl != null && parsedTp != null && !slDirectionError && !tpDirectionError) {
                        val riskDist = abs(fillEstimate.fillPrice - parsedSl)
                        val rewardDist = abs(parsedTp - fillEstimate.fillPrice)
                        if (riskDist > 0.0) {
                            val rr = rewardDist / riskDist
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Risk : Reward (R:R)", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                                Text(
                                    "1 : ${String.format(Locale.US, "%.2f", rr)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (rr >= 2.0) SignalEmerald else if (rr >= 1.2) QuantGold else BearishCrimson
                                )
                            }
                        }
                    }
                }
            }

            if (guardrailStatus != null && (killSwitchActive || guardrailBreached)) {
                Surface(
                    color = BearishCrimson.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BearishCrimson.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("order_guardrail_warning_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = BearishCrimson
                            )
                            Text(
                                text = if (killSwitchActive) "Kill Switch Active" else "Daily Risk Guardrail Reached",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = BearishCrimson
                            )
                        }
                        guardrailStatus.reasons.forEach { reason ->
                            Text(
                                text = "• $reason",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (guardrailBreached) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Override guardrail for this order",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = QuantGold
                                )
                                Switch(
                                    checked = overrideGuardrail,
                                    onCheckedChange = { overrideGuardrail = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ObsidianVoid,
                                        checkedTrackColor = QuantGold
                                    ),
                                    modifier = Modifier.testTag("order_guardrail_override_switch")
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (quantity > 0.0 && !hasOrderError && !blockedByGuardrail) {
                        onSubmitOrder(
                            side,
                            orderType,
                            quantity,
                            if (orderType == "MARKET") null else parsedTriggerPrice,
                            leverage,
                            parsedSl,
                            parsedTp,
                            if (orderType == "MARKET") trailingStopPct else null
                        )
                    }
                },
                enabled = quantity > 0.0 && totalUpfrontUsd <= cashBalance && !hasOrderError && !blockedByGuardrail,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (guardrailBreached && overrideGuardrail) QuantGold
                    else if (side == "BUY") SignalEmerald else BearishCrimson,
                    contentColor = ObsidianVoid
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_paper_order_button")
            ) {
                Text(
                    text = when (orderType) {
                        "MARKET" -> "Execute Paper $side"
                        "STOP" -> "Place Stop $side"
                        else -> "Place Limit $side"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
