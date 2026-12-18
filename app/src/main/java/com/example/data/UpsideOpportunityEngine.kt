package com.example.data

import com.example.model.BreakoutStage
import com.example.model.CompanyFundamentals
import com.example.model.DailyVerdict
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MarketDepthProfile
import com.example.model.MasterDecisionReport
import com.example.model.MasterVerdict
import com.example.model.StabilityGrade
import com.example.model.StockAnalysis
import com.example.model.UpsideOpportunity
import java.util.Locale
import kotlin.math.roundToInt

/**
 * High-conviction stability & upside opportunity detector.
 *
 * Applies:
 * 1) Strict upside threshold (min >= 2% or >= 3%+ target potential from live price)
 * 2) Multi-pillar consensus, SPK/KAP + profit-loss guards, & anti-chase filters
 * 3) Temporal hysteresis / EMA score smoothing across live scans to prevent noisy single-tick signal flips
 */
object UpsideOpportunityEngine {

    data class StabilityState(
        val smoothedScore: Double,
        val consecutiveStrongScans: Int,
        val lastEvaluatedMillis: Long
    )

    data class EvaluationResult(
        val opportunities: List<UpsideOpportunity>,
        val updatedHistory: Map<String, StabilityState>
    )

    fun evaluate(
        analyses: Collection<StockAnalysis>,
        masterReports: Map<String, MasterDecisionReport>,
        depths: Map<String, MarketDepthProfile>,
        fundamentalsBySymbol: Map<String, CompanyFundamentals> = emptyMap(),
        macro: MacroAndNewsSnapshot?,
        minUpsidePct: Double = 2.0,
        requireStabilityConfirmation: Boolean = true,
        previousHistory: Map<String, StabilityState> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): EvaluationResult {
        val nextHistory = previousHistory.toMutableMap()
        val opportunities = mutableListOf<UpsideOpportunity>()
        val safeMinUpside = minUpsidePct.coerceIn(1.5, 15.0)

        for (analysis in analyses) {
            val price = analysis.currentPrice
            if (price <= 0.0) continue

            val depth = depths[analysis.symbol]
            val fundamentals = fundamentalsBySymbol[analysis.symbol]
            val cachedReport = masterReports[analysis.symbol]
            val report = if (cachedReport != null && (fundamentals == null || cachedReport.fundamentalIncluded)) {
                cachedReport
            } else {
                UnifiedAnalysisEngine.synthesize(
                    analysis = analysis,
                    depth = depth,
                    fundamentals = fundamentals,
                    macro = macro
                )
            }

            val consensus = FinalConsensusEngine.synthesize(
                analysis = analysis,
                masterReport = report,
                aiPrediction = null
            )

            // Guard 1: Single Source of Truth + Anti-chase, SPK/VBTS regulatory warning, severe net-loss, & high-risk setups
            val isFundamentalRisky = fundamentals != null && (
                fundamentals.hasSpkWarning ||
                    (fundamentals.isNetLossCompany && fundamentals.financialHealthScore < 42)
                )
            val isChasedOrRisky = isFundamentalRisky ||
                !consensus.isOpportunity ||
                report.verdict == MasterVerdict.HIGH_RISK_AVOID ||
                analysis.preBreakout.stage == BreakoutStage.OVEREXTENDED ||
                analysis.dailySetup.verdict == DailyVerdict.AVOID

            // Guard 2: Minimum liquidity so the setup is actually tradeable on BIST
            val hasHealthyLiquidity = analysis.turnoverTl >= 10_000_000.0 || analysis.volume >= 250_000L

            // Guard 3: Realistic structural Target 1 & Target 2 upside from live price (strictly > price)
            val target1 = maxOf(report.refinedTarget1, analysis.tradePlan.target1)
            val target2 = TechnicalAnalysisEngine.roundPrice(
                maxOf(report.refinedTarget2, analysis.tradePlan.target2, target1 * 1.015)
            )
            val validLevels = report.refinedStopLoss < price && target1 > price && target2 > target1
            val upsideTp1Pct = ((target1 - price) / price) * 100.0
            val upsideTp2Pct = ((target2 - price) / price) * 100.0

            val alignedPillars = report.pillars.count { it.isBullish }
            val activePillars = report.activeLayerCount.coerceAtLeast(4)

            // Guard 4: Multi-pillar strength & positive buying support
            val hasPositiveMomentum = analysis.netMoneyFlowTl >= 0.0 ||
                analysis.score >= 22 ||
                analysis.preBreakout.obvAccumulationDetected ||
                (depth != null && depth.buyPressurePct >= 53.0)

            val minRequiredAligned = if (activePillars >= 6) 4 else 2
            val rawQualifies = !isChasedOrRisky &&
                validLevels &&
                hasHealthyLiquidity &&
                hasPositiveMomentum &&
                upsideTp1Pct >= safeMinUpside &&
                report.refinedRiskReward >= 1.35 &&
                report.masterScore >= 58 &&
                alignedPillars >= minRequiredAligned

            // Temporal EMA smoothing & consecutive confirmation hysteresis
            val prev = previousHistory[analysis.symbol]
            val smoothedScore = if (prev != null) {
                prev.smoothedScore * 0.60 + report.masterScore * 0.40
            } else {
                report.masterScore.toDouble()
            }
            val nextConsecutive = if (rawQualifies) {
                (prev?.consecutiveStrongScans ?: 0) + 1
            } else if (prev != null && report.masterScore >= 54 && !isChasedOrRisky) {
                (prev.consecutiveStrongScans - 1).coerceAtLeast(0)
            } else {
                0
            }

            nextHistory[analysis.symbol] = StabilityState(
                smoothedScore = smoothedScore,
                consecutiveStrongScans = nextConsecutive,
                lastEvaluatedMillis = nowMillis
            )

            if (!rawQualifies) continue

            // Compute composite Stability Score (0..98) normalized to currently active live layers
            val alignmentRatio = (alignedPillars.toDouble() / activePillars.toDouble()).coerceIn(0.0, 1.0)
            var stability = smoothedScore * 0.54 + alignmentRatio * 28.0
            if (nextConsecutive >= 3) stability += 12.0
            else if (nextConsecutive == 2) stability += 7.0
            if (analysis.turnoverTl >= 150_000_000.0) stability += 5.0
            if (report.depthIncluded && (report.buyerPressurePct ?: 50.0) >= 54.0) stability += 4.0
            if (report.refinedRiskReward >= 1.8) stability += 4.0
            if (fundamentals != null) {
                if (fundamentals.financialHealthScore >= 64 && !fundamentals.isNetLossCompany) stability += 4.0
                if (fundamentals.businessDealsScore >= 60) stability += 4.0
            }
            val safeStability = if (stability.isFinite()) stability else 50.0
            val stabilityScore = safeStability.roundToInt().coerceIn(10, 98)

            val grade = when {
                (nextConsecutive >= 2 && stabilityScore >= 66) ||
                    (alignmentRatio >= 0.72 && stabilityScore >= 72 && report.masterScore >= 68) ->
                    StabilityGrade.CONFIRMED_STABLE
                stabilityScore >= 62 && report.masterScore >= 62 ->
                    StabilityGrade.HIGH_CONVICTION
                else -> StabilityGrade.EMERGING
            }

            if (requireStabilityConfirmation &&
                grade == StabilityGrade.EMERGING &&
                report.masterScore < 66
            ) {
                continue
            }

            val safeUpsideTp1 = if (upsideTp1Pct.isFinite()) upsideTp1Pct else 0.0
            val safeUpsideTp2 = if (upsideTp2Pct.isFinite()) upsideTp2Pct else safeUpsideTp1

            val reasonSummary = buildReasonSummary(
                analysis = analysis,
                report = report,
                fundamentals = fundamentals,
                upsideTp1Pct = safeUpsideTp1,
                alignedPillars = alignedPillars,
                totalPillars = activePillars
            )

            opportunities += UpsideOpportunity(
                symbol = analysis.symbol,
                displayName = analysis.displayName,
                sector = analysis.sector,
                currentPrice = price,
                changePercent = if (analysis.changePercent.isFinite()) analysis.changePercent else 0.0,
                entryLow = report.refinedEntryLow,
                entryHigh = report.refinedEntryHigh,
                target1 = target1,
                target2 = target2,
                stopLoss = report.refinedStopLoss,
                upsideTp1Pct = safeUpsideTp1,
                upsideTp2Pct = safeUpsideTp2,
                riskReward = if (report.refinedRiskReward.isFinite()) report.refinedRiskReward else 0.0,
                masterScore = report.masterScore,
                stabilityScore = stabilityScore,
                stabilityGrade = grade,
                consecutiveConfirmations = nextConsecutive,
                alignedPillarCount = alignedPillars,
                totalPillarCount = activePillars,
                turnoverTl = if (analysis.turnoverTl.isFinite()) analysis.turnoverTl else 0.0,
                netMoneyFlowTl = if (analysis.netMoneyFlowTl.isFinite()) analysis.netMoneyFlowTl else 0.0,
                summaryReason = reasonSummary,
                detectedAtMillis = nowMillis
            )
        }

        val sorted = opportunities.sortedWith(
            compareByDescending<UpsideOpportunity> { it.stabilityGrade == StabilityGrade.CONFIRMED_STABLE }
                .thenByDescending { it.stabilityScore }
                .thenByDescending { it.masterScore }
                .thenByDescending { if (it.upsideTp1Pct.isFinite()) it.upsideTp1Pct else -1e9 }
                .thenBy { it.symbol }
        )

        return EvaluationResult(
            opportunities = sorted,
            updatedHistory = nextHistory
        )
    }

