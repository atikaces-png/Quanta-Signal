package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.Position
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted

@Composable
fun PositionQuickActionsRow(
    position: Position,
    markPrice: Double,
    tagPrefix: String,
    onMoveToBreakeven: () -> Unit,
    onPartialClose: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val isLong = position.side == "LONG"
    val isAtBreakeven = position.stopLoss?.let { sl ->
        if (isLong) sl >= position.entryPrice * 0.9999 else sl <= position.entryPrice * 1.0001
    } ?: false
    val isInProfit = if (isLong) markPrice > position.entryPrice else markPrice < position.entryPrice
    val canMoveToBe = isInProfit && !isAtBreakeven
    val beColor = when {
        isAtBreakeven -> SignalEmerald.copy(alpha = 0.7f)
        canMoveToBe -> SignalEmerald
        else -> TextMuted
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onMoveToBreakeven,
            enabled = canMoveToBe,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
                1.dp,
                if (canMoveToBe) SignalEmerald.copy(alpha = 0.6f)
                else if (isAtBreakeven) SignalEmerald.copy(alpha = 0.3f)
                else ObsidianBorder
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (canMoveToBe || isAtBreakeven) SignalEmerald.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface,
                contentColor = beColor,
                disabledContainerColor = if (isAtBreakeven) SignalEmerald.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                disabledContentColor = beColor
            ),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1.25f)
                .heightIn(min = 48.dp)
                .testTag("${tagPrefix}_be_${position.id}")
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = beColor,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (isAtBreakeven) "BE ✓" else "BE",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = beColor,
                maxLines = 1,
                softWrap = false
            )
        }

        listOf(0.25 to "25%", 0.50 to "50%", 0.75 to "75%").forEach { (fraction, label) ->
            OutlinedButton(
                onClick = { onPartialClose(fraction) },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.48f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = QuantGold.copy(alpha = 0.08f),
                    contentColor = QuantGold
                ),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("${tagPrefix}_partial_${(fraction * 100).toInt()}_${position.id}")
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold
                    ),
                    color = QuantGold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
