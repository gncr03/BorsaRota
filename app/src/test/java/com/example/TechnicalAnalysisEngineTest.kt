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

    @Test
    fun marketDepthEngineComputesBistTicksVwapPocAndOrderedBook() {
        assertEquals(0.01, com.example.data.MarketDepthEngine.bistTickSize(15.0), 1e-6)
        assertEquals(0.02, com.example.data.MarketDepthEngine.bistTickSize(32.5), 1e-6)
        assertEquals(0.05, com.example.data.MarketDepthEngine.bistTickSize(80.0), 1e-6)
        assertEquals(0.10, com.example.data.MarketDepthEngine.bistTickSize(145.0), 1e-6)
        assertEquals(0.25, com.example.data.MarketDepthEngine.bistTickSize(310.0), 1e-6)
        assertEquals(0.50, com.example.data.MarketDepthEngine.bistTickSize(720.0), 1e-6)
        assertEquals(1.00, com.example.data.MarketDepthEngine.bistTickSize(1500.0), 1e-6)
        assertEquals(2.50, com.example.data.MarketDepthEngine.bistTickSize(2800.0), 1e-6)

        val baseTs = 1_710_000_000L
        val intradayBars = List(30) { i ->
            val center = 148.0 + (i - 15) * 0.20
            Candle(
                timestampSec = baseTs + i * 60L,
                open = center - 0.10,
                high = center + 0.25,
                low = center - 0.20,
                close = center + 0.15,
                volume = if (i == 15) 450_000L else 40_000L
            )
        }

        val depth = com.example.data.MarketDepthEngine.buildDepth(
            symbol = "THYAO",
            intradayCandles = intradayBars,
            livePrice = 148.20,
            resolution = com.example.model.DepthSourceResolution.INTRADAY_1M
        )

        assertTrue("Depth profile should be generated", depth != null)
        val profile = depth!!
        assertTrue("Bid levels non-empty", profile.bidLevels.isNotEmpty())
        assertTrue("Ask levels non-empty", profile.askLevels.isNotEmpty())
        assertTrue("Ladder levels non-empty", profile.ladderLevels.isNotEmpty())
        assertTrue("Buy pressure in 0..100", profile.buyPressurePct in 0.0..100.0)
        assertTrue("VWAP within session range", profile.vwap in 144.0..152.0)

        // Bid levels must be strictly descending from current price downward
        for (i in 0 until profile.bidLevels.lastIndex) {
            assertTrue(
                "Bid prices descending",
                profile.bidLevels[i].price > profile.bidLevels[i + 1].price
            )
        }
        // Ask levels must be strictly ascending above current price
        for (i in 0 until profile.askLevels.lastIndex) {
            assertTrue(
                "Ask prices ascending",
                profile.askLevels[i].price < profile.askLevels[i + 1].price
            )
        }
        assertTrue(
            "Lowest ask strictly above highest bid",
            profile.askLevels.first().price > profile.bidLevels.first().price
        )
        assertEquals(1, profile.ladderLevels.count { it.isPoc })
    }

    @Test
    fun unifiedAnalysisEngineFusesTechnicalFlowAndLiveDepth() {
        val candles = buildTrendCandles(startPrice = 200.0, driftPerBar = 0.08)
        val last = candles.last()
        val prev = candles[candles.size - 2]
        val healthyLast = last.copy(
            open = prev.close * 1.002,
            low = prev.close * 0.998,
            close = prev.close * 1.018,
            high = prev.close * 1.020,
            volume = 10_000_000L
        )
        val analysis = TechnicalAnalysisEngine.analyze(
            stock = testStock,
            candles = candles.dropLast(1) + healthyLast,
            livePrice = healthyLast.close,
            previousCloseMeta = prev.close,
            dayHighMeta = healthyLast.high,
            dayLowMeta = healthyLast.low,
            liveVolumeMeta = healthyLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED,
            benchmark20dReturnPct = 0.8,
            benchmarkDailyChangePct = 0.2
        )

        val baseTs = 1_710_000_000L
        val bullishIntraday = List(25) { i ->
            val p = analysis.currentPrice - 2.0 + i * 0.09
            Candle(
                timestampSec = baseTs + i * 60L,
                open = p - 0.15,
                high = p + 0.20,
                low = p - 0.18,
                close = p + 0.17,
                volume = 80_000L
            )
        }
        val bearishIntraday = List(25) { i ->
            val p = analysis.currentPrice + 3.0 - i * 0.08
            Candle(
                timestampSec = baseTs + i * 60L,
                open = p + 0.18,
                high = p + 0.20,
                low = p - 0.22,
                close = p - 0.19,
                volume = 80_000L
            )
        }

        val bullishDepth = com.example.data.MarketDepthEngine.buildDepth(
            symbol = "THYAO",
            intradayCandles = bullishIntraday,
            livePrice = analysis.currentPrice,
            resolution = com.example.model.DepthSourceResolution.INTRADAY_1M
        )
        val bearishDepth = com.example.data.MarketDepthEngine.buildDepth(
            symbol = "THYAO",
            intradayCandles = bearishIntraday,
            livePrice = analysis.currentPrice,
            resolution = com.example.model.DepthSourceResolution.INTRADAY_1M
        )

        val bullishReport = com.example.data.UnifiedAnalysisEngine.synthesize(analysis, bullishDepth)
        val bearishReport = com.example.data.UnifiedAnalysisEngine.synthesize(analysis, bearishDepth)

        assertTrue("Depth included flag true", bullishReport.depthIncluded)
        assertEquals(7, bullishReport.pillars.size)
        assertTrue("Master score in 5..98", bullishReport.masterScore in 5..98)
        assertTrue("Refined stop < entryLow", bullishReport.refinedStopLoss < bullishReport.refinedEntryLow)
        assertTrue("Refined entryLow < entryHigh", bullishReport.refinedEntryLow < bullishReport.refinedEntryHigh)
        assertTrue("Refined entryHigh < target1", bullishReport.refinedEntryHigh < bullishReport.refinedTarget1)
        assertTrue("Refined target1 < target2", bullishReport.refinedTarget1 < bullishReport.refinedTarget2)
        assertTrue(
            "Bullish depth (above VWAP + buyer dominance) must beat bearish depth",
            bullishReport.masterScore > bearishReport.masterScore
        )
        assertTrue("Action briefing non-empty", bullishReport.actionBriefing.isNotBlank())
    }

    @Test
    fun bistCatalogContainsOver120UniqueStocksAcrossAllSectors() {
        val all = com.example.data.BistStockCatalog.allStocks
        assertTrue("Catalog should contain at least 120 BIST stocks", all.size >= 120)
        assertEquals(
            "All BIST symbols must be unique",
            all.size,
            all.map { it.symbol }.toSet().size
        )
        val coveredSectors = all.map { it.sector }.toSet()
        assertEquals(
            "All non-ALL BistSector enum entries must be represented",
            BistSector.entries.filter { it != BistSector.ALL }.toSet(),
            coveredSectors
        )
    }

    @Test
    fun marketNewsEngineParsesRssAndDistinguishesPositiveVsNegativeSentiment() {
        val sampleRss = """
            <rss version="2.0"><channel>
                <item>
                    <title><![CDATA[THYAO rekor kâr ve temettü açıkladı - Ekonomi Gazetesi]]></title>
                    <link>https://example.com/1</link>
                    <pubDate>Mon, 07 Dec 2026 08:30:00 GMT</pubDate>
                    <source>Ekonomi Gazetesi</source>
                </item>
                <item>
                    <title><![CDATA[Şirkete idari para cezası ve net zarar baskısı - Piyasa]]></title>
                    <link>https://example.com/2</link>
                    <pubDate>Mon, 07 Dec 2026 09:00:00 GMT</pubDate>
                    <source>Piyasa</source>
                </item>
                <item>
                    <title><![CDATA[Borsa İstanbul haftalık bülteni yayımlandı - BIST]]></title>
                    <link>https://example.com/3</link>
                    <pubDate>Mon, 07 Dec 2026 09:15:00 GMT</pubDate>
                    <source>BIST</source>
                </item>
            </channel></rss>
        """.trimIndent()

        val parsed = com.example.data.MarketNewsEngine.parseRssFeed(
            xml = sampleRss,
            scope = com.example.model.NewsScope.TURKEY
        )
        assertEquals(3, parsed.size)
        assertEquals("THYAO rekor kâr ve temettü açıkladı", parsed[0].title)
        assertEquals(com.example.model.NewsSentiment.POSITIVE, parsed[0].sentiment)
        assertEquals(com.example.model.NewsSentiment.NEGATIVE, parsed[1].sentiment)
        assertEquals(com.example.model.NewsSentiment.NEUTRAL, parsed[2].sentiment)
    }

    @Test
    fun unifiedAnalysisEngineIntegratesAllSevenLayersWithCompanyAndMacroNews() {
        val candles = buildTrendCandles(startPrice = 200.0, driftPerBar = 0.08)
        val last = candles.last()
        val prev = candles[candles.size - 2]
        val healthyLast = last.copy(
            open = prev.close * 1.002,
            low = prev.close * 0.998,
            close = prev.close * 1.018,
            high = prev.close * 1.020,
            volume = 10_000_000L
        )
        val analysis = TechnicalAnalysisEngine.analyze(
            stock = testStock.copy(isExporter = true, bistTier = "BIST 30"),
            candles = candles.dropLast(1) + healthyLast,
            livePrice = healthyLast.close,
            previousCloseMeta = prev.close,
            dayHighMeta = healthyLast.high,
            dayLowMeta = healthyLast.low,
            liveVolumeMeta = healthyLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED,
            benchmark20dReturnPct = 0.8,
            benchmarkDailyChangePct = 0.2
        )

        val baseTs = 1_710_000_000L
        val intraday = List(25) { i ->
            val p = analysis.currentPrice - 1.5 + i * 0.08
            Candle(baseTs + i * 60L, p - 0.12, p + 0.18, p - 0.15, p + 0.14, 70_000L)
        }
        val depth = com.example.data.MarketDepthEngine.buildDepth(
            symbol = "THYAO",
            intradayCandles = intraday,
            livePrice = analysis.currentPrice,
            resolution = com.example.model.DepthSourceResolution.INTRADAY_1M
        )

        val posNews = listOf(
            com.example.model.MarketNewsItem(
                title = "BIST'te yabancı girişi ve büyüme beklentisi güçlendi",
                source = "Bloomberg HT",
                publishedLabel = "07 Dec 09:00",
                link = "",
                scope = com.example.model.NewsScope.TURKEY,
                sentiment = com.example.model.NewsSentiment.POSITIVE,
                matchedKeywords = listOf("yabancı giriş", "büyüme")
            )
        )
        val negNews = listOf(
            com.example.model.MarketNewsItem(
                title = "Küresel resesyon ve savaş gerilimi borsalarda satış baskısı yarattı",
                source = "Reuters",
                publishedLabel = "07 Dec 09:00",
                link = "",
                scope = com.example.model.NewsScope.GLOBAL,
                sentiment = com.example.model.NewsSentiment.NEGATIVE,
                matchedKeywords = listOf("resesyon", "savaş", "satış baskı")
            )
        )

        val bullishMacro = com.example.data.MarketNewsEngine.evaluateMacroSnapshot(
            usdTry = com.example.model.MacroQuote("USDTRY=X", "Dolar/TL", 36.2, 0.2, "TL"),
            eurTry = com.example.model.MacroQuote("EURTRY=X", "Euro/TL", 39.1, 0.1, "TL"),
            goldOz = com.example.model.MacroQuote("GC=F", "Ons Altın", 2680.0, 0.5, "$"),
            brentOil = com.example.model.MacroQuote("BZ=F", "Brent Petrol", 71.0, -2.5, "$"),
            sp500 = com.example.model.MacroQuote("^GSPC", "S&P 500", 6100.0, 0.9, ""),
            vix = com.example.model.MacroQuote("^VIX", "VIX", 14.2, -4.0, ""),
            turkeyNews = posNews,
            globalNews = posNews
        )
        val bearishMacro = com.example.data.MarketNewsEngine.evaluateMacroSnapshot(
            usdTry = com.example.model.MacroQuote("USDTRY=X", "Dolar/TL", 37.5, 1.8, "TL"),
            eurTry = com.example.model.MacroQuote("EURTRY=X", "Euro/TL", 40.5, 1.5, "TL"),
            goldOz = com.example.model.MacroQuote("GC=F", "Ons Altın", 2650.0, -0.5, "$"),
            brentOil = com.example.model.MacroQuote("BZ=F", "Brent Petrol", 86.0, 3.8, "$"),
            sp500 = com.example.model.MacroQuote("^GSPC", "S&P 500", 5850.0, -1.6, ""),
            vix = com.example.model.MacroQuote("^VIX", "VIX", 28.5, 14.0, ""),
            turkeyNews = negNews,
            globalNews = negNews
        )

        val strongFundamentals = com.example.data.MarketNewsEngine.evaluateCompanyFundamentals(
            stockInfo = testStock.copy(isExporter = true, bistTier = "BIST 30"),
            currentPrice = analysis.currentPrice,
            fiftyTwoWeekHigh = analysis.currentPrice * 1.35,
            fiftyTwoWeekLow = analysis.currentPrice * 0.72,
            trailingPe = 7.4,
            priceToBook = 1.15,
            marketCapTl = 420_000_000_000.0,
            dividendYieldPct = 3.2,
            profitMarginPct = 18.0,
            returnOnEquityPct = 31.0,
            analystTargetPrice = analysis.currentPrice * 1.32,
            companyNews = posNews,
            macro = bullishMacro
        )
        val weakFundamentals = com.example.data.MarketNewsEngine.evaluateCompanyFundamentals(
            stockInfo = testStock.copy(isExporter = false, bistTier = "Ana Pazar"),
            currentPrice = analysis.currentPrice,
            fiftyTwoWeekHigh = analysis.currentPrice * 1.02,
            fiftyTwoWeekLow = analysis.currentPrice * 0.45,
            trailingPe = -10.0,
            priceToBook = 8.2,
            marketCapTl = 12_000_000_000.0,
            dividendYieldPct = null,
            profitMarginPct = -4.0,
            returnOnEquityPct = 1.0,
            analystTargetPrice = analysis.currentPrice * 0.85,
            companyNews = negNews,
            macro = bearishMacro
        )

        val strongReport = com.example.data.UnifiedAnalysisEngine.synthesize(
            analysis = analysis,
            depth = depth,
            fundamentals = strongFundamentals,
            macro = bullishMacro
        )
        val weakReport = com.example.data.UnifiedAnalysisEngine.synthesize(
            analysis = analysis,
            depth = depth,
            fundamentals = weakFundamentals,
            macro = bearishMacro
        )

        assertEquals(7, strongReport.activeLayerCount)
        assertEquals(7, strongReport.totalLayerCount)
        assertTrue("Fundamental layer active", strongReport.fundamentalIncluded)
        assertTrue("Macro/News layer active", strongReport.macroNewsIncluded)
        assertTrue(
            "Strong company fundamentals + bullish macro must outscore weak fundamentals + bearish macro",
            strongReport.masterScore > weakReport.masterScore
        )
    }

    @Test
    fun upsideOpportunityEngineDetectsStableTwoThreePercentOpportunitiesAndEnforcesCooldown() {
        val baseTs = 1_700_000_000L
        // Realistic BIST stock: prior swing high near 112 TL, pulled back & coiled tightly around 103..105 TL
        // with rising buying volume, leaving clear +4%..+6% structural upside headroom and healthy RSI (<68)
        val baseCandles = List(80) { i ->
            val tight = i >= 60
            val base = when {
                i in 45..55 -> 111.5 - (i - 45) * 0.4
                tight -> 103.5 + (i - 60) * 0.09
                else -> 100.0 + sin(i * 0.45) * 5.0
            }
            val spread = if (tight) 0.55 else 2.8
            val open = base - spread * 0.2
            val close = base + spread * 0.35
            Candle(
                timestampSec = baseTs + i * 86_400L,
                open = open,
                high = close + spread * 0.35,
                low = open - spread * 0.35,
                close = close,
                volume = if (tight) 8_500_000L + (i - 60) * 250_000L else 4_500_000L
            )
        }
        val last = baseCandles.last()
        val prev = baseCandles[baseCandles.size - 2]

        // Healthy liquid breakout candidate (+1.8% day, strong buying flow, not overextended)
        val healthyLast = last.copy(
            open = prev.close * 1.001,
            low = prev.close * 0.997,
            close = prev.close * 1.018,
            high = prev.close * 1.020,
            volume = 14_000_000L
        )
        val healthyAnalysis = TechnicalAnalysisEngine.analyze(
            stock = testStock.copy(symbol = "THYAO", isExporter = true, bistTier = "BIST 30"),
            candles = baseCandles.dropLast(1) + healthyLast,
            livePrice = healthyLast.close,
            previousCloseMeta = prev.close,
            dayHighMeta = healthyLast.high,
            dayLowMeta = healthyLast.low,
            liveVolumeMeta = healthyLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED,
            benchmark20dReturnPct = 0.5,
            benchmarkDailyChangePct = 0.1
        )

        // Overextended +8.5% spike must NEVER appear as a stable opportunity
        val spikedLast = last.copy(
            open = prev.close * 1.02,
            low = prev.close * 1.015,
            close = prev.close * 1.085,
            high = prev.close * 1.09,
            volume = 14_000_000L
        )
        val spikedAnalysis = TechnicalAnalysisEngine.analyze(
            stock = testStock.copy(symbol = "SPIKE", bistTier = "BIST 30"),
            candles = baseCandles.dropLast(1) + spikedLast,
            livePrice = spikedLast.close,
            previousCloseMeta = prev.close,
            dayHighMeta = spikedLast.high,
            dayLowMeta = spikedLast.low,
            liveVolumeMeta = spikedLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED
        )

        val t0 = 1_750_000_000_000L
        val pass1 = com.example.data.UpsideOpportunityEngine.evaluate(
            analyses = listOf(healthyAnalysis, spikedAnalysis),
            masterReports = emptyMap(),
            depths = emptyMap(),
            macro = null,
            minUpsidePct = 2.0,
            requireStabilityConfirmation = false,
            previousHistory = emptyMap(),
            nowMillis = t0
        )

        assertTrue(
            "Overextended +8.5% spike must be excluded from upside opportunities",
            pass1.opportunities.none { it.symbol == "SPIKE" }
        )
        val opp1 = pass1.opportunities.firstOrNull { it.symbol == "THYAO" }
        assertTrue("Healthy liquid candidate with >=2% target must qualify", opp1 != null)
        assertTrue("Detected upside must be >= 2.0%", (opp1?.upsideTp1Pct ?: 0.0) >= 2.0)
        assertEquals(1, opp1?.consecutiveConfirmations)

        // Second consecutive scan confirms stability streak
        val pass2 = com.example.data.UpsideOpportunityEngine.evaluate(
            analyses = listOf(healthyAnalysis, spikedAnalysis),
            masterReports = emptyMap(),
            depths = emptyMap(),
            macro = null,
            minUpsidePct = 2.0,
            requireStabilityConfirmation = true,
            previousHistory = pass1.updatedHistory,
            nowMillis = t0 + 15_000L
        )
        val opp2 = pass2.opportunities.firstOrNull { it.symbol == "THYAO" }
        assertTrue("Second consecutive scan must keep THYAO qualified", opp2 != null)
        assertEquals(2, opp2?.consecutiveConfirmations)

        // Cooldown filter: first dispatch allowed, repeat within 10 mins suppressed, after 35 mins allowed again
        val eligibleNow = com.example.data.UpsideOpportunityEngine.filterNotifyEligible(
            opportunities = pass2.opportunities,
            lastNotifiedAtBySymbol = emptyMap(),
            nowMillis = t0 + 15_000L
        )
        assertEquals(1, eligibleNow.size)

        val suppressedSoon = com.example.data.UpsideOpportunityEngine.filterNotifyEligible(
            opportunities = pass2.opportunities,
            lastNotifiedAtBySymbol = mapOf("THYAO" to (t0 + 15_000L)),
            nowMillis = t0 + 10 * 60 * 1000L
        )
        assertTrue("Cooldown must suppress repeat alerts within 30 minutes", suppressedSoon.isEmpty())

        val allowedAfterCooldown = com.example.data.UpsideOpportunityEngine.filterNotifyEligible(
            opportunities = pass2.opportunities,
            lastNotifiedAtBySymbol = mapOf("THYAO" to (t0 + 15_000L)),
            nowMillis = t0 + 35 * 60 * 1000L
        )
        assertEquals(1, allowedAfterCooldown.size)
    }

    @Test
    fun microScalpBotEngineSizesSmallCapitalLotsTriggersTrailingProtectAndClosesAtTakeProfit() {
        val baseTs = 1_700_000_000L
        val baseCandles = List(80) { i ->
            val tight = i >= 60
            val base = when {
                i in 45..55 -> 111.5 - (i - 45) * 0.4
                tight -> 103.5 + (i - 60) * 0.09
                else -> 100.0 + sin(i * 0.45) * 5.0
            }
            val spread = if (tight) 0.55 else 2.8
            val open = base - spread * 0.2
            val close = base + spread * 0.35
            Candle(
                timestampSec = baseTs + i * 86_400L,
                open = open,
                high = close + spread * 0.35,
                low = open - spread * 0.35,
                close = close,
                volume = if (tight) 8_500_000L + (i - 60) * 250_000L else 4_500_000L
            )
        }
        val last = baseCandles.last()
        val prev = baseCandles[baseCandles.size - 2]
        val healthyLast = last.copy(
            open = prev.close * 1.001,
            low = prev.close * 0.997,
            close = prev.close * 1.018,
            high = prev.close * 1.020,
            volume = 14_000_000L
        )
        val affordableStock = TechnicalAnalysisEngine.analyze(
            stock = testStock.copy(symbol = "GARAN", name = "Garanti BBVA", bistTier = "BIST 30"),
            candles = baseCandles.dropLast(1) + healthyLast,
            livePrice = healthyLast.close,
            previousCloseMeta = prev.close,
            dayHighMeta = healthyLast.high,
            dayLowMeta = healthyLast.low,
            liveVolumeMeta = healthyLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED
        )
        // Expensive stock (~1200 TL) must be skipped when perTradeBudgetTl = 500 TL
        val expensiveStock = affordableStock.copy(
            symbol = "EGEEN",
            displayName = "Ege Endüstri",
            currentPrice = 1200.0
        )

        val config = com.example.model.MicroBotConfig(
            isRunning = true,
            startingCapitalTl = 1_000.0,
            perTradeBudgetTl = 500.0,
            takeProfitPct = 1.5,
            stopLossPct = 1.0,
            maxConcurrentPositions = 1,
            commissionPct = 0.0,
            trailingProtectEnabled = true
        )
        val initial = com.example.model.BotStateSnapshot(
            config = config,
            cashBalanceTl = 1_000.0
        )

        val t0 = 1_760_000_000_000L
        val tick1 = com.example.data.MicroScalpBotEngine.processLiveTick(
            snapshot = initial,
            analyses = mapOf("GARAN" to affordableStock, "EGEEN" to expensiveStock),
            masterReports = emptyMap(),
            depths = emptyMap(),
            macro = null,
            nowMillis = t0
        )

        assertEquals("Bot must open 1 affordable position", 1, tick1.newlyOpened.size)
        val opened = tick1.newlyOpened.first()
        assertEquals("GARAN", opened.symbol)
        assertTrue("Whole lots >= 1 within 500 TL budget", opened.quantityLots >= 1 && opened.costTl <= 500.0)
        assertTrue("Target sell strictly above entry by ~1.5%", opened.targetSellPrice > opened.entryPrice * 1.014)
        assertTrue("Stop loss strictly below entry", opened.stopLossPrice < opened.entryPrice)
        assertTrue("Midas ticket includes symbol & lot count",
            com.example.data.MicroScalpBotEngine.formatMidasOrderTicket(opened).contains("${opened.quantityLots} Lot")
        )

        // Tick 2: Price moves +1.1% (>65% of 1.5% TP) -> trailing protection should lift stop above entry
        val midPrice = opened.entryPrice * 1.011
        val tick2 = com.example.data.MicroScalpBotEngine.processLiveTick(
            snapshot = tick1.snapshot,
            analyses = mapOf("GARAN" to affordableStock.copy(currentPrice = midPrice)),
            masterReports = emptyMap(),
            depths = emptyMap(),
            macro = null,
            nowMillis = t0 + 15_000L
        )
        val trailingPos = tick2.snapshot.openPositions.first()
        assertTrue("Trailing protect must activate above 65% of TP", trailingPos.trailingActivated)
        assertTrue("Protected stop must sit above entry price", trailingPos.stopLossPrice > trailingPos.entryPrice)

        // Tick 3: Price hits target sell (+1.6%) -> automatic TAKE_PROFIT close & cash credited
        val tpHitPrice = opened.targetSellPrice + 0.10
        val tick3 = com.example.data.MicroScalpBotEngine.processLiveTick(
            snapshot = tick2.snapshot,
            analyses = mapOf("GARAN" to affordableStock.copy(currentPrice = tpHitPrice)),
            masterReports = emptyMap(),
            depths = emptyMap(),
            macro = null,
            nowMillis = t0 + 30_000L
        )
        assertEquals("Position must close automatically at TP", 1, tick3.newlyClosed.size)
        val closed = tick3.newlyClosed.first()
        assertEquals(com.example.model.BotExitReason.TAKE_PROFIT, closed.exitReason)
        assertTrue("Closed trade net P&L must be positive", closed.netPnlTl > 0.0)
        assertTrue("Total equity must exceed starting 1000 TL capital", tick3.snapshot.totalEquityTl > 1_000.0)
    }

    @Test
    fun appUpdateCheckerParsesVersionJsonAndComparesVersionCode() {
        assertTrue(
            "Default update URL must point to BorsaRota, not smarters-pro",
            com.example.data.AppUpdateChecker.DEFAULT_VERSION_JSON_URL.contains("BorsaRota")
        )

        val newerJson = """
            {
              "versionCode": 3,
              "versionName": "1.2",
              "releaseUrl": "https://github.com/gncr03/BorsaRota/releases/tag/v1.2",
              "changelog": "Yeni robot iyileştirmeleri"
            }
        """.trimIndent()
        val newerResult = com.example.data.AppUpdateChecker.parseAndCompare(
            rawJson = newerJson,
            currentVersionCode = 1,
            currentVersionName = "1.0"
        )
        assertTrue("Newer versionCode must yield UpdateAvailable", newerResult is com.example.data.UpdateCheckResult.UpdateAvailable)
        val info = (newerResult as com.example.data.UpdateCheckResult.UpdateAvailable).info
        assertEquals(3, info.latestVersionCode)
        assertEquals("1.2", info.latestVersionName)
        assertEquals("https://github.com/gncr03/BorsaRota/releases/tag/v1.2", info.openUrl)

        val sameJson = """{"versionCode": 1, "versionName": "1.0"}"""
        val sameResult = com.example.data.AppUpdateChecker.parseAndCompare(
            rawJson = sameJson,
            currentVersionCode = 1,
            currentVersionName = "1.0"
        )
        assertTrue("Equal versionCode must yield UpToDate", sameResult is com.example.data.UpdateCheckResult.UpToDate)
    }

    @Test
    fun previousTradingDayCloseIgnoresSixMonthChartPreviousCloseAndDeduplicatesSameDayBars() {
        val day1Ts = 1_765_000_000L
        val day2Ts = day1Ts + 86_400L
        val day3Ts = day2Ts + 86_400L
        val day3DuplicateTs = day3Ts + 3_600L

        val rawCandles = listOf(
            Candle(day1Ts, 280.0, 285.0, 278.0, 284.0, 4_000_000L),
            Candle(day2Ts, 284.5, 292.0, 283.0, 290.0, 5_000_000L),
            Candle(day3Ts, 291.0, 296.0, 289.0, 295.0, 3_500_000L),
            Candle(day3DuplicateTs, 291.0, 298.0, 289.0, 297.0, 6_200_000L)
        )

        val deduped = com.example.data.BistRepository.deduplicateDailyCandles(rawCandles)
        assertEquals("Duplicate same-day trailing Yahoo bar must merge into 1 bar", 3, deduped.size)
        assertEquals(297.0, deduped.last().close, 1e-6)
        assertEquals(298.0, deduped.last().high, 1e-6)

        // Yahoo returns metaPreviousClose = null and chartPreviousClose = 180.0 (6 months ago!) on 6mo/1d
        val resolved = com.example.data.BistRepository.resolvePreviousTradingDayClose(
            range = "6mo",
            interval = "1d",
            candles = deduped,
            metaPreviousClose = null,
            metaChartPreviousClose = 180.0
        )
        assertEquals("True yesterday close must be 290.0, never 6-month-old 180.0", 290.0, resolved ?: 0.0, 1e-6)

        // Verify negative percent formatting places minus before %
        assertEquals("-%2,35", com.example.ui.BistFormatters.formatPercent(-2.35))
        assertEquals("+%1,50", com.example.ui.BistFormatters.formatPercent(1.5))
        assertEquals("%0,00", com.example.ui.BistFormatters.formatPercent(-0.001))
    }

    @Test
    fun spkWarningsProfitLossAndBusinessDealsCorrelateIntoForecastAndVerdict() {
        val baseTs = 1_700_000_000L
        val candles = List(80) { i ->
            val tight = i >= 60
            val base = when {
                i in 45..55 -> 111.5 - (i - 45) * 0.4
                tight -> 103.5 + (i - 60) * 0.09
                else -> 100.0 + sin(i * 0.45) * 5.0
            }
            val spread = if (tight) 0.55 else 2.8
            val open = base - spread * 0.2
            val close = base + spread * 0.35
            Candle(
                timestampSec = baseTs + i * 86_400L,
                open = open,
                high = close + spread * 0.35,
                low = open - spread * 0.35,
                close = close,
                volume = if (tight) 8_500_000L + (i - 60) * 250_000L else 4_500_000L
            )
        }
        val last = candles.last()
        val prev = candles[candles.size - 2]
        val healthyLast = last.copy(
            open = prev.close * 1.001,
            low = prev.close * 0.997,
            close = prev.close * 1.018,
            high = prev.close * 1.020,
            volume = 14_000_000L
        )
        val analysis = TechnicalAnalysisEngine.analyze(
            stock = testStock.copy(symbol = "ASELS", name = "Aselsan", bistTier = "BIST 30"),
            candles = candles.dropLast(1) + healthyLast,
            livePrice = healthyLast.close,
            previousCloseMeta = prev.close,
            dayHighMeta = healthyLast.high,
            dayLowMeta = healthyLast.low,
            liveVolumeMeta = healthyLast.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED,
            benchmark20dReturnPct = 0.5,
            benchmarkDailyChangePct = 0.1
        )

        val dealAndProfitNews = listOf(
            com.example.model.MarketNewsItem(
                title = "ASELS 120 milyon dolarlık yeni iş ilişkisi ve sözleşme imzaladı",
                source = "KAP",
                publishedLabel = "10 Dec 09:30",
                link = "",
                scope = com.example.model.NewsScope.COMPANY,
                sentiment = com.example.model.NewsSentiment.POSITIVE
            ),
            com.example.model.MarketNewsItem(
                title = "ASELS güçlü bilanço ile net kârını artırdı",
                source = "Bloomberg HT",
                publishedLabel = "10 Dec 09:00",
                link = "",
                scope = com.example.model.NewsScope.COMPANY,
                sentiment = com.example.model.NewsSentiment.POSITIVE
            )
        )
        val strongFund = com.example.data.MarketNewsEngine.evaluateCompanyFundamentals(
            stockInfo = testStock.copy(symbol = "ASELS", name = "Aselsan", bistTier = "BIST 30"),
            currentPrice = analysis.currentPrice,
            fiftyTwoWeekHigh = analysis.currentPrice * 1.30,
            fiftyTwoWeekLow = analysis.currentPrice * 0.72,
            trailingPe = 11.2,
            priceToBook = 1.6,
            marketCapTl = 350_000_000_000.0,
            dividendYieldPct = 1.5,
            profitMarginPct = 21.0,
            returnOnEquityPct = 32.0,
            analystTargetPrice = analysis.currentPrice * 1.28,
            companyNews = dealAndProfitNews,
            macro = null,
            netIncomeTl = 18_500_000_000.0,
            totalRevenueTl = 88_000_000_000.0,
            revenueGrowthPct = 34.0,
            earningsGrowthPct = 42.0,
            ebitdaMarginPct = 26.0,
            debtToEquity = 38.0
        )

        val spkWarnLossNews = listOf(
            com.example.model.MarketNewsItem(
                title = "SPK ve VBTS kapsamında hisseye brüt takas ve kredili işlem yasağı tedbiri getirildi",
                source = "KAP",
                publishedLabel = "10 Dec 09:30",
                link = "",
                scope = com.example.model.NewsScope.COMPANY,
                sentiment = com.example.model.NewsSentiment.NEGATIVE
            ),
            com.example.model.MarketNewsItem(
                title = "Şirket son çeyrek bilançosunda net zarar açıkladı",
                source = "KAP",
                publishedLabel = "10 Dec 09:00",
                link = "",
                scope = com.example.model.NewsScope.COMPANY,
                sentiment = com.example.model.NewsSentiment.NEGATIVE
            )
        )
        val riskyFund = com.example.data.MarketNewsEngine.evaluateCompanyFundamentals(
            stockInfo = testStock.copy(symbol = "RISKY", name = "Riskli Şirket", bistTier = "Ana Pazar"),
            currentPrice = analysis.currentPrice,
            fiftyTwoWeekHigh = analysis.currentPrice * 1.15,
            fiftyTwoWeekLow = analysis.currentPrice * 0.60,
            trailingPe = -8.0,
            priceToBook = 5.5,
            marketCapTl = 5_000_000_000.0,
            dividendYieldPct = null,
            profitMarginPct = -12.0,
            returnOnEquityPct = -6.0,
            analystTargetPrice = null,
            companyNews = spkWarnLossNews,
            macro = null,
            netIncomeTl = -950_000_000.0,
            totalRevenueTl = 4_000_000_000.0,
            revenueGrowthPct = -18.0,
            earningsGrowthPct = -45.0,
            ebitdaMarginPct = -4.0,
            debtToEquity = 240.0
        )

        assertTrue("Strong company must have active business deals score >= 60", strongFund.businessDealsScore >= 60)
        assertTrue("Strong company must not be flagged net loss", !strongFund.isNetLossCompany)
        assertTrue("Risky company must flag SPK warning", riskyFund.hasSpkWarning)
        assertTrue("Risky company must flag net loss", riskyFund.isNetLossCompany)

        val strongReport = com.example.data.UnifiedAnalysisEngine.synthesize(analysis, null, strongFund, null)
        val riskyReport = com.example.data.UnifiedAnalysisEngine.synthesize(analysis, null, riskyFund, null)

        assertTrue("Profitable company with deals must outscore SPK-warned loss company", strongReport.masterScore > riskyReport.masterScore + 20)
        assertEquals("SPK-warned company must trigger HIGH_RISK_AVOID", com.example.model.MasterVerdict.HIGH_RISK_AVOID, riskyReport.verdict)
        assertTrue("Strong forecast expected move must be positive", strongReport.forecastExpectedMovePct > 0.0)
        assertTrue("SPK-warned forecast expected move must be negative", riskyReport.forecastExpectedMovePct < 0.0)
        assertTrue("Correlation note must mention SPK/KAP and Bilanço", strongReport.fundamentalCorrelationNote?.contains("SPK/KAP") == true)

        // UpsideOpportunityEngine must exclude SPK-warned stocks
        val oppEval = com.example.data.UpsideOpportunityEngine.evaluate(
            analyses = listOf(analysis.copy(symbol = "RISKY")),
            masterReports = emptyMap(),
            depths = emptyMap(),
            fundamentalsBySymbol = mapOf("RISKY" to riskyFund),
            macro = null,
            minUpsidePct = 2.0,
            requireStabilityConfirmation = false
        )
        assertTrue("SPK-warned company must be excluded from upside opportunities", oppEval.opportunities.isEmpty())
    }

    @Test
    fun fullBistCatalogCoversAllMajorTiersWithoutDuplicates() {
        val all = com.example.data.BistStockCatalog.allStocks
        assertTrue(
            "Full BIST catalog should include at least 450 distinct stocks, found ${all.size}",
            all.size >= 450
        )
        assertEquals(
            "Every BIST ticker symbol must be strictly unique",
            all.size,
            all.map { it.symbol }.toSet().size
        )
        val symbols = all.map { it.symbol }.toSet()
        listOf("THYAO", "ASELS", "GARAN", "AKBNK", "KCHOL", "TUPRS", "BIMAS", "SASA", "ASTOR", "MIATK", "ALTNY", "CWENE", "REEDR", "EUPWR").forEach { key ->
            assertTrue("Expected BIST ticker $key to exist in catalog", key in symbols)
        }
    }

    @Test
    fun aiAdvisorDossiersIncludeTechnicalDepthSpkProfitDealsAndMacroLayers() {
        val candles = buildTrendCandles(startPrice = 180.0, driftPerBar = 0.25)
        val last = candles.last()
        val prev = candles[candles.size - 2]
        val analysis = TechnicalAnalysisEngine.analyze(
            stock = testStock.copy(symbol = "ASELS", name = "Aselsan", bistTier = "BIST 30"),
            candles = candles,
            livePrice = last.close,
            previousCloseMeta = prev.close,
            dayHighMeta = last.high,
            dayLowMeta = last.low,
            liveVolumeMeta = last.volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED
        )
        val baseTs = 1_710_000_000L
        val intraday = List(20) { i ->
            val p = analysis.currentPrice - 1.0 + i * 0.06
            Candle(baseTs + i * 60L, p - 0.1, p + 0.15, p - 0.12, p + 0.12, 65_000L)
        }
        val depth = com.example.data.MarketDepthEngine.buildDepth(
            symbol = "ASELS",
            intradayCandles = intraday,
            livePrice = analysis.currentPrice,
            resolution = com.example.model.DepthSourceResolution.INTRADAY_1M
        )
        val dealNews = listOf(
            com.example.model.MarketNewsItem(
                title = "ASELS 95 milyon dolarlık yeni iş anlaşması imzaladı",
                source = "KAP",
                publishedLabel = "10 Dec 10:00",
                link = "",
                scope = com.example.model.NewsScope.COMPANY,
                sentiment = com.example.model.NewsSentiment.POSITIVE
            )
        )
        val fundamentals = com.example.data.MarketNewsEngine.evaluateCompanyFundamentals(
            stockInfo = testStock.copy(symbol = "ASELS", name = "Aselsan", bistTier = "BIST 30"),
            currentPrice = analysis.currentPrice,
            fiftyTwoWeekHigh = analysis.currentPrice * 1.3,
            fiftyTwoWeekLow = analysis.currentPrice * 0.7,
            trailingPe = 12.5,
            priceToBook = 1.9,
            marketCapTl = 360_000_000_000.0,
            dividendYieldPct = 1.2,
            profitMarginPct = 19.5,
            returnOnEquityPct = 28.0,
            analystTargetPrice = analysis.currentPrice * 1.25,
            companyNews = dealNews,
            macro = null,
            netIncomeTl = 14_000_000_000.0,
            totalRevenueTl = 72_000_000_000.0
        )
        val macro = com.example.data.MarketNewsEngine.evaluateMacroSnapshot(
            usdTry = com.example.model.MacroQuote("USDTRY=X", "Dolar/TL", 36.2, 0.2, "TL"),
            eurTry = null,
            goldOz = null,
            brentOil = null,
            sp500 = null,
            vix = null,
            turkeyNews = emptyList(),
            globalNews = emptyList()
        )
        val report = com.example.data.UnifiedAnalysisEngine.synthesize(analysis, depth, fundamentals, macro)

        val singleDossier = com.example.data.AiStockAdvisorService.buildSingleStockDossier(
            analysis = analysis,
            depth = depth,
            fundamentals = fundamentals,
            macro = macro,
            masterReport = report,
            bist100 = com.example.model.MarketIndexQuote("XU100", "BIST 100", 10250.0, 0.85, 10163.0)
        )
        assertTrue(singleDossier.contains("ASELS"))
        assertTrue(singleDossier.contains("CANLI DERİNLİK"))
        assertTrue(singleDossier.contains("SPK/KAP RAPORLARI"))
        assertTrue(singleDossier.contains("TÜRKİYE & DÜNYA MAKRO"))
        assertTrue(singleDossier.contains("7 KATMANLI NİCEL KARAR"))
        assertTrue(singleDossier.contains("YÜKSELİŞ ÖNCESİ"))

        val preDossier = com.example.data.AiStockAdvisorService.buildPreBreakoutDossier(
            candidates = listOf(
                com.example.data.AiPreBreakoutCandidateInput(
                    analysis = analysis,
                    depth = depth,
                    fundamentals = fundamentals,
                    masterReport = report
                )
            ),
            macro = macro,
            bist100 = com.example.model.MarketIndexQuote("XU100", "BIST 100", 10250.0, 0.85, 10163.0),
            totalScannedUniverse = 500
        )
        assertTrue(preDossier.contains("Taranan BIST Evreni: 500 hisse"))
        assertTrue(preDossier.contains("ASELS"))
        assertTrue(preDossier.contains("SPK/Bilanço/İş"))
    }
}
