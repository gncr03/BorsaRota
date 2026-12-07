package com.example.data

import com.example.model.BistSector
import com.example.model.BistStockInfo
import com.example.model.CompanyFundamentals
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MacroQuote
import com.example.model.MarketNewsItem
import com.example.model.NewsScope
import com.example.model.NewsSentiment
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Real-time financial RSS parser, Turkish/English news sentiment classifier,
 * Turkey & World macro regime evaluator, and company fundamental profiler.
 */
object MarketNewsEngine {

    private val positiveKeywords = listOf(
        "rekor", "kâr art", "kar art", "net kâr", "net kar", "temettü", "bedelsiz",
        "ihale kazan", "yeni iş ilişkisi", "sözleşme imzala", "anlaşma imzala",
        "geri alım", "hedef fiyat yüksel", "tavsiye yüksel", "al tavsiyesi",
        "not artırım", "görünüm pozitif", "faiz indirim", "büyüme", "ihracat art",
        "yatırım teşvik", "kapasite art", "beklenti üstü", "beklentiyi aştı",
        "güçlü bilanço", "yükseliş", "ralli", "toparlanma", "yabancı giriş",
        "sermaye giriş", "rezerv art", "enflasyon düştü", "enflasyon gerile",
        "kazanç", "artış", "destek paketi", "teşvik", "iş birliği", "sipariş aldı",
        "upgrade", "outperform", "beat", "record profit", "dividend", "rate cut",
        "rally", "surge", "growth", "expansion", "contract win", "buyback"
    )