    fun filterNotifyEligible(
        opportunities: List<UpsideOpportunity>,
        lastNotifiedAtBySymbol: Map<String, Long>,
        nowMillis: Long = System.currentTimeMillis(),
        cooldownMillis: Long = 30 * 60 * 1000L,
        maxBatch: Int = 3
    ): List<UpsideOpportunity> {
        return opportunities
            .filter { opp ->
                val lastSent = lastNotifiedAtBySymbol[opp.symbol] ?: 0L
                val cooldownPassed = (nowMillis - lastSent) >= cooldownMillis
                val highEnoughConviction = opp.stabilityGrade != StabilityGrade.EMERGING || opp.masterScore >= 68
                cooldownPassed && highEnoughConviction
            }
            .take(maxBatch)
    }

    private fun buildReasonSummary(
        analysis: StockAnalysis,
        report: MasterDecisionReport,
        fundamentals: CompanyFundamentals?,
        upsideTp1Pct: Double,
        alignedPillars: Int,
        totalPillars: Int
    ): String {
        val parts = mutableListOf<String>()
        parts += "Hedef +%${String.format(Locale("tr", "TR"), "%.1f", upsideTp1Pct)}"
        parts += "$alignedPillars/$totalPillars katman uyumlu"
        if (fundamentals != null && fundamentals.businessDealsScore >= 60) {
            parts += "Yeni iş anlaşması"
        } else if (fundamentals != null && fundamentals.financialHealthScore >= 65 && !fundamentals.isNetLossCompany) {
            parts += "Kârlı bilanço"
        } else if (analysis.preBreakout.isSqueezeActive) {
            parts += "Bollinger sıkışması"
        } else if (analysis.netMoneyFlowTl > 0.0) {
            parts += "Net para girişi"
        }
        if (report.depthIncluded && (report.buyerPressurePct ?: 0.0) >= 54.0) {
            parts += "Alıcı ağırlıklı derinlik"
        }
        return parts.take(3).joinToString(" • ")
    }
}
