package com.example.data

import android.util.Log
import com.example.model.AssetClass
import com.example.model.EconomicNewsEvent
import com.example.model.InstrumentSpec
import com.example.model.NewsImpactLevel
import com.example.model.PairNewsContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val TAG = "ForexFactoryRepo"
private const val FF_CALENDAR_URL = "https://nfs.faireconomy.media/ff_calendar_thisweek.json"
private const val CACHE_TTL_MS = 45 * 60 * 1000L // Respect Forex Factory rate limits (max ~2 req / 5 min)

data class NewsFeedState(
    val events: List<EconomicNewsEvent> = emptyList(),
    val isLive: Boolean = false,
    val statusNote: String = "Loading Forex Factory calendar...",
    val fetchedAtMs: Long = 0L
)

class ForexFactoryRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    private val mutex = Mutex()
    private var cachedState: NewsFeedState = NewsFeedState()

    suspend fun fetchWeeklyCalendar(forceRefresh: Boolean = false): NewsFeedState = withContext(Dispatchers.IO) {
        mutex.withLock {
            val now = System.currentTimeMillis()
            if (!forceRefresh && cachedState.events.isNotEmpty() && (now - cachedState.fetchedAtMs) < CACHE_TTL_MS) {
                return@withLock cachedState
            }

            try {
                val req = Request.Builder()
                    .url(FF_CALENDAR_URL)
                    .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) QuantSignal/1.0")
                    .header("Accept", "application/json")
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty().trim()
                    if (!resp.isSuccessful || !body.startsWith("[")) {
                        val reason = if (body.contains("Request Denied", ignoreCase = true) || resp.code == 429) {
                            "Forex Factory rate limit active; using cached calendar"
                        } else {
                            "Forex Factory HTTP ${resp.code}"
                        }
                        Log.w(TAG, reason)
                        return@withLock if (cachedState.events.isNotEmpty()) {
                            cachedState
                        } else {
                            NewsFeedState(emptyList(), isLive = false, statusNote = reason, fetchedAtMs = now)
                        }
                    }

                    val parsed = parseCalendarJson(body)
                    val updated = NewsFeedState(
                        events = parsed,
                        isLive = true,
                        statusNote = "${parsed.size} weekly Forex Factory events synced",
                        fetchedAtMs = now
                    )
                    cachedState = updated
                    return@withLock updated
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Forex Factory fetch failed: ${e.message}")
                return@withLock if (cachedState.events.isNotEmpty()) {
                    cachedState
                } else {
                    NewsFeedState(
                        events = emptyList(),
                        isLive = false,
                        statusNote = "Calendar offline (${e.localizedMessage ?: "network error"})",
                        fetchedAtMs = now
                    )
                }
            }
        }
    }

    fun evaluatePairNewsImpact(
        spec: InstrumentSpec,
        events: List<EconomicNewsEvent>,
        nowMs: Long = System.currentTimeMillis()
    ): PairNewsContext {
        if (events.isEmpty()) {
            return PairNewsContext(
                impactLevel = NewsImpactLevel.CALM,
                headline = "No active Forex Factory feed events",
                cautionNote = "News Neutral"
            )
        }

        val targetCurrencies: Set<String> = when (spec.assetClass) {
            AssetClass.FOREX -> setOfNotNull(spec.forexBase?.uppercase(), spec.forexQuote?.uppercase())
            AssetClass.CRYPTO -> setOf("USD")
            AssetClass.STOCKS -> setOf("USD")
        }

        val windowStart = nowMs - 4 * 3600_000L
        val windowEnd = nowMs + 18 * 3600_000L

        val nearby = events.filter { ev ->
            ev.currency.uppercase() in targetCurrencies &&
                ev.timestampMs in windowStart..windowEnd &&
                ev.impact != NewsImpactLevel.CALM
        }.sortedWith(
            compareBy<EconomicNewsEvent> {
                when (it.impact) {
                    NewsImpactLevel.HIGH -> 0
                    NewsImpactLevel.MEDIUM -> 1
                    NewsImpactLevel.LOW -> 2
                    NewsImpactLevel.CALM -> 3
                }
            }.thenBy { abs(it.timestampMs - nowMs) }
        )

        val primary = nearby.firstOrNull()
        if (primary == null) {
            return PairNewsContext(
                impactLevel = NewsImpactLevel.CALM,
                headline = "No High/Med ${targetCurrencies.joinToString("/")} events in 18h window",
                cautionNote = "News Clear",
                relevantEvents = emptyList()
            )
        }

        val diffMin = ((primary.timestampMs - nowMs) / 60_000L).toInt()
        val timingTag = when {
            diffMin in -45..60 -> "ACTIVE SHOCK (${if (diffMin >= 0) "in ${diffMin}m" else "${abs(diffMin)}m ago"})"
            diffMin > 60 -> "in ${diffMin / 60}h ${diffMin % 60}m"
            else -> "${abs(diffMin) / 60}h ago"
        }

        val cautionNote = when {
            primary.impact == NewsImpactLevel.HIGH && diffMin in -60..90 ->
                "High Volatility Window • Tight Risk ($timingTag)"
            primary.impact == NewsImpactLevel.HIGH ->
                "High Impact ${primary.currency} Catalyst ($timingTag)"
            primary.impact == NewsImpactLevel.MEDIUM && diffMin in -30..60 ->
                "Moderate ${primary.currency} Volatility ($timingTag)"
            primary.impact == NewsImpactLevel.MEDIUM ->
                "Medium ${primary.currency} Event ($timingTag)"
            else -> "Low Macro Impact"
        }

        val forecastSuffix = buildString {
            if (primary.forecast.isNotBlank()) append(" • Fcst ${primary.forecast}")
            if (primary.previous.isNotBlank()) append(" / Prev ${primary.previous}")
        }

        return PairNewsContext(
            impactLevel = primary.impact,
            headline = "${primary.currency}: ${primary.title}$forecastSuffix",
            cautionNote = cautionNote,
            relevantEvents = nearby.take(5)
        )
    }

    private fun parseCalendarJson(jsonStr: String): List<EconomicNewsEvent> {
        val arr = JSONArray(jsonStr)
        val out = ArrayList<EconomicNewsEvent>(arr.length())
        val outFmt = SimpleDateFormat("EEE HH:mm", Locale.US)

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim()
            val country = obj.optString("country", "").trim().uppercase()
            val dateRaw = obj.optString("date", "").trim()
            val impactRaw = obj.optString("impact", "Low").trim()
            if (title.isBlank() || country.isBlank() || dateRaw.isBlank()) continue
            if (impactRaw.equals("Holiday", ignoreCase = true)) continue

            val tsMs = parseIsoDate(dateRaw) ?: continue
            val impact = NewsImpactLevel.fromRaw(impactRaw)
            out.add(
                EconomicNewsEvent(
                    title = title,
                    currency = country,
                    timestampMs = tsMs,
                    formattedTime = outFmt.format(Date(tsMs)),
                    impact = impact,
                    forecast = obj.optString("forecast", "").trim(),
                    previous = obj.optString("previous", "").trim()
                )
            )
        }
        return out.sortedBy { it.timestampMs }
    }

    private fun parseIsoDate(raw: String): Long? {
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (p in patterns) {
            try {
                val df = SimpleDateFormat(p, Locale.US)
                val parsed = df.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }
}
