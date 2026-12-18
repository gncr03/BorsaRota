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
import java.util.Locale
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
 * 5) SPK/KAP Reports + Profit/Loss Financial Statements + Business Deals/Contracts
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

        // Pillar 3: Pre-Breakout Readiness (correlated with SPK, profit/loss & business deal catalysts)
        var breakoutVal = pre.readinessScore.toDouble()
        if (fundamentals != null) {
            if (fundamentals.businessDealsScore >= 60 && pre.stage != BreakoutStage.OVEREXTENDED) breakoutVal += 5.0
            if (fundamentals.financialHealthScore >= 65 && pre.stage != BreakoutStage.OVEREXTENDED) breakoutVal += 4.0
            if (fundamentals.hasSpkWarning) breakoutVal -= 14.0
            else if (fundamentals.isNetLossCompany) breakoutVal -= 7.0
            if (fundamentals.companyNewsScore >= 65) breakoutVal += 3.0
            else if (fundamentals.companyNewsScore <= 35) breakoutVal -= 5.0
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

        // Pillar 5: SPK/KAP Reports + Profit/Loss Financial Statements + Business Deals
        val fundamentalScoreInt: Int
        val fundamentalSummary: String
        if (fundamentals != null) {
            fundamentalScoreInt = fundamentals.fundamentalScore.coerceIn(5, 98)
            fundamentalSummary = buildString {
                if (fundamentals.hasSpkWarning) {
                    append("SPK Uyarı")
                } else {
                    append(if (fundamentals.isNetLossCompany) "Zarar" else fundamentals.profitLossStatusLabel.take(18))
                }
                if (fundamentals.businessDealsScore >= 58) {
                    append(" • İş Anlaşması")
                } else {
                    fundamentals.trailingPe?.takeIf { it > 0.0 }?.let {
                        append(" • F/K ${String.format(Locale("tr", "TR"), "%.1f", it)}")
                    }
                }
            }
        } else {
            fundamentalScoreInt = 50
            fundamentalSummary = "SPK/Bilanço yükleniyor"
        }

        // Pillar 6: Turkey & World Macro + News Sentiment
        val macroNewsScoreInt: Int
        val macroNewsSummary: String
        val hasMacroOrNews = macro != null || (fundamentals != null && fundamentals.companyNews.isNotEmpty())
        if (hasMacroOrNews) {
            val baseMacro = macro?.macroScore?.toDouble() ?: 50.0
            val compNews = fundamentals?.companyNewsScore?.toDouble()
            val blended = if (compNews != null && fundamentals.companyNews.isNotEmpty()) {
                baseMacro * 0.52 + compNews * 0.48
            } else {
                baseMacro
            }
            macroNewsScoreInt = blended.roundToInt().coerceIn(5, 98)
            macroNewsSummary = macro?.macroRegimeLabel ?: "Haber Skoru $macroNewsScoreInt"
        } else {
            macroNewsScoreInt = 50
            macroNewsSummary = "TR/Dünya gündemi yükleniyor"
        }

        // Pillar 7: Risk / Reward & Anti-Chase Discipline (0..100)
        val hasSpkWarning = fundamentals?.hasSpkWarning == true
        val isNetLoss = fundamentals?.isNetLossCompany == true
        val distFromHighRatio = if (analysis.dayHigh.isFinite() && analysis.dayHigh > 0.0) {
            ((analysis.dayHigh - price) / analysis.dayHigh).coerceAtLeast(0.0)
        } else {
            1.0
        }
        val isOverextended = analysis.changePercent > 4.0 ||
            analysis.mfi14 > 78.0 ||
            analysis.rsi14 > 72.0 ||
            (distFromHighRatio <= 0.005 && analysis.changePercent > 3.0) ||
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
        val minStep = max(MarketDepthEngine.bistTickSize(price), price * 0.004)
        stopLoss = TechnicalAnalysisEngine.roundPrice(
            min(
                stopLoss.coerceIn(entryLow * 0.93, entryLow - max(MarketDepthEngine.bistTickSize(price), atr * 0.35)),
                price - max(minStep, atr * 0.45)
            ).coerceAtLeast(0.01)
        )

        val riskPerShare = max(price - stopLoss, price * 0.006)
        var target1 = max(daily.target1, max(price, idealEntry) + riskPerShare * 1.55)
        if (strongestAskWall != null &&
            strongestAskWall.price > max(price, entryHigh) * 1.012 &&
            strongestAskWall.price < target1
        ) {
            val frontRunWall = TechnicalAnalysisEngine.roundPrice(
                strongestAskWall.price - MarketDepthEngine.bistTickSize(price)
            )
            if ((frontRunWall - price) / riskPerShare >= 1.35) {
                target1 = frontRunWall
            }
        }
        // Align upper target conservatively when SPK warning, net loss, or analyst ceiling caps upside
        if (fundamentals != null) {
            val analystTarget = fundamentals.analystTargetPrice
            if (analystTarget != null && analystTarget > max(price, entryHigh) * 1.015 && analystTarget < target1) {
                target1 = TechnicalAnalysisEngine.roundPrice(target1 * 0.55 + analystTarget * 0.45)
            }
            if (hasSpkWarning || isNetLoss) {
                target1 = TechnicalAnalysisEngine.roundPrice(min(target1, price + riskPerShare * 1.65))
            }
        }
        target1 = TechnicalAnalysisEngine.roundPrice(max(target1, max(price * 1.012, entryHigh * 1.012)))
        val target2 = TechnicalAnalysisEngine.roundPrice(
            max(daily.target2, target1 + max(riskPerShare * 1.15, minStep * 2.0))
        )
        val refinedRR = ((target1 - price) / riskPerShare).coerceAtLeast(1.0)

        var riskScore = 52.0
        riskScore += when {
            refinedRR >= 2.1 -> 24.0
            refinedRR >= 1.7 -> 16.0
            refinedRR >= 1.4 -> 8.0
            else -> -10.0
        }
        if (isOverextended) riskScore -= 34.0
        if (hasSpkWarning) riskScore -= 24.0
        if (isNetLoss) riskScore -= 10.0
        if (analysis.changePercent in -1.5..3.8) riskScore += 10.0
        val riskScoreInt = riskScore.roundToInt().coerceIn(5, 98)
        val riskSummary = when {
            hasSpkWarning -> "SPK Tedbir • R/Ö 1:${String.format(Locale("tr", "TR"), "%.1f", refinedRR)}"
            isOverextended -> "Zirve Riski • R/Ö 1:${String.format(Locale("tr", "TR"), "%.1f", refinedRR)}"
            else -> "Disiplinli • R/Ö 1:${String.format(Locale("tr", "TR"), "%.1f", refinedRR)}"
        }

        // Dynamic Weighted Composite Master Score across all available live layers
        // Elevated 17% weight for SPK/KAP + Profit/Loss + Business Deals pillar when available
        var weightedSum = technicalScore * 0.20 +
            flowScoreInt * 0.16 +
            breakoutScoreInt * 0.13 +
            riskScoreInt * 0.11
        var weightTotal = 0.60
        var activeLayers = 4

        if (depth != null) {
            weightedSum += depthScoreInt * 0.15
            weightTotal += 0.15
            activeLayers += 1
        }
        if (fundamentals != null) {
            weightedSum += fundamentalScoreInt * 0.17
            weightTotal += 0.17
            activeLayers += 1
        }
        if (hasMacroOrNews) {
            weightedSum += macroNewsScoreInt * 0.08
            weightTotal += 0.08
            activeLayers += 1
        }

        var rawMaster = weightedSum / weightTotal
        if (hasSpkWarning) rawMaster = min(rawMaster - 16.0, 44.0)
        if (isNetLoss && (fundamentals?.businessDealsScore ?: 50) < 62) rawMaster -= 7.0
        val masterScore = (if (isOverextended) min(rawMaster - 22.0, 49.0) else rawMaster)
            .roundToInt()
            .coerceIn(5, 98)

        val verdict = when {
            isOverextended || hasSpkWarning || masterScore < 46 -> MasterVerdict.HIGH_RISK_AVOID
            masterScore >= 72 &&
                flowScoreInt >= 54 &&
                !isNetLoss &&
                !(depth != null && depthScoreInt < 48) ->
                MasterVerdict.STRONG_OPPORTUNITY
            masterScore >= 58 -> MasterVerdict.TACTICAL_BUY
            else -> MasterVerdict.WAIT_CONFIRMATION
        }

        // Realistic Correlated Short-Term Forecast (Price + ATR + Technical + Depth + SPK/Bilanço/İş Anlaşması)
        val atrPct = if (price > 0.0) (atr / price) * 100.0 else 2.0
        val normalizedSignal = ((masterScore - 50.0) / 50.0).coerceIn(-1.0, 1.0)
        var expectedMovePct = normalizedSignal * atrPct * 1.45
        if (fundamentals != null) {
            if (fundamentals.businessDealsScore >= 60 && !hasSpkWarning) expectedMovePct += 0.75
            if (fundamentals.financialHealthScore >= 66 && !isNetLoss) expectedMovePct += 0.55
            if (hasSpkWarning) expectedMovePct = min(expectedMovePct - 2.0, -1.5)
            else if (isNetLoss) expectedMovePct = min(expectedMovePct - 0.9, 1.4)
            val analystTarget = fundamentals.analystTargetPrice
            if (analystTarget != null && analystTarget > 0.0 && price > 0.0) {
                val analystUpsidePct = ((analystTarget - price) / price) * 100.0
                if (analystUpsidePct < expectedMovePct && expectedMovePct > 0.0) {
                    expectedMovePct = expectedMovePct * 0.65 + analystUpsidePct.coerceAtLeast(-2.0) * 0.35
                }
            }
        }
        if (isOverextended) {
            expectedMovePct = min(expectedMovePct, -1.2)
        }
        expectedMovePct = (expectedMovePct.coerceIn(-8.5, 9.5) * 10.0).roundToInt() / 10.0

        val forecastDirectionLabel = when {
            hasSpkWarning -> "SPK Riski / Temkinli Düşüş"
            isOverextended -> "Kâr Satışı / Düzeltme Riski"
            expectedMovePct >= 2.8 && masterScore >= 68 -> "Güçlü Yükseliş Beklentisi"
            expectedMovePct >= 1.2 -> "Kademeli Yükseliş Eğilimi"
            expectedMovePct <= -2.0 -> "Düşüş / Satış Baskısı"
            expectedMovePct <= -0.8 -> "Zayıf / Geri Çekilme Riski"
            else -> "Yatay / Seçici Seyir"
        }

        val activePillarsList = buildList {
            add(technicalScore)
            add(flowScoreInt)
            add(breakoutScoreInt)
            add(riskScoreInt)
            if (depth != null) add(depthScoreInt)
            if (fundamentals != null) add(fundamentalScoreInt)
            if (hasMacroOrNews) add(macroNewsScoreInt)
        }
        val bullishAligned = activePillarsList.count { it >= 56 }
        val bearishAligned = activePillarsList.count { it <= 44 }
        val consensusRatio = max(bullishAligned, bearishAligned).toDouble() / activePillarsList.size.toDouble()
        val coverageBonus = (activeLayers / 7.0) * 22.0
        val confidencePct = (36.0 + consensusRatio * 34.0 + coverageBonus - (if (hasSpkWarning) 10.0 else 0.0))
            .roundToInt()
            .coerceIn(32, 91)

        val fundamentalCorrelationNote = fundamentals?.let { f ->
            buildString {
                append("SPK/KAP: ${f.spkStatusLabel} (${f.spkKapScore})")
                append(" • Bilanço: ${f.profitLossStatusLabel} (${f.financialHealthScore})")
                append(" • İş: ${f.businessDealsSummary} (${f.businessDealsScore})")
            }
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
                confirmations += "Fiyat canlı VWAP (${fmtTl(depth.vwap)}) üzerinde tutunuyor."
            } else {
                warnings += "Fiyat canlı VWAP (${fmtTl(depth.vwap)}) altında — satış baskısı sürebilir."
            }
            if (depth.buyPressurePct >= 54.0) {
                confirmations += "Kademe derinliğinde alıcı hakimiyeti yüksek (%${depth.buyPressurePct.roundToInt()})."
            } else if (depth.buyPressurePct <= 45.0) {
                warnings += "Kademe işlemlerinde satıcı ağırlığı baskın (%${(100.0 - depth.buyPressurePct).roundToInt()} satıcı)."
            }
        }

        fundamentals?.positiveConditions?.take(3)?.let { confirmations.addAll(it) }
        fundamentals?.negativeConditions?.take(3)?.let { warnings.addAll(it) }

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
                    if (fundamentals != null) append(", SPK/KAP durumu, kârlı bilanço ve iş anlaşmaları")
                    append(" eşzamanlı alım yönünde hizalı. ")
                    append("${fmtTl(entryLow)}–${fmtTl(entryHigh)} bandında kademeli giriş, ${fmtTl(stopLoss)} altında kesin stop disipliniyle ${fmtTl(target1)} ilk hedefi öne çıkıyor.")
                }
                MasterVerdict.TACTICAL_BUY -> {
                    append("${analysis.symbol} genel olarak pozitif görünümde")
                    if (isNetLoss) append(" (ancak zarar eden bilanço nedeniyle pozisyon boyutu sınırlı tutulmalı)")
                    append("; ${fmtTl(entryLow)}–${fmtTl(entryHigh)} destek/VWAP bandına çekilmelerde kademeli değerlendirme daha sağlıklı. Stop: ${fmtTl(stopLoss)}.")
                }
                MasterVerdict.WAIT_CONFIRMATION -> {
                    append("${analysis.symbol} teknik ve temel katmanlarda karmaşık sinyal üretiyor. ")
                    if (depth != null && price < depth.vwap) {
                        append("Fiyatın VWAP (${fmtTl(depth.vwap)}) üzerine yerleşmesi ve bilanço/akış teyidi beklenmeli.")
                    } else {
                        append("${fmtTl(pre.breakoutTriggerPrice)} kırılım onayı veya daha net para girişi görülmeden işlem açılmamalı.")
                    }
                }
                MasterVerdict.HIGH_RISK_AVOID -> {
                    append("${analysis.symbol} şu an yüksek risk bölgesinde. ")
                    if (hasSpkWarning) {
                        append("SPK/VBTS tedbir veya ceza bildirimi nedeniyle yüksek oynaklık riski mevcut; sermaye koruma öncelikli tutulmalı.")
                    } else if (isOverextended) {
                        append("Sert yükseliş sonrası kâr satışı olasılığı yüksek; kovalama yerine destek testi beklenmeli.")
                    } else {
                        append("Olumsuz bilanço/haber baskısı veya para çıkışı nedeniyle sermaye koruma öncelikli tutulmalı.")
                    }
                }
            }
        }

        val pillars = listOf(
            AnalysisPillar("Teknik", technicalScore, technicalSummary, technicalScore >= 58),
            AnalysisPillar("Para Akışı", flowScoreInt, flowSummary, flowScoreInt >= 56),
            AnalysisPillar("Kırılım Öncesi", breakoutScoreInt, breakoutSummary, breakoutScoreInt >= 58),
            AnalysisPillar("Derinlik", depthScoreInt, depthSummary, depthScoreInt >= 55),
            AnalysisPillar("SPK/Bilanço/İş", fundamentalScoreInt, fundamentalSummary, fundamentalScoreInt >= 56 && !hasSpkWarning),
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
            forecastDirectionLabel = forecastDirectionLabel,
            forecastExpectedMovePct = expectedMovePct,
            forecastConfidencePct = confidencePct,
            fundamentalCorrelationNote = fundamentalCorrelationNote,
            keyConfirmations = confirmations.distinct().take(6),
            riskWarnings = warnings.distinct().take(5),
            actionBriefing = briefing
        )
    }

    private fun fmtTl(value: Double): String {
        return "${String.format(Locale("tr", "TR"), "%.2f", value)} ₺"
    }
}
