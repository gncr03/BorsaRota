package com.example.data

import com.example.model.Candle
import com.example.model.CompanyFundamentals
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MacroQuote
import com.example.model.MarketNewsItem
import com.example.model.NewsScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class MarketIntelRepository(
    private val primaryApi: YahooFinanceApi = YahooFinanceClient.primaryApi,
    private val fallbackApi: YahooFinanceApi = YahooFinanceClient.fallbackApi,
    private val httpClient: OkHttpClient = YahooFinanceClient.okHttpClient
) {
    private val macroCacheTtlMillis = 3 * 60 * 1000L
    private val companyCacheTtlMillis = 5 * 60 * 1000L
    private val crumbTtlMillis = 20 * 60 * 1000L

    @Volatile
    private var cachedMacro: MacroAndNewsSnapshot? = null

    private val companyCache = ConcurrentHashMap<String, CompanyFundamentals>()

    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
    private val crumbLock = Any()

    @Volatile
    private var cachedYahooCrumb: String? = null

    @Volatile
    private var crumbFetchedAtMillis: Long = 0L

    private val yahooSessionClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .cookieJar(object : CookieJar {
                override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                    if (cookies.isNotEmpty()) {
                        val existing = cookieStore[url.host].orEmpty().associateBy { it.name }.toMutableMap()
                        cookies.forEach { existing[it.name] = it }
                        cookieStore[url.host] = existing.values.toList()
                    }
                }

                override fun loadForRequest(url: HttpUrl): List<Cookie> {
                    val now = System.currentTimeMillis()
                    return cookieStore.entries
                        .filter { (host, _) -> url.host == host || url.host.endsWith(".$host") || host.endsWith("yahoo.com") && url.host.endsWith("yahoo.com") }
                        .flatMap { it.value }
                        .filter { it.expiresAt >= now }
                        .distinctBy { it.name }
                }
            })
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .build()
    }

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
                            query = "Borsa İstanbul OR BIST 100 OR TCMB OR SPK OR Türkiye ekonomi",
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
            val shortName = baseInfo.name.split(" ").take(2).joinToString(" ")

            val fundamentals = coroutineScope {
                val chartDef = async {
                    runCatching { fetchChartSafe(yahooTicker, "1y", "1wk") }.getOrNull()
                }
                val summaryDef = async {
                    runCatching { fetchQuoteSummaryWithCrumb(yahooTicker) }.getOrNull()
                }
                val spkKapNewsDef = async {
                    fetchGoogleNewsRss(
                        query = "($cleanSymbol OR \"$shortName\") (SPK OR KAP OR bilanço OR \"net kar\" OR \"net zarar\" OR VBTS OR \"özel durum\")",
                        scope = NewsScope.COMPANY,
                        limit = 7
                    )
                }
                val dealsNewsDef = async {
                    fetchGoogleNewsRss(
                        query = "($cleanSymbol OR \"$shortName\") (\"yeni iş ilişkisi\" OR \"iş anlaşması\" OR sözleşme OR ihale OR sipariş OR anlaşma)",
                        scope = NewsScope.COMPANY,
                        limit = 6
                    )
                }
                val generalNewsDef = async {
                    fetchGoogleNewsRss(
                        query = "$cleanSymbol hisse OR \"$shortName\" borsa",
                        scope = NewsScope.COMPANY,
                        limit = 5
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

                val mergedNews = (spkKapNewsDef.await() + dealsNewsDef.await() + generalNewsDef.await() + yahooNewsDef.await())
                    .distinctBy { it.title.lowercase(Locale("tr", "TR")).replace(Regex("[^a-zçğıöşü0-9]"), "").take(48) }
                    .take(14)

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
                    netIncomeTl = summary?.netIncomeTl,
                    totalRevenueTl = summary?.totalRevenueTl,
                    revenueGrowthPct = summary?.revenueGrowthPct,
                    earningsGrowthPct = summary?.earningsGrowthPct,
                    ebitdaMarginPct = summary?.ebitdaMarginPct,
                    debtToEquity = summary?.debtToEquity,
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
            val timestamps = result.timestamp.orEmpty()
            val quote = result.indicators?.quote?.firstOrNull()
            val opens = quote?.open.orEmpty()
            val highs = quote?.high.orEmpty()
            val lows = quote?.low.orEmpty()
            val closes = quote?.close.orEmpty()
            val volumes = quote?.volume.orEmpty()

            val rawCandles = ArrayList<Candle>(timestamps.size)
            for (i in timestamps.indices) {
                val close = closes.getOrNull(i) ?: continue
                if (close <= 0.0) continue
                val open = opens.getOrNull(i) ?: close
                val high = highs.getOrNull(i) ?: maxOf(open, close)
                val low = lows.getOrNull(i) ?: minOf(open, close)
                val vol = volumes.getOrNull(i) ?: 0L
                rawCandles.add(Candle(timestamps[i], open, high, low, close, vol))
            }
            val gmtOffset = meta?.gmtOffset ?: 0L
            val candles = BistRepository.deduplicateDailyCandles(rawCandles, gmtOffset)
            val price = meta?.regularMarketPrice?.takeIf { it > 0.0 }
                ?: candles.lastOrNull()?.close
                ?: return null
            val prev = BistRepository.resolvePreviousTradingDayClose(
                range = "5d",
                interval = "1d",
                candles = candles,
                metaPreviousClose = meta?.previousClose,
                metaChartPreviousClose = meta?.chartPreviousClose,
                regularMarketTimeSec = meta?.regularMarketTime,
                gmtOffsetSec = gmtOffset
            ) ?: price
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
                val category = MarketNewsEngine.classifyDisclosureCategory(title)
                val pub = item.providerPublishTime?.let { sdf.format(Date(it * 1000L)) } ?: ""
                MarketNewsItem(
                    title = title,
                    source = item.publisher ?: "Yahoo Finance",
                    publishedLabel = pub,
                    link = item.link.orEmpty(),
                    scope = NewsScope.COMPANY,
                    sentiment = sentiment,
                    matchedKeywords = hits,
                    category = category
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
        val analystTargetPrice: Double?,
        val netIncomeTl: Double?,
        val totalRevenueTl: Double?,
        val revenueGrowthPct: Double?,
        val earningsGrowthPct: Double?,
        val ebitdaMarginPct: Double?,
        val debtToEquity: Double?
    )

    private fun ensureYahooCrumb(forceRefresh: Boolean = false): String? {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cachedYahooCrumb?.let { crumb ->
                if (now - crumbFetchedAtMillis <= crumbTtlMillis && crumb.isNotBlank()) {
                    return crumb
                }
            }
        }
        synchronized(crumbLock) {
            val innerNow = System.currentTimeMillis()
            if (!forceRefresh) {
                cachedYahooCrumb?.let { crumb ->
                    if (innerNow - crumbFetchedAtMillis <= crumbTtlMillis && crumb.isNotBlank()) {
                        return crumb
                    }
                }
            }
            return runCatching {
                val initReq = Request.Builder()
                    .url("https://fc.yahoo.com/")
                    .get()
                    .build()
                yahooSessionClient.newCall(initReq).execute().use { /* collects A3/B session cookie */ }

                val crumbReq = Request.Builder()
                    .url("https://query2.finance.yahoo.com/v1/test/getcrumb")
                    .get()
                    .build()
                yahooSessionClient.newCall(crumbReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val crumb = resp.body?.string()?.trim().orEmpty()
                    if (crumb.isBlank() || crumb.startsWith("<") || crumb.contains("Unauthorized", ignoreCase = true)) {
                        return@runCatching null
                    }
                    cachedYahooCrumb = crumb
                    crumbFetchedAtMillis = System.currentTimeMillis()
                    crumb
                }
            }.getOrNull()
        }
    }

    private fun fetchQuoteSummaryWithCrumb(yahooTicker: String): OptionalSummaryMetrics? {
        val modules = "summaryDetail,defaultKeyStatistics,financialData,incomeStatementHistory,incomeStatementHistoryQuarterly"
        val crumb = ensureYahooCrumb(forceRefresh = false)
        val firstAttempt = executeQuoteSummaryRequest(yahooTicker, modules, crumb)
        if (firstAttempt != null) return firstAttempt

        // Retry once with fresh crumb in case cookie expired
        val freshCrumb = ensureYahooCrumb(forceRefresh = true)
        return executeQuoteSummaryRequest(yahooTicker, modules, freshCrumb)
    }

    private fun executeQuoteSummaryRequest(
        yahooTicker: String,
        modules: String,
        crumb: String?
    ): OptionalSummaryMetrics? {
        val encodedCrumb = crumb?.let { "&crumb=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        val urls = listOf(
            "https://query2.finance.yahoo.com/v10/finance/quoteSummary/$yahooTicker?modules=$modules$encodedCrumb",
            "https://query1.finance.yahoo.com/v10/finance/quoteSummary/$yahooTicker?modules=$modules$encodedCrumb"
        )
        for (url in urls) {
            val req = Request.Builder().url(url).get().build()
            val parsed = runCatching {
                yahooSessionClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val text = resp.body?.string().orEmpty()
                    if (text.isBlank()) return@use null
                    parseQuoteSummaryJson(text)
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseQuoteSummaryJson(text: String): OptionalSummaryMetrics? {
        val root = JSONObject(text)
        val resultArr = root.optJSONObject("quoteSummary")?.optJSONArray("result") ?: return null
        if (resultArr.length() == 0) return null
        val obj = resultArr.getJSONObject(0)
        val summaryDetail = obj.optJSONObject("summaryDetail")
        val keyStats = obj.optJSONObject("defaultKeyStatistics")
        val finData = obj.optJSONObject("financialData")

        val annualStatements = obj.optJSONObject("incomeStatementHistory")
            ?.optJSONArray("incomeStatementHistory")
        val quarterlyStatements = obj.optJSONObject("incomeStatementHistoryQuarterly")
            ?.optJSONArray("incomeStatementHistory")
        val latestAnnual = if (annualStatements != null && annualStatements.length() > 0) {
            annualStatements.optJSONObject(0)
        } else {
            null
        }
        val latestQuarter = if (quarterlyStatements != null && quarterlyStatements.length() > 0) {
            quarterlyStatements.optJSONObject(0)
        } else {
            null
        }

        val netIncomeTl = keyStats.optRawDouble("netIncomeToCommon")
            ?: latestAnnual.optRawDouble("netIncome")
            ?: latestQuarter.optRawDouble("netIncome")
        val totalRevenueTl = finData.optRawDouble("totalRevenue")
            ?: latestAnnual.optRawDouble("totalRevenue")
            ?: latestQuarter.optRawDouble("totalRevenue")

        return OptionalSummaryMetrics(
            trailingPe = summaryDetail.optRawDouble("trailingPE") ?: keyStats.optRawDouble("forwardPE"),
            priceToBook = keyStats.optRawDouble("priceToBook"),
            marketCapTl = summaryDetail.optRawDouble("marketCap"),
            dividendYieldPct = summaryDetail.optRawDouble("dividendYield")?.let { it * 100.0 },
            profitMarginPct = finData.optRawDouble("profitMargins")?.let { it * 100.0 },
            returnOnEquityPct = finData.optRawDouble("returnOnEquity")?.let { it * 100.0 },
            analystTargetPrice = finData.optRawDouble("targetMeanPrice"),
            netIncomeTl = netIncomeTl,
            totalRevenueTl = totalRevenueTl,
            revenueGrowthPct = finData.optRawDouble("revenueGrowth")?.let { it * 100.0 },
            earningsGrowthPct = finData.optRawDouble("earningsGrowth")?.let { it * 100.0 }
                ?: keyStats.optRawDouble("earningsQuarterlyGrowth")?.let { it * 100.0 },
            ebitdaMarginPct = finData.optRawDouble("ebitdaMargins")?.let { it * 100.0 },
            debtToEquity = finData.optRawDouble("debtToEquity")
        )
    }

    private fun JSONObject?.optRawDouble(field: String): Double? {
        if (this == null || !has(field)) return null
        val nested = optJSONObject(field)
        val raw = nested?.optDouble("raw", Double.NaN) ?: optDouble(field, Double.NaN)
        return raw.takeIf { !it.isNaN() && !it.isInfinite() }
    }
}
