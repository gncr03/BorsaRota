package com.example.data

import com.example.model.AiStockPrediction
import com.example.model.AiTradeAction
import com.example.model.ConsensusAlignment
import com.example.model.FinalConsensusDecision
import com.example.model.MasterDecisionReport
import com.example.model.MasterVerdict
import com.example.model.SignalAction
import com.example.model.SimpleVerdict
import com.example.model.StockAnalysis
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * SINGLE SOURCE OF TRUTH ("TEK KAYNAK KURALI") for every stock's final verdict across
 * Radar, Scanner, Watchlist, Money Flow, High Opportunity, and Stock Detail screens.
 *
 * Technical score, 7-Layer Master report, and AI prediction are strictly internal inputs
 * fused into ONE final decision (AL / BEKLE / SAT) and ONE 0..100 score.
 *
 * Hard Veto Rules (if ANY applies, final decision can NEVER be AL — max BEKLE):
 * 1) Daily gain > +4.0% -> "Kovalamaca / Geç Kalındı"
 * 2) MFI > 78.0 or RSI > 72.0 -> "Aşırı Alım (MFI/RSI)"
 * 3) Price within 0.5% of intraday high AND daily gain > +3.0% -> "Kovalamaca / Geç Kalındı"
 * 4) Technical vs AI (or Technical vs 7-Layer) conflict -> BEKLE, NEVER GÜÇLÜ AL / AL
 */
object FinalConsensusEngine {

    const val VETO_CHASE_LABEL = "Kovalamaca / Geç Kalındı"
    const val VETO_OVERBOUGHT_LABEL = "Aşırı Alım (MFI/RSI)"
    const val VETO_CONFLICT_LABEL = "Çelişkili sinyal"
    const val OPPORTUNITY_MIN_SCORE = 76 // Strictly > 75

