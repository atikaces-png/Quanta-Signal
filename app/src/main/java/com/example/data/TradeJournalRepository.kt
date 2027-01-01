package com.example.data

import android.content.Context
import com.example.model.Position
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class TradeJournalEntry(
    val positionId: String,
    val tags: List<String> = emptyList(),
    val note: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class JournalTagStat(
    val tag: String,
    val tradeCount: Int,
    val winCount: Int,
    val winRatePct: Double,
    val netPnlUsd: Double
)

class TradeJournalRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadEntries(): Map<String, TradeJournalEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("positionId", "")
                    if (id.isBlank()) continue
                    val tagArr = obj.optJSONArray("tags")
                    val tags = buildList {
                        if (tagArr != null) {
                            for (t in 0 until tagArr.length()) {
                                val v = tagArr.optString(t, "").trim()
                                if (v.isNotEmpty()) add(v)
                            }
                        }
                    }
                    put(
                        id,
                        TradeJournalEntry(
                            positionId = id,
                            tags = tags,
                            note = obj.optString("note", ""),
                            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveEntry(entry: TradeJournalEntry): Map<String, TradeJournalEntry> {
        val current = loadEntries().toMutableMap()
        if (entry.tags.isEmpty() && entry.note.isBlank()) {
            current.remove(entry.positionId)
        } else {
            current[entry.positionId] = entry.copy(
                note = entry.note.trim().take(280),
                updatedAtMs = System.currentTimeMillis()
            )
        }
        persist(current)
        return current
    }

    private fun persist(map: Map<String, TradeJournalEntry>) {
        val arr = JSONArray()
        map.values
            .sortedByDescending { it.updatedAtMs }
            .take(MAX_ENTRIES)
            .forEach { entry ->
                arr.put(
                    JSONObject().apply {
                        put("positionId", entry.positionId)
                        put("tags", JSONArray(entry.tags))
                        put("note", entry.note)
                        put("updatedAtMs", entry.updatedAtMs)
                    }
                )
            }
        prefs.edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "quantsignal_journal_store"
        private const val KEY_ENTRIES = "journal_entries_json"
        private const val MAX_ENTRIES = 250

        val DEFAULT_SETUP_TAGS = listOf(
            "OB Retest",
            "Killzone",
            "Liquidity Sweep",
            "Mean-Reversion",
            "Trend Breakout",
            "News Fade",
            "Scalp"
        )

        fun computeTagStats(
            closedPositions: List<Position>,
            entries: Map<String, TradeJournalEntry>
        ): List<JournalTagStat> {
            val grouped = mutableMapOf<String, MutableList<Position>>()
            closedPositions.forEach { pos ->
                val tags = entries[pos.id]?.tags.orEmpty()
                tags.forEach { tag ->
                    grouped.getOrPut(tag) { mutableListOf() }.add(pos)
                }
            }
            return grouped.entries.map { (tag, list) ->
                val wins = list.count { (it.realizedPnl ?: 0.0) > 0.0 }
                val total = list.size.coerceAtLeast(1)
                JournalTagStat(
                    tag = tag,
                    tradeCount = list.size,
                    winCount = wins,
                    winRatePct = (wins.toDouble() / total.toDouble()) * 100.0,
                    netPnlUsd = list.sumOf { it.realizedPnl ?: 0.0 }
                )
            }.sortedByDescending { it.netPnlUsd }
        }

        fun buildCsv(
            closedPositions: List<Position>,
            entries: Map<String, TradeJournalEntry>
        ): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val sb = StringBuilder()
            sb.appendLine("ClosedAtUTC,Symbol,Side,Leverage,Quantity,EntryPrice,ExitPrice,RealizedPnL,CloseReason,Strategy,Tags,Note")
            closedPositions.forEach { pos ->
                val closedMs = pos.updatedAt?.toDate()?.time ?: pos.createdAt?.toDate()?.time ?: 0L
                val dateStr = if (closedMs > 0L) fmt.format(Date(closedMs)) else ""
                val journal = entries[pos.id]
                val tags = journal?.tags?.joinToString(" | ").orEmpty()
                val note = journal?.note.orEmpty()
                sb.appendLine(
                    listOf(
                        csvEscape(dateStr),
                        csvEscape(pos.symbol),
                        csvEscape(pos.side),
                        String.format(Locale.US, "%.1f", pos.leverage),
                        String.format(Locale.US, "%.6f", pos.quantity),
                        String.format(Locale.US, "%.6f", pos.entryPrice),
                        String.format(Locale.US, "%.6f", pos.exitPrice ?: pos.entryPrice),
                        String.format(Locale.US, "%.2f", pos.realizedPnl ?: 0.0),
                        csvEscape(pos.closeReason ?: "MANUAL"),
                        csvEscape(pos.strategyName),
                        csvEscape(tags),
                        csvEscape(note)
                    ).joinToString(",")
                )
            }
            return sb.toString()
        }

        private fun csvEscape(raw: String): String {
            val clean = raw.replace("\n", " ").replace("\r", " ")
            return if (clean.contains(",") || clean.contains("\"")) {
                "\"${clean.replace("\"", "\"\"")}\""
            } else clean
        }
    }
}
