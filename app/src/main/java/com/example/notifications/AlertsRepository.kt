package com.example.notifications

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class PriceAlertCondition(val label: String, val shortLabel: String) {
    ABOVE("Crosses Above", "≥"),
    BELOW("Crosses Below", "≤");

    companion object {
        fun fromRaw(raw: String): PriceAlertCondition =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ABOVE
    }
}

data class PriceAlertRule(
    val id: String = UUID.randomUUID().toString(),
    val symbol: String,
    val condition: PriceAlertCondition,
    val targetPrice: Double,
    val note: String = "",
    val enabled: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
    val triggeredAtMs: Long? = null
)

enum class AlertHistoryType(val label: String) {
    PRICE_ALERT("PRICE"),
    ORDER_FILL("FILL"),
    ORDER_EXIT("EXIT"),
    BOT_SIGNAL("BOT"),
    SMC_OB("OB"),
    SMC_SWEEP("SWEEP");

    companion object {
        fun fromRaw(raw: String): AlertHistoryType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PRICE_ALERT
    }
}

data class AlertHistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val type: AlertHistoryType,
    val symbol: String,
    val title: String,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

class AlertsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPriceAlerts(): List<PriceAlertRule> {
        val raw = prefs.getString(KEY_PRICE_ALERTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val target = obj.optDouble("targetPrice", 0.0)
                    val sym = obj.optString("symbol", "")
                    if (sym.isBlank() || target <= 0.0) continue
                    add(
                        PriceAlertRule(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            symbol = sym,
                            condition = PriceAlertCondition.fromRaw(obj.optString("condition")),
                            targetPrice = target,
                            note = obj.optString("note", ""),
                            enabled = obj.optBoolean("enabled", true),
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            triggeredAtMs = if (obj.has("triggeredAtMs") && !obj.isNull("triggeredAtMs")) {
                                obj.optLong("triggeredAtMs")
                            } else null
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun savePriceAlerts(alerts: List<PriceAlertRule>) {
        val arr = JSONArray()
        alerts.take(MAX_PRICE_ALERTS).forEach { rule ->
            arr.put(
                JSONObject().apply {
                    put("id", rule.id)
                    put("symbol", rule.symbol)
                    put("condition", rule.condition.name)
                    put("targetPrice", rule.targetPrice)
                    put("note", rule.note.take(80))
                    put("enabled", rule.enabled)
                    put("createdAtMs", rule.createdAtMs)
                    if (rule.triggeredAtMs != null) {
                        put("triggeredAtMs", rule.triggeredAtMs)
                    } else {
                        put("triggeredAtMs", JSONObject.NULL)
                    }
                }
            )
        }
        prefs.edit().putString(KEY_PRICE_ALERTS, arr.toString()).apply()
    }

    fun loadAlertHistory(): List<AlertHistoryItem> {
        val raw = prefs.getString(KEY_ALERT_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "")
                    if (title.isBlank()) continue
                    add(
                        AlertHistoryItem(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            type = AlertHistoryType.fromRaw(obj.optString("type")),
                            symbol = obj.optString("symbol", ""),
                            title = title,
                            detail = obj.optString("detail", ""),
                            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAlertHistory(items: List<AlertHistoryItem>) {
        val arr = JSONArray()
        items.take(MAX_HISTORY_ITEMS).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("type", item.type.name)
                    put("symbol", item.symbol)
                    put("title", item.title.take(100))
                    put("detail", item.detail.take(180))
                    put("timestampMs", item.timestampMs)
                }
            )
        }
        prefs.edit().putString(KEY_ALERT_HISTORY, arr.toString()).apply()
    }

    fun loadFavoriteSymbols(): Set<String> {
        val saved = prefs.getStringSet(KEY_FAVORITES, null)
        return if (saved.isNullOrEmpty()) DEFAULT_FAVORITES else saved.toSet()
    }

    fun saveFavoriteSymbols(symbols: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, symbols.toSet()).apply()
    }

    fun loadDailyGuardrailSettings(): com.example.engine.DailyGuardrailSettings {
        return com.example.engine.DailyGuardrailSettings(
            enabled = prefs.getBoolean(KEY_GUARDRAILS_ENABLED, true),
            maxDailyTrades = prefs.getInt(KEY_MAX_DAILY_TRADES, 8).coerceIn(1, 50),
            maxOpenPositions = prefs.getInt(KEY_MAX_OPEN_POSITIONS, 5).coerceIn(1, 25)
        )
    }

    fun saveDailyGuardrailSettings(settings: com.example.engine.DailyGuardrailSettings) {
        prefs.edit()
            .putBoolean(KEY_GUARDRAILS_ENABLED, settings.enabled)
            .putInt(KEY_MAX_DAILY_TRADES, settings.maxDailyTrades.coerceIn(1, 50))
            .putInt(KEY_MAX_OPEN_POSITIONS, settings.maxOpenPositions.coerceIn(1, 25))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "quantsignal_alerts_store"
        private const val KEY_PRICE_ALERTS = "custom_price_alerts_json"
        private const val KEY_ALERT_HISTORY = "alert_history_json"
        private const val KEY_FAVORITES = "favorite_symbols_set"
        private const val KEY_GUARDRAILS_ENABLED = "guardrails_enabled"
        private const val KEY_MAX_DAILY_TRADES = "guardrails_max_daily_trades"
        private const val KEY_MAX_OPEN_POSITIONS = "guardrails_max_open_positions"
        private const val MAX_PRICE_ALERTS = 50
        private const val MAX_HISTORY_ITEMS = 100
        val DEFAULT_FAVORITES: Set<String> = linkedSetOf(
            "BTC/USDT",
            "ETH/USDT",
            "EUR/USD",
            "NVDA"
        )
    }
}
