package com.example.data

import com.example.model.AnalysisPillar
import com.example.model.BreakoutStage
import com.example.model.CompanyFundamentals
import com.example.model.DailyVerdict
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MarketDepthProfile
import com.example.model.MasterDecisionReport
import com.example.model.MasterVerdict
import com.example.model.StockAnalysis
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Institutional-grade 7-pillar synthesis engine combining ALL real live data:
 * 1) Technical Trend & Momentum (EMA, RSI, MACD, Bollinger)
 * 2) Money Flow & TL Liquidity (Turnover, Net Inflow, 5-Day Flow, MFI)
 * 3) Pre-Breakout & Relative Strength vs BIST 100 (Squeeze, OBV, Divergence)
 * 4) Live Intraday Market Depth (VWAP, POC, Buy/Sell Pressure, Bid/Ask Liquidity Walls)
 * 5) Company Fundamentals & 52-Week Valuation Profile (F/K, PD/DD, 52H Position, Sector Synergy)
 * 6) Turkey & World Macro + Live News Sentiment (USD/TRY, Brent, Gold, S&P 500, VIX, RSS News)
 * 7) Risk / Reward Discipline & Anti-Chase Guard
 */
object UnifiedAnalysisEngine {

    fun synthesize(
        analysis: StockAnalysis,
        depth: MarketDepthProfile?,
        fundamentals: CompanyFundamentals? = null,
        macro: MacroAndNewsSnapshot? = null
    ): MasterDecisionReport {
        val price = analysis.currentPrice
        val daily = analysis.dailySetup
        val pre = analysis.preBreakout
        val atr = analysis.atr14.coerceAtLeast(price * 0.01)

        // Pillar 1: Technical Trend & Momentum (0..100)
        val technicalScore = (((analysis.score + 100.0) / 2.0) * 0.72 + daily.dailyScore * 0.28)
            .roundToInt()
            .coerceIn(5, 98)
        val technicalSummary = "Skor ${analysis.score} • RSI ${analysis.rsi14.toInt()} • ${analysis.action.label}"

        // Pillar 2: Money Flow & Liquidity (0..100)
        var flowScore = 50.0
        val turnoverMn = analysis.turnoverTl / 1_000_000.0
        flowScore += when {
            turnoverMn >= 300.0 -> 14.0
            turnoverMn >= 100.0 -> 9.0
            turnoverMn >= 25.0 -> 4.0
            else -> -12.0
        }
        val netFlowRatio = if (analysis.turnoverTl > 0.0) analysis.netMoneyFlowTl / analysis.turnoverTl else 0.0
        flowScore += (netFlowRatio * 95.0).coerceIn(-28.0, 28.0)
        if (analysis.fiveDayMoneyFlowTl > 0.0) flowScore += 7.0 else if (analysis.fiveDayMoneyFlowTl < 0.0) flowScore -= 7.0
        flowScore += when {
            analysis.mfi14 in 45.0..76.0 -> 6.0
            analysis.mfi14 > 82.0 -> -6.0
            analysis.mfi14 < 25.0 -> -4.0
            else -> 0.0
        }
        val flowScoreInt = flowScore.roundToInt().coerceIn(5, 98)
        val flowLabel = if (analysis.netMoneyFlowTl >= 0.0) "Net Giriş" else "Net Çıkış"
        val flowSummary = "$flowLabel • MFI ${analysis.mfi14.toInt()}"

        // Pillar 3: Pre-Breakout Readiness (boosted/guarded by fundamental + news catalysts)
        var breakoutVal = pre.readinessScore.toDouble()
        if (fundamentals != null) {
            if (fundamentals.fundamentalScore >= 65 && pre.stage != BreakoutStage.OVEREXTENDED) breakoutVal += 4.0
            if (fundamentals.companyNewsScore >= 65) breakoutVal += 3.0
            else if (fundamentals.companyNewsScore <= 35) breakoutVal -= 6.0
        }
        val breakoutScoreInt = breakoutVal.roundToInt().coerceIn(5, 98)
        val breakoutSummary = pre.stage.label

        // Pillar 4: Live Intraday Market Depth (0..100)
        val strongestBidWall = depth?.bidLevels
            ?.filter { it.totalLots > 0L }
            ?.maxByOrNull { it.totalLots }
        val strongestAskWall = depth?.askLevels
            ?.filter { it.totalLots > 0L }
            ?.maxByOrNull { it.totalLots }

        val top5BidLots = depth?.bidLevels?.take(5)?.sumOf { it.totalLots } ?: 0L
        val top5AskLots = depth?.askLevels?.take(5)?.sumOf { it.totalLots } ?: 0L
        val bidAskRatio = if (top5AskLots > 0L) top5BidLots.toDouble() / top5AskLots.toDouble() else 1.0

        val depthScoreInt: Int
        val depthSummary: String
        if (depth != null) {
            var dScore = 50.0
            val vwapDiffPct = if (depth.vwap > 0.0) ((price - depth.vwap) / depth.vwap) * 100.0 else 0.0
            dScore += when {
                vwapDiffPct in 0.0..2.2 -> 16.0
                vwapDiffPct > 2.2 -> 6.0
                vwapDiffPct in -1.0..0.0 -> 2.0
                else -> -14.0
            }
            dScore += ((depth.buyPressurePct - 50.0) * 0.9).coerceIn(-22.0, 22.0)
            if (price >= depth.pocPrice) dScore += 8.0 else dScore -= 7.0
            dScore += when {
                bidAskRatio >= 1.35 -> 10.0
                bidAskRatio >= 1.08 -> 5.0
                bidAskRatio <= 0.72 -> -10.0
                bidAskRatio <= 0.90 -> -4.0
                else -> 0.0
            }
            depthScoreInt = dScore.roundToInt().coerceIn(5, 98)
            val vwapTag = if (price >= depth.vwap) "VWAP Üstü" else "VWAP Altı"
            depthSummary = "$vwapTag • %${depth.buyPressurePct.roundToInt()} Alıcı"
        } else {
            depthScoreInt = 50
            depthSummary = "Canlı kademe bekleniyor"
        }

        // Pillar 5: Company Fundamentals & 52-Week Profile
        val fundamentalScoreInt: Int
        val fundamentalSummary: String
        if (fundamentals != null) {
            fundamentalScoreInt = fundamentals.fundamentalScore.coerceIn(5, 98)
            val posText = fundamentals.fiftyTwoWeekPositionPct?.let { "52H %${it.roundToInt()}" } ?: fundamentals.bistTier
            val peText = fundamentals.trailingPe?.takeIf { it > 0.0 }?.let { " • F/K ${String.format("%.1f", it)}" } ?: ""
            fundamentalSummary = "$posText$peText"
        } else {
            fundamentalScoreInt = 50
            fundamentalSummary = "Şirket verisi yükleniyor"
        }

        // Pillar 6: Turkey & World Macro + News Sentiment
        val macroNewsScoreInt: Int
        val macroNewsSummary: String
        val hasMacroOrNews = macro != null || (fundamentals != null && fundamentals.companyNews.isNotEmpty())
        if (hasMacroOrNews) {
            val baseMacro = macro?.macroScore?.toDouble() ?: 50.0
            val compNews = fundamentals?.companyNewsScore?.toDouble()
            val blended = if (compNews != null && fundamentals.companyNews.isNotEmpty()) {
                baseMacro * 0.55 + compNews * 0.45
            } else {
                baseMacro
            }
            macroNewsScoreInt = blended.roundToInt().coerceIn(5, 98)
            macroNewsSummary = macro?.macroRegimeLabel ?: "Haber Skoru ${macroNewsScoreInt}"
        } else {
            macroNewsScoreInt = 50
            macroNewsSummary = "TR/Dünya gündemi yükleniyor"
        }

        // Pillar 7: Risk / Reward & Anti-Chase Discipline (0..100)
        val isOverextended = analysis.changePercent >= 6.2 ||
            analysis.rsi14 >= 74.0 ||
            pre.stage == BreakoutStage.OVEREXTENDED ||
            daily.verdict == DailyVerdict.AVOID

        var entryLow = daily.entryLow
        var entryHigh = daily.entryHigh
        if (depth != null && depth.vwap > 0.0) {
            val vwapDistPct = abs(price - depth.vwap) / price * 100.0
            if (vwapDistPct <= 2.2) {
                val anchor = min(price, (depth.vwap + depth.pocPrice) / 2.0)
                entryLow = TechnicalAnalysisEngine.roundPrice(min(entryLow, anchor - atr * 0.25).coerceAtLeast(price * 0.94))
                entryHigh = TechnicalAnalysisEngine.roundPrice(max(entryHigh, min(price * 1.004, anchor + atr * 0.20)))
            }
        }
        if (entryLow >= entryHigh) {
            entryLow = TechnicalAnalysisEngine.roundPrice(entryHigh - max(MarketDepthEngine.bistTickSize(price), price * 0.004))
        }
        val idealEntry = TechnicalAnalysisEngine.roundPrice((entryLow + entryHigh) / 2.0)

        var stopLoss = daily.stopLoss
        if (strongestBidWall != null && strongestBidWall.price < entryLow && strongestBidWall.price >= entryLow - atr * 1.35) {
            val wallStop = TechnicalAnalysisEngine.roundPrice(
                strongestBidWall.price - max(MarketDepthEngine.bistTickSize(price) * 2.0, atr * 0.25)
            )
            stopLoss = min(stopLoss, wallStop)
        }
        stopLoss = TechnicalAnalysisEngine.roundPrice(
            stopLoss.coerceIn(entryLow * 0.93, entryLow - max(MarketDepthEngine.bistTickSize(price), atr * 0.35))
        )

        val riskPerShare = (idealEntry - stopLoss).coerceAtLeast(price * 0.006)
        var target1 = max(daily.target1, idealEntry + riskPerShare * 1.55)
        if (strongestAskWall != null &&
            strongestAskWall.price > entryHigh * 1.012 &&
            strongestAskWall.price < target1
        ) {
            val frontRunWall = TechnicalAnalysisEngine.roundPrice(
                strongestAskWall.price - MarketDepthEngine.bistTickSize(price)
            )
            if ((frontRunWall - idealEntry) / riskPerShare >= 1.35) {
                target1 = frontRunWall
            }
        }
        target1 = TechnicalAnalysisEngine.roundPrice(max(target1, entryHigh * 1.012))
        val target2 = TechnicalAnalysisEngine.roundPrice(
            max(daily.target2, target1 + riskPerShare * 1.15)
        )
        val refinedRR = ((target1 - idealEntry) / riskPerShare).coerceAtLeast(1.0)

        var riskScore = 52.0
        riskScore += when {
            refinedRR >= 2.1 -> 24.0
            refinedRR >= 1.7 -> 16.0
            refinedRR >= 1.4 -> 8.0
            else -> -10.0
        }
        if (isOverextended) riskScore -= 34.0
        if (analysis.changePercent in -1.5..3.8) riskScore += 10.0
        val riskScoreInt = riskScore.roundToInt().coerceIn(5, 98)
        val riskSummary = if (isOverextended) {
            "Zirve Riski • R/Ö 1:${String.format("%.1f", refinedRR)}"
        } else {
            "Disiplinli • R/Ö 1:${String.format("%.1f", refinedRR)}"
        }

        // Dynamic Weighted Composite Master Score across all available live layers
        var weightedSum = technicalScore * 0.21 +
            flowScoreInt * 0.18 +
            breakoutScoreInt * 0.15 +
            riskScoreInt * 0.12
        var weightTotal = 0.66
        var activeLayers = 4

        if (depth != null) {
            weightedSum += depthScoreInt * 0.16
            weightTotal += 0.16
            activeLayers += 1
        }
        if (fundamentals != null) {
            weightedSum += fundamentalScoreInt * 0.10
            weightTotal += 0.10
            activeLayers += 1
        }
        if (hasMacroOrNews) {
            weightedSum += macroNewsScoreInt * 0.08
            weightTotal += 0.08
            activeLayers += 1
        }

        val rawMaster = weightedSum / weightTotal
        val masterScore = (if (isOverextended) min(rawMaster - 22.0, 49.0) else rawMaster)
            .roundToInt()
            .coerceIn(5, 98)

        val verdict = when {
            isOverextended || masterScore < 46 -> MasterVerdict.HIGH_RISK_AVOID
            masterScore >= 72 && flowScoreInt >= 54 && (!(depth != null && depthScoreInt < 48)) ->
                MasterVerdict.STRONG_OPPORTUNITY
            masterScore >= 58 -> MasterVerdict.TACTICAL_BUY
            else -> MasterVerdict.WAIT_CONFIRMATION
        }

        val confirmations = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (analysis.score >= 25) {
            confirmations += "Teknik trend ve momentum göstergeleri pozitif (${analysis.action.label})."
        } else if (analysis.score <= -20) {
            warnings += "Teknik göstergeler zayıf görünüm veriyor (Skor ${analysis.score})."
        }

        if (analysis.netMoneyFlowTl > 0.0) {
            confirmations += "Gün içi net para girişi pozitif (MFI ${analysis.mfi14.toInt()})."
        } else if (analysis.netMoneyFlowTl < 0.0) {
            warnings += "Gün içi para çıkışı görülüyor — alıcı teyidi olmadan acele edilmemeli."
        }

        if (depth != null) {
            if (price >= depth.vwap) {
                confirmations += "Fiyat canlı VWAP (${TechnicalAnalysisEngine.roundPrice(depth.vwap)} ₺) üzerinde tutunuyor."
            } else {
                warnings += "Fiyat canlı VWAP (${TechnicalAnalysisEngine.roundPrice(depth.vwap)} ₺) altında — satış baskısı sürebilir."
            }
            if (depth.buyPressurePct >= 54.0) {
                confirmations += "Kademe derinliğinde alıcı hakimiyeti yüksek (%${depth.buyPressurePct.roundToInt()})."
            } else if (depth.buyPressurePct <= 45.0) {
                warnings += "Kademe işlemlerinde satıcı ağırlığı baskın (%${(100.0 - depth.buyPressurePct).roundToInt()} satıcı)."
            }
        }

        fundamentals?.positiveConditions?.take(2)?.let { confirmations.addAll(it) }
        fundamentals?.negativeConditions?.take(2)?.let { warnings.addAll(it) }

        macro?.positiveFactors?.firstOrNull()?.let { confirmations += it }
        macro?.negativeFactors?.firstOrNull()?.let { warnings += it }

        if (pre.isSqueezeActive && !isOverextended) {
            confirmations += "Bollinger sıkışması aktif; kırılım halinde hızlı momentum potansiyeli var."
        }
        if (isOverextended) {
            warnings += "Hisse gün içinde sert yükselmiş veya aşırı alım bölgesinde — zirveden kovalama riski yüksek."
        }

        val briefing = buildString {
            when (verdict) {
                MasterVerdict.STRONG_OPPORTUNITY -> {
                    append("${analysis.symbol} için teknik yapı, para akışı")
                    if (depth != null) append(", canlı derinlik")
                    if (fundamentals != null || macro != null) append(", şirket temeli ve TR/Dünya makro görünümü")
                    append(" eşzamanlı alım yönünde hizalı. ")
                    append("${entryLow}–${entryHigh} ₺ bandında kademeli giriş, ${stopLoss} ₺ altında kesin stop disipliniyle ${target1} ₺ ilk hedefi öne çıkıyor.")
                }
                MasterVerdict.TACTICAL_BUY -> {
                    append("${analysis.symbol} genel olarak pozitif görünümde ancak tek hamlede değil, ")
                    append("${entryLow}–${entryHigh} ₺ destek/VWAP bandına çekilmelerde kademeli değerlendirme daha sağlıklı. Stop: ${stopLoss} ₺.")
                }
                MasterVerdict.WAIT_CONFIRMATION -> {
                    append("${analysis.symbol} verileri karışık sinyal üretiyor. ")
                    if (depth != null && price < depth.vwap) {
                        append("Fiyatın VWAP (${depth.vwap} ₺) üzerine yerleşmesi ve haber/akış teyidi beklenmeli.")
                    } else {
                        append("${pre.breakoutTriggerPrice} ₺ kırılım onayı veya daha net para girişi görülmeden işlem açılmamalı.")
                    }
                }
                MasterVerdict.HIGH_RISK_AVOID -> {
                    append("${analysis.symbol} şu an yüksek risk bölgesinde. ")
                    if (isOverextended) {
                        append("Sert yükseliş sonrası kâr satışı olasılığı yüksek; kovalama yerine destek testi beklenmeli.")
                    } else {
                        append("Olumsuz makro/haber baskısı veya para çıkışı nedeniyle sermaye koruma öncelikli tutulmalı.")
                    }
                }
            }
        }

        val pillars = listOf(
            AnalysisPillar("Teknik", technicalScore, technicalSummary, technicalScore >= 58),
            AnalysisPillar("Para Akışı", flowScoreInt, flowSummary, flowScoreInt >= 56),
            AnalysisPillar("Kırılım Öncesi", breakoutScoreInt, breakoutSummary, breakoutScoreInt >= 58),
            AnalysisPillar("Derinlik", depthScoreInt, depthSummary, depthScoreInt >= 55),
            AnalysisPillar("Şirket Temeli", fundamentalScoreInt, fundamentalSummary, fundamentalScoreInt >= 56),
            AnalysisPillar("TR/Dünya Haber", macroNewsScoreInt, macroNewsSummary, macroNewsScoreInt >= 55),
            AnalysisPillar("Risk/Ödül", riskScoreInt, riskSummary, riskScoreInt >= 58)
        )

        return MasterDecisionReport(
            symbol = analysis.symbol,
            masterScore = masterScore,
            verdict = verdict,
            depthIncluded = depth != null,
            fundamentalIncluded = fundamentals != null,
            macroNewsIncluded = hasMacroOrNews,
            activeLayerCount = activeLayers,
            totalLayerCount = 7,
            pillars = pillars,
            refinedEntryLow = entryLow,
            refinedEntryHigh = entryHigh,
            refinedTarget1 = target1,
            refinedTarget2 = target2,
            refinedStopLoss = stopLoss,
            refinedRiskReward = refinedRR,
            strongestBidWallPrice = strongestBidWall?.price,
            strongestAskWallPrice = strongestAskWall?.price,
            vwapPrice = depth?.vwap,
            pocPrice = depth?.pocPrice,
            buyerPressurePct = depth?.buyPressurePct,
            keyConfirmations = confirmations.distinct().take(5),
            riskWarnings = warnings.distinct().take(4),
            actionBriefing = briefing
        )
    }
}