    fun synthesize(
        analysis: StockAnalysis,
        masterReport: MasterDecisionReport? = null,
        aiPrediction: AiStockPrediction? = null
    ): FinalConsensusDecision {
        val price = if (analysis.currentPrice.isFinite() && analysis.currentPrice > 0.0) {
            analysis.currentPrice
        } else {
            0.01
        }
        val changePct = if (analysis.changePercent.isFinite()) analysis.changePercent else 0.0
        val rsi = if (analysis.rsi14.isFinite()) analysis.rsi14 else 50.0
        val mfi = if (analysis.mfi14.isFinite()) analysis.mfi14 else 50.0
        val dayHigh = if (analysis.dayHigh.isFinite() && analysis.dayHigh > 0.0) analysis.dayHigh else price

        val techScore = analysis.score.coerceIn(-100, 100).toDouble()
        val techDir = directionOf(analysis.action)

        val masterScoreNormalized = masterReport?.let { report ->
            val raw = ((report.masterScore - 52.0) * 2.05).coerceIn(-95.0, 95.0)
            when (report.verdict) {
                MasterVerdict.STRONG_OPPORTUNITY -> maxOf(raw, 42.0)
                MasterVerdict.TACTICAL_BUY -> raw.coerceIn(18.0, 58.0)
                MasterVerdict.WAIT_CONFIRMATION -> raw.coerceIn(-15.0, 15.0)
                MasterVerdict.HIGH_RISK_AVOID -> minOf(raw, -35.0)
            }
        }
        val masterDir = masterReport?.let {
            when (it.verdict) {
                MasterVerdict.STRONG_OPPORTUNITY, MasterVerdict.TACTICAL_BUY -> 1
                MasterVerdict.WAIT_CONFIRMATION -> 0
                MasterVerdict.HIGH_RISK_AVOID -> -1
            }
        }

        val aiScoreNormalized = aiPrediction?.let { ai ->
            val confWeight = (ai.confidencePct.coerceIn(30, 95) / 80.0).coerceIn(0.65, 1.15)
            val base = when (ai.action) {
                AiTradeAction.STRONG_BUY -> 72.0
                AiTradeAction.BUY -> 42.0
                AiTradeAction.HOLD -> 0.0
                AiTradeAction.SELL -> -44.0
                AiTradeAction.STRONG_SELL -> -76.0
            }
            (base * confWeight).coerceIn(-96.0, 96.0)
        }
        val aiDir = aiPrediction?.let {
            when (it.action) {
                AiTradeAction.STRONG_BUY, AiTradeAction.BUY -> 1
                AiTradeAction.HOLD -> 0
                AiTradeAction.SELL, AiTradeAction.STRONG_SELL -> -1
            }
        }

        // Weighted fusion across active internal inputs
        var weightedScore = when {
            aiScoreNormalized != null && masterScoreNormalized != null ->
                aiScoreNormalized * 0.50 + masterScoreNormalized * 0.30 + techScore * 0.20
            aiScoreNormalized != null ->
                aiScoreNormalized * 0.65 + techScore * 0.35
            masterScoreNormalized != null ->
                masterScoreNormalized * 0.60 + techScore * 0.40
            else ->
                techScore
        }

        // Check inter-layer conflict (Rule 2d)
        val dirs = buildList {
            add(techDir)
            if (masterDir != null) add(masterDir)
            if (aiDir != null) add(aiDir)
        }
        val hasTechVsAiConflict = aiDir != null && techDir != 0 && aiDir != 0 && techDir != aiDir
        val hasDirectConflict = hasTechVsAiConflict || (dirs.contains(1) && dirs.contains(-1))
        val allSameNonZero = !hasDirectConflict && dirs.size >= 2 && dirs.all { it == dirs.first() } && dirs.first() != 0

        // Check Hard Veto Rules 2a, 2b, 2c
        val distFromHighRatio = if (dayHigh > 0.0) {
            ((dayHigh - price) / dayHigh).coerceAtLeast(0.0)
        } else {
            1.0
        }
        val vetoOver4Pct = changePct > 4.0
        val vetoNearHighChase = distFromHighRatio <= 0.005 && changePct > 3.0
        val vetoOverbought = mfi > 78.0 || rsi > 72.0

        val activeVetoReason: String? = when {
            vetoOver4Pct || vetoNearHighChase -> VETO_CHASE_LABEL
            vetoOverbought -> VETO_OVERBOUGHT_LABEL
            hasDirectConflict -> VETO_CONFLICT_LABEL
            else -> null
        }

        val alignment = when {
            hasDirectConflict -> ConsensusAlignment.CONFLICT_RESOLVED
            allSameNonZero -> ConsensusAlignment.FULL_AGREEMENT
            else -> ConsensusAlignment.PARTIAL_AGREEMENT
        }

        // Determine final action strictly respecting all 4 Veto Rules
        val rawAction = when {
            weightedScore >= 46.0 -> SignalAction.STRONG_BUY
            weightedScore >= 18.0 -> SignalAction.BUY
            weightedScore > -18.0 -> SignalAction.HOLD
            weightedScore > -46.0 -> SignalAction.SELL
            else -> SignalAction.STRONG_SELL
        }

        val finalAction = when {
            // Rule 2d: Technical vs AI (or Master) conflict -> ALWAYS BEKLE (HOLD), NEVER AL / GÜÇLÜ AL
            hasDirectConflict -> SignalAction.HOLD
            // Rules 2a / 2b / 2c: Overextended / Overbought / Near-High Chase -> NEVER AL, max BEKLE
            (vetoOver4Pct || vetoNearHighChase || vetoOverbought) &&
                (rawAction == SignalAction.STRONG_BUY || rawAction == SignalAction.BUY) -> SignalAction.HOLD
            else -> rawAction
        }

        val simpleDecision = when (finalAction) {
            SignalAction.STRONG_BUY, SignalAction.BUY -> SimpleVerdict.AL
            SignalAction.HOLD -> SimpleVerdict.BEKLE
            SignalAction.SELL, SignalAction.STRONG_SELL -> SimpleVerdict.SAT
        }

        val cappedSignedScore = when {
            hasDirectConflict -> 0
            simpleDecision == SimpleVerdict.BEKLE -> weightedScore.roundToInt().coerceIn(-16, 16)
            else -> weightedScore.roundToInt().coerceIn(-100, 100)
        }

        // Unified 0..100 Quality Score — disciplined so ONLY genuine elite AL setups exceed 75
        val finalScore100 = computeUnifiedScore100(
            analysis = analysis,
            masterReport = masterReport,
            aiPrediction = aiPrediction,
            simpleDecision = simpleDecision,
            signedScore = cappedSignedScore,
            isVetoed = activeVetoReason != null,
            alignment = alignment
        )

        val confidencePct = when {
            aiPrediction != null && masterReport != null -> {
                val base = aiPrediction.confidencePct * 0.58 + masterReport.forecastConfidencePct * 0.42
                val adj = when {
                    activeVetoReason != null -> -12.0
                    alignment == ConsensusAlignment.FULL_AGREEMENT -> 6.0
                    else -> 0.0
                }
                (base + adj).roundToInt().coerceIn(35, 94)
            }
            masterReport != null -> {
                val adj = when {
                    activeVetoReason != null -> -10
                    allSameNonZero -> 5
                    else -> 0
                }
                (masterReport.forecastConfidencePct + adj).coerceIn(35, 90)
            }
            else -> {
                val base = 44 + (abs(cappedSignedScore) * 0.42).roundToInt()
                val adj = if (activeVetoReason != null) -10 else 0
                (base + adj).coerceIn(35, 85)
            }
        }

        val sourceBadge = when {
            aiPrediction != null && masterReport != null -> "NİHAİ KARAR • TÜM KATMANLAR"
            aiPrediction != null -> "NİHAİ KARAR • AI + TEKNİK"
            masterReport != null -> "NİHAİ KARAR • ${masterReport.activeLayerCount} KATMAN"
            else -> "NİHAİ KARAR • TEK KARAR"
        }

        val summary = buildAlignmentSummary(
            simpleDecision = simpleDecision,
            vetoReason = activeVetoReason,
            alignment = alignment,
            aiPrediction = aiPrediction,
            masterReport = masterReport,
            analysis = analysis
        )

        return FinalConsensusDecision(
            action = finalAction,
            simpleDecision = simpleDecision,
            hasSignalConflict = hasDirectConflict,
            conflictBadge = activeVetoReason,
            consensusScore = cappedSignedScore,
            finalScore100 = finalScore100,
            confidencePct = confidencePct,
            sourceBadge = sourceBadge,
            alignment = alignment,
            alignmentSummary = summary,
            technicalLabel = analysis.action.label,
            masterLabel = masterReport?.verdict?.label,
            aiLabel = aiPrediction?.action?.label,
            includesAi = aiPrediction != null,
            vetoReason = activeVetoReason
        )
    }

