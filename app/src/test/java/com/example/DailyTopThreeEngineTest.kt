package com.example

import com.example.data.DailyPickOutcomeEvaluator
import com.example.data.DailyTopThreeEngine
import com.example.data.TechnicalAnalysisEngine
import com.example.model.AiStockPrediction
import com.example.model.AiTradeAction
import com.example.model.AnalysisTimeframe
import com.example.model.BistSector
import com.example.model.BistStockInfo
import com.example.model.Candle
import com.example.model.DailyPickJournalSnapshot
import com.example.model.MarketIndexQuote
import com.example.model.PickOutcomeStatus
import com.example.model.RiskProfile
import com.example.model.SignalAction
import com.example.model.SimpleVerdict
import com.example.model.StockAnalysis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyTopThreeEngineTest {

    private val bullishBist100 = MarketIndexQuote(
        symbol = "XU100",
        name = "BIST 100",
        price = 10_450.0,
        changeAmount = 120.0,
        changePercent = 1.16,
        ema20 = 10_180.0
    )

    private val bearishBist100 = MarketIndexQuote(
        symbol = "XU100",
        name = "BIST 100",
        price = 9_820.0,
        changeAmount = -180.0,
        changePercent = -1.80,
        ema20 = 10_180.0
    )

    private fun buildQualifyingStock(
        symbol: String,
        scoreBoostVolumeMult: Double = 2.0,
        netFlowRatio: Double = 0.50
    ): StockAnalysis {
        val baseTs = 1_760_000_000L
        val candles = List(80) { i ->
            val close = 80.0 + i * 0.45
            val open = close - 0.35
            Candle(
                timestampSec = baseTs + i * 86_400L,
                open = open,
                high = close + 0.50,
                low = open - 0.35,
                close = close,
                volume = if (i == 79) (4_000_000L * scoreBoostVolumeMult).toLong() else 4_000_000L
            )
        }
        val last = candles.last()
        val prev = candles[candles.size - 2]
        val base = TechnicalAnalysisEngine.analyze(
            stock = BistStockInfo(symbol, "$symbol A.Ş.", BistSector.SANAYI),
            candles = candles,
            livePrice = last.close,
            previousCloseMeta = prev.close,
            dayHighMeta = last.high,
            dayLowMeta = last.low,
            liveVolumeMeta = last.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED
        )
        val entry = base.currentPrice
        val stop = entry * 0.97 // 3.0% stop (<= 4%)
        val tp1 = entry * 1.078 // +7.8% -> R/R = 2.6 (>= 2.0)
        val tp2 = entry * 1.13
        val turnover = 450_000_000.0
        return base.copy(
            symbol = symbol,
            displayName = "$symbol A.Ş.",
            changePercent = 1.4,
            rsi14 = 57.0,
            mfi14 = 63.0,
            turnoverTl = turnover,
            netMoneyFlowTl = turnover * netFlowRatio,
            fiveDayMoneyFlowTl = turnover * 1.15,
            volume = (base.avgVolume20 * scoreBoostVolumeMult).toLong(),
            action = SignalAction.STRONG_BUY,
            preBreakout = base.preBreakout.copy(
                isSqueezeActive = true,
                obvAccumulationDetected = true
            ),
            tradePlan = base.tradePlan.copy(
                buyZoneLow = entry * 0.992,
                buyZoneHigh = entry * 1.004,
                idealEntry = entry,
                stopLoss = stop,
                target1 = tp1,
                target2 = tp2,
                riskPct = 3.0,
                upsideTp1Pct = 7.8,
                upsideTp2Pct = 13.0,
                riskRewardTp1 = 2.6,
                riskRewardTp2 = 4.3
            )
        )
    }

    @Test
    fun bist100BelowEma20BlocksAllRecommendationsAndShowsEmptyMessage() {
        val candidate = buildQualifyingStock("THYAO")
        val result = DailyTopThreeEngine.evaluate(
            analyses = listOf(candidate),
            bist100 = bearishBist100
        )

        assertTrue("BIST100 < EMA20 must block all picks", result.bist100Blocked)
        assertTrue("Picks list must be empty when BIST100 < EMA20", result.picks.isEmpty())
        assertEquals("Bugün sağlam fırsat yok", result.emptyStateTitle)
    }

    @Test
    fun eachHardFilterIndependentlyEliminatesCandidate() {
        val good = buildQualifyingStock("GARAN")
        assertTrue("Baseline stock must pass all hard filters", DailyTopThreeEngine.passesHardFilters(good))

        // 1. Turnover < 100M TL
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(turnoverTl = 95_000_000.0)))

        // 2. Price <= EMA20 or <= EMA50
        val ema20 = good.ema20Series.lastOrNull { it != null }!!
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(currentPrice = ema20 - 0.5)))

        // 3. RSI outside 45..68
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(rsi14 = 44.0)))
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(rsi14 = 69.5)))

        // 4. MFI outside 50..75
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(mfi14 = 49.0)))
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(mfi14 = 76.0)))

        // 5. Daily change outside -2%..+3%
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(changePercent = -2.3)))
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(changePercent = 3.4)))

        // 6. Daily or 5-day net money flow <= 0
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(netMoneyFlowTl = -100_000.0)))
        assertFalse(DailyTopThreeEngine.passesHardFilters(good.copy(fiveDayMoneyFlowTl = 0.0)))

        // 7. R/R < 2.0 or stop > 4.0%
        assertFalse(
            DailyTopThreeEngine.passesHardFilters(
                good.copy(tradePlan = good.tradePlan.copy(riskRewardTp1 = 1.9))
            )
        )
        assertFalse(
            DailyTopThreeEngine.passesHardFilters(
                good.copy(tradePlan = good.tradePlan.copy(riskPct = 4.2))
            )
        )
    }

    @Test
    fun scoresWithFixed100PointWeightsKeepsOnly75PlusAndCapsAtTop3() {
        val candidates = listOf(
            buildQualifyingStock("ASELS", scoreBoostVolumeMult = 2.2, netFlowRatio = 0.52),
            buildQualifyingStock("THYAO", scoreBoostVolumeMult = 1.9, netFlowRatio = 0.45),
            buildQualifyingStock("KCHOL", scoreBoostVolumeMult = 1.6, netFlowRatio = 0.36),
            buildQualifyingStock("TUPRS", scoreBoostVolumeMult = 1.3, netFlowRatio = 0.25),
            // Low-scoring qualifier (< 75) should be excluded
            buildQualifyingStock("WEAK1", scoreBoostVolumeMult = 0.65, netFlowRatio = 0.03).let { weak ->
                weak.copy(
                    rsi14 = 46.0,
                    mfi14 = 74.0,
                    fiveDayMoneyFlowTl = 1_000_000.0,
                    preBreakout = weak.preBreakout.copy(
                        isSqueezeActive = false,
                        obvAccumulationDetected = false
                    ),
                    tradePlan = weak.tradePlan.copy(upsideTp1Pct = 3.2, riskRewardTp1 = 2.0)
                )
            }
        )

        val result = DailyTopThreeEngine.evaluate(
            analyses = candidates,
            bist100 = bullishBist100
        )

        assertTrue("Must return at most 3 stocks", result.picks.size in 1..3)
        assertEquals("Should cap at 3 when 4+ qualify at 75+", 3, result.picks.size)
        assertTrue("All returned picks must score >= 75", result.picks.all { it.score >= 75 })
        assertTrue("Weak sub-75 candidate must not appear", result.picks.none { it.symbol == "WEAK1" })

        for (i in 0 until result.picks.lastIndex) {
            assertTrue("Picks sorted descending by score", result.picks[i].score >= result.picks[i + 1].score)
        }
        result.picks.forEach { pick ->
            assertEquals(SimpleVerdict.AL, pick.finalDecision)
            assertEquals(pick.score, pick.breakdown.totalScore)
            assertTrue(pick.oneSentenceRationale.isNotBlank())
            assertTrue(pick.whySelected.isNotBlank())
            assertTrue(pick.whyCouldBeEliminated.isNotBlank())
        }
    }

    @Test
    fun conflictingAiSellEliminatesBullishStockWithConflictBadge() {
        val good = buildQualifyingStock("MNDTR")
        val bearishAi = AiStockPrediction(
            symbol = "MNDTR",
            action = AiTradeAction.SELL,
            confidencePct = 78,
            preBreakoutProbabilityPct = 10,
            riskLevel = "Yüksek",
            horizonLabel = "1-3 Hafta",
            expectedMovePct = -6.5,
            entryLow = 2.37,
            entryHigh = 2.52,
            target1 = 2.79,
            target2 = 2.95,
            stopLoss = 2.35,
            executiveSummary = "Satış baskısı sürüyor.",
            spkFinancialDealImpact = "Nötr",
            bullishFactors = emptyList(),
            riskFactors = listOf("Düşüş riski"),
            actionPlan = "Kademeli sat",
            dataLayersUsed = listOf("Teknik", "AI"),
            modelUsed = "gemini",
            generatedAtMillis = 1_760_000_000_000L
        )

        val result = DailyTopThreeEngine.evaluate(
            analyses = listOf(good),
            bist100 = bullishBist100,
            aiPredictions = mapOf("MNDTR" to bearishAi)
        )

        assertTrue("Conflicting stock must be eliminated from top picks", result.picks.isEmpty())
        assertEquals(1, result.conflictEliminated.size)
        val eliminated = result.conflictEliminated.first()
        assertEquals("MNDTR", eliminated.symbol)
        assertEquals("Çelişkili sinyal", eliminated.badgeLabel)
        assertEquals(SimpleVerdict.BEKLE, eliminated.finalDecision)
    }

    @Test
    fun journalRecordsPicksIdempotentlyAndAutoGradesNextDayTp1AndStopOutcomes() {
        val stockA = buildQualifyingStock("ASELS")
        val stockB = buildQualifyingStock("TUPRS")
        val day1Millis = 1_765_008_000_000L // 2025-12-06 ~11:00 UTC+3
        val day2Millis = day1Millis + 86_400_000L

        val eval = DailyTopThreeEngine.evaluate(
            analyses = listOf(stockA, stockB),
            bist100 = bullishBist100
        )
        assertEquals(2, eval.picks.size)

        val recordedOnce = DailyPickOutcomeEvaluator.recordPicks(
            current = DailyPickJournalSnapshot(),
            picks = eval.picks,
            nowMillis = day1Millis
        )
        assertEquals(2, recordedOnce.totalCount)

        // Second scan on same day must NOT duplicate records
        val recordedTwice = DailyPickOutcomeEvaluator.recordPicks(
            current = recordedOnce,
            picks = eval.picks,
            nowMillis = day1Millis + 60_000L
        )
        assertEquals(2, recordedTwice.totalCount)

        // Next day: ASELS hits TP1, TUPRS hits Stop-Loss
        val recA = recordedTwice.records.first { it.symbol == "ASELS" }
        val recB = recordedTwice.records.first { it.symbol == "TUPRS" }

        val day2Sec = day2Millis / 1000L
        val nextDayA = stockA.copy(
            candles = stockA.candles + Candle(
                timestampSec = day2Sec,
                open = recA.entryPrice,
                high = recA.target1 + 0.50,
                low = recA.entryPrice - 0.10,
                close = recA.target1 + 0.20,
                volume = 6_000_000L
            )
        )
        val nextDayB = stockB.copy(
            candles = stockB.candles + Candle(
                timestampSec = day2Sec,
                open = recB.entryPrice,
                high = recB.entryPrice + 0.10,
                low = recB.stopLoss - 0.50,
                close = recB.stopLoss - 0.30,
                volume = 6_000_000L
            )
        )

        val graded = DailyPickOutcomeEvaluator.evaluateOutcomes(
            current = recordedTwice,
            analysesBySymbol = mapOf("ASELS" to nextDayA, "TUPRS" to nextDayB),
            nowMillis = day2Millis
        )

        assertEquals(PickOutcomeStatus.TP1_HIT, graded.records.first { it.symbol == "ASELS" }.status)
        assertEquals(PickOutcomeStatus.STOP_HIT, graded.records.first { it.symbol == "TUPRS" }.status)
        assertEquals(1, graded.tp1HitCount)
        assertEquals(1, graded.stopHitCount)
        assertEquals(50.0, graded.successRatePct ?: 0.0, 0.01)
    }
}
