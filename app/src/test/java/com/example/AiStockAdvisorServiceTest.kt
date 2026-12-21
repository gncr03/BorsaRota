package com.example

import com.example.data.AiPreBreakoutCandidateInput
import com.example.data.AiStockAdvisorService
import com.example.data.TechnicalAnalysisEngine
import com.example.model.AiTradeAction
import com.example.model.AnalysisTimeframe
import com.example.model.BistSector
import com.example.model.BistStockInfo
import com.example.model.Candle
import com.example.model.RiskProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
class AiStockAdvisorServiceTest {

    private fun sampleAnalysis(symbol: String, name: String, startPrice: Double): com.example.model.StockAnalysis {
        var price = startPrice
        val baseTs = 1_700_000_000L
        val candles = List(80) { i ->
            val open = price
            val close = (price + 0.30 + sin(i * 0.4) * 0.4).coerceAtLeast(1.0)
            val high = maxOf(open, close) + 1.0
            val low = (minOf(open, close) - 0.9).coerceAtLeast(0.5)
            price = close
            Candle(baseTs + i * 86_400L, open, high, low, close, 6_000_000L)
        }
        return TechnicalAnalysisEngine.analyze(
            stock = BistStockInfo(symbol, name, BistSector.TEKNOLOJI, bistTier = "BIST 30"),
            candles = candles,
            livePrice = candles.last().close,
            previousCloseMeta = candles[candles.size - 2].close,
            dayHighMeta = candles.last().high,
            dayLowMeta = candles.last().low,
            liveVolumeMeta = candles.last().volume,
            timeframe = AnalysisTimeframe.SWING,
            riskProfile = RiskProfile.BALANCED
        )
    }

    @Test
    fun parseSingleStockPredictionJsonParsesActionLevelsAndReasons() {
        val analysis = sampleAnalysis("ASELS", "Aselsan", 75.0)
        val rawJson = """
            {
              "action": "STRONG_BUY",
              "confidencePct": 82,
              "preBreakoutProbabilityPct": 78,
              "riskLevel": "Orta",
              "horizonLabel": "3–10 İş Günü",
              "expectedMovePct": 6.4,
              "entryLow": 96.50,
              "entryHigh": 98.20,
              "target1": 104.50,
              "target2": 111.00,
              "stopLoss": 92.80,
              "executiveSummary": "Sıkışma kırılımına yakın, kurumsal para girişi ve yeni iş anlaşmaları fiyatı destekliyor.",
              "spkFinancialDealImpact": "SPK/KAP uyarısı yok; güçlü kâr marjı ve savunma ihaleleri temel tarafı destekliyor.",
              "bullishFactors": ["Bollinger sıkışması", "Pozitif 5 günlük para akışı", "Yeni ihracat sözleşmesi"],
              "riskFactors": ["Genel BIST 100 oynaklığı", "R1 direncinde kâr satışı"],
              "actionPlan": "96.50-98.20 bandında kademeli alım, 92.80 altında disiplinli stop."
            }
        """.trimIndent()

        val parsed = AiStockAdvisorService.parseSingleStockPredictionJson(
            jsonString = rawJson,
            analysis = analysis,
            dataLayersUsed = listOf("Canlı Fiyat & Teknik", "SPK/KAP & Bilanço Kâr-Zarar"),
            modelUsed = "gemini-4-hydrogen",
            nowMillis = 1_765_000_000_000L
        )

        assertEquals("ASELS", parsed.symbol)
        assertEquals(AiTradeAction.STRONG_BUY, parsed.action)
        assertEquals(82, parsed.confidencePct)
        assertEquals(78, parsed.preBreakoutProbabilityPct)
        assertEquals(96.50, parsed.entryLow, 1e-2)
        assertEquals(98.20, parsed.entryHigh, 1e-2)
        assertEquals(104.50, parsed.target1, 1e-2)
        assertEquals(111.00, parsed.target2, 1e-2)
        assertEquals(92.80, parsed.stopLoss, 1e-2)
        assertEquals(3, parsed.bullishFactors.size)
        assertEquals(2, parsed.riskFactors.size)
        assertEquals("gemini-4-hydrogen", parsed.modelUsed)
    }