    /**
     * Computes a strict 0..100 score where ONLY clean, non-vetoed AL stocks with strong trend,
     * positive money flow, healthy risk/reward, and multi-layer alignment exceed 75.
     */
    private fun computeUnifiedScore100(
        analysis: StockAnalysis,
        masterReport: MasterDecisionReport?,
        aiPrediction: AiStockPrediction?,
        simpleDecision: SimpleVerdict,
        signedScore: Int,
        isVetoed: Boolean,
        alignment: ConsensusAlignment
    ): Int {
        if (simpleDecision == SimpleVerdict.SAT) {
            return (38 + (signedScore * 0.30)).roundToInt().coerceIn(5, 38)
        }
        if (isVetoed || simpleDecision == SimpleVerdict.BEKLE) {
            val baseWait = 48.0 + (signedScore * 0.45)
            return baseWait.roundToInt().coerceIn(25, 64)
        }

        // simpleDecision == AL and NOT vetoed
        val ema20 = analysis.ema20Series.lastOrNull { it != null } ?: analysis.currentPrice
        val ema50 = analysis.ema50Series.lastOrNull { it != null } ?: ema20
        val aboveBothEmas = analysis.currentPrice > ema20 && analysis.currentPrice > ema50
        val goldenOrder = analysis.currentPrice > ema20 && ema20 > ema50

        val plan = analysis.tradePlan
        val netFlow = if (analysis.netMoneyFlowTl.isFinite()) analysis.netMoneyFlowTl else 0.0
        val fiveDayFlow = if (analysis.fiveDayMoneyFlowTl.isFinite()) analysis.fiveDayMoneyFlowTl else 0.0
        val turnover = if (analysis.turnoverTl.isFinite()) analysis.turnoverTl else 0.0
        val rsi = if (analysis.rsi14.isFinite()) analysis.rsi14 else 50.0
        val mfi = if (analysis.mfi14.isFinite()) analysis.mfi14 else 50.0
        val rr = if (plan.riskRewardTp1.isFinite()) plan.riskRewardTp1 else 0.0
        val upside = if (plan.upsideTp1Pct.isFinite()) plan.upsideTp1Pct else 0.0

        // Start from weighted consensus baseline (0..100 mapped cleanly)
        var score = 46.0 + (signedScore.coerceIn(0, 100) * 0.28) // up to ~74

        // Structural quality bonuses — only genuine high-conviction setups break past 75
        if (goldenOrder) score += 6.0 else if (aboveBothEmas) score += 3.0 else score -= 8.0
        if (netFlow > 0.0 && fiveDayFlow > 0.0) score += 6.0
        else if (netFlow > 0.0) score += 2.5
        else score -= 6.0

        if (turnover >= 100_000_000.0) score += 4.0
        else if (turnover >= 30_000_000.0) score += 2.0
        else score -= 4.0

        if (rr >= 2.0 && upside >= 5.0) score += 5.0
        else if (rr >= 1.5 && upside >= 3.0) score += 2.5
        else score -= 5.0

        if (rsi in 45.0..68.0 && mfi in 50.0..75.0) score += 4.0
        else if (rsi in 40.0..70.0 && mfi in 42.0..76.0) score += 1.5

        if (plan.isCurrentlyInBuyZone) score += 3.0
        if (analysis.preBreakout.isSqueezeActive || analysis.preBreakout.obvAccumulationDetected) score += 2.5
        if (masterReport != null && masterReport.masterScore >= 72) score += 3.0
        if (aiPrediction != null && alignment == ConsensusAlignment.FULL_AGREEMENT) score += 4.0

        // Hard structural gates so mediocre AL stocks stay <= 74
        val meetsEliteGates = aboveBothEmas &&
            netFlow > 0.0 &&
            turnover >= 25_000_000.0 &&
            rr >= 1.5 &&
            upside >= 3.0 &&
            plan.stopLoss < analysis.currentPrice &&
            plan.target1 > analysis.currentPrice

        val rounded = score.roundToInt()
        return if (meetsEliteGates) {
            rounded.coerceIn(55, 98)
        } else {
            rounded.coerceIn(50, 74)
        }
    }

