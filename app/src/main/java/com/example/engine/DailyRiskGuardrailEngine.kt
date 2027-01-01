package com.example.engine

import com.example.model.PaperAccount
import com.example.model.PortfolioRiskMetrics
import com.example.model.Position
import com.example.model.TradeOrder
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class DailyGuardrailSettings(
    val enabled: Boolean = true,
    val maxDailyTrades: Int = 8,
    val maxOpenPositions: Int = 5
)

enum class GuardrailSeverity(val label: String) {
    ARMED("ARMED"),
    CAUTION("CAUTION"),
    BREACHED("LIMIT"),
    HALTED("HALTED")
}

data class DailyGuardrailStatus(
    val enabled: Boolean = true,
    val dailyLossLimitPct: Double = 10.0,
    val dailyLossLimitUsd: Double = 10_000.0,
    val dailyRealizedPnlUsd: Double = 0.0,
    val dailyUnrealizedPnlUsd: Double = 0.0,
    val dailyNetPnlUsd: Double = 0.0,
    val dailyLossPctUsed: Double = 0.0,
    val dailyLossProgress: Float = 0f,
    val dailyLossBreached: Boolean = false,
    val tradesTodayCount: Int = 0,
    val maxDailyTrades: Int = 8,
    val tradesProgress: Float = 0f,
    val tradesLimitBreached: Boolean = false,
    val openPositionsCount: Int = 0,
    val maxOpenPositions: Int = 5,
    val openPositionsProgress: Float = 0f,
    val openPositionsBreached: Boolean = false,
    val killSwitchActive: Boolean = false,
    val severity: GuardrailSeverity = GuardrailSeverity.ARMED,
    val reasons: List<String> = emptyList()
) {
    val anyBreached: Boolean
        get() = killSwitchActive || (enabled && (dailyLossBreached || tradesLimitBreached || openPositionsBreached))

    val isWarningOrBreached: Boolean
        get() = severity != GuardrailSeverity.ARMED
}

object DailyRiskGuardrailEngine {

    private val utcZone: TimeZone = TimeZone.getTimeZone("UTC")

    fun utcDayStartMs(nowMs: Long = System.currentTimeMillis()): Long {
        return Calendar.getInstance(utcZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun evaluate(
        account: PaperAccount,
        riskMetrics: PortfolioRiskMetrics,
        positions: List<Position>,
        orders: List<TradeOrder>,
        settings: DailyGuardrailSettings,
        nowMs: Long = System.currentTimeMillis()
    ): DailyGuardrailStatus {
        val dayStart = utcDayStartMs(nowMs)
        val baseCapital = account.initialCapital.coerceAtLeast(1.0)
        val limitPct = account.maxDailyDrawdownPct.coerceIn(0.5, 50.0)
        val limitUsd = baseCapital * (limitPct / 100.0)

        val closedToday = positions.filter { pos ->
            pos.status == "CLOSED" && (pos.updatedAt?.toDate()?.time ?: 0L) >= dayStart
        }
        val dailyRealized = closedToday.sumOf { it.realizedPnl ?: 0.0 }
        val dailyUnrealized = riskMetrics.unrealizedPnlUsd
        val dailyNet = dailyRealized + dailyUnrealized

        val lossUsd = if (dailyNet < 0.0) abs(dailyNet) else 0.0
        val lossPctOfCapital = (lossUsd / baseCapital) * 100.0
        val lossProgress = (lossUsd / limitUsd.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
        val lossBreached = settings.enabled && lossUsd >= limitUsd

        val tradesToday = orders.count { ord ->
            val createdMs = ord.createdAt?.toDate()?.time ?: 0L
            createdMs >= dayStart && ord.status != "CANCELLED" && ord.status != "REJECTED"
        }
        val maxTrades = settings.maxDailyTrades.coerceIn(1, 50)
        val tradesProgress = (tradesToday.toFloat() / maxTrades.toFloat()).coerceIn(0f, 1f)
        val tradesBreached = settings.enabled && tradesToday >= maxTrades

        val openCount = positions.count { it.status == "OPEN" }
        val maxOpen = settings.maxOpenPositions.coerceIn(1, 25)
        val openProgress = (openCount.toFloat() / maxOpen.toFloat()).coerceIn(0f, 1f)
        val openBreached = settings.enabled && openCount >= maxOpen

        val reasons = buildList {
            if (account.killSwitchEnabled) {
                add("Kill switch is enabled — new orders are halted.")
            }
            if (lossBreached) {
                add(
                    "Daily loss ${String.format(Locale.US, "%.2f", lossPctOfCapital)}% hit your ${String.format(Locale.US, "%.1f", limitPct)}% limit."
                )
            }
            if (tradesBreached) {
                add("Daily trade cap reached ($tradesToday / $maxTrades orders today).")
            }
            if (openBreached) {
                add("Max open positions reached ($openCount / $maxOpen active).")
            }
        }

        val severity = when {
            account.killSwitchEnabled -> GuardrailSeverity.HALTED
            settings.enabled && (lossBreached || tradesBreached || openBreached) -> GuardrailSeverity.BREACHED
            settings.enabled && (lossProgress >= 0.7f || tradesProgress >= 0.75f || openProgress >= 0.8f) -> GuardrailSeverity.CAUTION
            else -> GuardrailSeverity.ARMED
        }

        return DailyGuardrailStatus(
            enabled = settings.enabled,
            dailyLossLimitPct = limitPct,
            dailyLossLimitUsd = limitUsd,
            dailyRealizedPnlUsd = dailyRealized,
            dailyUnrealizedPnlUsd = dailyUnrealized,
            dailyNetPnlUsd = dailyNet,
            dailyLossPctUsed = lossPctOfCapital,
            dailyLossProgress = lossProgress,
            dailyLossBreached = lossBreached,
            tradesTodayCount = tradesToday,
            maxDailyTrades = maxTrades,
            tradesProgress = tradesProgress,
            tradesLimitBreached = tradesBreached,
            openPositionsCount = openCount,
            maxOpenPositions = maxOpen,
            openPositionsProgress = openProgress,
            openPositionsBreached = openBreached,
            killSwitchActive = account.killSwitchEnabled,
            severity = severity,
            reasons = reasons
        )
    }
}
