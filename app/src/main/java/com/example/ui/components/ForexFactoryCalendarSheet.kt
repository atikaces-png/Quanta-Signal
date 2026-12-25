package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AssetClass
import com.example.model.EconomicNewsEvent
import com.example.model.InstrumentSpec
import com.example.model.NewsImpactLevel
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
import kotlin.math.abs

private enum class CalendarImpactFilter(val label: String) {
    ALL("All"),
    HIGH("High"),
    MEDIUM("Med"),
    LOW("Low")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForexFactoryCalendarSheet(
    events: List<EconomicNewsEvent>,
    feedStatus: String,
    activeSpec: InstrumentSpec,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var impactFilter by remember { mutableStateOf(CalendarImpactFilter.ALL) }
    var pairOnly by remember { mutableStateOf(false) }

    val targetCurrencies = remember(activeSpec) {
        when (activeSpec.assetClass) {
            AssetClass.FOREX -> setOfNotNull(
                activeSpec.forexBase?.uppercase(Locale.US),
                activeSpec.forexQuote?.uppercase(Locale.US)
            )
            AssetClass.CRYPTO, AssetClass.STOCKS -> setOf("USD")
        }
    }

    val nowMs = remember(events) { System.currentTimeMillis() }
    val filteredEvents = remember(events, impactFilter, pairOnly, targetCurrencies) {
        events.filter { ev ->
            val matchesCurrency = !pairOnly || ev.currency.uppercase(Locale.US) in targetCurrencies
            val matchesImpact = when (impactFilter) {
                CalendarImpactFilter.ALL -> true
                CalendarImpactFilter.HIGH -> ev.impact == NewsImpactLevel.HIGH
                CalendarImpactFilter.MEDIUM -> ev.impact == NewsImpactLevel.MEDIUM
                CalendarImpactFilter.LOW -> ev.impact == NewsImpactLevel.LOW
            }
            matchesCurrency && matchesImpact
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        modifier = Modifier.testTag("ff_calendar_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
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
                    Icon(
                        imageVector = Icons.Filled.Newspaper,
                        contentDescription = null,
                        tint = QuantGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Forex Factory Calendar",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = feedStatus,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            ),
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("ff_sheet_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh Forex Factory calendar",
                            tint = SignalCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("ff_sheet_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close calendar",
                            tint = TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = pairOnly,
                    onClick = { pairOnly = !pairOnly },
                    label = {
                        Text(
                            text = "${activeSpec.symbol} (${targetCurrencies.joinToString("/")})",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (pairOnly) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SignalCyan.copy(alpha = 0.18f),
                        selectedLabelColor = SignalCyan
                    ),
                    modifier = Modifier.testTag("ff_filter_pair_chip")
                )

                CalendarImpactFilter.entries.forEach { f ->
                    val chipColor = when (f) {
                        CalendarImpactFilter.HIGH -> BearishCrimson
                        CalendarImpactFilter.MEDIUM -> QuantGold
                        CalendarImpactFilter.LOW -> SignalCyan
                        CalendarImpactFilter.ALL -> SignalEmerald
                    }
                    FilterChip(
                        selected = impactFilter == f,
                        onClick = { impactFilter = f },
                        label = {
                            Text(
                                text = f.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (impactFilter == f) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = chipColor.copy(alpha = 0.18f),
                            selectedLabelColor = chipColor
                        ),
                        modifier = Modifier.testTag("ff_filter_${f.name.lowercase(Locale.US)}")
                    )
                }
            }

            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.6f))

            if (filteredEvents.isEmpty()) {
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EventBusy,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (events.isEmpty()) {
                                "No calendar events loaded yet. Tap refresh to sync Forex Factory."
                            } else {
                                "No events match your current currency/impact filters."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredEvents) { ev ->
                        CalendarEventRow(event = ev, nowMs = nowMs)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun CalendarEventRow(
    event: EconomicNewsEvent,
    nowMs: Long
) {
    val impactColor = when (event.impact) {
        NewsImpactLevel.HIGH -> BearishCrimson
        NewsImpactLevel.MEDIUM -> QuantGold
        NewsImpactLevel.LOW -> SignalCyan
        NewsImpactLevel.CALM -> SignalEmerald
    }
    val diffMin = ((event.timestampMs - nowMs) / 60_000L).toInt()
    val countdown = when {
        diffMin in -30..15 -> "LIVE"
        diffMin in 16..59 -> "in ${diffMin}m"
        diffMin >= 60 && diffMin < 1440 -> "in ${diffMin / 60}h ${diffMin % 60}m"
        diffMin >= 1440 -> "in ${diffMin / 1440}d"
        diffMin > -1440 -> "${abs(diffMin) / 60}h ago"
        else -> "${abs(diffMin) / 1440}d ago"
    }
    val isUpcoming = diffMin >= -30

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (event.impact == NewsImpactLevel.HIGH && isUpcoming) {
                BearishCrimson.copy(alpha = 0.45f)
            } else {
                ObsidianBorder
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = impactColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = event.impact.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = impactColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        color = SignalCyan.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = event.currency,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SignalCyan,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = "${event.formattedTime} • $countdown",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum",
                        fontSize = 10.sp,
                        fontWeight = if (countdown == "LIVE") FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (countdown == "LIVE") BearishCrimson else if (isUpcoming) SignalEmerald else TextMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (event.forecast.isNotBlank() || event.previous.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (event.forecast.isNotBlank()) {
                        Text(
                            text = "Fcst: ${event.forecast}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                                fontSize = 10.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (event.previous.isNotBlank()) {
                        Text(
                            text = "Prev: ${event.previous}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum",
                                fontSize = 10.5.sp
                            ),
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}
