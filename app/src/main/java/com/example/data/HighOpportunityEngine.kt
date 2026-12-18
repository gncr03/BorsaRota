package com.example.data

import com.example.model.AiStockPrediction
import com.example.model.CompanyFundamentals
import com.example.model.HighOpportunityFilter
import com.example.model.HighOpportunityStock
import com.example.model.MasterDecisionReport
import com.example.model.SimpleVerdict
import com.example.model.StockAnalysis

/**
 * Curates ONLY genuinely elite BIST buying opportunities:
 * - Final unified decision MUST be SimpleVerdict.AL (SAT / BEKLE NEVER appear)
 * - Not vetoed by any chase, overbought, or conflict rule
 * - Unified finalScore100 MUST be strictly > 75 (>= 76)
 * - Validated price levels: stopLoss < currentPrice < target1 < target2
 * - Target list size: 0..10 (returns emptyList when none qualify — NEVER forces picks)
 */
object HighOpportunityEngine {

    const val MIN_OPPORTUNITY_SCORE = 76 // Strictly > 75
    const val MAX_OPPORTUNITIES = 10

    private fun Double.safeFinite(fallback: Double = 0.0): Double =
        if (isFinite()) this else fallback

    fun rank(
        analyses: Collection<StockAnalysis>,
        masterReports: Map<String, MasterDecisionReport> = emptyMap(),
        fundamentalsBySymbol: Map<String, CompanyFundamentals> = emptyMap(),
        aiPredictions: Map<String, AiStockPrediction> = emptyMap(),
        minUpsidePct: Double = 3.0
    ): List<HighOpportunityStock> {
        if (analyses.isEmpty()) return emptyList()
        val safeMinUpside = minUpsidePct.safeFinite(3.0).coerceIn(1.5, 25.0)
        val ranked = ArrayList<HighOpportunityStock>(MAX_OPPORTUNITIES)

        for (analysis in analyses) {
            val price = analysis.currentPrice
            if (!price.isFinite() || price <= 0.0) continue

            val master = masterReports[analysis.symbol]
            val ai = aiPredictions[analysis.symbol]
            val fundamentals = fundamentalsBySymbol[analysis.symbol]

            if (fundamentals?.hasSpkWarning == true) continue
            if (fundamentals != null && fundamentals.isNetLossCompany && fundamentals.financialHealthScore < 40) continue

            // Single Source of Truth: MUST be AL, non-vetoed, and score > 75
            val decision = FinalConsensusEngine.synthesize(
                analysis = analysis,
                masterReport = master,
                aiPrediction = ai
            )
            if (!decision.isOpportunity) continue
            if (decision.simpleDecision != SimpleVerdict.AL) continue
            if (decision.finalScore100 < MIN_OPPORTUNITY_SCORE) continue

            val validatedPlan = TechnicalAnalysisEngine.validateTradePlan(
                currentPrice = price,
                atr14 = analysis.atr14,
                levels = TechnicalAnalysisEngine.validateLevels(price, analysis.atr14, analysis.levels),
                plan = analysis.tradePlan,
                riskProfile = analysis.riskProfile
            )

            val buyLow = (master?.refinedEntryLow ?: validatedPlan.buyZoneLow).safeFinite(validatedPlan.buyZoneLow)
            val buyHigh = maxOf(
                (master?.refinedEntryHigh ?: validatedPlan.buyZoneHigh).safeFinite(validatedPlan.buyZoneHigh),
                buyLow
            )
            val rawTarget1 = maxOf(
                (master?.refinedTarget1 ?: validatedPlan.target1).safeFinite(validatedPlan.target1),
                validatedPlan.target1
            )
            val target1 = if (rawTarget1 > price) rawTarget1 else validatedPlan.target1
            val rawTarget2 = maxOf(
                (master?.refinedTarget2 ?: validatedPlan.target2).safeFinite(validatedPlan.target2),
                validatedPlan.target2
            )
            val target2 = if (rawTarget2 > target1) rawTarget2 else TechnicalAnalysisEngine.roundPrice(target1 * 1.03)
            val rawStop = (master?.refinedStopLoss ?: validatedPlan.stopLoss).safeFinite(validatedPlan.stopLoss)
            val stopLoss = if (rawStop > 0.01 && rawStop < price) rawStop else validatedPlan.stopLoss

            // Final strict level sanity guard
            if (stopLoss >= price || target1 <= price || target2 <= target1) continue

            val upsideTp1Pct = (((target1 - price) / price) * 100.0).safeFinite(0.0)
            val upsideTp2Pct = (((target2 - price) / price) * 100.0).safeFinite(0.0)
            val riskPct = (((price - stopLoss) / price) * 100.0).safeFinite(0.0)
            val riskReward = if (riskPct > 0.05) upsideTp1Pct / riskPct else 0.0

            if (upsideTp1Pct < safeMinUpside) continue
            if (riskReward < 1.5) continue

            // Rule 3b: > 5% distance from buy zone can NEVER be marked "Alım Bölgesinde"
            val distFromZonePct = when {
                price in buyLow..buyHigh -> 0.0
                price > buyHigh -> ((price - buyHigh) / price) * 100.0
                else -> ((buyLow - price) / price) * 100.0
            }
            val isInBuyZone = validatedPlan.isCurrentlyInBuyZone && distFromZonePct <= 5.0

            val highlights = buildList {
                if (isInBuyZone) add("Alım Bölgesinde")
                if (analysis.preBreakout.isSqueezeActive) add("Bollinger Sıkışması")
                if (analysis.preBreakout.obvAccumulationDetected) add("Sessiz Birikim")
                if (analysis.netMoneyFlowTl.safeFinite(0.0) > 0.0) add("Net Para Girişi")
                if (fundamentals != null && fundamentals.businessDealsScore >= 60) add("Yeni İş Anlaşması")
                if (fundamentals != null && fundamentals.financialHealthScore >= 65 && !fundamentals.isNetLossCompany) {
                    add("Kârlı Bilanço")
                }
            }.take(3)

            val tier = BistStockCatalog.findOrCreate(analysis.symbol).bistTier

            ranked += HighOpportunityStock(
                analysis = analysis,
                symbol = analysis.symbol,
                displayName = analysis.displayName,
                sector = analysis.sector,
                bistTier = tier,
                opportunityScore = decision.finalScore100,
                badgeLabel = SimpleVerdict.AL.label,
                currentPrice = price,
                changePercent = analysis.changePercent.safeFinite(0.0),
                buyZoneLow = buyLow,
                buyZoneHigh = buyHigh,
                target1 = target1,
                target2 = target2,
                stopLoss = stopLoss,
                upsideTp1Pct = upsideTp1Pct,
                upsideTp2Pct = upsideTp2Pct,
                riskReward = riskReward,
                isInBuyZone = isInBuyZone,
                isSqueezeActive = analysis.preBreakout.isSqueezeActive,
                masterScore = master?.masterScore,
                netMoneyFlowTl = analysis.netMoneyFlowTl.safeFinite(0.0),
                turnoverTl = analysis.turnoverTl.safeFinite(0.0),
                highlights = highlights,
                finalDecision = SimpleVerdict.AL
            )
        }

        return ranked
            .sortedWith(
                compareByDescending<HighOpportunityStock> { it.opportunityScore }
                    .thenByDescending { it.upsideTp1Pct.safeFinite(-1e9) }
                    .thenByDescending { it.riskReward.safeFinite(-1e9) }
                    .thenBy { it.symbol }
            )
            .take(MAX_OPPORTUNITIES)
    }

    fun applyFilter(
        items: List<HighOpportunityStock>,
        filter: HighOpportunityFilter
    ): List<HighOpportunityStock> {
        return when (filter) {
            HighOpportunityFilter.ALL -> items
            HighOpportunityFilter.UPSIDE_5 -> items.filter { it.upsideTp1Pct >= 5.0 }
            HighOpportunityFilter.UPSIDE_8 -> items.filter { it.upsideTp1Pct >= 8.0 }
            HighOpportunityFilter.UPSIDE_12 -> items.filter { it.upsideTp1Pct >= 12.0 }
            HighOpportunityFilter.IN_BUY_ZONE -> items.filter { it.isInBuyZone }
        }
    }
}
