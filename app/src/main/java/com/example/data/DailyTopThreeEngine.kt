package com.example.data

import com.example.model.AiStockPrediction
import com.example.model.AiTradeAction
import com.example.model.Candle
import com.example.model.ConflictEliminatedStock
import com.example.model.DailyTopThreePick
import com.example.model.DailyTopThreeResult
import com.example.model.DailyTopThreeScoreBreakdown
import com.example.model.MarketIndexQuote
import com.example.model.MasterDecisionReport
import com.example.model.MasterVerdict
import com.example.model.SignalAction
import com.example.model.SimpleVerdict
import com.example.model.StockAnalysis
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * "Günün 2-3 Hissesi" ultra-selective elimination & 100-point scoring engine.
 *
 * Scoring weights are FIXED (25 + 25 + 15 + 15 + 10 + 10 = 100) and must NOT be
 * modified without verified backtest evidence.
 *
 * Returns at most 3 stocks scoring >= 75 after passing all 8 hard filters and
 * technical/AI conflict checks. Returns an empty list with "Bugün sağlam fırsat yok"
 * when no stock qualifies or when BIST 100 trades below its EMA20.
 */
object DailyTopThreeEngine {

    const val MIN_DAILY_TURNOVER_TL = 100_000_000.0
    const val MIN_RSI = 45.0
    const val MAX_RSI = 68.0
    const val MIN_MFI = 50.0
    const val MAX_MFI = 75.0
    const val MIN_DAILY_CHANGE_PCT = -2.0
    const val MAX_DAILY_CHANGE_PCT = 3.0
    const val MIN_RISK_REWARD = 2.0
    const val MAX_STOP_DISTANCE_PCT = 4.0
    const val MIN_QUALIFYING_SCORE = 75
    const val MAX_PICKS = 3

    private val trLocale = Locale("tr", "TR")

