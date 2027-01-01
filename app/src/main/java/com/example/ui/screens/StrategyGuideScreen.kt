package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.MarketRegime
import com.example.engine.MarketRegimeSnapshot
import com.example.model.SignalScanRecord
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted

private enum class StrategyStyle(val label: String, val accent: Color) {
    MEAN_REVERSION("MEAN-REVERSION", QuantGold),
    TREND("TREND / MOMENTUM", SignalEmerald),
    SMART_MONEY("SMART MONEY", SignalCyan),
    HYBRID_ML("HYBRID / ML", SignalCyan)
}

private data class ToolGuideEntry(
    val name: String,
    val style: StrategyStyle,
    val triggerRule: String,
    val bestIn: String,
    val avoidIn: String,
    val whyOppositeNote: String? = null,
    val liveVote: String? = null
)

@Composable
fun StrategyGuideScreen(
    activeSummary: SignalScanRecord? = null,
    activeSymbol: String = "",
    activeTimeframeLabel: String = "",
    activeRegime: MarketRegimeSnapshot? = null
) {
    val freqVote = activeSummary?.freqtradeVote
    val nautilusVote = activeSummary?.nautilusVote
    val jesseVote = activeSummary?.jesseVote
    val qlibVote = activeSummary?.qlibVote
    val btVote = activeSummary?.backtestingPyVote

    val entries = listOf(
        ToolGuideEntry(
            name = "Freqtrade (RSI + BB Reversion)",
            style = StrategyStyle.MEAN_REVERSION,
            triggerRule = "Votes BUY when RSI ≤ 38 or price touches the lower Bollinger Band. Votes SELL when RSI ≥ 62 or price touches the upper Bollinger Band.",
            bestIn = "Sideways / ranging markets & clean bounce zones",
            avoidIn = "Strong breakouts and parabolic trends (it fades the trend early)",
            whyOppositeNote = "By design, Freqtrade is contrarian: it buys red dips and sells green spikes. Trend engines buy strength and sell weakness, so they naturally disagree whenever price is stretched.",
            liveVote = freqVote
        ),
        ToolGuideEntry(
            name = "Nautilus Trader (EMA Structure)",
            style = StrategyStyle.TREND,
            triggerRule = "Votes BUY when EMA 9 > EMA 21 with price holding above EMA 9; SELL when EMA 9 < EMA 21 with price below EMA 9.",
            bestIn = "Clean directional trends across 15m–4H",
            avoidIn = "Tight choppy ranges where EMAs whip back and forth",
            liveVote = nautilusVote
        ),
        ToolGuideEntry(
            name = "Jesse AI (Donchian + Volume)",
            style = StrategyStyle.TREND,
            triggerRule = "Votes BUY when price breaks an 8-bar high with volume confirmation; SELL on an 8-bar low breakdown with volume.",
            bestIn = "Session opens & volatility expansions",
            avoidIn = "Late-session fakeouts around BSL/SSL liquidity sweeps",
            liveVote = jesseVote
        ),
        ToolGuideEntry(
            name = "Backtesting.py (MACD Momentum)",
            style = StrategyStyle.TREND,
            triggerRule = "Votes BUY when MACD histogram > 0 and close rises; SELL when histogram < 0 and close drops.",
            bestIn = "Momentum continuation after pullbacks",
            avoidIn = "Flat low-volume consolidation",
            liveVote = btVote
        ),
        ToolGuideEntry(
            name = "Microsoft Qlib (Alpha158 Z-Score)",
            style = StrategyStyle.HYBRID_ML,
            triggerRule = "Combines EMA spread momentum + 5-bar return + a mild RSI mean-reversion weight into one Alpha Z-score.",
            bestIn = "Balancing trend drift against overextension",
            avoidIn = "High-impact news spikes where historical weights lag",
            liveVote = qlibVote
        ),
        ToolGuideEntry(
            name = "Order Block Retest (SMC)",
            style = StrategyStyle.SMART_MONEY,
            triggerRule = "Enters LONG on a bullish A+/A OB retest or SSL sweep reclaim; SHORT on a bearish OB retest or BSL sweep reclaim.",
            bestIn = "Killzone windows (London / NY AM) near PDH/PDL or Asian H/L",
            avoidIn = "Chasing price mid-range away from unmitigated zones"
        )
    )

    val freqConflictsWithTrend = activeSummary != null &&
        freqVote != null && freqVote != "HOLD" &&
        listOfNotNull(nautilusVote, jesseVote, btVote).any { it != "HOLD" && it != freqVote }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
            .testTag("strategy_guide_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (activeRegime != null) {
            item {
                val regColor = when (activeRegime.regime) {
                    MarketRegime.TRENDING -> SignalEmerald
                    MarketRegime.RANGING -> QuantGold
                    MarketRegime.TRANSITION -> SignalCyan
                }
                Surface(
                    color = ObsidianCard,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, regColor.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("guide_live_regime_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "LIVE REGIME: ${activeRegime.regime.label}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = regColor
                            )
                            Text(
                                text = "ADX ${String.format(java.util.Locale.US, "%.0f", activeRegime.adx)} • ER ${String.format(java.util.Locale.US, "%.2f", activeRegime.efficiencyRatio)} • BBW ${String.format(java.util.Locale.US, "%.1f", activeRegime.bbWidthPct)}%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                    fontSize = 10.sp
                                ),
                                color = TextMuted
                            )
                        }
                        Text(
                            text = "${activeRegime.favoredEnginesHint} • $activeSymbol ($activeTimeframeLabel)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = activeRegime.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Hero Explanation Card: Why Freqtrade Gives Opposite Signals
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("freqtrade_explainer_hero_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = QuantGold.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CompareArrows,
                                contentDescription = null,
                                tint = QuantGold,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Why Freqtrade Gives Opposite Signals",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Mean-reversion (contrarian) vs. Trend-following",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = PlusJakartaFontFamily
                                ),
                                color = QuantGold
                            )
                        }
                    }

                    Text(
                        text = "It is not a bug—it is how the two families of trading bots think. When price rockets higher, trend bots see strength and say BUY. Freqtrade (RSI + BB Reversion) sees a rubber band stretched too far and says SELL, expecting a pullback.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = PlusJakartaFontFamily,
                            lineHeight = 19.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Side-by-side Polarity Comparison
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PolarityBox(
                            title = "FREQTRADE",
                            subtitle = "Mean-Reversion",
                            rallyText = "Upper BB / RSI ≥ 62\n→ SELL (fade spike)",
                            dipText = "Lower BB / RSI ≤ 38\n→ BUY (catch bounce)",
                            accent = QuantGold,
                            modifier = Modifier.weight(1f)
                        )
                        PolarityBox(
                            title = "TREND BOTS",
                            subtitle = "Nautilus / Jesse / BT.PY",
                            rallyText = "Highs / EMA 9 > 21\n→ BUY (ride trend)",
                            dipText = "Lows / EMA 9 < 21\n→ SELL (ride drop)",
                            accent = SignalEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (activeSummary != null) {
                        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LIVE CHECK • $activeSymbol ($activeTimeframeLabel)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = TextMuted
                                )
                                Text(
                                    text = if (freqConflictsWithTrend) {
                                        "Freqtrade is opposing trend engines right now — price is stretched."
                                    } else {
                                        "Freqtrade is neutral or aligned with trend engines right now."
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (freqConflictsWithTrend) QuantGold else SignalEmerald
                                )
                            }
                            if (freqVote != null) {
                                VotePill(label = "FT", vote = freqVote)
                            }
                        }
                    }
                }
            }
        }

        // Quick Decision Cheat-Sheet
        item {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lightbulb,
                            contentDescription = null,
                            tint = SignalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "How To Read Disagreement",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    GuideBullet("Strong trend + active Killzone?", "Trust Nautilus, Jesse & SMC OB Retest. Treat Freqtrade's opposite signal as an early warning to tighten your stop, not an automatic reversal.")
                    GuideBullet("Choppy range near PDH / PDL or Asian H/L?", "Freqtrade shines here—its mean-reversion signal often catches the sweep before trend bots flip.")
                    GuideBullet("Both families agree?", "Highest-conviction setup: trend momentum aligns with a fresh pullback reset instead of chasing extremes.")
                }
            }
        }

        // Section Header
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Psychology,
                    contentDescription = null,
                    tint = SignalCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Bot & Signal Engine Reference",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        items(entries, key = { it.name }) { entry ->
            val isBestFit = when (activeRegime?.regime) {
                MarketRegime.TRENDING -> entry.style == StrategyStyle.TREND
                MarketRegime.RANGING -> entry.style == StrategyStyle.MEAN_REVERSION
                MarketRegime.TRANSITION -> entry.style == StrategyStyle.SMART_MONEY || entry.style == StrategyStyle.HYBRID_ML
                null -> false
            }
            ToolGuideCard(entry = entry, isBestFit = isBestFit)
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PolarityBox(
    title: String,
    subtitle: String,
    rallyText: String,
    dipText: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(accent, CircleShape)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.5f))
            Text(
                text = rallyText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    lineHeight = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = dipText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    lineHeight = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun GuideBullet(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = PlusJakartaFontFamily,
                lineHeight = 18.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ToolGuideCard(entry: ToolGuideEntry, isBestFit: Boolean = false) {
    val icon = when (entry.style) {
        StrategyStyle.MEAN_REVERSION -> Icons.Filled.SwapHoriz
        StrategyStyle.TREND -> Icons.Filled.TrendingUp
        StrategyStyle.SMART_MONEY -> Icons.Filled.ShowChart
        StrategyStyle.HYBRID_ML -> Icons.Filled.Psychology
    }

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isBestFit) 1.5.dp else 1.dp,
            color = if (isBestFit) entry.style.accent
            else if (entry.style == StrategyStyle.MEAN_REVERSION) QuantGold.copy(alpha = 0.5f)
            else ObsidianBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = entry.style.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 3.dp)
                        ) {
                            Surface(
                                color = entry.style.accent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = entry.style.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = entry.style.accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (isBestFit) {
                                Surface(
                                    color = entry.style.accent.copy(alpha = 0.24f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "BEST FIT NOW",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = entry.style.accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (entry.liveVote != null) {
                    VotePill(label = "NOW", vote = entry.liveVote)
                }
            }

            Text(
                text = entry.triggerRule,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = PlusJakartaFontFamily,
                    lineHeight = 18.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )

            entry.whyOppositeNote?.let { note ->
                Surface(
                    color = QuantGold.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, QuantGold.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = PlusJakartaFontFamily,
                            lineHeight = 16.sp
                        ),
                        color = QuantGold,
                        modifier = Modifier.padding(9.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "BEST IN",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SignalEmerald
                        )
                        Text(
                            text = entry.bestIn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "WATCH OUT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = BearishCrimson
                        )
                        Text(
                            text = entry.avoidIn,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VotePill(label: String, vote: String) {
    val color = when (vote) {
        "BUY" -> SignalEmerald
        "SELL" -> BearishCrimson
        else -> TextMuted
    }
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp
                ),
                color = TextMuted
            )
            Spacer(Modifier.width(1.dp))
            Text(
                text = vote,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = color
            )
        }
    }
}
