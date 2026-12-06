package com.example

import com.example.data.TechnicalAnalysisEngine
import com.example.model.AnalysisTimeframe
import com.example.model.BistSector
import com.example.model.BistStockInfo
import com.example.model.Candle
import com.example.model.RiskProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class TechnicalAnalysisEngineTest {

    private val testStock = BistStockInfo("THYAO", "Türk Hava Yolları", BistSector.ULASIM)

    private fun buildTrendCandles(startPrice: Double, driftPerBar: Double, count: Int = 80): List<Candle> {
        var price = startPrice
        val baseTs = 1_700_000_000L
        return List(count) { i ->
            val wave = sin(i * 0.45) * 1.8
            val open = price
            val close = (price + driftPerBar + wave * 0.35).coerceAtLeast(1.0)
            val high = maxOf(open, close) + 1.5
            val low = (minOf(open, close) - 1.4).coerceAtLeast(0.5)
            price = close
            Candle(
                timestampSec = baseTs + i * 86_400L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 5_000_000L + (i * 15_000L)
            )
        }
    }

    @Test
    fun tradePlanMaintainsStrictPriceOrderingAcrossAllRiskProfiles() {
        val candles = buildTrendCandles(startPrice = 260.0, driftPerBar = 0.65)
        RiskProfile.entries.forEach { profile ->
            val analysis = TechnicalAnalysisEngine.analyze(
                stock = testStock,
                candles = candles,
                livePrice = candles.last().close,
                previousCloseMeta = candles[candles.size - 2].close,
                dayHighMeta = candles.last().high,
                dayLowMeta = candles.last().low,
                liveVolumeMeta = candles.last().volume,
                timeframe = AnalysisTimeframe.SWING,
                riskProfile = profile
            )

            val plan = analysis.tradePlan
            assertTrue("Stop must be below buy zone low", plan.stopLoss < plan.buyZoneLow)
            assertTrue("Buy low <= ideal entry", plan.buyZoneLow <= plan.idealEntry)
            assertTrue("Ideal entry <= buy high", plan.idealEntry <= plan.buyZoneHigh)
            assertTrue("Buy high < TP1", plan.buyZoneHigh < plan.target1)
            assertTrue("TP1 < TP2", plan.target1 < plan.target2)
            assertTrue("R/R TP1 positive", plan.riskRewardTp1 >= 1.0)
            assertTrue("R/R TP2 > R/R TP1", plan.riskRewardTp2 > plan.riskRewardTp1)
            assertTrue("RSI in 0..100", analysis.rsi14 in 0.0..100.0)
            assertTrue("MFI in 0..100", analysis.mfi14 in 0.0..100.0)
            assertTrue("Turnover TL positive", analysis.turnoverTl > 0.0)
            assertTrue("Score in -100..100", analysis.score in -100..100)
            assertEquals(7, analysis.indicators.size)
        }
    }

    @Test
    fun conservativeProfileSetsWiderStopThanAggressiveProfile() {
        val candles = buildTrendCandles(startPrice = 100.0, driftPerBar = 0.25)
        val conservative = TechnicalAnalysisEngine.analyze(
            stock = testStock,
            candles = candles,
            livePrice = candles.last().close,
            previousCloseMeta = candles[candles.size - 2].close,
            dayHighMeta = candles.last().high,
            dayLowMeta = candles.last().low,
            liveVolumeMeta = candles.last().volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.CONSERVATIVE
        )
        val aggressive = TechnicalAnalysisEngine.analyze(
            stock = testStock,
            candles = candles,
            livePrice = candles.last().close,
            previousCloseMeta = candles[candles.size - 2].close,
            dayHighMeta = candles.last().high,
            dayLowMeta = candles.last().low,
            liveVolumeMeta = candles.last().volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.AGGRESSIVE
        )

        assertTrue(
            "Conservative stop loss should be lower than aggressive stop loss",
            conservative.tradePlan.stopLoss < aggressive.tradePlan.stopLoss
        )
    }

    @Test
    fun sessionNetMoneyFlowDistinguishesInflowAndOutflow() {
        val inflow = TechnicalAnalysisEngine.calculateSessionNetMoneyFlow(
            high = 110.0,
            low = 100.0,
            close = 109.0,
            previousClose = 102.0,
            turnoverTl = 500_000_000.0
        )
        val outflow = TechnicalAnalysisEngine.calculateSessionNetMoneyFlow(
            high = 110.0,
            low = 100.0,
            close = 101.0,
            previousClose = 108.0,
            turnoverTl = 500_000_000.0
        )

        assertTrue("Close near high must yield positive net money inflow", inflow > 0.0)
        assertTrue("Close near low must yield negative net money outflow", outflow < 0.0)
    }

    @Test
    fun preBreakoutDetectsSqueezeAndGuardsAgainstChasingOverextendedSpikes() {
        val baseTs = 1_700_000_000L
        // Build 60 volatile bars followed by 20 tightly coiled bars with increasing up-volume
        val coiledCandles = List(80) { i ->
            val tight = i >= 60
            val base = if (tight) 105.0 + (i - 60) * 0.08 else 100.0 + sin(i * 0.5) * 6.5
            val spread = if (tight) 0.45 else 3.2
            val open = base - spread * 0.25
            val close = base + spread * 0.35
            Candle(
                timestampSec = baseTs + i * 86_400L,
                open = open,
                high = close + spread * 0.35,
                low = open - spread * 0.35,
                close = close,
                volume = if (tight) 8_000_000L + (i - 60) * 200_000L else 4_000_000L
            )
        }

        val coiledAnalysis = TechnicalAnalysisEngine.analyze(
            stock = testStock,
            candles = coiledCandles,
            livePrice = coiledCandles.last().close,
            previousCloseMeta = coiledCandles[coiledCandles.size - 2].close,
            dayHighMeta = coiledCandles.last().high,
            dayLowMeta = coiledCandles.last().low,
            liveVolumeMeta = coiledCandles.last().volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED,
            benchmark20dReturnPct = 0.5
        )

        assertTrue("Tight consolidation must activate squeeze", coiledAnalysis.preBreakout.isSqueezeActive)
        assertTrue(
            "Breakout trigger must sit above current price",
            coiledAnalysis.preBreakout.breakoutTriggerPrice > coiledAnalysis.currentPrice
        )
        assertTrue(
            "Coiled accumulation setup should score >= 55",
            coiledAnalysis.preBreakout.readinessScore >= 55
        )
        assertEquals(3, coiledAnalysis.preBreakout.executionSteps.size)

        // Overextended vertical spike (+9% in one day) should be flagged OVEREXTENDED
        val spikedLast = coiledCandles.last().copy(
            close = coiledCandles.last().close * 1.095,
            high = coiledCandles.last().close * 1.10
        )
        val spikedCandles = coiledCandles.dropLast(1) + spikedLast
        val spikedAnalysis = TechnicalAnalysisEngine.analyze(
            stock = testStock,
            candles = spikedCandles,
            livePrice = spikedLast.close,
            previousCloseMeta = coiledCandles[coiledCandles.size - 2].close,
            dayHighMeta = spikedLast.high,
            dayLowMeta = spikedLast.low,
            liveVolumeMeta = spikedLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED
        )

        assertEquals(
            com.example.model.BreakoutStage.OVEREXTENDED,
            spikedAnalysis.preBreakout.stage
        )
    }

    @Test
    fun dailyTradeSetupMaintainsTightOrderingAndAvoidsOverextendedSpikes() {
        val candles = buildTrendCandles(startPrice = 150.0, driftPerBar = 0.55)
        val last = candles.last()
        val prev = candles[candles.size - 2]

        // Healthy liquid daily leader: +2.4% vs BIST 100 +0.2%, closing near high with strong volume
        val strongLast = last.copy(
            open = prev.close * 1.003,
            low = prev.close * 0.998,
            close = prev.close * 1.024,
            high = prev.close * 1.026,
            volume = 12_000_000L
        )
        val strongCandles = candles.dropLast(1) + strongLast

        RiskProfile.entries.forEach { profile ->
            val analysis = TechnicalAnalysisEngine.analyze(
                stock = testStock,
                candles = strongCandles,
                livePrice = strongLast.close,
                previousCloseMeta = prev.close,
                dayHighMeta = strongLast.high,
                dayLowMeta = strongLast.low,
                liveVolumeMeta = strongLast.volume,
                timeframe = AnalysisTimeframe.SWING,
                riskProfile = profile,
                benchmark20dReturnPct = 1.0,
                benchmarkDailyChangePct = 0.2
            )

            val daily = analysis.dailySetup
            assertTrue("Daily stop < entryLow", daily.stopLoss < daily.entryLow)
            assertTrue("Daily entryLow <= idealEntry", daily.entryLow <= daily.idealEntry)
            assertTrue("Daily idealEntry <= entryHigh", daily.idealEntry <= daily.entryHigh)
            assertTrue("Daily entryHigh < target1", daily.entryHigh < daily.target1)
            assertTrue("Daily target1 < target2", daily.target1 < daily.target2)
            assertTrue("Daily R/R1 >= 1.4", daily.riskReward1 >= 1.4)
            assertTrue("Daily R/R2 > R/R1", daily.riskReward2 > daily.riskReward1)
            assertTrue("Daily score in 5..98", daily.dailyScore in 5..98)
            assertTrue("Daily reasons populated", daily.reasons.isNotEmpty())
            assertTrue(
                "Intraday alpha positive vs benchmark",
                (daily.intradayAlphaVsBist100Pct ?: -99.0) > 1.5
            )
        }

        val strongBalanced = TechnicalAnalysisEngine.analyze(
            stock = testStock,
            candles = strongCandles,
            livePrice = strongLast.close,
            previousCloseMeta = prev.close,
            dayHighMeta = strongLast.high,
            dayLowMeta = strongLast.low,
            liveVolumeMeta = strongLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED,
            benchmark20dReturnPct = 1.0,
            benchmarkDailyChangePct = 0.2
        )

        // Overextended +8.5% spike should trigger anti-chase AVOID verdict
        val chasedLast = last.copy(
            open = prev.close * 1.02,
            low = prev.close * 1.015,
            close = prev.close * 1.085,
            high = prev.close * 1.09,
            volume = 12_000_000L
        )
        val chasedCandles = candles.dropLast(1) + chasedLast
        val chasedAnalysis = TechnicalAnalysisEngine.analyze(
            stock = testStock,
            candles = chasedCandles,
            livePrice = chasedLast.close,
            previousCloseMeta = prev.close,
            dayHighMeta = chasedLast.high,
            dayLowMeta = chasedLast.low,
            liveVolumeMeta = chasedLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED,
            benchmark20dReturnPct = 1.0,
            benchmarkDailyChangePct = 0.2
        )

        assertEquals(
            com.example.model.DailyVerdict.AVOID,
            chasedAnalysis.dailySetup.verdict
        )
        assertTrue(
            "Healthy daily leader should score higher than chased spike",
            strongBalanced.dailySetup.dailyScore > chasedAnalysis.dailySetup.dailyScore
        )
    }
}