    fun evaluate(
        analyses: Collection<StockAnalysis>,
        bist100: MarketIndexQuote?,
        aiPredictions: Map<String, AiStockPrediction> = emptyMap(),
        masterReports: Map<String, MasterDecisionReport> = emptyMap()
    ): DailyTopThreeResult {
        val list = analyses.toList()
        if (list.isEmpty()) {
            return DailyTopThreeResult(
                picks = emptyList(),
                scannedCount = 0,
                bist100Price = bist100?.price,
                bist100Ema20 = bist100?.ema20,
                emptyStateTitle = "Bugün sağlam fırsat yok",
                emptyStateSubtitle = "Canlı BIST verileri taranıyor; kriterler tarama sonrası değerlendirilecek."
            )
        }

        // HARD FILTER 8: BIST 100 < EMA20 -> produce ZERO recommendations
        if (bist100 != null && bist100.isBelowEma20) {
            val idxPrice = String.format(trLocale, "%,.0f", bist100.price)
            val idxEma20 = String.format(trLocale, "%,.0f", bist100.ema20 ?: 0.0)
            return DailyTopThreeResult(
                picks = emptyList(),
                conflictEliminated = emptyList(),
                scannedCount = list.size,
                passedHardFiltersCount = 0,
                bist100Blocked = true,
                bist100Price = bist100.price,
                bist100Ema20 = bist100.ema20,
                emptyStateTitle = "Bugün sağlam fırsat yok",
                emptyStateSubtitle = "BIST 100 ($idxPrice) 20 günlük ortalamanın ($idxEma20) altında — piyasa filtresi yeni alım önerilerini kapattı."
            )
        }

        val conflictEliminated = mutableListOf<ConflictEliminatedStock>()
        val qualified = mutableListOf<DailyTopThreePick>()
        var passedHardCount = 0

        for (stock in list) {
            // Check conflict first so any AI vs Technical clash is visibly flagged & eliminated
            val conflict = detectSignalConflict(
                analysis = stock,
                aiPrediction = aiPredictions[stock.symbol],
                masterReport = masterReports[stock.symbol]
            )
            if (conflict != null) {
                conflictEliminated.add(conflict)
                continue
            }

            if (!passesHardFilters(stock)) continue
            passedHardCount += 1

            val ema20 = stock.ema20Series.lastOrNull { it != null } ?: continue
            val ema50 = stock.ema50Series.lastOrNull { it != null } ?: continue
            val prevEma20 = stock.ema20Series.dropLast(1).lastOrNull { it != null } ?: ema20
            val adx14 = calculateAdx14(stock.candles)
            val obvRising = isObvRising(stock.candles)

            val breakdown = scoreStock(
                analysis = stock,
                ema20 = ema20,
                ema50 = ema50,
                prevEma20 = prevEma20,
                adx14 = adx14,
                obvRising = obvRising
            )
            val totalScore = breakdown.totalScore
            if (totalScore < MIN_QUALIFYING_SCORE) continue

            val plan = stock.tradePlan
            val oneSentence = buildOneSentenceRationale(stock, totalScore, adx14, plan.riskRewardTp1)
            val whySelected = buildWhySelected(stock, ema20, ema50, adx14, breakdown)
            val whyEliminated = buildWhyCouldBeEliminated(stock, plan.stopLoss, plan.riskPct)

            qualified.add(
                DailyTopThreePick(
                    symbol = stock.symbol,
                    displayName = stock.displayName,
                    sector = stock.sector,
                    analysis = stock,
                    score = totalScore,
                    breakdown = breakdown,
                    finalDecision = SimpleVerdict.AL,
                    currentPrice = stock.currentPrice,
                    changePercent = stock.changePercent,
                    buyZoneLow = plan.buyZoneLow,
                    buyZoneHigh = plan.buyZoneHigh,
                    idealEntry = plan.idealEntry,
                    target1 = plan.target1,
                    target2 = plan.target2,
                    stopLoss = plan.stopLoss,
                    riskRewardTp1 = plan.riskRewardTp1,
                    stopDistancePct = plan.riskPct,
                    upsideTp1Pct = plan.upsideTp1Pct,
                    adx14 = adx14,
                    oneSentenceRationale = oneSentence,
                    whySelected = whySelected,
                    whyCouldBeEliminated = whyEliminated
                )
            )
        }

        val topThree = qualified
            .sortedWith(
                compareByDescending<DailyTopThreePick> { it.score }
                    .thenByDescending { it.riskRewardTp1.safeFinite() }
                    .thenByDescending { it.analysis.netMoneyFlowTl.safeFinite() }
                    .thenBy { it.symbol }
            )
            .take(MAX_PICKS)

        val emptySubtitle = when {
            topThree.isNotEmpty() -> ""
            passedHardCount == 0 ->
                "Taranan ${list.size} hissenin hiçbiri 8 sert filtrenin tamamını (100 Mn+ hacim, EMA20/50 üstü, RSI/MFI, para girişi, R/Ö >= 1:2, stop <= %4) aynı anda geçemedi."
            else ->
                "$passedHardCount hisse sert filtreleri geçti ancak hiçbiri 75+ kalite puanına ulaşamadı."
        }

        return DailyTopThreeResult(
            picks = topThree,
            conflictEliminated = conflictEliminated.sortedBy { it.symbol },
            scannedCount = list.size,
            passedHardFiltersCount = passedHardCount,
            bist100Blocked = false,
            bist100Price = bist100?.price,
            bist100Ema20 = bist100?.ema20,
            emptyStateTitle = "Bugün sağlam fırsat yok",
            emptyStateSubtitle = emptySubtitle
        )
    }

