package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.DailyPickJournalSnapshot
import com.example.model.DailyPickRecord
import com.example.model.DailyTopThreePick
import com.example.model.PickOutcomeStatus
import com.example.model.StockAnalysis
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Context.dailyPickJournalStore: DataStore<Preferences> by preferencesDataStore(
    name = "bist_daily_pick_journal_store"
)

/**
 * Pure-Kotlin evaluator that records daily picks idempotently and automatically
 * grades previous days' recommendations against subsequent trading days' OHLC candles:
 * did TP1 hit or did Stop-Loss trigger?
 */
object DailyPickOutcomeEvaluator {

    private const val MAX_STORED_RECORDS = 120
    private val istanbulTz: TimeZone = TimeZone.getTimeZone("Europe/Istanbul")

    fun istanbulDateKey(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = istanbulTz
        return sdf.format(Date(epochMillis))
    }

    fun candleDateKey(timestampSec: Long): String = istanbulDateKey(timestampSec * 1000L)

    /**
     * Saves today's top picks (date, entry, target, stop) idempotently per (dateKey, symbol).
     * Never overwrites an existing pick from earlier today so entry/TP/stop remain audit-clean.
     */
    fun recordPicks(
        current: DailyPickJournalSnapshot,
        picks: List<DailyTopThreePick>,
        nowMillis: Long = System.currentTimeMillis()
    ): DailyPickJournalSnapshot {
        if (picks.isEmpty()) return current
        val dateKey = istanbulDateKey(nowMillis)
        val existingIds = current.records.map { it.id }.toSet()
        val newRecords = picks.mapNotNull { pick ->
            val id = "${dateKey}_${pick.symbol}"
            if (id in existingIds) return@mapNotNull null
            DailyPickRecord(
                id = id,
                dateKey = dateKey,
                createdAtMillis = nowMillis,
                symbol = pick.symbol,
                displayName = pick.displayName,
                score = pick.score,
                entryLow = pick.buyZoneLow,
                entryHigh = pick.buyZoneHigh,
                entryPrice = pick.idealEntry,
                target1 = pick.target1,
                target2 = pick.target2,
                stopLoss = pick.stopLoss,
                riskReward = pick.riskRewardTp1,
                rationale = pick.oneSentenceRationale,
                statusName = PickOutcomeStatus.PENDING.name
            )
        }
        if (newRecords.isEmpty()) return current
        val merged = (newRecords + current.records)
            .sortedByDescending { it.createdAtMillis }
            .take(MAX_STORED_RECORDS)
        return DailyPickJournalSnapshot(records = merged)
    }

    /**
     * Evaluates all open/pending historical picks (dateKey < todayDateKey) using
     * subsequent daily candles.
     *
     * Tie-breaker when both high >= TP1 and low <= Stop on the same day:
     * only counts as TP1_HIT if the session opened at/above TP1; otherwise conservatively
     * marks STOP_HIT to never inflate win rate.
     */
    fun evaluateOutcomes(
        current: DailyPickJournalSnapshot,
        analysesBySymbol: Map<String, StockAnalysis>,
        nowMillis: Long = System.currentTimeMillis()
    ): DailyPickJournalSnapshot {
        if (current.records.isEmpty()) return current
        val todayKey = istanbulDateKey(nowMillis)
        var changed = false

        val updated = current.records.map { record ->
            val st = record.status
            if (st == PickOutcomeStatus.TP1_HIT || st == PickOutcomeStatus.STOP_HIT) {
                return@map record
            }
            if (record.dateKey >= todayKey) {
                return@map record
            }
            val analysis = analysesBySymbol[record.symbol] ?: return@map record
            val subsequentCandles = analysis.candles
                .filter { candleDateKey(it.timestampSec) > record.dateKey }
                .sortedBy { it.timestampSec }

            if (subsequentCandles.isEmpty()) {
                return@map record
            }

            var resolvedStatus: PickOutcomeStatus? = null
            var resolvedDate: String? = null
            var resolvedPrice: Double? = null

            for (candle in subsequentCandles) {
                val hitStop = candle.low <= record.stopLoss
                val hitTp1 = candle.high >= record.target1
                val cDate = candleDateKey(candle.timestampSec)
                if (hitStop && hitTp1) {
                    if (candle.open >= record.target1) {
                        resolvedStatus = PickOutcomeStatus.TP1_HIT
                        resolvedPrice = record.target1
                    } else {
                        resolvedStatus = PickOutcomeStatus.STOP_HIT
                        resolvedPrice = record.stopLoss
                    }
                    resolvedDate = cDate
                    break
                } else if (hitStop) {
                    resolvedStatus = PickOutcomeStatus.STOP_HIT
                    resolvedPrice = record.stopLoss
                    resolvedDate = cDate
                    break
                } else if (hitTp1) {
                    resolvedStatus = PickOutcomeStatus.TP1_HIT
                    resolvedPrice = record.target1
                    resolvedDate = cDate
                    break
                }
            }

            val nextRecord = if (resolvedStatus != null && resolvedPrice != null) {
                val retPct = if (record.entryPrice > 0.0) {
                    ((resolvedPrice - record.entryPrice) / record.entryPrice) * 100.0
                } else {
                    0.0
                }
                record.copy(
                    statusName = resolvedStatus.name,
                    resolvedDateKey = resolvedDate,
                    resolvedPrice = TechnicalAnalysisEngine.roundPrice(resolvedPrice),
                    realizedReturnPct = retPct
                )
            } else {
                val latest = subsequentCandles.last()
                val retPct = if (record.entryPrice > 0.0) {
                    ((latest.close - record.entryPrice) / record.entryPrice) * 100.0
                } else {
                    0.0
                }
                record.copy(
                    statusName = PickOutcomeStatus.OPEN_NEXT_DAY.name,
                    resolvedDateKey = candleDateKey(latest.timestampSec),
                    resolvedPrice = TechnicalAnalysisEngine.roundPrice(latest.close),
                    realizedReturnPct = retPct
                )
            }

            if (nextRecord != record) {
                changed = true
            }
            nextRecord
        }

        return if (changed) DailyPickJournalSnapshot(records = updated) else current
    }
}

class DailyPickJournalRepository(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder().build()
    private val adapter = moshi.adapter(DailyPickJournalSnapshot::class.java)

    private object Keys {
        val JOURNAL_JSON = stringPreferencesKey("daily_pick_journal_json")
    }

    val journalFlow: Flow<DailyPickJournalSnapshot> = context.dailyPickJournalStore.data.map { prefs ->
        val raw = prefs[Keys.JOURNAL_JSON]
        if (raw.isNullOrBlank()) {
            DailyPickJournalSnapshot()
        } else {
            runCatching { adapter.fromJson(raw) }.getOrNull() ?: DailyPickJournalSnapshot()
        }
    }

    suspend fun loadCurrent(): DailyPickJournalSnapshot = journalFlow.first()

    suspend fun save(snapshot: DailyPickJournalSnapshot) {
        val json = runCatching { adapter.toJson(snapshot) }.getOrNull() ?: return
        context.dailyPickJournalStore.edit { prefs ->
            prefs[Keys.JOURNAL_JSON] = json
        }
    }
}
