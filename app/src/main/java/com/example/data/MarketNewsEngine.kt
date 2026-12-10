package com.example.data

import com.example.model.BistSector
import com.example.model.BistStockInfo
import com.example.model.CompanyFundamentals
import com.example.model.DisclosureCategory
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MacroQuote
import com.example.model.MarketNewsItem
import com.example.model.NewsScope
import com.example.model.NewsSentiment
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Real-time financial RSS parser, Turkish/English news & KAP/SPK disclosure classifier,
 * Turkey & World macro regime evaluator, and company fundamental + business-deal profiler.
 */
object MarketNewsEngine {

    private val positiveKeywords = listOf(
        "rekor", "kâr art", "kar art", "kârını art", "karını art", "net kâr", "net kar",
        "temettü", "bedelsiz", "ihale kazan", "yeni iş ilişkisi", "iş anlaşması",
        "sözleşme imzala", "anlaşma imzala", "tedarik anlaşması", "ortaklık anlaşması",
        "geri alım", "hedef fiyat yüksel", "tavsiye yüksel", "al tavsiyesi",
        "not artırım", "görünüm pozitif", "faiz indirim", "büyüme", "ihracat art",
        "yatırım teşvik", "kapasite art", "beklenti üstü", "beklentiyi aştı",
        "güçlü bilanço", "yükseliş", "ralli", "toparlanma", "yabancı giriş",
        "sermaye giriş", "rezerv art", "enflasyon düştü", "enflasyon gerile",
        "kazanç", "artış", "destek paketi", "teşvik", "iş birliği", "sipariş aldı",
        "spk onay", "izahname onay", "sermaye artırımı onay", "ciro art", "hasılat art",
        "favök art", "kârlılık art", "karlılık art", "kâra geçti", "kara geçti",
        "upgrade", "outperform", "beat", "record profit", "dividend", "rate cut",
        "rally", "surge", "growth", "expansion", "contract win", "buyback"
    )

    private val negativeKeywords = listOf(
        "zarar açıkl", "net zarar", "zarara geç", "kâr düş", "kar düş", "kârı eridi",
        "ceza kes", "idari para cezası", "spk ceza", "spk uyarı", "vbts", "brüt takas",
        "kredili işlem yasağı", "açığa satış yasağı", "tedbir getir", "yakın izleme",
        "soruşturma", "dava aç", "faiz art", "enflasyon sürpriz", "enflasyon yüksel",
        "savaş", "çatışma", "jeopolitik gerilim", "saldırı", "ambargo", "yaptırım",
        "resesyon", "durgunluk", "kriz", "not indirim", "görünüm negatif",
        "bedelli sermaye", "borç yükü", "temerrüt", "iflas", "grev", "üretim dur",
        "satış baskı", "sert düşüş", "çöküş", "kayıp", "gerileme", "daralma",
        "yabancı çıkış", "hedef fiyat düş", "sat tavsiyesi", "vergi art",
        "sözleşme iptal", "ihale iptal", "anlaşma iptal", "sipariş iptal",
        "downgrade", "underperform", "miss", "loss", "lawsuit", "fine", "war",
        "conflict", "recession", "rate hike", "inflation shock", "sell-off", "plunge"
    )

    private val spkWarningKeywords = listOf(
        "vbts", "brüt takas", "kredili işlem yasağı", "açığa satış yasağı",
        "idari para cezası", "spk ceza", "spk uyarı", "tedbir getir", "tedbir uygulan",
        "yakın izleme", "gözaltı pazarı", "soruşturma", "manipülasyon", "işlem yasağı",
        "suç duyurusu", "kısıtlama getir"
    )

    private val spkPositiveKeywords = listOf(
        "spk onay", "izahname onay", "bedelsiz onay", "sermaye artırımı onay",
        "geri alım programı", "pay geri alım", "temettü karar", "kâr payı dağıt"
    )

    private val spkKapCategoryKeywords = listOf(
        "spk", "kap", "vbts", "brüt takas", "özel durum", "sermaye artırımı",
        "izahname", "idari para cezası", "tedbir", "pay geri alım", "genel kurul", "temettü"
    )

    private val profitLossCategoryKeywords = listOf(
        "bilanço", "net kâr", "net kar", "net zarar", "zarar açıkl", "kâr açıkl",
        "kar açıkl", "favök", "hasılat", "ciro", "finansal sonuç", "çeyrek sonuç",
        "finansal tablo", "kârlılık", "karlılık", "earnings", "profit", "revenue"
    )