    /**
     * Checks all 7 stock-level hard filters (Filter #8 BIST100 < EMA20 is checked at universe level).
     * Failing even ONE condition eliminates the stock immediately.
     */
    fun passesHardFilters(analysis: StockAnalysis): Boolean {
        // 1. Günlük TL hacmi >= 100.000.000
        if (!analysis.turnoverTl.isFinite() || analysis.turnoverTl < MIN_DAILY_TURNOVER_TL) return false

        // 2. Fiyat > EMA20 ve Fiyat > EMA50
        val ema20 = analysis.ema20Series.lastOrNull { it != null } ?: return false
        val ema50 = analysis.ema50Series.lastOrNull { it != null } ?: return false
        if (!analysis.currentPrice.isFinite() || !ema20.isFinite() || !ema50.isFinite()) return false
        if (analysis.currentPrice <= ema20 || analysis.currentPrice <= ema50) return false

        // 3. RSI 45–68 arası
        if (!analysis.rsi14.isFinite() || analysis.rsi14 !in MIN_RSI..MAX_RSI) return false

        // 4. MFI 50–75 arası
        if (!analysis.mfi14.isFinite() || analysis.mfi14 !in MIN_MFI..MAX_MFI) return false

        // 5. Günlük değişim -%2 ile +%3 arası (aşırı yükselmişi ve gün içi zirve kovalamacasını ele)
        if (!analysis.changePercent.isFinite() ||
            analysis.changePercent !in MIN_DAILY_CHANGE_PCT..MAX_DAILY_CHANGE_PCT
        ) return false
        if (analysis.dayHigh.isFinite() && analysis.dayHigh > 0.0) {
            val distFromHigh = ((analysis.dayHigh - analysis.currentPrice) / analysis.dayHigh).coerceAtLeast(0.0)
            if (distFromHigh <= 0.005 && analysis.changePercent > 3.0) return false
        }

        // 6. Günlük net para girişi > 0 VE 5 günlük net akış > 0
        if (!analysis.netMoneyFlowTl.isFinite() || analysis.netMoneyFlowTl <= 0.0) return false
        if (!analysis.fiveDayMoneyFlowTl.isFinite() || analysis.fiveDayMoneyFlowTl <= 0.0) return false

        // 7. Risk/Ödül >= 1:2 ve stop mesafesi <= %4
        val plan = analysis.tradePlan
        if (!plan.riskRewardTp1.isFinite() || plan.riskRewardTp1 < MIN_RISK_REWARD) return false
        if (!plan.riskPct.isFinite() || plan.riskPct <= 0.0 || plan.riskPct > MAX_STOP_DISTANCE_PCT) return false

        // Never recommend a stock whose own technical verdict is SELL / STRONG_SELL
        if (analysis.action == SignalAction.SELL || analysis.action == SignalAction.STRONG_SELL) return false

        return true
    }

    /**
     * Detects direct conflict between technical score and AI/Master decision.
     * Example: Technical = GÜÇLÜ AL / AL while AI = KADEMELİ SAT / GÜÇLÜ SAT (or vice versa).
     */
    fun detectSignalConflict(
        analysis: StockAnalysis,
        aiPrediction: AiStockPrediction?,
        masterReport: MasterDecisionReport?
    ): ConflictEliminatedStock? {
        val techDir = when (analysis.action) {
            SignalAction.STRONG_BUY, SignalAction.BUY -> 1
            SignalAction.HOLD -> 0
            SignalAction.SELL, SignalAction.STRONG_SELL -> -1
        }
        val aiDir = aiPrediction?.let {
            when (it.action) {
                AiTradeAction.STRONG_BUY, AiTradeAction.BUY -> 1
                AiTradeAction.HOLD -> 0
                AiTradeAction.SELL, AiTradeAction.STRONG_SELL -> -1
            }
        }
        val masterDir = masterReport?.let {
            when (it.verdict) {
                MasterVerdict.STRONG_OPPORTUNITY, MasterVerdict.TACTICAL_BUY -> 1
                MasterVerdict.WAIT_CONFIRMATION -> 0
                MasterVerdict.HIGH_RISK_AVOID -> -1
            }
        }

        if (aiPrediction != null && techDir != 0 && aiDir != null && aiDir != 0 && techDir != aiDir) {
            return ConflictEliminatedStock(
                symbol = analysis.symbol,
                displayName = analysis.displayName,
                technicalLabel = analysis.action.label,
                aiOrMasterLabel = "AI: ${aiPrediction.action.label}",
                finalDecision = SimpleVerdict.BEKLE,
                badgeLabel = "Çelişkili sinyal",
                detail = "Teknik (${analysis.action.label}) ile AI (${aiPrediction.action.label}) ters düştüğü için otomatik elendi (Nihai Karar: BEKLE)."
            )
        }

        if (masterReport != null && techDir == 1 && masterDir == -1) {
            return ConflictEliminatedStock(
                symbol = analysis.symbol,
                displayName = analysis.displayName,
                technicalLabel = analysis.action.label,
                aiOrMasterLabel = "7 Katman: ${masterReport.verdict.label}",
                finalDecision = SimpleVerdict.BEKLE,
                badgeLabel = "Çelişkili sinyal",
                detail = "Teknik (${analysis.action.label}) ile 7 katmanlı analiz (${masterReport.verdict.label}) çeliştiği için elendi."
            )
        }

        return null
    }