    @Test
    fun parsePreBreakoutScanJsonMapsValidCandidatesAndDropsHallucinatedTickers() {
        val asels = sampleAnalysis("ASELS", "Aselsan", 75.0)
        val thyao = sampleAnalysis("THYAO", "Türk Hava Yolları", 260.0)
        val candidates = listOf(
            AiPreBreakoutCandidateInput(asels, null, null, null),
            AiPreBreakoutCandidateInput(thyao, null, null, null)
        )

        val rawJson = """
            {
              "marketOutlook": "Seçici kurumsal birikim sürüyor; sıkışma içindeki likit hisseler öne çıkıyor.",
              "topPreBreakoutPicks": [
                {
                  "symbol": "ASELS",
                  "action": "BUY",
                  "preBreakoutScore": 84,
                  "confidencePct": 79,
                  "stageLabel": "Kırılım Eşiğinde",
                  "triggerPrice": 100.50,
                  "entryLow": 97.00,
                  "entryHigh": 99.50,
                  "target1": 107.00,
                  "stopLoss": 93.50,
                  "expectedUpsidePct": 7.8,
                  "whyBeforeRally": "Dar bant sıkışması ve artan hacimle kırılım öncesi birikim.",
                  "keyRisk": "Hacim teyidi gelmezse yatay seyir uzayabilir."
                },
                {
                  "symbol": "FAKE99",
                  "action": "STRONG_BUY",
                  "preBreakoutScore": 95,
                  "confidencePct": 90,
                  "stageLabel": "Uydurma",
                  "triggerPrice": 10.0,
                  "entryLow": 9.0,
                  "entryHigh": 9.5,
                  "target1": 12.0,
                  "stopLoss": 8.5,
                  "expectedUpsidePct": 20.0,
                  "whyBeforeRally": "Uydurma sembol filtrelenmeli.",
                  "keyRisk": "Yok"
                }
              ],
              "sellWarnings": [
                {
                  "symbol": "THYAO",
                  "action": "SELL",
                  "reason": "Kısa vadeli aşırı uzama ve dirençte kâr satışı riski."
                }
              ]
            }
        """.trimIndent()

        val result = AiStockAdvisorService.parsePreBreakoutScanJson(
            jsonString = rawJson,
            candidates = candidates,
            macroIncluded = true,
            modelUsed = "gemini-4-hydrogen",
            nowMillis = 1_765_000_000_000L
        )

        assertEquals(1, result.topPreBreakoutPicks.size)
        assertEquals("ASELS", result.topPreBreakoutPicks.first().symbol)
        assertEquals(AiTradeAction.BUY, result.topPreBreakoutPicks.first().action)
        assertEquals(84, result.topPreBreakoutPicks.first().preBreakoutScore)
        assertEquals(1, result.sellWarnings.size)
        assertEquals("THYAO", result.sellWarnings.first().symbol)
        assertEquals(AiTradeAction.SELL, result.sellWarnings.first().action)
        assertTrue(result.dataLayersSummary.contains("TR & Dünya makro"))
    }

    @Test
    fun firebaseOptionsFromResourceInitializesDefaultFirebaseApp() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val options = com.google.firebase.FirebaseOptions.fromResource(context)
        // Skip only when app/google-services.json is not bundled (e.g. GitHub Actions without GOOGLE_SERVICES_JSON secret)
        org.junit.Assume.assumeNotNull(
            "Skipping Firebase resource check because app/google-services.json is not present in this build environment",
            options
        )
        assertTrue("FirebaseOptions projectId must not be blank", !options?.projectId.isNullOrBlank())
        val app = if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(context)
        } else {
            com.google.firebase.FirebaseApp.getInstance()
        }
        assertTrue("Default FirebaseApp must initialize cleanly", app != null)
    }
}