    private val negativeKeywords = listOf(
        "zarar açıkl", "net zarar", "kâr düş", "kar düş", "ceza kes", "idari para cezası",
        "soruşturma", "dava aç", "faiz art", "enflasyon sürpriz", "enflasyon yüksel",
        "savaş", "çatışma", "jeopolitik gerilim", "saldırı", "ambargo", "yaptırım",
        "resesyon", "durgunluk", "kriz", "not indirim", "görünüm negatif",
        "bedelli sermaye", "borç yükü", "temerrüt", "iflas", "grev", "üretim dur",
        "satış baskı", "sert düşüş", "çöküş", "kayıp", "gerileme", "daralma",
        "yabancı çıkış", "hedef fiyat düş", "sat tavsiyesi", "vergi art",
        "downgrade", "underperform", "miss", "loss", "lawsuit", "fine", "war",
        "conflict", "recession", "rate hike", "inflation shock", "sell-off", "plunge"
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
            results += MarketNewsItem(
                title = cleanedTitle,
                source = rawSource.ifBlank { if (scope == NewsScope.GLOBAL) "Dünya Basını" else "Ekonomi Basını" },
                publishedLabel = pubDate,
                link = link,
                scope = scope,
                sentiment = sentiment,
                matchedKeywords = matched
            )
        }
        return results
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
                    positives += "ABD S&P 500 pozitif (%${String.format(Locale("tr", "TR"), "+.2f", sp500.changePercent)}) — küresel risk iştahı destekleyici."
                }
                sp500.changePercent <= -0.7 -> {
                    score -= 10.0
                    negatives += "S&P 500 satıcılı (%${String.format(Locale("tr", "TR"), "%.2f", sp500.changePercent)}) — küresel borsalarda baskı."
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
                    negatives += "Dolar/TL hızlı yükseliyor (%+${String.format(Locale("tr", "TR"), "%.2f", usdTry.changePercent)}) — kur oynaklığı iç piyasayı zorlayabilir (ihracatçılar hariç)."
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
                    negatives += "Brent petrol sert yükselişte (%+${String.format(Locale("tr", "TR"), "%.1f", brentOil.changePercent)}) — enerji ithalatı ve havacılık maliyet baskısı."
                }
                brentOil.changePercent <= -2.0 -> {
                    score += 5.0
                    positives += "Brent petrol geri çekiliyor (%${String.format(Locale("tr", "TR"), "%.1f", brentOil.changePercent)}) — Türkiye cari açık ve ulaşım sektörü için olumlu."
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
        nowMillis: Long = System.currentTimeMillis()
    ): CompanyFundamentals {
        val pos = mutableListOf<String>()
        val neg = mutableListOf<String>()
        var fScore = 52.0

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

        // 1. 52-week structural value vs blow-off top guard
        if (position52w != null) {
            when {
                position52w in 28.0..72.0 -> {
                    fScore += 10.0
                    pos += "52 haftalık bandın dengeli bölgesinde (%${position52w.roundToInt()}) — yükseliş alanı mevcut."
                }
                position52w < 28.0 -> {
                    fScore += 5.0
                    pos += "52 haftalık dip bölgesine yakın (%${position52w.roundToInt()}) — iskontolu taban potansiyeli."
                }
                position52w >= 93.0 -> {
                    fScore -= 8.0
                    neg += "52 haftalık zirve sınırında (%${position52w.roundToInt()}) — yeni girişlerde kâr realizasyonu riski."
                }
            }
        }

        // 2. Valuation multiples (when available from Yahoo quoteSummary)
        if (trailingPe != null && trailingPe > 0.0) {
            when {
                trailingPe <= 12.0 -> {
                    fScore += 10.0
                    pos += "Cazip F/K çarpanı (${String.format(Locale("tr", "TR"), "%.1f", trailingPe)}x) — kazanca göre makul değerleme."
                }
                trailingPe >= 35.0 -> {
                    fScore -= 9.0
                    neg += "Yüksek F/K çarpanı (${String.format(Locale("tr", "TR"), "%.1f", trailingPe)}x) — büyüme beklentisi yüksek fiyatlanmış."
                }
            }
        } else if (trailingPe != null && trailingPe < 0.0) {
            fScore -= 12.0
            neg += "Şirket son 12 ayda net zarar üretmiş (negatif F/K)."
        }

        if (priceToBook != null && priceToBook > 0.0) {
            when {
                priceToBook <= 1.8 -> {
                    fScore += 6.0
                    pos += "Düşük PD/DD (${String.format(Locale("tr", "TR"), "%.2f", priceToBook)}x) — defter değerine yakın fiyatlama."
                }
                priceToBook >= 6.5 -> {
                    fScore -= 5.0
                    neg += "Yüksek PD/DD (${String.format(Locale("tr", "TR"), "%.2f", priceToBook)}x) — primli değerleme."
                }
            }
        }

        if (returnOnEquityPct != null) {
            when {
                returnOnEquityPct >= 25.0 -> {
                    fScore += 7.0
                    pos += "Güçlü özsermaye kârlılığı (ROE %${returnOnEquityPct.roundToInt()})."
                }
                returnOnEquityPct < 5.0 -> {
                    fScore -= 6.0
                    neg += "Zayıf özsermaye kârlılığı (ROE %${returnOnEquityPct.roundToInt()})."
                }
            }
        }

        if (analystTargetPrice != null && analystTargetPrice > 0.0 && currentPrice > 0.0) {
            val upside = ((analystTargetPrice - currentPrice) / currentPrice) * 100.0
            if (upside >= 18.0) {
                fScore += 8.0
                pos += "Analist ortalama hedef fiyatı (%+${upside.roundToInt()} potansiyel) güncel fiyatın üzerinde."
            } else if (upside <= -5.0) {
                fScore -= 6.0
                neg += "Hisse analist konsensüs hedef fiyatının üzerinde işlem görüyor."
            }
        }

        // 3. BIST Tier & Liquidity Quality
        if (stockInfo.bistTier == "BIST 30") {
            fScore += 5.0
            pos += "BIST 30 kurumsal likidite katmanında — derin tahta ve yabancı ilgisine açık."
        }

        // 4. Sector-Macro Synergy (real Turkey & Global macro interaction)
        if (macro != null) {
            val usdChange = macro.usdTry?.changePercent ?: 0.0
            val brentChange = macro.brentOil?.changePercent ?: 0.0
            val goldChange = macro.goldOz?.changePercent ?: 0.0
            val vixVal = macro.vix?.price ?: 18.0

            if (stockInfo.isExporter && usdChange >= 0.4) {
                fScore += 6.0
                pos += "İhracatçı/döviz gelirli şirket profili kur artışından pozitif destek buluyor."
            }
            if (stockInfo.sector == BistSector.MADEN && goldChange >= 0.6) {
                fScore += 7.0
                pos += "Ons Altın yükselişi (%+${String.format(Locale("tr", "TR"), "%.1f", goldChange)}) madencilik gelirlerini destekliyor."
            } else if (stockInfo.sector == BistSector.MADEN && goldChange <= -1.0) {
                fScore -= 6.0
                neg += "Ons Altın düşüşü madencilik marjları üzerinde kısa vadeli baskı yaratabilir."
            }
            if (stockInfo.sector == BistSector.ULASIM && brentChange >= 2.0) {
                fScore -= 7.0
                neg += "Brent petrol yükselişi havacılık/ulaşım yakıt maliyetlerini artırıyor."
            } else if (stockInfo.sector == BistSector.ULASIM && brentChange <= -1.5) {
                fScore += 6.0
                pos += "Petrol fiyatlarındaki düşüş ulaşım/havacılık kâr marjlarını destekliyor."
            }
            if (stockInfo.symbol == "TUPRS" && brentChange >= 1.5) {
                fScore += 5.0
                pos += "Enerji/rafineri marjları yüksek petrol ortamından olumlu etkilenebilir."
            }
            if (stockInfo.sector == BistSector.BANKA && vixVal >= 23.0) {
                fScore -= 5.0
                neg += "Küresel riskten kaçış (VIX yüksek) bankacılık hisselerinde yabancı satış riski yaratabilir."
            }
        }

        // 5. Company-Specific News Sentiment
        val companyNewsScore = computeNewsSentimentScore(companyNews)
        val posNews = companyNews.count { it.sentiment == NewsSentiment.POSITIVE }
        val negNews = companyNews.count { it.sentiment == NewsSentiment.NEGATIVE }
        if (companyNews.isNotEmpty()) {
            fScore += (companyNewsScore - 50) * 0.30
            if (posNews > negNews) {
                pos += "Şirkete özel canlı haber akışı olumlu ($posNews olumlu başlık)."
            } else if (negNews > posNews) {
                neg += "Şirkete özel haberlerde olumsuz/riskli başlıklar öne çıkıyor ($negNews olumsuz)."
            }
        }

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
            companyNews = companyNews,
            companyNewsScore = companyNewsScore,
            fundamentalScore = fScore.roundToInt().coerceIn(10, 96),
            positiveConditions = pos.take(5),
            negativeConditions = neg.take(5),
            updatedAtMillis = nowMillis
        )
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
        // Typical RSS date: "Mon, 07 Dec 2026 08:30:00 GMT" -> "07 Dec 08:30"
        val parts = pubDate.split(" ")
        return if (parts.size >= 5) {
            val hm = parts[4].take(5)
            "${parts[1]} ${parts[2]} $hm"
        } else {
            pubDate.take(16)
        }
    }
}
