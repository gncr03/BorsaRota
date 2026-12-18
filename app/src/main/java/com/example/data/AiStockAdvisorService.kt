package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.AiPreBreakoutPick
import com.example.model.AiPreBreakoutScanResult
import com.example.model.AiSellWarningItem
import com.example.model.AiStockPrediction
import com.example.model.AiTradeAction
import com.example.model.CompanyFundamentals
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MarketDepthProfile
import com.example.model.MarketIndexQuote
import com.example.model.MasterDecisionReport
import com.example.model.StockAnalysis
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "AiStockAdvisor"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class AiPreBreakoutCandidateInput(
    val analysis: StockAnalysis,
    val depth: MarketDepthProfile?,
    val fundamentals: CompanyFundamentals?,
    val masterReport: MasterDecisionReport?
)

class AiStockAdvisorService(
    private val appContext: Context? = null
) {

    private val singleStockSystemInstruction = content {
        text(
            """
            Sen Borsa İstanbul (BIST) piyasasında uzman, kurumsal seviyede bir nicel teknik analiz, temel bilanço, SPK/KAP mevzuat ve makroekonomi analistisin.
            Görevin: Sana verilen CANLI verilerin TÜMÜNÜ (fiyat, teknik indikatörler, para akışı, canlı derinlik/VWAP/POC, SPK/KAP bildirimleri ve tedbirleri, şirket kâr/zarar bilanço rasyoları, yeni iş anlaşmaları/ihaleler, Türkiye ve Dünya makro verileri ile haber akışı) çapraz doğrulayarak profesyonel, objektif ve disiplinli bir AL / SAT / BEKLE tahmini üretmek.
            Kurallar:
            1. Sadece sana verilen canlı verilere dayan; veri uydurma.
            2. SPK tedbiri, brüt takas, soruşturma, sürekli net zarar veya zayıf bilanço varsa güven puanını düşür ve aşırı iyimser AL verme; riskleri açıkça belirt.
            3. Yükseliş gerçekleşmiş ve aşırı uzamış (RSI > 74, dirençte yorulma) hisselerde kovalama uyarısı yap (BEKLE veya SAT); yükseliş öncesi sıkışma, sessiz birikim, pozitif para akışı ve iş anlaşması destekli yapıları öne çıkar.
            4. Giriş bandı, 1. hedef, 2. hedef ve stop-loss fiyatlarını güncel fiyata ve destek/direnç/VWAP/ATR seviyelerine tutarlı ve gerçekçi ver. Kararın SAT veya GÜÇLÜ SAT ise entryLow-entryHigh aralığını yeniden alım için beklenecek alt destek bandı olarak ver ve actionPlan içinde satış/koruma disiplinini net yaz.
            5. Tüm metin alanlarını net, profesyonel, kısa ve anlaşılır Türkçe yaz.
            """.trimIndent()
        )
    }

    private val preBreakoutSystemInstruction = content {
        text(
            """
            Sen Borsa İstanbul (BIST) piyasasında "YÜKSELİŞ ÖNCESİ" (henüz sert ralli yapmamış, patlama/kırılım hazırlığında olan) hisseleri tespit eden kurumsal bir yapay zeka portföy stratejistisin.
            Görevin: Sana sunulan canlı çoklu hisse dosyasındaki TÜM verileri (Bollinger sıkışması, OBV birikimi, RSI/MACD dönüşü, BIST 100 rölatif gücü, gün içi ve 5 günlük para akışı, canlı derinlik/VWAP/alıcı baskısı, SPK/KAP raporları, kâr/zarar durumu, yeni iş anlaşmaları ve Türkiye/Dünya makro gündemi) birlikte analiz ederek:
            1. Henüz zirveye gitmemiş, yükseliş öncesinde (kırılım eşiği, sessiz birikim veya dip dönüşü) olan EN GÜÇLÜ 3 ila 5 BIST hissesini sırala ve her biri için net AL/BEKLE kararı, kırılım tetik fiyatı, giriş bandı, hedef, stop ve neden yükseliş öncesinde olduğunu yaz.
            2. Aşırı uzamış, dağıtım yaşayan, SPK uyarılı veya zarar baskısı altında olan en riskli 1 ila 3 hisseyi SAT / UZAK DUR uyarısı olarak işaretle.
            3. Sadece sana verilen hisse kodlarını kullan; kesinlikle liste dışından sembol veya fiyat uydurma.
            4. Tüm açıklamaları profesyonel, kısa, net ve veri destekli Türkçe yaz.
            """.trimIndent()
        )
    }

    private val singleStockSchema = Schema.obj(
        properties = mapOf(
            "action" to Schema.enumeration(
                values = listOf("STRONG_BUY", "BUY", "HOLD", "SELL", "STRONG_SELL"),
                description = "Kurumsal AL/SAT/BEKLE kararı"
            ),
            "confidencePct" to Schema.integer(description = "Tahmin güven yüzdesi (20 ile 95 arası)"),
            "preBreakoutProbabilityPct" to Schema.integer(description = "Yükseliş öncesi kırılım olasılığı yüzdesi (0 ile 100 arası)"),
            "riskLevel" to Schema.enumeration(
                values = listOf("Düşük", "Orta", "Yüksek"),
                description = "İşlem risk seviyesi"
            ),
            "horizonLabel" to Schema.string(description = "Öngörülen vade, örn: 1-5 İş Günü veya 1-3 Hafta"),
            "expectedMovePct" to Schema.double(description = "Beklenen yüzde hareket (örn +6.5 veya -4.2)"),
            "entryLow" to Schema.double(description = "Önerilen alım/izleme bandı alt fiyatı (TL)"),
            "entryHigh" to Schema.double(description = "Önerilen alım/izleme bandı üst fiyatı (TL)"),
            "target1" to Schema.double(description = "1. kâr al / direnç hedef fiyatı (TL)"),
            "target2" to Schema.double(description = "2. kâr al / ana hedef fiyatı (TL)"),
            "stopLoss" to Schema.double(description = "Disiplinli zarar kes (stop-loss) fiyatı (TL)"),
            "executiveSummary" to Schema.string(description = "2-3 cümlelik profesyonel özet değerlendirme"),
            "spkFinancialDealImpact" to Schema.string(description = "SPK/KAP raporları, kâr-zarar bilançosu ve iş anlaşmalarının bu tahmine etkisi"),
            "bullishFactors" to Schema.array(
                items = Schema.string(),
                description = "En fazla 4 somut yükseliş / destekleyici faktör"
            ),
            "riskFactors" to Schema.array(
                items = Schema.string(),
                description = "En fazla 4 somut risk / olumsuz faktör"
            ),
            "actionPlan" to Schema.string(description = "Kademeli giriş, kırılım teyidi ve stop yönetimi için net 2 cümlelik strateji")
        )
    )

    private val preBreakoutScanSchema = Schema.obj(
        properties = mapOf(
            "marketOutlook" to Schema.string(description = "BIST 100, makro veriler ve genel yükseliş öncesi piyasa değerlendirmesi (2 cümle)"),
            "topPreBreakoutPicks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "symbol" to Schema.string(description = "Verilen listedeki BIST hisse kodu"),
                        "action" to Schema.enumeration(
                            values = listOf("STRONG_BUY", "BUY", "HOLD", "SELL", "STRONG_SELL"),
                            description = "Hisse için AL/BEKLE/SAT kararı"
                        ),
                        "preBreakoutScore" to Schema.integer(description = "Yükseliş öncesi hazırlık puanı (0-100)"),
                        "confidencePct" to Schema.integer(description = "Tahmin güven yüzdesi (25-95)"),
                        "stageLabel" to Schema.string(description = "Kısa evre etiketi, örn: Sıkışma & Birikim, Kırılım Eşiğinde, Dip Dönüşü"),
                        "triggerPrice" to Schema.double(description = "Yükseliş kırılım tetik fiyatı (TL)"),
                        "entryLow" to Schema.double(description = "Alım bölgesi alt sınırı (TL)"),
                        "entryHigh" to Schema.double(description = "Alım bölgesi üst sınırı (TL)"),
                        "target1" to Schema.double(description = "İlk yükseliş hedefi (TL)"),
                        "stopLoss" to Schema.double(description = "Stop-loss seviyesi (TL)"),
                        "expectedUpsidePct" to Schema.double(description = "Beklenen kısa vadeli yükseliş yüzdesi"),
                        "whyBeforeRally" to Schema.string(description = "Neden yükseliş öncesinde olduğuna dair teknik + derinlik + SPK/bilanço/iş anlaşması kanıtı (1-2 cümle)"),
                        "keyRisk" to Schema.string(description = "Ana risk veya geçersiz kılma koşulu (kısa 1 cümle)")
                    )
                ),
                description = "Yükseliş öncesinde olan en güçlü 3-5 BIST hissesi"
            ),
            "sellWarnings" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "symbol" to Schema.string(description = "Verilen listedeki riskli veya sat sinyalli BIST kodu"),
                        "action" to Schema.enumeration(
                            values = listOf("SELL", "STRONG_SELL", "HOLD"),
                            description = "Uyarı aksiyonu"
                        ),
                        "reason" to Schema.string(description = "Neden satış/uzak durma uyarısı verildiği (1 cümle)")
                    )
                ),
                description = "Aşırı uzamış, satış baskılı veya SPK/zarar riski taşıyan 1-3 hisse"
            )
        )
    )

    private fun createSingleStockConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = singleStockSchema
        maxOutputTokens = 4096
        temperature = 0.25f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createPreBreakoutConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = preBreakoutScanSchema
        maxOutputTokens = 6144
        temperature = 0.25f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primarySingleStockModel by lazy {
        // gemini-4-hydrogen rejects MINIMAL with HTTP 400; LOW keeps latency fast and reliable.
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = createSingleStockConfig(ThinkingLevel.LOW),
            systemInstruction = singleStockSystemInstruction
        )
    }

    private val fallbackSingleStockModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = createSingleStockConfig(ThinkingLevel.MINIMAL),
            systemInstruction = singleStockSystemInstruction
        )
    }

    private val primaryPreBreakoutModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = createPreBreakoutConfig(ThinkingLevel.LOW),
            systemInstruction = preBreakoutSystemInstruction
        )
    }

    private val fallbackPreBreakoutModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = createPreBreakoutConfig(ThinkingLevel.MINIMAL),
            systemInstruction = preBreakoutSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): Pair<String, String> {
        try {
            val text = withTimeout(PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                primary.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (text.isNotBlank()) {
                return text to PRIMARY_MODEL_NAME
            }
            Log.w(TAG, "Primary model returned empty JSON; falling back to $FALLBACK_MODEL_NAME")
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL_NAME", e)
        }

        val fallbackText = withTimeout(FALLBACK_TIMEOUT_MS) {
            val buffer = StringBuilder()
            fallback.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        return fallbackText to FALLBACK_MODEL_NAME
    }

    private fun ensureFirebaseReady() {
        val ctx = appContext
        val initialized = if (ctx != null) {
            ensureFirebaseInitialized(ctx) != null
        } else {
            runCatching { FirebaseApp.getInstance() }.isSuccess
        }
        if (!initialized) {
            throw IllegalStateException(
                "Bu APK derlemesinde Firebase yapılandırması (google-services.json) eksik. Lütfen APK'yı doğrudan AI Studio'dan 'Generate APK' ile oluşturun veya GitHub Actions'a GOOGLE_SERVICES_JSON secret ekleyin."
            )
        }
    }

    suspend fun analyzeSingleStock(
        analysis: StockAnalysis,
        depth: MarketDepthProfile?,
        fundamentals: CompanyFundamentals?,
        macro: MacroAndNewsSnapshot?,
        masterReport: MasterDecisionReport?,
        bist100: MarketIndexQuote?
    ): AiStockPrediction {
        ensureFirebaseReady()
        val dataLayers = buildDataLayerTags(depth, fundamentals, macro, masterReport)
        val prompt = buildSingleStockDossier(
            analysis = analysis,
            depth = depth,
            fundamentals = fundamentals,
            macro = macro,
            masterReport = masterReport,
            bist100 = bist100
        )

        val (jsonString, modelUsed) = streamJsonWithFallback(
            primary = primarySingleStockModel,
            fallback = fallbackSingleStockModel,
            prompt = prompt
        )
        if (jsonString.isBlank()) {
            throw IllegalStateException("Yapay zeka boş yanıt döndürdü. Lütfen tekrar deneyin.")
        }

        return parseSingleStockPredictionJson(
            jsonString = jsonString,
            analysis = analysis,
            dataLayersUsed = dataLayers,
            modelUsed = modelUsed,
            nowMillis = System.currentTimeMillis()
        )
    }

    suspend fun findPreBreakoutStocks(
        candidates: List<AiPreBreakoutCandidateInput>,
        macro: MacroAndNewsSnapshot?,
        bist100: MarketIndexQuote?,
        totalScannedUniverse: Int
    ): AiPreBreakoutScanResult {
        require(candidates.isNotEmpty()) { "Yükseliş öncesi AI taraması için canlı hisse verisi bulunamadı." }
        ensureFirebaseReady()

        val prompt = buildPreBreakoutDossier(
            candidates = candidates,
            macro = macro,
            bist100 = bist100,
            totalScannedUniverse = totalScannedUniverse
        )

        val (jsonString, modelUsed) = streamJsonWithFallback(
            primary = primaryPreBreakoutModel,
            fallback = fallbackPreBreakoutModel,
            prompt = prompt
        )
        if (jsonString.isBlank()) {
            throw IllegalStateException("Yapay zeka yükseliş öncesi taraması boş yanıt döndürdü.")
        }

        return parsePreBreakoutScanJson(
            jsonString = jsonString,
            candidates = candidates,
            macroIncluded = macro != null,
            modelUsed = modelUsed,
            nowMillis = System.currentTimeMillis()
        )
    }

    companion object {

        fun buildDataLayerTags(
            depth: MarketDepthProfile?,
            fundamentals: CompanyFundamentals?,
            macro: MacroAndNewsSnapshot?,
            masterReport: MasterDecisionReport?
        ): List<String> = buildList {
            add("Canlı Fiyat & Teknik")
            add("Para Akışı & Yükseliş Öncesi")
            if (depth != null) add("Canlı Derinlik & VWAP")
            if (fundamentals != null) {
                add("SPK/KAP & Bilanço Kâr-Zarar")
                add("İş Anlaşmaları & Haberler")
            }
            if (macro != null) add("Türkiye & Dünya Makro")
            if (masterReport != null) add("7 Katmanlı Skor (${masterReport.masterScore}/100)")
        }

        fun buildSingleStockDossier(
            analysis: StockAnalysis,
            depth: MarketDepthProfile?,
            fundamentals: CompanyFundamentals?,
            macro: MacroAndNewsSnapshot?,
            masterReport: MasterDecisionReport?,
            bist100: MarketIndexQuote?
        ): String {
            val sb = StringBuilder()
            sb.appendLine("=== BIST KURUMSAL CANLI VERİ DOSYASI: ${analysis.symbol} (${analysis.displayName}) ===")
            sb.appendLine("Sektör: ${analysis.sector.label} | Zaman Dilimi: ${analysis.timeframe.displayTitle} | Risk Profili: ${analysis.riskProfile.label}")
            bist100?.let {
                sb.appendLine("BIST 100 Endeks: ${f2(it.price)} (Günlük ${signedPct(it.changePercent)})")
            }
            sb.appendLine()

            sb.appendLine("[1] FİYAT, HACİM & PARA AKIŞI")
            sb.appendLine("Güncel Fiyat: ${f2(analysis.currentPrice)} TL | Önceki Kapanış: ${f2(analysis.previousClose)} TL | Günlük Değişim: ${signedPct(analysis.changePercent)}")
            sb.appendLine("Gün İçi Aralık: ${f2(analysis.dayLow)} - ${f2(analysis.dayHigh)} TL")
            val volRatio = if (analysis.avgVolume20 > 0.0) analysis.volume / analysis.avgVolume20 else 1.0
            sb.appendLine("İşlem Hacmi: ${analysis.volume} lot (20G Ortalamaya Göre ${f2(volRatio)}x) | İşlem Tutarı: ${fM(analysis.turnoverTl)}")
            sb.appendLine("Seans Net Para Akışı: ${fSignedM(analysis.netMoneyFlowTl)} | 5 Günlük Net Para Akışı: ${fSignedM(analysis.fiveDayMoneyFlowTl)} | MFI(14): ${f1(analysis.mfi14)}")
            sb.appendLine()

            sb.appendLine("[2] TEKNİK İNDİKATÖRLER & SEVİYELER")
            val lastEma20 = analysis.ema20Series.lastOrNull { it != null }
            val lastEma50 = analysis.ema50Series.lastOrNull { it != null }
            sb.appendLine("Teknik Skor: ${analysis.score}/100 (${analysis.action.label})")
            sb.appendLine("EMA20: ${lastEma20?.let(::f2) ?: "Yok"} | EMA50: ${lastEma50?.let(::f2) ?: "Yok"} | RSI(14): ${f1(analysis.rsi14)}")
            sb.appendLine("MACD: ${f3(analysis.macdLine)} | Sinyal: ${f3(analysis.macdSignal)} | Histogram: ${f3(analysis.macdHistogram)}")
            sb.appendLine("Bollinger: Alt ${f2(analysis.bollingerLower)} / Orta ${f2(analysis.bollingerMiddle)} / Üst ${f2(analysis.bollingerUpper)} | ATR(14): ${f2(analysis.atr14)}")
            sb.appendLine("Pivot/Destek/Direnç: S2=${f2(analysis.levels.s2)}, S1=${f2(analysis.levels.s1)}, Pivot=${f2(analysis.levels.pivot)}, R1=${f2(analysis.levels.r1)}, R2=${f2(analysis.levels.r2)}")
            sb.appendLine("Mevcut Swing Planı: Alım ${f2(analysis.tradePlan.buyZoneLow)}-${f2(analysis.tradePlan.buyZoneHigh)}, TP1=${f2(analysis.tradePlan.target1)} (${signedPct(analysis.tradePlan.upsideTp1Pct)}), TP2=${f2(analysis.tradePlan.target2)}, Stop=${f2(analysis.tradePlan.stopLoss)} (R/Ö ${f2(analysis.tradePlan.riskRewardTp1)})")
            sb.appendLine()

            sb.appendLine("[3] YÜKSELİŞ ÖNCESİ (PRE-BREAKOUT) YAPISI")
            val pre = analysis.preBreakout
            sb.appendLine("Yükseliş Öncesi Skor: ${pre.readinessScore}/100 | Evre: ${pre.stage.label} (${pre.stage.shortHint})")
            sb.appendLine("Kırılım Tetik Fiyatı: ${f2(pre.breakoutTriggerPrice)} TL (Mesafe: ${signedPct(pre.breakoutDistancePct)})")
            sb.appendLine("Bollinger Bant Genişliği: %${f1(pre.bollingerBandwidthPct)} | Sıkışma Aktif: ${yesNo(pre.isSqueezeActive)} | OBV Birikimi: ${yesNo(pre.obvAccumulationDetected)} | Pozitif Uyumsuzluk: ${yesNo(pre.bullishDivergenceDetected)} | MACD Yukarı Dönüş: ${yesNo(pre.macdTurningUp)}")
            pre.relativeStrengthVsBist100Pct?.let {
                sb.appendLine("BIST 100'e Göre 20G Rölatif Güç (Alpha): ${signedPct(it)}")
            }
            if (pre.catalysts.isNotEmpty()) {
                sb.appendLine("Erken Katalizörler: " + pre.catalysts.joinToString("; ") { "${it.title}: ${it.detail}" })
            }
            sb.appendLine()

            if (depth != null) {
                val topBid = depth.bidLevels.maxByOrNull { it.totalLots }
                val topAsk = depth.askLevels.maxByOrNull { it.totalLots }
                sb.appendLine("[4] CANLI DERİNLİK & KADEME PROFİLİ (${depth.resolution.label})")
                sb.appendLine("VWAP: ${f2(depth.vwap)} TL | POC (En Yoğun Fiyat): ${f2(depth.pocPrice)} TL | Alıcı Baskısı: %${f1(depth.buyPressurePct)}")
                sb.appendLine("Alım Lotu: ${depth.totalBuyLots} | Satım Lotu: ${depth.totalSellLots}")
                sb.appendLine("En Güçlü Alım Duvarı: ${topBid?.let { "${f2(it.price)} TL (${it.totalLots} lot)" } ?: "Yok"} | En Güçlü Satım Duvarı: ${topAsk?.let { "${f2(it.price)} TL (${it.totalLots} lot)" } ?: "Yok"}")
                sb.appendLine()
            } else {
                sb.appendLine("[4] CANLI DERİNLİK: Veri alınamadı (seans dışı veya gecikmeli).")
                sb.appendLine()
            }

            if (fundamentals != null) {
                sb.appendLine("[5] SPK/KAP RAPORLARI, BİLANÇO KÂR-ZARAR & İŞ ANLAŞMALARI")
                sb.appendLine("Pazar: ${fundamentals.bistTier} | İhracatçı: ${yesNo(fundamentals.isExporter)} | Temel Skor: ${fundamentals.fundamentalScore}/100")
                sb.appendLine("52 Hafta Aralığı: ${fundamentals.fiftyTwoWeekLow?.let(::f2) ?: "?"} - ${fundamentals.fiftyTwoWeekHigh?.let(::f2) ?: "?"} TL (Konum: ${fundamentals.fiftyTwoWeekPositionPct?.let { "%${f0(it)}" } ?: "?"})")
                sb.appendLine("F/K: ${fundamentals.trailingPe?.let(::f2) ?: "Yok"} | PD/DD: ${fundamentals.priceToBook?.let(::f2) ?: "Yok"} | Piyasa Değeri: ${fundamentals.marketCapTl?.let(::fM) ?: "Yok"} | Temettü: ${fundamentals.dividendYieldPct?.let { "%${f2(it)}" } ?: "Yok"}")
                sb.appendLine("Net Kâr/Zarar: ${fundamentals.netIncomeTl?.let(::fSignedM) ?: "Veri yok"} | Ciro: ${fundamentals.totalRevenueTl?.let(::fM) ?: "Veri yok"} | Net Kâr Marjı: ${fundamentals.profitMarginPct?.let { "%${f1(it)}" } ?: "Yok"} | FAVÖK Marjı: ${fundamentals.ebitdaMarginPct?.let { "%${f1(it)}" } ?: "Yok"} | ROE: ${fundamentals.returnOnEquityPct?.let { "%${f1(it)}" } ?: "Yok"}")
                sb.appendLine("Ciro Büyümesi: ${fundamentals.revenueGrowthPct?.let(::signedPct) ?: "Yok"} | Kâr Büyümesi: ${fundamentals.earningsGrowthPct?.let(::signedPct) ?: "Yok"} | Borç/Özkaynak: ${fundamentals.debtToEquity?.let(::f1) ?: "Yok"} | Analist Hedef Fiyat: ${fundamentals.analystTargetPrice?.let { "${f2(it)} TL" } ?: "Yok"}")
                sb.appendLine("Bilanço Durumu (${fundamentals.financialHealthScore}/100): ${fundamentals.profitLossStatusLabel} | Zarar Şirketi mi: ${yesNo(fundamentals.isNetLossCompany)}")
                sb.appendLine("SPK/KAP Durumu (${fundamentals.spkKapScore}/100): ${fundamentals.spkStatusLabel} | SPK Uyarısı Var mı: ${yesNo(fundamentals.hasSpkWarning)}")
                sb.appendLine("İş Anlaşmaları / İhale (${fundamentals.businessDealsScore}/100): ${fundamentals.businessDealsSummary}")
                if (fundamentals.spkKapReports.isNotEmpty()) {
                    sb.appendLine("SPK/KAP Başlıkları: " + fundamentals.spkKapReports.take(4).joinToString(" | ") { "[${it.sentiment.label}] ${it.title}" })
                }
                if (fundamentals.businessDealNews.isNotEmpty()) {
                    sb.appendLine("İş Anlaşması Başlıkları: " + fundamentals.businessDealNews.take(4).joinToString(" | ") { "[${it.sentiment.label}] ${it.title}" })
                }
                if (fundamentals.companyNews.isNotEmpty()) {
                    sb.appendLine("Şirket Haberleri: " + fundamentals.companyNews.take(4).joinToString(" | ") { "[${it.sentiment.label}] ${it.title}" })
                }
                sb.appendLine()
            } else {
                sb.appendLine("[5] SPK/KAP & BİLANÇO: Canlı temel veri yüklenemedi.")
                sb.appendLine()
            }

            if (macro != null) {
                sb.appendLine("[6] TÜRKİYE & DÜNYA MAKRO + HABER AKIŞI")
                sb.appendLine("Makro Rejim: ${macro.macroRegimeLabel} | Makro Skor: ${macro.macroScore}/100 | TR Haber: ${macro.turkeyNewsScore}/100 | Dünya Haber: ${macro.globalNewsScore}/100")
                val quotesLine = macro.allQuotes.joinToString(" | ") { "${it.label}: ${f2(it.price)} (${signedPct(it.changePercent)})" }
                if (quotesLine.isNotBlank()) sb.appendLine("Piyasalar: $quotesLine")
                if (macro.turkeyNews.isNotEmpty()) {
                    sb.appendLine("TR Gündem: " + macro.turkeyNews.take(3).joinToString(" | ") { "[${it.sentiment.label}] ${it.title}" })
                }
                if (macro.globalNews.isNotEmpty()) {
                    sb.appendLine("Dünya Gündem: " + macro.globalNews.take(2).joinToString(" | ") { "[${it.sentiment.label}] ${it.title}" })
                }
                sb.appendLine()
            }

            if (masterReport != null) {
                sb.appendLine("[7] 7 KATMANLI NİCEL KARAR ÖZETİ")
                sb.appendLine("Bileşik Skor: ${masterReport.masterScore}/100 (${masterReport.verdict.label}) | Nicel Yön: ${masterReport.forecastDirectionLabel} (${signedPct(masterReport.forecastExpectedMovePct)}, Güven %${masterReport.forecastConfidencePct})")
                sb.appendLine("Sütunlar: " + masterReport.pillars.joinToString(" | ") { "${it.name}=${it.score}" })
                if (masterReport.riskWarnings.isNotEmpty()) {
                    sb.appendLine("Risk Uyarıları: " + masterReport.riskWarnings.joinToString("; "))
                }
            }

            sb.appendLine()
            sb.appendLine("Yukarıdaki TÜM canlı verileri sentezleyerek ${analysis.symbol} için istenen JSON şemasında profesyonel AL/SAT/BEKLE tahminini üret.")
            return sb.toString()
        }

        fun buildPreBreakoutDossier(
            candidates: List<AiPreBreakoutCandidateInput>,
            macro: MacroAndNewsSnapshot?,
            bist100: MarketIndexQuote?,
            totalScannedUniverse: Int
        ): String {
            val sb = StringBuilder()
            sb.appendLine("=== BIST YAPAY ZEKA YÜKSELİŞ ÖNCESİ (PRE-BREAKOUT) & AL/SAT TARAMA DOSYASI ===")
            sb.appendLine("Taranan BIST Evreni: $totalScannedUniverse hisse | Detaylı Aday Sayısı: ${candidates.size} hisse")
            bist100?.let {
                sb.appendLine("BIST 100: ${f2(it.price)} (${signedPct(it.changePercent)})")
            }
            macro?.let { m ->
                sb.appendLine("Makro Rejim: ${m.macroRegimeLabel} (Skor ${m.macroScore}/100) | TR Haber: ${m.turkeyNewsScore}/100 | Dünya Haber: ${m.globalNewsScore}/100")
                val quotesLine = m.allQuotes.joinToString(" | ") { "${it.label}=${f2(it.price)} (${signedPct(it.changePercent)})" }
                if (quotesLine.isNotBlank()) sb.appendLine("Makro Göstergeler: $quotesLine")
                if (m.turkeyNews.isNotEmpty()) {
                    sb.appendLine("Öne Çıkan TR Haberleri: " + m.turkeyNews.take(3).joinToString(" | ") { "[${it.sentiment.label}] ${it.title}" })
                }
            }
            sb.appendLine()
            sb.appendLine("ADAY HİSSELERİN CANLI VERİLERİ:")

            candidates.forEachIndexed { index, item ->
                val a = item.analysis
                val pre = a.preBreakout
                val d = item.depth
                val f = item.fundamentals
                val m = item.masterReport
                val volRatio = if (a.avgVolume20 > 0.0) a.volume / a.avgVolume20 else 1.0

                sb.appendLine("--- #${index + 1} ${a.symbol} (${a.displayName} | ${a.sector.label}) ---")
                sb.appendLine(
                    "Fiyat: ${f2(a.currentPrice)} TL (${signedPct(a.changePercent)}) | Teknik: ${a.score}/100 (${a.action.label}) | RSI: ${f1(a.rsi14)} | MACD Hist: ${f3(a.macdHistogram)} | Hacim: ${f2(volRatio)}x (${fM(a.turnoverTl)})"
                )
                sb.appendLine(
                    "Para Akışı: Günlük ${fSignedM(a.netMoneyFlowTl)} / 5G ${fSignedM(a.fiveDayMoneyFlowTl)} / MFI ${f0(a.mfi14)}"
                )
                sb.appendLine(
                    "Yükseliş Öncesi: Skor ${pre.readinessScore}/100 | Evre: ${pre.stage.label} | Kırılım Tetik: ${f2(pre.breakoutTriggerPrice)} TL (${signedPct(pre.breakoutDistancePct)}) | Sıkışma: ${yesNo(pre.isSqueezeActive)} (BW %${f1(pre.bollingerBandwidthPct)}) | OBV Birikim: ${yesNo(pre.obvAccumulationDetected)} | Poz. Uyumsuzluk: ${yesNo(pre.bullishDivergenceDetected)} | BIST100 Alpha: ${pre.relativeStrengthVsBist100Pct?.let(::signedPct) ?: "Yok"}"
                )
                sb.appendLine(
                    "Teknik Plan: Alım ${f2(a.tradePlan.buyZoneLow)}-${f2(a.tradePlan.buyZoneHigh)} | TP1 ${f2(a.tradePlan.target1)} (${signedPct(a.tradePlan.upsideTp1Pct)}) | Stop ${f2(a.tradePlan.stopLoss)} | R/Ö ${f2(a.tradePlan.riskRewardTp1)}"
                )
                if (d != null) {
                    sb.appendLine(
                        "Derinlik: VWAP ${f2(d.vwap)} TL | POC ${f2(d.pocPrice)} TL | Alıcı Baskısı %${f1(d.buyPressurePct)}"
                    )
                }
                if (f != null) {
                    sb.appendLine(
                        "SPK/Bilanço/İş: Temel ${f.fundamentalScore}/100 | SPK: ${f.spkStatusLabel} (Uyarı=${yesNo(f.hasSpkWarning)}) | Bilanço: ${f.profitLossStatusLabel} (Zarar=${yesNo(f.isNetLossCompany)}, F/K=${f.trailingPe?.let(::f1) ?: "-"}, PD/DD=${f.priceToBook?.let(::f2) ?: "-"}) | İş Anlaşması: ${f.businessDealsSummary}"
                    )
                    val headlines = (f.spkKapReports.take(1) + f.businessDealNews.take(1) + f.companyNews.take(1))
                        .distinctBy { it.title }
                    if (headlines.isNotEmpty()) {
                        sb.appendLine("Başlıklar: " + headlines.joinToString(" | ") { "[${it.category.label}/${it.sentiment.label}] ${it.title}" })
                    }
                }
                if (m != null) {
                    sb.appendLine("7-Katman Skor: ${m.masterScore}/100 (${m.verdict.label})")
                }
            }

            sb.appendLine()
            sb.appendLine("Görev: Yukarıdaki hisselerden HENÜZ RALLİSİNİ TAMAMLAMAMIŞ, YÜKSELİŞ ÖNCESİNDE olan en iyi 3-5 hisseyi (topPreBreakoutPicks) ve aşırı uzamış/riskli 1-3 hisseyi (sellWarnings) belirleyip JSON şemasına uygun döndür.")
            return sb.toString()
        }

        fun parseSingleStockPredictionJson(
            jsonString: String,
            analysis: StockAnalysis,
            dataLayersUsed: List<String>,
            modelUsed: String,
            nowMillis: Long
        ): AiStockPrediction {
            val json = JSONObject(jsonString)
            val action = AiTradeAction.fromWire(json.optString("action"))
            val confidencePct = json.optInt("confidencePct", 60).coerceIn(15, 95)
            val preBreakoutProb = json.optInt("preBreakoutProbabilityPct", analysis.preBreakout.readinessScore).coerceIn(0, 100)
            val riskLevel = json.optString("riskLevel", "Orta").ifBlank { "Orta" }
            val horizonLabel = json.optString("horizonLabel", "1–5 İş Günü").ifBlank { "1–5 İş Günü" }
            val expectedMovePct = json.optDouble("expectedMovePct", 0.0).takeIf { it.isFinite() } ?: 0.0

            val fallbackPlan = analysis.tradePlan
            val rawEntryLow = sanitizePrice(json.optDouble("entryLow", Double.NaN), fallbackPlan.buyZoneLow)
            val rawEntryHigh = sanitizePrice(json.optDouble("entryHigh", Double.NaN), fallbackPlan.buyZoneHigh)
            val entryLow = minOf(rawEntryLow, rawEntryHigh)
            val entryHigh = maxOf(rawEntryLow, rawEntryHigh)
            val target1 = sanitizePrice(json.optDouble("target1", Double.NaN), fallbackPlan.target1)
            val target2 = maxOf(
                target1,
                sanitizePrice(json.optDouble("target2", Double.NaN), fallbackPlan.target2)
            )
            val stopLoss = sanitizePrice(json.optDouble("stopLoss", Double.NaN), fallbackPlan.stopLoss)

            val executiveSummary = json.optString("executiveSummary").trim()
                .ifBlank { analysis.summaryText }
            val spkImpact = json.optString("spkFinancialDealImpact").trim()
                .ifBlank { "SPK/KAP, bilanço ve iş anlaşması verileri teknik görünümle birlikte değerlendirildi." }
            val bullishFactors = readStringArray(json, "bullishFactors").take(4)
            val riskFactors = readStringArray(json, "riskFactors").take(4)
            val actionPlan = json.optString("actionPlan").trim()
                .ifBlank { "Kademeli giriş ve stop-loss disipliniyle takip edilmelidir." }

            return AiStockPrediction(
                symbol = analysis.symbol,
                action = action,
                confidencePct = confidencePct,
                preBreakoutProbabilityPct = preBreakoutProb,
                riskLevel = riskLevel,
                horizonLabel = horizonLabel,
                expectedMovePct = expectedMovePct,
                entryLow = TechnicalAnalysisEngine.roundPrice(entryLow),
                entryHigh = TechnicalAnalysisEngine.roundPrice(entryHigh),
                target1 = TechnicalAnalysisEngine.roundPrice(target1),
                target2 = TechnicalAnalysisEngine.roundPrice(target2),
                stopLoss = TechnicalAnalysisEngine.roundPrice(stopLoss),
                executiveSummary = executiveSummary,
                spkFinancialDealImpact = spkImpact,
                bullishFactors = bullishFactors,
                riskFactors = riskFactors,
                actionPlan = actionPlan,
                dataLayersUsed = dataLayersUsed,
                modelUsed = modelUsed,
                generatedAtMillis = nowMillis
            )
        }

        fun parsePreBreakoutScanJson(
            jsonString: String,
            candidates: List<AiPreBreakoutCandidateInput>,
            macroIncluded: Boolean,
            modelUsed: String,
            nowMillis: Long
        ): AiPreBreakoutScanResult {
            val json = JSONObject(jsonString)
            val bySymbol = candidates.associateBy { it.analysis.symbol.uppercase(Locale.US) }

            val marketOutlook = json.optString("marketOutlook").trim()
                .ifBlank { "BIST canlı verileri, sıkışma ve para akışı sinyalleri yapay zeka tarafından sentezlendi." }

            val picks = mutableListOf<AiPreBreakoutPick>()
            val picksArray = json.optJSONArray("topPreBreakoutPicks")
            if (picksArray != null) {
                for (i in 0 until picksArray.length()) {
                    val obj = picksArray.optJSONObject(i) ?: continue
                    val rawSym = BistStockCatalog.normalizeSymbol(obj.optString("symbol"))
                    val matched = bySymbol[rawSym] ?: continue
                    val a = matched.analysis
                    val rawLow = sanitizePrice(obj.optDouble("entryLow", Double.NaN), a.tradePlan.buyZoneLow)
                    val rawHigh = sanitizePrice(obj.optDouble("entryHigh", Double.NaN), a.tradePlan.buyZoneHigh)
                    val entryLow = minOf(rawLow, rawHigh)
                    val entryHigh = maxOf(rawLow, rawHigh)
                    val target1 = sanitizePrice(obj.optDouble("target1", Double.NaN), a.tradePlan.target1)
                    val stopLoss = sanitizePrice(obj.optDouble("stopLoss", Double.NaN), a.tradePlan.stopLoss)
                    val triggerPrice = sanitizePrice(
                        obj.optDouble("triggerPrice", Double.NaN),
                        a.preBreakout.breakoutTriggerPrice
                    )
                    val expectedUpside = obj.optDouble("expectedUpsidePct", a.tradePlan.upsideTp1Pct)
                        .takeIf { it.isFinite() } ?: a.tradePlan.upsideTp1Pct

                    picks += AiPreBreakoutPick(
                        symbol = a.symbol,
                        displayName = a.displayName,
                        action = AiTradeAction.fromWire(obj.optString("action")),
                        preBreakoutScore = obj.optInt("preBreakoutScore", a.preBreakout.readinessScore).coerceIn(0, 100),
                        confidencePct = obj.optInt("confidencePct", 65).coerceIn(20, 95),
                        stageLabel = obj.optString("stageLabel", a.preBreakout.stage.label)
                            .ifBlank { a.preBreakout.stage.label },
                        currentPrice = a.currentPrice,
                        triggerPrice = TechnicalAnalysisEngine.roundPrice(triggerPrice),
                        entryLow = TechnicalAnalysisEngine.roundPrice(entryLow),
                        entryHigh = TechnicalAnalysisEngine.roundPrice(entryHigh),
                        target1 = TechnicalAnalysisEngine.roundPrice(target1),
                        stopLoss = TechnicalAnalysisEngine.roundPrice(stopLoss),
                        expectedUpsidePct = expectedUpside,
                        whyBeforeRally = obj.optString("whyBeforeRally").trim()
                            .ifBlank { a.preBreakout.stage.shortHint },
                        keyRisk = obj.optString("keyRisk").trim()
                            .ifBlank { "Kırılım hacimsiz kalırsa stop-loss disiplini uygulanmalıdır." }
                    )
                }
            }

            val warnings = mutableListOf<AiSellWarningItem>()
            val warnArray = json.optJSONArray("sellWarnings")
            if (warnArray != null) {
                for (i in 0 until warnArray.length()) {
                    val obj = warnArray.optJSONObject(i) ?: continue
                    val rawSym = BistStockCatalog.normalizeSymbol(obj.optString("symbol"))
                    val matched = bySymbol[rawSym] ?: continue
                    val reason = obj.optString("reason").trim()
                    if (reason.isNotBlank()) {
                        warnings += AiSellWarningItem(
                            symbol = matched.analysis.symbol,
                            displayName = matched.analysis.displayName,
                            action = AiTradeAction.fromWire(obj.optString("action")),
                            reason = reason
                        )
                    }
                }
            }

            val depthCount = candidates.count { it.depth != null }
            val fundCount = candidates.count { it.fundamentals != null }
            val layersSummary = buildList {
                add("${candidates.size} hisse teknik+akış")
                if (depthCount > 0) add("$depthCount canlı derinlik")
                if (fundCount > 0) add("$fundCount SPK/bilanço/iş anlaşması")
                if (macroIncluded) add("TR & Dünya makro")
            }.joinToString(" • ")

            return AiPreBreakoutScanResult(
                marketOutlook = marketOutlook,
                analyzedCandidateCount = candidates.size,
                dataLayersSummary = layersSummary,
                topPreBreakoutPicks = picks.distinctBy { it.symbol }.take(5),
                sellWarnings = warnings.distinctBy { it.symbol }.take(3),
                modelUsed = modelUsed,
                generatedAtMillis = nowMillis
            )
        }

        private fun sanitizePrice(value: Double, fallback: Double): Double {
            return if (value.isFinite() && value > 0.0) value else fallback
        }

        private fun readStringArray(json: JSONObject, key: String): List<String> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }

        private fun yesNo(flag: Boolean): String = if (flag) "Evet" else "Hayır"
        private fun f0(v: Double): String = String.format(Locale.US, "%.0f", v)
        private fun f1(v: Double): String = String.format(Locale.US, "%.1f", v)
        private fun f2(v: Double): String = String.format(Locale.US, "%.2f", v)
        private fun f3(v: Double): String = String.format(Locale.US, "%.3f", v)
        private fun signedPct(v: Double): String = if (v >= 0.0) "+%${f2(v)}" else "-%${f2(kotlin.math.abs(v))}"
        private fun fM(v: Double): String {
            val absV = kotlin.math.abs(v)
            return when {
                absV >= 1_000_000_000.0 -> "${f2(v / 1_000_000_000.0)} Mr TL"
                absV >= 1_000_000.0 -> "${f1(v / 1_000_000.0)} Mn TL"
                else -> "${f0(v)} TL"
            }
        }

        private fun fSignedM(v: Double): String {
            val sign = if (v >= 0.0) "+" else "-"
            return "$sign${fM(kotlin.math.abs(v))}"
        }
    }
}
