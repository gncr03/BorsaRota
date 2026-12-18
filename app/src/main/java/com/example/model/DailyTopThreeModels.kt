package com.example.model

import com.squareup.moshi.JsonClass

data class DailyTopThreeScoreBreakdown(
    val trendPowerScore: Int,      // Max 25 (EMA alignment + ADX)
    val moneyFlowRatioScore: Int,  // Max 25 (Net inflow / volume ratio)
    val volumeExpansionScore: Int, // Max 15 (vs 20-day avg volume)
    val rsiMfiAlignmentScore: Int, // Max 15 (RSI + MFI harmony)
    val resistanceHeadroomScore: Int, // Max 10 (distance to resistance / target space)
    val squeezeObvScore: Int       // Max 10 (Bollinger squeeze + OBV accumulation)
) {
    val totalScore: Int
        get() = (trendPowerScore +
            moneyFlowRatioScore +
            volumeExpansionScore +
            rsiMfiAlignmentScore +
            resistanceHeadroomScore +
            squeezeObvScore).coerceIn(0, 100)
}

data class DailyTopThreePick(
    val symbol: String,
    val displayName: String,
    val sector: BistSector,
    val analysis: StockAnalysis,
    val score: Int,
    val breakdown: DailyTopThreeScoreBreakdown,
    val finalDecision: SimpleVerdict,
    val currentPrice: Double,
    val changePercent: Double,
    val buyZoneLow: Double,
    val buyZoneHigh: Double,
    val idealEntry: Double,
    val target1: Double,
    val target2: Double,
    val stopLoss: Double,
    val riskRewardTp1: Double,
    val stopDistancePct: Double,
    val upsideTp1Pct: Double,
    val adx14: Double,
    val oneSentenceRationale: String,
    val whySelected: String,
    val whyCouldBeEliminated: String
)

data class ConflictEliminatedStock(
    val symbol: String,
    val displayName: String,
    val technicalLabel: String,
    val aiOrMasterLabel: String,
    val finalDecision: SimpleVerdict,
    val badgeLabel: String = "Çelişkili sinyal",
    val detail: String
)

data class DailyTopThreeResult(
    val picks: List<DailyTopThreePick> = emptyList(),
    val conflictEliminated: List<ConflictEliminatedStock> = emptyList(),
    val scannedCount: Int = 0,
    val passedHardFiltersCount: Int = 0,
    val bist100Blocked: Boolean = false,
    val bist100Price: Double? = null,
    val bist100Ema20: Double? = null,
    val emptyStateTitle: String = "Bugün sağlam fırsat yok",
    val emptyStateSubtitle: String = "Sert filtrelerden geçip 75+ puan alan hisse bulunamadı."
)

enum class PickOutcomeStatus(val label: String) {
    PENDING("Bekliyor"),
    OPEN_NEXT_DAY("Takip Sürüyor"),
    TP1_HIT("TP1 Geldi"),
    STOP_HIT("Stop Oldu")
}

@JsonClass(generateAdapter = true)
data class DailyPickRecord(
    val id: String,
    val dateKey: String,
    val createdAtMillis: Long,
    val symbol: String,
    val displayName: String,
    val score: Int,
    val entryLow: Double,
    val entryHigh: Double,
    val entryPrice: Double,
    val target1: Double,
    val target2: Double,
    val stopLoss: Double,
    val riskReward: Double,
    val rationale: String,
    val statusName: String = PickOutcomeStatus.PENDING.name,
    val resolvedDateKey: String? = null,
    val resolvedPrice: Double? = null,
    val realizedReturnPct: Double? = null
) {
    val status: PickOutcomeStatus
        get() = PickOutcomeStatus.entries.firstOrNull { it.name == statusName }
            ?: PickOutcomeStatus.PENDING
}

@JsonClass(generateAdapter = true)
data class DailyPickJournalSnapshot(
    val records: List<DailyPickRecord> = emptyList()
) {
    val totalCount: Int get() = records.size
    val tp1HitCount: Int get() = records.count { it.status == PickOutcomeStatus.TP1_HIT }
    val stopHitCount: Int get() = records.count { it.status == PickOutcomeStatus.STOP_HIT }
    val closedCount: Int get() = tp1HitCount + stopHitCount
    val pendingCount: Int get() = records.count {
        it.status == PickOutcomeStatus.PENDING || it.status == PickOutcomeStatus.OPEN_NEXT_DAY
    }
    val successRatePct: Double?
        get() = if (closedCount > 0) (tp1HitCount.toDouble() / closedCount.toDouble()) * 100.0 else null
    val averageRealizedReturnPct: Double?
        get() {
            val closedReturns = records
                .filter { it.status == PickOutcomeStatus.TP1_HIT || it.status == PickOutcomeStatus.STOP_HIT }
                .mapNotNull { it.realizedReturnPct }
                .filter { it.isFinite() }
            return if (closedReturns.isNotEmpty()) closedReturns.average() else null
        }
}