    private val businessDealCategoryKeywords = listOf(
        "yeni iş ilişkisi", "iş anlaşması", "sözleşme", "ihale", "sipariş",
        "tedarik anlaşması", "iş birliği", "ortaklık", "yatırım anlaşması",
        "sözleşmesi imzala", "anlaşma imzala", "contract", "tender", "order win"
    )

    private val itemRegex = Regex("<item>(.*?)</item>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val titleRegex = Regex("<title>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val linkRegex = Regex("<link>(.*?)</link>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val pubDateRegex = Regex("<pubDate>(.*?)</pubDate>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val sourceRegex = Regex("<source[^>]*>(.*?)</source>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    fun parseRssFeed(
        xml: String,
        scope: NewsScope,
        limit: Int = 8
    ): List<MarketNewsItem> {
        if (xml.isBlank()) return emptyList()
        val results = mutableListOf<MarketNewsItem>()
        for (match in itemRegex.findAll(xml)) {
            if (results.size >= limit) break
            val block = match.groupValues[1]
            val rawTitle = cleanXmlText(titleRegex.find(block)?.groupValues?.get(1).orEmpty())
            if (rawTitle.length < 8) continue

            val rawSource = cleanXmlText(sourceRegex.find(block)?.groupValues?.get(1).orEmpty())
            val cleanedTitle = if (rawSource.isNotBlank() && rawTitle.endsWith(" - $rawSource")) {
                rawTitle.removeSuffix(" - $rawSource").trim()
            } else {
                rawTitle
            }
            val link = cleanXmlText(linkRegex.find(block)?.groupValues?.get(1).orEmpty())
            val pubDate = formatRssDateShort(cleanXmlText(pubDateRegex.find(block)?.groupValues?.get(1).orEmpty()))

            val (sentiment, matched) = classifyHeadline(cleanedTitle)
            val category = classifyDisclosureCategory(cleanedTitle)
            results += MarketNewsItem(
                title = cleanedTitle,
                source = rawSource.ifBlank { if (scope == NewsScope.GLOBAL) "Dünya Basını" else "Ekonomi Basını" },
                publishedLabel = pubDate,
                link = link,
                scope = scope,
                sentiment = sentiment,
                matchedKeywords = matched,
                category = category
            )
        }
        return results
    }

    fun classifyDisclosureCategory(headline: String): DisclosureCategory {
        val lower = headline.lowercase(Locale("tr", "TR"))
        val dealHits = businessDealCategoryKeywords.count { lower.contains(it) }
        val spkHits = spkKapCategoryKeywords.count { lower.contains(it) }
        val profitHits = profitLossCategoryKeywords.count { lower.contains(it) }
        return when {
            dealHits > 0 && dealHits >= profitHits -> DisclosureCategory.BUSINESS_DEAL
            spkHits > 0 && (spkWarningKeywords.any { lower.contains(it) } || spkHits >= profitHits) ->
                DisclosureCategory.SPK_KAP_REPORT
            profitHits > 0 -> DisclosureCategory.PROFIT_LOSS
            spkHits > 0 -> DisclosureCategory.SPK_KAP_REPORT
            else -> DisclosureCategory.GENERAL
        }
    }

    fun classifyHeadline(headline: String): Pair<NewsSentiment, List<String>> {
        val lower = headline.lowercase(Locale("tr", "TR"))
        val posHits = positiveKeywords.filter { lower.contains(it) }
        val negHits = negativeKeywords.filter { lower.contains(it) }

        val sentiment = when {
            posHits.size > negHits.size -> NewsSentiment.POSITIVE
            negHits.size > posHits.size -> NewsSentiment.NEGATIVE
            else -> NewsSentiment.NEUTRAL
        }
        val hits = (posHits + negHits).take(3)
        return sentiment to hits
    }

    fun computeNewsSentimentScore(news: List<MarketNewsItem>): Int {
        if (news.isEmpty()) return 50
        var sum = 0.0
        for (item in news) {
            sum += when (item.sentiment) {
                NewsSentiment.POSITIVE -> 1.0
                NewsSentiment.NEUTRAL -> 0.0
                NewsSentiment.NEGATIVE -> -1.0
            }
        }
        val avg = sum / news.size.toDouble() // -1.0 .. +1.0
        return (50.0 + avg * 40.0).roundToInt().coerceIn(10, 92)
    }

    fun evaluateMacroSnapshot(
        usdTry: MacroQuote?,
        eurTry: MacroQuote?,
        goldOz: MacroQuote?,
        brentOil: MacroQuote?,
        sp500: MacroQuote?,
        vix: MacroQuote?,
        turkeyNews: List<MarketNewsItem>,
        globalNews: List<MarketNewsItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): MacroAndNewsSnapshot {
        val turkeyScore = computeNewsSentimentScore(turkeyNews)
        val globalScore = computeNewsSentimentScore(globalNews)

        var score = 50.0
        val positives = mutableListOf<String>()
        val negatives = mutableListOf<String>()

        // S&P 500 global equity risk appetite
        if (sp500 != null) {
            when {
                sp500.changePercent >= 0.4 -> {
                    score += 9.0
                    positives += "ABD S&P 500 pozitif (${fmtSignedPct(sp500.changePercent)}) — küresel risk iştahı destekleyici."
                }
                sp500.changePercent <= -0.7 -> {
                    score -= 10.0
                    negatives += "S&P 500 satıcılı (${fmtSignedPct(sp500.changePercent)}) — küresel borsalarda baskı."
                }
            }
        }

        // VIX Fear Gauge
        if (vix != null) {
            when {
                vix.price < 17.5 -> {
                    score += 8.0
                    positives += "Küresel Korku Endeksi (VIX ${String.format(Locale("tr", "TR"), "%.1f", vix.price)}) sakin — hisse senetleri için uygun zemin."
                }
                vix.price >= 24.0 || vix.changePercent >= 8.0 -> {
                    score -= 12.0
                    negatives += "VIX korku endeksi yüksek (${String.format(Locale("tr", "TR"), "%.1f", vix.price)}) — küresel oynaklık ve satış riski."
                }
            }
        }

        // USD/TRY currency stability
        if (usdTry != null) {
            when {
                usdTry.changePercent >= 1.2 -> {
                    score -= 6.0
                    negatives += "Dolar/TL hızlı yükseliyor (${fmtSignedPct(usdTry.changePercent)}) — kur oynaklığı iç piyasayı zorlayabilir (ihracatçılar hariç)."
                }
                usdTry.changePercent in -0.5..0.5 -> {
                    score += 5.0
                    positives += "Dolar/TL dengeli seyrediyor — BIST hisselerinde öngörülebilir fiyatlama."
                }
            }
        }

        // Brent oil cost/inflation impact on Turkey
        if (brentOil != null) {
            when {
                brentOil.changePercent >= 2.5 -> {
                    score -= 5.0
                    negatives += "Brent petrol sert yükselişte (${fmtSignedPct(brentOil.changePercent, 1)}) — enerji ithalatı ve havacılık maliyet baskısı."
                }
                brentOil.changePercent <= -2.0 -> {
                    score += 5.0
                    positives += "Brent petrol geri çekiliyor (${fmtSignedPct(brentOil.changePercent, 1)}) — Türkiye cari açık ve ulaşım sektörü için olumlu."
                }
            }
        }

        // News sentiment blend
        score += (turkeyScore - 50) * 0.35
        score += (globalScore - 50) * 0.25

        val trPos = turkeyNews.count { it.sentiment == NewsSentiment.POSITIVE }
        val trNeg = turkeyNews.count { it.sentiment == NewsSentiment.NEGATIVE }
        if (trPos > trNeg && trPos > 0) {
            positives += "Türkiye ekonomi haber akışı olumlu ağırlıklı ($trPos olumlu / $trNeg olumsuz başlık)."
        } else if (trNeg > trPos && trNeg > 0) {
            negatives += "Türkiye ekonomi gündeminde temkinli başlıklar öne çıkıyor ($trNeg olumsuz / $trPos olumlu)."
        }

        val glPos = globalNews.count { it.sentiment == NewsSentiment.POSITIVE }
        val glNeg = globalNews.count { it.sentiment == NewsSentiment.NEGATIVE }
        if (glPos > glNeg && glPos > 0) {
            positives += "Dünya piyasaları haber akışı risk iştahını destekliyor ($glPos olumlu başlık)."
        } else if (glNeg > glPos && glNeg > 0) {
            negatives += "Küresel haber akışında risk ve gerilim başlıkları artmış ($glNeg olumsuz başlık)."
        }

        val finalScore = score.roundToInt().coerceIn(10, 95)
        val regimeLabel = when {
            finalScore >= 65 -> "RİSK İŞTAHI YÜKSEK"
            finalScore >= 48 -> "DENGELİ / SEÇİCİ PİYASA"
            else -> "TEMKİNLİ / RİSKTEN KAÇIŞ"
        }

        return MacroAndNewsSnapshot(
            usdTry = usdTry,
            eurTry = eurTry,
            goldOz = goldOz,
            brentOil = brentOil,
            sp500 = sp500,
            vix = vix,
            turkeyNews = turkeyNews,
            globalNews = globalNews,
            macroScore = finalScore,
            turkeyNewsScore = turkeyScore,
            globalNewsScore = globalScore,
            macroRegimeLabel = regimeLabel,
            positiveFactors = positives.take(4),
            negativeFactors = negatives.take(4),
            updatedAtMillis = nowMillis
        )
    }

    fun evaluateCompanyFundamentals(
        stockInfo: BistStockInfo,
        currentPrice: Double,
        fiftyTwoWeekHigh: Double?,
        fiftyTwoWeekLow: Double?,
        trailingPe: Double?,
        priceToBook: Double?,
        marketCapTl: Double?,
        dividendYieldPct: Double?,
        profitMarginPct: Double?,
        returnOnEquityPct: Double?,
        analystTargetPrice: Double?,
        companyNews: List<MarketNewsItem>,
        macro: MacroAndNewsSnapshot?,
        nowMillis: Long = System.currentTimeMillis(),
        netIncomeTl: Double? = null,
        totalRevenueTl: Double? = null,
        revenueGrowthPct: Double? = null,
        earningsGrowthPct: Double? = null,
        ebitdaMarginPct: Double? = null,
        debtToEquity: Double? = null
    ): CompanyFundamentals {
        val pos = mutableListOf<String>()
        val neg = mutableListOf<String>()
        val trLocale = Locale("tr", "TR")

        // Ensure every company news item has an accurate disclosure category
        val categorizedNews = companyNews.map { item ->
            if (item.category == DisclosureCategory.GENERAL) {
                item.copy(category = classifyDisclosureCategory(item.title))
            } else {
                item
            }
        }

        val spkKapReports = categorizedNews.filter { it.category == DisclosureCategory.SPK_KAP_REPORT }
        val profitLossNews = categorizedNews.filter { it.category == DisclosureCategory.PROFIT_LOSS }
        val businessDealNews = categorizedNews.filter { it.category == DisclosureCategory.BUSINESS_DEAL }

        // --- A. SPK / KAP Reports & Regulatory Risk ---
        var spkScore = 54.0
        var hasSpkWarning = false
        var spkPosCount = 0
        var spkNegCount = 0
        for (item in categorizedNews) {
            val lower = item.title.lowercase(trLocale)
            if (spkWarningKeywords.any { lower.contains(it) }) {
                hasSpkWarning = true
                spkNegCount++
                spkScore -= 20.0
            } else if (spkPositiveKeywords.any { lower.contains(it) }) {
                spkPosCount++
                spkScore += 10.0
            } else if (item.category == DisclosureCategory.SPK_KAP_REPORT) {
                when (item.sentiment) {
                    NewsSentiment.POSITIVE -> {
                        spkPosCount++
                        spkScore += 7.0
                    }
                    NewsSentiment.NEGATIVE -> {
                        spkNegCount++
                        spkScore -= 11.0
                    }
                    NewsSentiment.NEUTRAL -> Unit
                }
            }
        }
        val spkScoreInt = spkScore.roundToInt().coerceIn(8, 95)
        val spkStatusLabel = when {
            hasSpkWarning -> "SPK/VBTS Tedbir / Ceza Uyarısı"
            spkNegCount > spkPosCount -> "SPK/KAP Olumsuz Bildirim ($spkNegCount)"
            spkPosCount > 0 -> "SPK/KAP Pozitif ($spkPosCount bildirim)"
            spkKapReports.isNotEmpty() -> "SPK/KAP Olağan (${spkKapReports.size})"
            else -> "SPK/KAP Temiz"
        }
        if (hasSpkWarning) {
            neg += "SPK / VBTS tedbir, kısıtlama veya ceza bildirimi tespit edildi — yüksek oynaklık ve kısıt riski."
        } else if (spkPosCount > 0) {
            pos += "SPK / KAP bildirimleri şirket lehine pozitif akış gösteriyor ($spkPosCount olumlu karar)."
        }

        // --- B. Profit / Loss Financial Statement & KAP Bilanço Health ---
        var finScore = 50.0
        var isNetLossCompany = false
        var hasFinancialMetrics = false

        if (netIncomeTl != null) {
            hasFinancialMetrics = true
            if (netIncomeTl > 0.0) {
                finScore += 12.0
                pos += "Şirket net kâr üretiyor (Net Kâr ${fmtCompactTl(netIncomeTl)})."
            } else if (netIncomeTl < 0.0) {
                isNetLossCompany = true
                finScore -= 18.0
                neg += "Şirket finansal tabloda net zarar açıklamış (${fmtSignedCompactTl(netIncomeTl)})."
            }
        }

        if (profitMarginPct != null) {
            hasFinancialMetrics = true
            when {
                profitMarginPct >= 15.0 -> {
                    finScore += 10.0
                    pos += "Güçlü net kâr marjı (${fmtSignedPct(profitMarginPct, 1, false)})."
                }
                profitMarginPct >= 5.0 -> finScore += 4.0
                profitMarginPct < 0.0 -> {
                    isNetLossCompany = true
                    finScore -= 14.0
                    neg += "Negatif net kâr marjı (${fmtSignedPct(profitMarginPct, 1)}) — kârlılık baskı altında."
                }
            }
        }

        if (earningsGrowthPct != null) {
            hasFinancialMetrics = true
            when {
                earningsGrowthPct >= 20.0 -> {
                    finScore += 10.0
                    pos += "Kâr büyümesi ivmeli (${fmtSignedPct(earningsGrowthPct, 0)})."
                }
                earningsGrowthPct <= -15.0 -> {
                    finScore -= 10.0
                    neg += "Kâr büyümesinde daralma (${fmtSignedPct(earningsGrowthPct, 0)})."
                }
            }
        }

        if (revenueGrowthPct != null) {
            hasFinancialMetrics = true
            when {
                revenueGrowthPct >= 25.0 -> {
                    finScore += 7.0
                    pos += "Hasılat büyümesi güçlü (${fmtSignedPct(revenueGrowthPct, 0)})."
                }
                revenueGrowthPct <= -10.0 -> {
                    finScore -= 7.0
                    neg += "Satış/hasılat tarafında gerileme (${fmtSignedPct(revenueGrowthPct, 0)})."
                }
            }
        }

        if (ebitdaMarginPct != null) {
            hasFinancialMetrics = true
            if (ebitdaMarginPct >= 22.0) finScore += 6.0
            else if (ebitdaMarginPct < 5.0) finScore -= 6.0
        }

        if (debtToEquity != null && debtToEquity >= 0.0) {
            hasFinancialMetrics = true
            when {
                debtToEquity <= 60.0 -> finScore += 5.0
                debtToEquity >= 180.0 -> {
                    finScore -= 9.0
                    neg += "Yüksek borçluluk oranı (Borç/Özkaynak %${debtToEquity.roundToInt()})."
                }
            }
        }

        if (trailingPe != null && trailingPe < 0.0) {
            hasFinancialMetrics = true
            isNetLossCompany = true
            finScore -= 10.0
            neg += "Şirket son 12 ayda net zarar üretmiş (negatif F/K)."
        }

        if (returnOnEquityPct != null) {
            hasFinancialMetrics = true
            when {
                returnOnEquityPct >= 25.0 -> {
                    finScore += 8.0
                    pos += "Güçlü özsermaye kârlılığı (ROE %${returnOnEquityPct.roundToInt()})."
                }
                returnOnEquityPct < 5.0 -> {
                    finScore -= 7.0
                    neg += "Zayıf özsermaye kârlılığı (ROE %${returnOnEquityPct.roundToInt()})."
                }
            }
        }

        // Correlate KAP / Bilanço profit-loss headlines
        var posProfitNews = 0
        var negProfitNews = 0
        for (item in profitLossNews) {
            when (item.sentiment) {
                NewsSentiment.POSITIVE -> {
                    posProfitNews++
                    finScore += 7.0
                }
                NewsSentiment.NEGATIVE -> {
                    negProfitNews++
                    finScore -= 10.0
                    val lower = item.title.lowercase(trLocale)
                    if (lower.contains("net zarar") || lower.contains("zarar açıkl") || lower.contains("zarara geç")) {
                        isNetLossCompany = true
                    }
                }
                NewsSentiment.NEUTRAL -> Unit
            }
        }
        if (posProfitNews > negProfitNews && posProfitNews > 0) {
            pos += "Güncel bilanço/kâr haberleri pozitif ($posProfitNews olumlu kâr bildirimi)."
        } else if (negProfitNews > posProfitNews && negProfitNews > 0) {
            neg += "Bilanço haberlerinde zarar veya kâr düşüşü vurgusu var ($negProfitNews olumsuz başlık)."
        }

        val financialHealthScore = finScore.roundToInt().coerceIn(8, 96)
        val profitLossStatusLabel = when {
            isNetLossCompany -> "Net Zarar / Zayıf Bilanço"
            financialHealthScore >= 68 -> "Güçlü Kârlı Bilanço"
            financialHealthScore >= 54 && (hasFinancialMetrics || posProfitNews > 0) -> "Kârlı / Dengeli Bilanço"
            financialHealthScore < 44 -> "Kârlılık Baskı Altında"
            else -> "Bilanço Nötr"
        }

        // --- C. Business Deals, Tenders, Contracts & Orders (İş Anlaşmaları) ---
        var dealScore = 50.0
        var posDeals = 0
        var negDeals = 0
        for (item in businessDealNews) {
            when (item.sentiment) {
                NewsSentiment.POSITIVE -> {
                    posDeals++
                    dealScore += 12.0
                }
                NewsSentiment.NEGATIVE -> {
                    negDeals++
                    dealScore -= 14.0
                }
                NewsSentiment.NEUTRAL -> {
                    posDeals++
                    dealScore += 5.0
                }
            }
        }
        val businessDealsScore = dealScore.roundToInt().coerceIn(10, 96)
        val businessDealsSummary = when {
            negDeals > posDeals && negDeals > 0 -> "Sözleşme / İhale İptali ($negDeals)"
            posDeals >= 2 -> "$posDeals Yeni İş Anlaşması / İhale"
            posDeals == 1 -> "Yeni İş Anlaşması / Sözleşme"
            else -> "Güncel iş anlaşması bildirimi yok"
        }
        if (posDeals > negDeals && posDeals > 0) {
            pos += "Aktif yeni iş anlaşması / ihale / sözleşme akışı ($posDeals bildirim) ciroyu destekliyor."
        } else if (negDeals > 0) {
            neg += "Sözleşme veya ihale iptaline dair olumsuz bildirim bulunuyor ($negDeals)."
        }

        // --- D. Valuation, 52-Week Position & Sector-Macro Synergy ---
        var valuationScore = 52.0
        val position52w = if (fiftyTwoWeekHigh != null && fiftyTwoWeekLow != null && fiftyTwoWeekHigh > fiftyTwoWeekLow) {
            (((currentPrice - fiftyTwoWeekLow) / (fiftyTwoWeekHigh - fiftyTwoWeekLow)) * 100.0).coerceIn(0.0, 100.0)
        } else {
            null
        }
        val distFromHigh = if (fiftyTwoWeekHigh != null && fiftyTwoWeekHigh > 0.0) {
            ((currentPrice - fiftyTwoWeekHigh) / fiftyTwoWeekHigh) * 100.0
        } else {
            null
        }

        if (position52w != null) {
            when {
                position52w in 28.0..72.0 -> {
                    valuationScore += 10.0
                    pos += "52 haftalık bandın dengeli bölgesinde (%${position52w.roundToInt()}) — yükseliş alanı mevcut."
                }
                position52w < 28.0 -> {
                    valuationScore += 5.0
                    pos += "52 haftalık dip bölgesine yakın (%${position52w.roundToInt()}) — iskontolu taban potansiyeli."
                }
                position52w >= 93.0 -> {
                    valuationScore -= 9.0
                    neg += "52 haftalık zirve sınırında (%${position52w.roundToInt()}) — yeni girişlerde kâr realizasyonu riski."
                }
            }
        }

        if (trailingPe != null && trailingPe > 0.0) {
            when {
                trailingPe <= 12.0 -> {
                    valuationScore += 10.0
                    pos += "Cazip F/K çarpanı (${String.format(trLocale, "%.1f", trailingPe)}x) — kazanca göre makul değerleme."
                }
                trailingPe >= 35.0 -> {
                    valuationScore -= 9.0
                    neg += "Yüksek F/K çarpanı (${String.format(trLocale, "%.1f", trailingPe)}x) — büyüme beklentisi yüksek fiyatlanmış."
                }
            }
        }

        if (priceToBook != null && priceToBook > 0.0) {
            when {
                priceToBook <= 1.8 -> {
                    valuationScore += 6.0
                    pos += "Düşük PD/DD (${String.format(trLocale, "%.2f", priceToBook)}x) — defter değerine yakın fiyatlama."
                }
                priceToBook >= 6.5 -> {
                    valuationScore -= 5.0
                    neg += "Yüksek PD/DD (${String.format(trLocale, "%.2f", priceToBook)}x) — primli değerleme."
                }
            }
        }

        if (analystTargetPrice != null && analystTargetPrice > 0.0 && currentPrice > 0.0) {
            val upside = ((analystTargetPrice - currentPrice) / currentPrice) * 100.0
            if (upside >= 18.0) {
                valuationScore += 8.0
                pos += "Analist ortalama hedef fiyatı (${fmtSignedPct(upside, 0)} potansiyel) güncel fiyatın üzerinde."
            } else if (upside <= -5.0) {
                valuationScore -= 7.0
                neg += "Hisse analist konsensüs hedef fiyatının üzerinde işlem görüyor."
            }
        }

        if (stockInfo.bistTier == "BIST 30") {
            valuationScore += 5.0
            pos += "BIST 30 kurumsal likidite katmanında — derin tahta ve yabancı ilgisine açık."
        }

        if (macro != null) {
            val usdChange = macro.usdTry?.changePercent ?: 0.0
            val brentChange = macro.brentOil?.changePercent ?: 0.0
            val goldChange = macro.goldOz?.changePercent ?: 0.0
            val vixVal = macro.vix?.price ?: 18.0

            if (stockInfo.isExporter && usdChange >= 0.4) {
                valuationScore += 6.0
                pos += "İhracatçı/döviz gelirli şirket profili kur artışından pozitif destek buluyor."
            }
            if (stockInfo.sector == BistSector.MADEN && goldChange >= 0.6) {
                valuationScore += 7.0
                pos += "Ons Altın yükselişi (${fmtSignedPct(goldChange, 1)}) madencilik gelirlerini destekliyor."
            } else if (stockInfo.sector == BistSector.MADEN && goldChange <= -1.0) {
                valuationScore -= 6.0
                neg += "Ons Altın düşüşü madencilik marjları üzerinde kısa vadeli baskı yaratabilir."
            }
            if (stockInfo.sector == BistSector.ULASIM && brentChange >= 2.0) {
                valuationScore -= 7.0
                neg += "Brent petrol yükselişi havacılık/ulaşım yakıt maliyetlerini artırıyor."
            } else if (stockInfo.sector == BistSector.ULASIM && brentChange <= -1.5) {
                valuationScore += 6.0
                pos += "Petrol fiyatlarındaki düşüş ulaşım/havacılık kâr marjlarını destekliyor."
            }
            if (stockInfo.symbol == "TUPRS" && brentChange >= 1.5) {
                valuationScore += 5.0
                pos += "Enerji/rafineri marjları yüksek petrol ortamından olumlu etkilenebilir."
            }
            if (stockInfo.sector == BistSector.BANKA && vixVal >= 23.0) {
                valuationScore -= 5.0
                neg += "Küresel riskten kaçış (VIX yüksek) bankacılık hisselerinde yabancı satış riski yaratabilir."
            }
        }

        val companyNewsScore = computeNewsSentimentScore(categorizedNews)
        val posNews = categorizedNews.count { it.sentiment == NewsSentiment.POSITIVE }
        val negNews = categorizedNews.count { it.sentiment == NewsSentiment.NEGATIVE }
        if (categorizedNews.isNotEmpty()) {
            if (posNews > negNews) {
                pos += "Şirkete özel canlı haber akışı olumlu ($posNews olumlu başlık)."
            } else if (negNews > posNews) {
                neg += "Şirkete özel haberlerde olumsuz/riskli başlıklar öne çıkıyor ($negNews olumsuz)."
            }
        }

        // Blend all 4 fundamental sub-scores into composite fundamentalScore
        val valuationScoreInt = valuationScore.roundToInt().coerceIn(10, 96)
        var compositeFundamental =
            financialHealthScore * 0.34 +
                spkScoreInt * 0.22 +
                businessDealsScore * 0.20 +
                valuationScoreInt * 0.16 +
                companyNewsScore * 0.08
        if (hasSpkWarning) compositeFundamental = minOf(compositeFundamental, 38.0)
        if (isNetLossCompany && businessDealsScore < 65) compositeFundamental -= 6.0

        return CompanyFundamentals(
            symbol = stockInfo.symbol,
            companyName = stockInfo.name,
            sector = stockInfo.sector,
            bistTier = stockInfo.bistTier,
            isExporter = stockInfo.isExporter,
            fiftyTwoWeekHigh = fiftyTwoWeekHigh,
            fiftyTwoWeekLow = fiftyTwoWeekLow,
            fiftyTwoWeekPositionPct = position52w,
            distanceFrom52wHighPct = distFromHigh,
            trailingPe = trailingPe,
            priceToBook = priceToBook,
            marketCapTl = marketCapTl,
            dividendYieldPct = dividendYieldPct,
            profitMarginPct = profitMarginPct,
            returnOnEquityPct = returnOnEquityPct,
            analystTargetPrice = analystTargetPrice,
            netIncomeTl = netIncomeTl,
            totalRevenueTl = totalRevenueTl,
            revenueGrowthPct = revenueGrowthPct,
            earningsGrowthPct = earningsGrowthPct,
            ebitdaMarginPct = ebitdaMarginPct,
            debtToEquity = debtToEquity,
            spkKapScore = spkScoreInt,
            spkStatusLabel = spkStatusLabel,
            hasSpkWarning = hasSpkWarning,
            financialHealthScore = financialHealthScore,
            profitLossStatusLabel = profitLossStatusLabel,
            isNetLossCompany = isNetLossCompany,
            businessDealsScore = businessDealsScore,
            businessDealsSummary = businessDealsSummary,
            spkKapReports = spkKapReports,
            businessDealNews = businessDealNews,
            companyNews = categorizedNews,
            companyNewsScore = companyNewsScore,
            fundamentalScore = compositeFundamental.roundToInt().coerceIn(8, 96),
            positiveConditions = pos.distinct().take(6),
            negativeConditions = neg.distinct().take(6),
            updatedAtMillis = nowMillis
        )
    }

    private fun fmtSignedPct(value: Double, decimals: Int = 2, includePlus: Boolean = true): String {
        val cleaned = if (abs(value) < 0.005) 0.0 else value
        val sign = when {
            cleaned < 0.0 -> "-"
            includePlus && cleaned > 0.0 -> "+"
            else -> ""
        }
        val pattern = if (decimals == 0) "%.0f" else "%.${decimals}f"
        return "$sign%${String.format(Locale("tr", "TR"), pattern, abs(cleaned))}"
    }

    private fun fmtCompactTl(amount: Double): String {
        val absVal = abs(amount)
        val tr = Locale("tr", "TR")
        return when {
            absVal >= 1_000_000_000.0 -> String.format(tr, "%.2f Mr ₺", absVal / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(tr, "%.1f Mn ₺", absVal / 1_000_000.0)
            absVal >= 1_000.0 -> String.format(tr, "%.0f B ₺", absVal / 1_000.0)
            else -> String.format(tr, "%.0f ₺", absVal)
        }
    }

    private fun fmtSignedCompactTl(amount: Double): String {
        val prefix = when {
            amount > 0.0 -> "+"
            amount < 0.0 -> "-"
            else -> ""
        }
        return "$prefix${fmtCompactTl(amount)}"
    }

    private fun cleanXmlText(raw: String): String {
        return raw
            .replace("<![CDATA[", "")
            .replace("]]>", "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("<[^>]+>"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun formatRssDateShort(pubDate: String): String {
        val parts = pubDate.split(" ")
        return if (parts.size >= 5) {
            val hm = parts[4].take(5)
            "${parts[1]} ${parts[2]} $hm"
        } else {
            pubDate.take(16)
        }
    }
}