    /**
     * Fixed 100-point rubric:
     * - Trend gücü (EMA dizilimi + ADX): 25
     * - Para girişi / hacim oranı: 25
     * - Hacim artışı (20G ortalamaya göre): 15
     * - RSI + MFI uyumu: 15
     * - Dirence mesafe / hedef alanı: 10
     * - Bollinger sıkışması + OBV birikimi: 10
     */
    fun scoreStock(
        analysis: StockAnalysis,
        ema20: Double,
        ema50: Double,
        prevEma20: Double,
        adx14: Double,
        obvRising: Boolean
    ): DailyTopThreeScoreBreakdown {
        // 1) Trend gücü (EMA dizilimi + ADX) — max 25
        var trendPts = 0
        if (analysis.currentPrice > ema20 && ema20 > ema50) {
            trendPts += 8
        } else if (analysis.currentPrice > ema20 && analysis.currentPrice > ema50) {
            trendPts += 5
        }
        if (ema20 > prevEma20) trendPts += 3
        val distAboveEma20Pct = ((analysis.currentPrice - ema20) / max(ema20, 0.01)) * 100.0
        if (distAboveEma20Pct in 0.3..5.5) trendPts += 2
        trendPts += when {
            adx14 >= 30.0 -> 12
            adx14 >= 25.0 -> 10
            adx14 >= 20.0 -> 8
            adx14 >= 16.0 -> 5
            else -> 2
        }
        trendPts = trendPts.coerceIn(0, 25)

        // 2) Para girişi / hacim oranı — max 25
        val turnover = max(analysis.turnoverTl, 1.0)
        val sessionFlowRatio = (analysis.netMoneyFlowTl / turnover).coerceIn(0.0, 1.0)
        val fiveDayFlowRatio = (analysis.fiveDayMoneyFlowTl / (turnover * 5.0)).coerceIn(0.0, 1.0)
        val sessionPts = when {
            sessionFlowRatio >= 0.42 -> 16
            sessionFlowRatio >= 0.28 -> 13
            sessionFlowRatio >= 0.16 -> 10
            sessionFlowRatio >= 0.08 -> 7
            else -> 4
        }
        val fiveDayPts = when {
            fiveDayFlowRatio >= 0.20 -> 9
            fiveDayFlowRatio >= 0.12 -> 7
            fiveDayFlowRatio >= 0.05 -> 5
            else -> 3
        }
        val moneyFlowPts = (sessionPts + fiveDayPts).coerceIn(0, 25)

        // 3) Hacim artışı (20 günlük ortalamaya göre) — max 15
        val volRatio = if (analysis.avgVolume20 > 0.0) {
            analysis.volume.toDouble() / analysis.avgVolume20
        } else {
            1.0
        }
        val volumePts = when {
            volRatio >= 1.80 -> 15
            volRatio >= 1.45 -> 13
            volRatio >= 1.20 -> 11
            volRatio >= 1.00 -> 8
            volRatio >= 0.85 -> 5
            else -> 2
        }.coerceIn(0, 15)

        // 4) RSI + MFI uyumu — max 15
        val rsiPts = when (analysis.rsi14) {
            in 52.0..62.0 -> 6
            in 48.0..65.0 -> 4
            else -> 2
        }
        val mfiPts = when (analysis.mfi14) {
            in 56.0..70.0 -> 5
            in 52.0..73.0 -> 3
            else -> 1
        }
        val diffRsiMfi = abs(analysis.mfi14 - analysis.rsi14)
        val harmonyPts = when {
            diffRsiMfi <= 10.0 && analysis.mfi14 >= analysis.rsi14 - 3.0 -> 4
            diffRsiMfi <= 14.0 -> 3
            diffRsiMfi <= 18.0 -> 1
            else -> 0
        }
        val rsiMfiPts = (rsiPts + mfiPts + harmonyPts).coerceIn(0, 15)

        // 5) Dirence mesafe / hedef alanı — max 10
        val tp1Pct = analysis.tradePlan.upsideTp1Pct
        val rr1 = analysis.tradePlan.riskRewardTp1
        val targetSpacePts = when {
            tp1Pct >= 7.5 -> 6
            tp1Pct >= 5.5 -> 5
            tp1Pct >= 4.0 -> 4
            else -> 2
        }
        val rrRoomPts = when {
            rr1 >= 2.6 -> 4
            rr1 >= 2.25 -> 3
            else -> 2
        }
        val resistancePts = (targetSpacePts + rrRoomPts).coerceIn(0, 10)

        // 6) Bollinger sıkışması + OBV birikimi — max 10
        val bbWidthPct = if (analysis.bollingerMiddle > 0.0) {
            ((analysis.bollingerUpper - analysis.bollingerLower) / analysis.bollingerMiddle) * 100.0
        } else {
            20.0
        }
        val squeezePts = when {
            analysis.preBreakout.isSqueezeActive -> 5
            bbWidthPct <= 14.0 -> 4
            bbWidthPct <= 19.0 -> 2
            else -> 1
        }
        val obvPts = when {
            analysis.preBreakout.obvAccumulationDetected -> 5
            obvRising -> 3
            else -> 1
        }
        val squeezeObvPts = (squeezePts + obvPts).coerceIn(0, 10)

        return DailyTopThreeScoreBreakdown(
            trendPowerScore = trendPts,
            moneyFlowRatioScore = moneyFlowPts,
            volumeExpansionScore = volumePts,
            rsiMfiAlignmentScore = rsiMfiPts,
            resistanceHeadroomScore = resistancePts,
            squeezeObvScore = squeezeObvPts
        )
    }

