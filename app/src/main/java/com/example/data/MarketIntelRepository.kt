package com.example.data

import com.example.model.CompanyFundamentals
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MacroQuote
import com.example.model.MarketNewsItem
import com.example.model.NewsScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class MarketIntelRepository(
    private val primaryApi: YahooFinanceApi = YahooFinanceClient.primaryApi,
    private val fallbackApi: YahooFinanceApi = YahooFinanceClient.fallbackApi,
    private val httpClient: OkHttpClient = YahooFinanceClient.okHttpClient
) {
    private val macroCacheTtlMillis = 3 * 60 * 1000L
    private val companyCacheTtlMillis = 5 * 60 * 1000L

    @Volatile
    private var cachedMacro: MacroAndNewsSnapshot? = null

    private val companyCache = ConcurrentHashMap<String, CompanyFundamentals>()

    suspend fun fetchMacroAndNews(forceRefresh: Boolean = false): Result<MacroAndNewsSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                if (!forceRefresh) {
                    cachedMacro?.let { existing ->
                        if (now - existing.updatedAtMillis <= macroCacheTtlMillis) {
                            return@runCatching existing
                        }
                    }
                }

                val snapshot = coroutineScope {
                    val usdDef = async { fetchMacroQuote("USDTRY=X", "Dolar/TL", unitSuffix = " ₺") }
                    val eurDef = async { fetchMacroQuote("EURTRY=X", "Euro/TL", unitSuffix = " ₺") }
                    val goldDef = async { fetchMacroQuote("GC=F", "Ons Altın", unitSuffix = " $") }
                    val brentDef = async { fetchMacroQuote("BZ=F", "Brent Petrol", unitSuffix = " $") }
                    val spDef = async { fetchMacroQuote("^GSPC", "S&P 500") }
                    val vixDef = async { fetchMacroQuote("^VIX", "VIX Korku", isRiskGauge = true) }

                    val trNewsDef = async {
                        fetchGoogleNewsRss(
                            query = "Borsa İstanbul OR BIST 100 OR TCMB OR Türkiye ekonomi",
                            scope = NewsScope.TURKEY,
                            limit = 8
                        )
                    }
                    val globalNewsDef = async {
                        fetchGoogleNewsRss(
                            query = "Fed faiz OR dünya piyasaları OR brent petrol OR ons altın OR küresel ekonomi",
                            scope = NewsScope.GLOBAL,
                            limit = 8
                        )
                    }

                    MarketNewsEngine.evaluateMacroSnapshot(
                        usdTry = usdDef.await(),
                        eurTry = eurDef.await(),
                        goldOz = goldDef.await(),
                        brentOil = brentDef.await(),
                        sp500 = spDef.await(),
                        vix = vixDef.await(),
                        turkeyNews = trNewsDef.await(),
                        globalNews = globalNewsDef.await(),
                        nowMillis = now
                    )
                }

                cachedMacro = snapshot
                snapshot
            }
        }

    suspend fun fetchCompanyFundamentals(
        rawSymbol: String,
        currentPrice: Double,
        macro: MacroAndNewsSnapshot?,
        forceRefresh: Boolean = false
    ): Result<CompanyFundamentals> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanSymbol = BistStockCatalog.normalizeSymbol(rawSymbol)
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                companyCache[cleanSymbol]?.let { existing ->
                    if (now - existing.updatedAtMillis <= companyCacheTtlMillis) {
                        return@runCatching existing
                    }
                }
            }

            val yahooTicker = BistStockCatalog.toYahooTicker(cleanSymbol)
            val baseInfo = BistStockCatalog.findOrCreate(cleanSymbol)

            val fundamentals = coroutineScope {
                val chartDef = async {
                    runCatching { fetchChartSafe(yahooTicker, "1y", "1wk") }.getOrNull()
                }
                val summaryDef = async {
                    runCatching { fetchQuoteSummaryOptional(yahooTicker) }.getOrNull()
                }
                val trNewsDef = async {
                    val shortName = baseInfo.name.split(" ").take(2).joinToString(" ")
                    fetchGoogleNewsRss(
                        query = "$cleanSymbol hisse OR \"$shortName\" borsa",
                        scope = NewsScope.COMPANY,
                        limit = 6
                    )
                }
                val yahooNewsDef = async {
                    fetchYahooCompanyNews(yahooTicker)
                }

                val chartRes = chartDef.await()?.chart?.result?.firstOrNull()
                val meta = chartRes?.meta
                val quote = chartRes?.indicators?.quote?.firstOrNull()
                val highs = quote?.high.orEmpty().filterNotNull().filter { it > 0.0 }
                val lows = quote?.low.orEmpty().filterNotNull().filter { it > 0.0 }

                val high52w = meta?.fiftyTwoWeekHigh?.takeIf { it > 0.0 } ?: highs.maxOrNull()
                val low52w = meta?.fiftyTwoWeekLow?.takeIf { it > 0.0 } ?: lows.minOrNull()
                val effectivePrice = (meta?.regularMarketPrice ?: currentPrice).takeIf { it > 0.0 } ?: currentPrice

                val stockInfo = BistStockCatalog.findOrCreate(
                    cleanSymbol,
                    meta?.longName ?: meta?.shortName
                )
                val summary = summaryDef.await()

                val mergedNews = (trNewsDef.await() + yahooNewsDef.await())
                    .distinctBy { it.title.lowercase(Locale("tr", "TR")).take(45) }
                    .take(8)

                MarketNewsEngine.evaluateCompanyFundamentals(
                    stockInfo = stockInfo,
                    currentPrice = effectivePrice,
                    fiftyTwoWeekHigh = high52w,
                    fiftyTwoWeekLow = low52w,
                    trailingPe = summary?.trailingPe,
                    priceToBook = summary?.priceToBook,
                    marketCapTl = summary?.marketCapTl,
                    dividendYieldPct = summary?.dividendYieldPct,
                    profitMarginPct = summary?.profitMarginPct,
                    returnOnEquityPct = summary?.returnOnEquityPct,
                    analystTargetPrice = summary?.analystTargetPrice,
                    companyNews = mergedNews,
                    macro = macro,
                    nowMillis = now
                )
            }

            companyCache[cleanSymbol] = fundamentals
            fundamentals
        }
    }

    private suspend fun fetchMacroQuote(
        ticker: String,
        label: String,
        unitSuffix: String = "",
        isRiskGauge: Boolean = false
    ): MacroQuote? {
        return runCatching {
            val response = fetchChartSafe(ticker, "5d", "1d")
            val result = response.chart?.result?.firstOrNull() ?: return null
            val meta = result.meta
            val closes = result.indicators?.quote?.firstOrNull()?.close.orEmpty().filterNotNull().filter { it > 0.0 }
            val price = meta?.regularMarketPrice ?: closes.lastOrNull() ?: return null
            val prev = meta?.previousClose
                ?: meta?.chartPreviousClose
                ?: closes.getOrNull(closes.size - 2)
                ?: price
            val pct = if (prev > 0.0) ((price - prev) / prev) * 100.0 else 0.0
            MacroQuote(
                symbol = ticker,
                label = label,
                price = TechnicalAnalysisEngine.roundPrice(price),
                changePercent = pct,
                unitSuffix = unitSuffix,
                isRiskGauge = isRiskGauge
            )
        }.getOrNull()
    }

    private suspend fun fetchChartSafe(ticker: String, range: String, interval: String): YahooChartResponse {
        return try {
            primaryApi.getChart(ticker, range, interval)
        } catch (_: Exception) {
            fallbackApi.getChart(ticker, range, interval)
        }
    }

    private fun fetchGoogleNewsRss(
        query: String,
        scope: NewsScope,
        limit: Int
    ): List<MarketNewsItem> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://news.google.com/rss/search?q=$encoded&hl=tr&gl=TR&ceid=TR:tr"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                MarketNewsEngine.parseRssFeed(body, scope = scope, limit = limit)
            }
        }.getOrElse { emptyList() }
    }

    private suspend fun fetchYahooCompanyNews(yahooTicker: String): List<MarketNewsItem> {
        return runCatching {
            val resp = try {
                primaryApi.searchNews(yahooTicker, quotesCount = 1, newsCount = 5)
            } catch (_: Exception) {
                fallbackApi.searchNews(yahooTicker, quotesCount = 1, newsCount = 5)
            }
            val sdf = SimpleDateFormat("dd MMM HH:mm", Locale("tr", "TR"))
            resp.news.orEmpty().mapNotNull { item ->
                val title = item.title?.trim().orEmpty()
                if (title.length < 8) return@mapNotNull null
                val (sentiment, hits) = MarketNewsEngine.classifyHeadline(title)
                val pub = item.providerPublishTime?.let { sdf.format(Date(it * 1000L)) } ?: ""
                MarketNewsItem(
                    title = title,
                    source = item.publisher ?: "Yahoo Finance",
                    publishedLabel = pub,
                    link = item.link.orEmpty(),
                    scope = NewsScope.COMPANY,
                    sentiment = sentiment,
                    matchedKeywords = hits
                )
            }
        }.getOrElse { emptyList() }
    }

    private data class OptionalSummaryMetrics(
        val trailingPe: Double?,
        val priceToBook: Double?,
        val marketCapTl: Double?,
        val dividendYieldPct: Double?,
        val profitMarginPct: Double?,
        val returnOnEquityPct: Double?,
        val analystTargetPrice: Double?
    )

    private fun fetchQuoteSummaryOptional(yahooTicker: String): OptionalSummaryMetrics? {
        val url = "https://query1.finance.yahoo.com/v10/finance/quoteSummary/$yahooTicker?modules=summaryDetail,defaultKeyStatistics,financialData"
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val text = resp.body?.string().orEmpty()
            if (text.isBlank()) return null
            val root = JSONObject(text)
            val resultArr = root.optJSONObject("quoteSummary")?.optJSONArray("result") ?: return null
            if (resultArr.length() == 0) return null
            val obj = resultArr.getJSONObject(0)
            val summaryDetail = obj.optJSONObject("summaryDetail")
            val keyStats = obj.optJSONObject("defaultKeyStatistics")
            val finData = obj.optJSONObject("financialData")

            return OptionalSummaryMetrics(
                trailingPe = summaryDetail.optRawDouble("trailingPE") ?: keyStats.optRawDouble("forwardPE"),
                priceToBook = keyStats.optRawDouble("priceToBook"),
                marketCapTl = summaryDetail.optRawDouble("marketCap"),
                dividendYieldPct = summaryDetail.optRawDouble("dividendYield")?.let { it * 100.0 },
                profitMarginPct = finData.optRawDouble("profitMargins")?.let { it * 100.0 },
                returnOnEquityPct = finData.optRawDouble("returnOnEquity")?.let { it * 100.0 },
                analystTargetPrice = finData.optRawDouble("targetMeanPrice")
            )
        }
    }

    private fun JSONObject?.optRawDouble(field: String): Double? {
        if (this == null || !has(field)) return null
        val nested = optJSONObject(field)
        val raw = nested?.optDouble("raw", Double.NaN) ?: optDouble(field, Double.NaN)
        return raw.takeIf { !it.isNaN() && !it.isInfinite() }
    }
}
