package com.example.engine

import androidx.compose.ui.graphics.Color
import com.example.model.Candle
import com.example.model.Timeframe
import com.example.ui.theme.BearishCrimson
import com.example.ui.theme.QuantGold
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class TradingSessionId(
    val label: String,
    val shortLabel: String,
    val utcStartHour: Int,
    val utcEndHour: Int,
    val summary: String,
    val accent: Color
) {
    ASIAN(
        label = "Asian Killzone",
        shortLabel = "ASIAN",
        utcStartHour = 0,
        utcEndHour = 5,
        summary = "Accumulation range • watch Asian H/L liquidity sweeps",
        accent = SignalCyan
    ),
    LONDON(
        label = "London Killzone",
        shortLabel = "LDN",
        utcStartHour = 7,
        utcEndHour = 10,
        summary = "European open expansion • FX & major breakout setups",
        accent = SignalEmerald
    ),
    NY_AM(
        label = "New York AM",
        shortLabel = "NY AM",
        utcStartHour = 12,
        utcEndHour = 15,
        summary = "London–NY overlap peak liquidity & reversal window",
        accent = QuantGold
    ),
    NY_PM(
        label = "New York PM",
        shortLabel = "NY PM",
        utcStartHour = 18,
        utcEndHour = 20,
        summary = "Afternoon continuation & US session rebalancing",
        accent = BearishCrimson
    )
}

data class MarketSessionStatus(
    val activeSession: TradingSessionId?,
    val nextSession: TradingSessionId,
    val countdownLabel: String,
    val utcTimeLabel: String,
    val isKillzoneActive: Boolean,
    val progressFraction: Float
)

data class SessionSpan(
    val session: TradingSessionId,
    val startLocalIndex: Int,
    val endLocalIndex: Int
)

data class SessionScheduleRow(
    val session: TradingSessionId,
    val utcWindowLabel: String,
    val localWindowLabel: String,
    val isActive: Boolean,
    val statusText: String,
    val progressFraction: Float
)

data class AsianRangeLevel(
    val high: Double,
    val low: Double,
    val startLocalIndex: Int,
    val endLocalIndex: Int,
    val highSwept: Boolean,
    val lowSwept: Boolean
)

data class KeyLiquidityLevels(
    val pdh: Double?,
    val pdl: Double?,
    val pdhSwept: Boolean = false,
    val pdlSwept: Boolean = false,
    val pwh: Double?,
    val pwl: Double?,
    val pwhSwept: Boolean = false,
    val pwlSwept: Boolean = false,
    val dailyLabel: String = ""
)

object MarketSessionEngine {

    private val utcZone: TimeZone = TimeZone.getTimeZone("UTC")