    /**
     * Standard Wilder ADX(14) computed from daily OHLC candles.
     */
    fun calculateAdx14(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size < period * 2 + 1) return 18.0
        val trList = DoubleArray(candles.size)
        val plusDm = DoubleArray(candles.size)
        val minusDm = DoubleArray(candles.size)

        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prev = candles[i - 1]
            val highDiff = cur.high - prev.high
            val lowDiff = prev.low - cur.low
            plusDm[i] = if (highDiff > lowDiff && highDiff > 0.0) highDiff else 0.0
            minusDm[i] = if (lowDiff > highDiff && lowDiff > 0.0) lowDiff else 0.0
            trList[i] = max(
                cur.high - cur.low,
                max(abs(cur.high - prev.close), abs(cur.low - prev.close))
            )
        }

        var smoothTr = 0.0
        var smoothPlus = 0.0
        var smoothMinus = 0.0
        for (i in 1..period) {
            smoothTr += trList[i]
            smoothPlus += plusDm[i]
            smoothMinus += minusDm[i]
        }

        val dxValues = ArrayList<Double>(candles.size)
        fun computeDx(tr: Double, pDm: Double, mDm: Double): Double {
            if (tr <= 1e-9) return 0.0
            val pDi = 100.0 * (pDm / tr)
            val mDi = 100.0 * (mDm / tr)
            val sum = pDi + mDi
            return if (sum <= 1e-9) 0.0 else (100.0 * abs(pDi - mDi) / sum)
        }
        dxValues.add(computeDx(smoothTr, smoothPlus, smoothMinus))

        for (i in (period + 1) until candles.size) {
            smoothTr = smoothTr - (smoothTr / period) + trList[i]
            smoothPlus = smoothPlus - (smoothPlus / period) + plusDm[i]
            smoothMinus = smoothMinus - (smoothMinus / period) + minusDm[i]
            dxValues.add(computeDx(smoothTr, smoothPlus, smoothMinus))
        }

        if (dxValues.size < period) {
            return dxValues.average().takeIf { it.isFinite() }?.coerceIn(0.0, 100.0) ?: 18.0
        }

        var adx = dxValues.take(period).average()
        for (i in period until dxValues.size) {
            adx = ((adx * (period - 1)) + dxValues[i]) / period
        }
        return if (adx.isFinite()) adx.coerceIn(0.0, 100.0) else 18.0
    }

    private fun isObvRising(candles: List<Candle>): Boolean {
        if (candles.size < 12) return false
        var obv = 0L
        val series = LongArray(candles.size)
        for (i in 1 until candles.size) {
            obv += when {
                candles[i].close > candles[i - 1].close -> candles[i].volume
                candles[i].close < candles[i - 1].close -> -candles[i].volume
                else -> 0L
            }
            series[i] = obv
        }
        val recent = series.last()
        val tenAgo = series[max(0, series.lastIndex - 10)]
        return recent > tenAgo
    }

    private fun buildOneSentenceRationale(
        analysis: StockAnalysis,
        score: Int,
        adx14: Double,
        rr1: Double
    ): String {
        val volRatio = if (analysis.avgVolume20 > 0.0) analysis.volume.toDouble() / analysis.avgVolume20 else 1.0
        val rrStr = String.format(trLocale, "1:%.1f", rr1)
        val volStr = String.format(trLocale, "%.1fx", volRatio)
        return "${analysis.symbol}, EMA20/50 üzerinde net para girişi, ADX ${adx14.roundToInt()} trend gücü, $volStr hacim ve $rrStr R/Ö ile $score/100 kalite puanı aldı."
    }

    private fun buildWhySelected(
        analysis: StockAnalysis,
        ema20: Double,
        ema50: Double,
        adx14: Double,
        breakdown: DailyTopThreeScoreBreakdown
    ): String {
        val turnoverMn = String.format(trLocale, "%.0f Mn ₺", analysis.turnoverTl / 1_000_000.0)
        val rsiStr = analysis.rsi14.roundToInt()
        val mfiStr = analysis.mfi14.roundToInt()
        val extras = mutableListOf<String>()
        if (analysis.preBreakout.isSqueezeActive) extras.add("Bollinger sıkışması")
        if (analysis.preBreakout.obvAccumulationDetected) extras.add("OBV birikimi")
        val extraText = if (extras.isNotEmpty()) ", ${extras.joinToString(" + ")} desteği" else ""
        return "Günlük $turnoverMn hacim, günlük ve 5G pozitif para akışı, EMA20 (${fmt(ema20)}) & EMA50 (${fmt(ema50)}) üstü dizilim (ADX ${adx14.roundToInt()}), uyumlu RSI $rsiStr / MFI $mfiStr$extraText (Trend ${breakdown.trendPowerScore}/25, Para ${breakdown.moneyFlowRatioScore}/25)."
    }

    private fun buildWhyCouldBeEliminated(
        analysis: StockAnalysis,
        stopLoss: Double,
        stopDistancePct: Double
    ): String {
        val stopStr = fmt(stopLoss)
        val stopPctStr = String.format(trLocale, "%%%.1f", stopDistancePct)
        val r1Str = fmt(analysis.levels.r1)
        val volNote = if (analysis.avgVolume20 > 0.0 && analysis.volume < analysis.avgVolume20) {
            "20G ortalama hacmin altında kalması kırılımı zayıflatabilir; "
        } else {
            ""
        }
        return "${volNote}$stopStr ₺ ($stopPctStr) stop kırılırsa, $r1Str ₺ direncinde sert satış gelirse, günlük/5G para çıkışı başlarsa veya BIST 100 EMA20 altına sarkarsa kurulum geçersiz olur."
    }

    private fun fmt(price: Double): String = String.format(trLocale, "%.2f", price)

    private fun Double.safeFinite(): Double = if (isFinite()) this else -1e18
}