    private fun directionOf(action: SignalAction): Int = when (action) {
        SignalAction.STRONG_BUY, SignalAction.BUY -> 1
        SignalAction.HOLD -> 0
        SignalAction.SELL, SignalAction.STRONG_SELL -> -1
    }

    private fun buildAlignmentSummary(
        simpleDecision: SimpleVerdict,
        vetoReason: String?,
        alignment: ConsensusAlignment,
        aiPrediction: AiStockPrediction?,
        masterReport: MasterDecisionReport?,
        analysis: StockAnalysis
    ): String {
        return when {
            vetoReason == VETO_CHASE_LABEL ->
                "Veto kuralı: Hisse gün içinde sert yükseldiği veya gün içi zirveye çok yakın olduğu için AL engellendi ($VETO_CHASE_LABEL). Nihai karar: ${simpleDecision.label}."
            vetoReason == VETO_OVERBOUGHT_LABEL ->
                "Veto kuralı: Aşırı alım bölgesi (RSI ${analysis.rsi14.roundToInt()} / MFI ${analysis.mfi14.roundToInt()}) nedeniyle AL engellendi. Nihai karar: ${simpleDecision.label}."
            vetoReason == VETO_CONFLICT_LABEL ->
                "Çelişkili sinyal: Girdiler ters düştüğü için AL verilmedi; nihai karar güvenlik gereği ${simpleDecision.label} olarak sabitlendi."
            aiPrediction != null && alignment == ConsensusAlignment.FULL_AGREEMENT ->
                "Teknik, 7 katmanlı veri ve Yapay Zeka aynı yönde birleşti — tek nihai karar: ${simpleDecision.label}."
            masterReport != null ->
                "Tüm canlı piyasa katmanları birleştirildi — tek nihai karar: ${simpleDecision.label}."
            else ->
                "Tüm ekranlarda geçerli tek nihai karar: ${simpleDecision.label}."
        }
    }
}