    fun sessionForTimestamp(timestampMs: Long): TradingSessionId? {
        val cal = Calendar.getInstance(utcZone).apply { timeInMillis = timestampMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return TradingSessionId.entries.firstOrNull { hour >= it.utcStartHour && hour < it.utcEndHour }
    }

    fun evaluateNow(nowMs: Long = System.currentTimeMillis()): MarketSessionStatus {
        val cal = Calendar.getInstance(utcZone).apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val minuteOfDay = hour * 60 + minute
        val utcFmt = SimpleDateFormat("HH:mm 'UTC'", Locale.US).apply { timeZone = utcZone }
        val utcTimeLabel = utcFmt.format(Date(nowMs))

        val active = TradingSessionId.entries.firstOrNull { hour >= it.utcStartHour && hour < it.utcEndHour }
        if (active != null) {
            val startMin = active.utcStartHour * 60
            val endMin = active.utcEndHour * 60
            val total = (endMin - startMin).coerceAtLeast(1)
            val elapsed = (minuteOfDay - startMin).coerceIn(0, total)
            val remaining = (endMin - minuteOfDay).coerceAtLeast(1)
            val nextIdx = (TradingSessionId.entries.indexOf(active) + 1) % TradingSessionId.entries.size
            return MarketSessionStatus(
                activeSession = active,
                nextSession = TradingSessionId.entries[nextIdx],
                countdownLabel = "${formatDuration(remaining)} left",
                utcTimeLabel = utcTimeLabel,
                isKillzoneActive = true,
                progressFraction = elapsed.toFloat() / total.toFloat()
            )
        }

        val upcoming = TradingSessionId.entries
            .map { session ->
                val startMin = session.utcStartHour * 60
                val delta = if (startMin > minuteOfDay) startMin - minuteOfDay else (1440 - minuteOfDay) + startMin
                session to delta
            }
            .minByOrNull { it.second } ?: (TradingSessionId.ASIAN to 60)

        return MarketSessionStatus(
            activeSession = null,
            nextSession = upcoming.first,
            countdownLabel = "in ${formatDuration(upcoming.second)}",
            utcTimeLabel = utcTimeLabel,
            isKillzoneActive = false,
            progressFraction = 0f
        )
    }

    fun buildSchedule(nowMs: Long = System.currentTimeMillis()): List<SessionScheduleRow> {
        val cal = Calendar.getInstance(utcZone).apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val minuteOfDay = hour * 60 + minute
        val localFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

        return TradingSessionId.entries.map { session ->
            val startMin = session.utcStartHour * 60
            val endMin = session.utcEndHour * 60
            val isActive = hour >= session.utcStartHour && hour < session.utcEndHour
            val progress = if (isActive) {
                ((minuteOfDay - startMin).toFloat() / (endMin - startMin).coerceAtLeast(1)).coerceIn(0f, 1f)
            } else {
                0f
            }
            val statusText = if (isActive) {
                "LIVE • ${formatDuration((endMin - minuteOfDay).coerceAtLeast(1))} left"
            } else {
                val delta = if (startMin > minuteOfDay) startMin - minuteOfDay else (1440 - minuteOfDay) + startMin
                "Opens in ${formatDuration(delta)}"
            }

            val startUtc = Calendar.getInstance(utcZone).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, session.utcStartHour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endUtc = Calendar.getInstance(utcZone).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, session.utcEndHour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val utcWindow = String.format(Locale.US, "%02d:00–%02d:00 UTC", session.utcStartHour, session.utcEndHour)
            val localWindow = "${localFmt.format(startUtc.time)}–${localFmt.format(endUtc.time)} Local"

            SessionScheduleRow(
                session = session,
                utcWindowLabel = utcWindow,
                localWindowLabel = localWindow,
                isActive = isActive,
                statusText = statusText,
                progressFraction = progress
            )
        }
    }

    fun computeChartSessionSpans(
        visibleCandles: List<Candle>,
        timeframe: Timeframe
    ): List<SessionSpan> {
        if (visibleCandles.isEmpty()) return emptyList()
        // Only shade killzones on intraday timeframes (<= 1H) to avoid clutter on 4H/1D bars
        val supported = timeframe == Timeframe.M1 ||
            timeframe == Timeframe.M5 ||
            timeframe == Timeframe.M10 ||
            timeframe == Timeframe.M15 ||
            timeframe == Timeframe.H1
        if (!supported) return emptyList()

        val spans = mutableListOf<SessionSpan>()
        var currentSession: TradingSessionId? = null
        var spanStart = 0

        visibleCandles.forEachIndexed { idx, candle ->
            val sess = sessionForTimestamp(candle.timestampMs)
            if (sess != currentSession) {
                if (currentSession != null) {
                    spans.add(SessionSpan(currentSession!!, spanStart, idx - 1))
                }
                currentSession = sess
                spanStart = idx
            }
        }
        if (currentSession != null) {
            spans.add(SessionSpan(currentSession!!, spanStart, visibleCandles.lastIndex))
        }
        return spans
    }

    fun computeAsianRange(
        visibleCandles: List<Candle>,
        timeframe: Timeframe
    ): AsianRangeLevel? {
        val spans = computeChartSessionSpans(visibleCandles, timeframe)
        val asianSpan = spans.lastOrNull { it.session == TradingSessionId.ASIAN } ?: return null
        if (asianSpan.startLocalIndex > asianSpan.endLocalIndex) return null

        var asianHigh = Double.NEGATIVE_INFINITY
        var asianLow = Double.POSITIVE_INFINITY
        for (i in asianSpan.startLocalIndex..asianSpan.endLocalIndex) {
            val c = visibleCandles[i]
            if (c.high > asianHigh) asianHigh = c.high
            if (c.low < asianLow) asianLow = c.low
        }
        if (!asianHigh.isFinite() || !asianLow.isFinite() || asianHigh <= asianLow) return null

        var highSwept = false
        var lowSwept = false
        for (i in (asianSpan.endLocalIndex + 1) until visibleCandles.size) {
            val c = visibleCandles[i]
            if (c.high > asianHigh) highSwept = true
            if (c.low < asianLow) lowSwept = true
        }
        return AsianRangeLevel(
            high = asianHigh,
            low = asianLow,
            startLocalIndex = asianSpan.startLocalIndex,
            endLocalIndex = asianSpan.endLocalIndex,
            highSwept = highSwept,
            lowSwept = lowSwept
        )
    }

    fun computeKeyLiquidityLevels(
        dailyCandles: List<Candle>,
        livePrice: Double = 0.0,
        intradayCandles: List<Candle> = emptyList()
    ): KeyLiquidityLevels? {
        if (dailyCandles.size < 2) return null

        val sorted = dailyCandles.sortedBy { it.timestampMs }
        val latest = sorted.last()
        val prevDay = sorted[sorted.lastIndex - 1]
        val dayFmt = SimpleDateFormat("MMM d", Locale.US).apply { timeZone = utcZone }

        val calToday = Calendar.getInstance(utcZone).apply {
            timeInMillis = latest.timestampMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStartMs = calToday.timeInMillis

        // Compute Monday 00:00 UTC start of the current week
        val calWeek = Calendar.getInstance(utcZone).apply {
            timeInMillis = latest.timestampMs
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val currentWeekStartMs = calWeek.timeInMillis
        val prevWeekStartMs = currentWeekStartMs - 7L * 24L * 60L * 60L * 1000L

        val prevWeekBars = sorted.filter { it.timestampMs in prevWeekStartMs until currentWeekStartMs }
        val pwh = prevWeekBars.maxOfOrNull { it.high }
        val pwl = prevWeekBars.minOfOrNull { it.low }

        val todayBars = intradayCandles.filter { it.timestampMs >= todayStartMs }
        val todayHigh = maxOf(
            latest.high,
            todayBars.maxOfOrNull { it.high } ?: Double.NEGATIVE_INFINITY,
            if (livePrice > 0.0) livePrice else Double.NEGATIVE_INFINITY
        )
        val todayLow = minOf(
            latest.low,
            todayBars.minOfOrNull { it.low } ?: Double.POSITIVE_INFINITY,
            if (livePrice > 0.0) livePrice else Double.POSITIVE_INFINITY
        )

        val currentWeekBars = sorted.filter { it.timestampMs >= currentWeekStartMs }
        val weekHigh = maxOf(
            currentWeekBars.maxOfOrNull { it.high } ?: Double.NEGATIVE_INFINITY,
            todayHigh
        )
        val weekLow = minOf(
            currentWeekBars.minOfOrNull { it.low } ?: Double.POSITIVE_INFINITY,
            todayLow
        )

        val pdh = prevDay.high.takeIf { it.isFinite() && it > 0.0 }
        val pdl = prevDay.low.takeIf { it.isFinite() && it > 0.0 }
        val validPwh = pwh?.takeIf { it.isFinite() && it > 0.0 }
        val validPwl = pwl?.takeIf { it.isFinite() && it > 0.0 }

        if (pdh == null && pdl == null && validPwh == null && validPwl == null) return null

        return KeyLiquidityLevels(
            pdh = pdh,
            pdl = pdl,
            pdhSwept = pdh != null && todayHigh > pdh,
            pdlSwept = pdl != null && todayLow < pdl,
            pwh = validPwh,
            pwl = validPwl,
            pwhSwept = validPwh != null && weekHigh > validPwh,
            pwlSwept = validPwl != null && weekLow < validPwl,
            dailyLabel = dayFmt.format(Date(prevDay.timestampMs))
        )
    }

    fun refreshKeyLevelSweeps(levels: KeyLiquidityLevels, livePrice: Double): KeyLiquidityLevels {
        if (livePrice <= 0.0) return levels
        return levels.copy(
            pdhSwept = levels.pdhSwept || (levels.pdh != null && livePrice > levels.pdh),
            pdlSwept = levels.pdlSwept || (levels.pdl != null && livePrice < levels.pdl),
            pwhSwept = levels.pwhSwept || (levels.pwh != null && livePrice > levels.pwh),
            pwlSwept = levels.pwlSwept || (levels.pwl != null && livePrice < levels.pwl)
        )
    }

    private fun formatDuration(totalMinutes: Int): String {
        val m = totalMinutes.coerceAtLeast(0)
        val hours = m / 60
        val mins = m % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }
}
