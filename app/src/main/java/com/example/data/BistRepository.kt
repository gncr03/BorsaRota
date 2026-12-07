package com.example.data

import com.example.model.AnalysisTimeframe
import com.example.model.Candle
import com.example.model.DepthSourceResolution
import com.example.model.MarketDepthProfile
import com.example.model.MarketIndexQuote
import com.example.model.RiskProfile
import com.example.model.StockAnalysis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class BistRepository(
    private val primaryApi: YahooFinanceApi = YahooFinanceClient.primaryApi,
    private val fallbackApi: YahooFinanceApi = YahooFinanceClient.fallbackApi
) {
    private data class CachedChart(
        val fetchedAtMillis: Long,
        val longName: String?,
        val livePrice: Double?,
        val previousClose: Double?,
        val dayHigh: Double?,
        val dayLow: Double?,
        val liveVolume: Long?,
        val candles: List<Candle>
    )

    private val chartCache = ConcurrentHashMap<String, CachedChart>()
    private val cacheTtlMillis = 3 * 60 * 1000L
    private val networkSemaphore = Semaphore(5)

    @Volatile
    private var cachedBist100Return20dPct: Double? = null

    @Volatile
    private var cachedBist100DailyChangePct: Double? = null

    suspend fun fetchBist100Index(forceRefresh: Boolean = false): Result<MarketIndexQuote> =
        withContext(Dispatchers.IO) {
            runCatching {
                val response = fetchRawChart("XU100.IS", "3mo", "1d", forceRefresh)
                val last = response.candles.lastOrNull()
                    ?: error("BIST 100 verisi boş döndü.")
                val price = response.livePrice ?: last.close
                val prevClose = response.previousClose
                    ?: response.candles.getOrNull(response.candles.size - 2)?.close
                    ?: price
                if (response.candles.size >= 21) {
                    val base20 = response.candles[response.candles.size - 21].close
                    if (base20 > 0.0) {
                        cachedBist100Return20dPct = ((price - base20) / base20) * 100.0
                    }
                }
                val diff = price - prevClose
                val pct = if (prevClose > 0.0) (diff / prevClose) * 100.0 else 0.0
                cachedBist100DailyChangePct = pct
                MarketIndexQuote(
                    symbol = "XU100",
                    name = "BIST 100",
                    price = TechnicalAnalysisEngine.roundPrice(price),
                    changeAmount = TechnicalAnalysisEngine.roundPrice(diff),
                    changePercent = pct
                )
            }
        }

    suspend fun analyzeStock(
        rawSymbol: String,
        timeframe: AnalysisTimeframe = AnalysisTimeframe.SWING,
        riskProfile: RiskProfile = RiskProfile.BALANCED,
        forceRefresh: Boolean = false
    ): Result<StockAnalysis> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanSymbol = BistStockCatalog.normalizeSymbol(rawSymbol)
            require(cleanSymbol.length in 2..8) { "Geçerli bir BIST hisse kodu girin (örn. THYAO)." }

            val yahooTicker = BistStockCatalog.toYahooTicker(cleanSymbol)
            val cached = fetchRawChart(
                yahooTicker = yahooTicker,
                range = timeframe.yahooRange,
                interval = timeframe.yahooInterval,
                forceRefresh = forceRefresh
            )
            if (cached.candles.size < 15) {
                error("$cleanSymbol için yeterli geçmiş fiyat verisi bulunamadı.")
            }

            val stockInfo = BistStockCatalog.findOrCreate(cleanSymbol, cached.longName)
            TechnicalAnalysisEngine.analyze(
                stock = stockInfo,
                candles = cached.candles,
                livePrice = cached.livePrice,
                previousCloseMeta = cached.previousClose,
                dayHighMeta = cached.dayHigh,
                dayLowMeta = cached.dayLow,
                liveVolumeMeta = cached.liveVolume,
                timeframe = timeframe,
                riskProfile = riskProfile,
                benchmark20dReturnPct = if (timeframe == AnalysisTimeframe.SWING || timeframe == AnalysisTimeframe.MEDIUM) {
                    cachedBist100Return20dPct
                } else {
                    null
                },
                benchmarkDailyChangePct = cachedBist100DailyChangePct,
                nowMillis = cached.fetchedAtMillis
            )
        }
    }

    suspend fun analyzeBatch(
        symbols: Collection<String>,
        timeframe: AnalysisTimeframe = AnalysisTimeframe.SWING,
        riskProfile: RiskProfile = RiskProfile.BALANCED,
        forceRefresh: Boolean = false
    ): List<StockAnalysis> = coroutineScope {
        symbols.distinct().map { sym ->
            async(Dispatchers.IO) {
                analyzeStock(sym, timeframe, riskProfile, forceRefresh).getOrNull()
            }
        }.awaitAll().filterNotNull()
    }

    data class LiveQuoteAndDepth(
        val symbol: String,
        val livePrice: Double?,
        val previousClose: Double?,
        val dayHigh: Double?,
        val dayLow: Double?,
        val liveVolume: Long?,
        val depth: MarketDepthProfile,
        val fetchedAtMillis: Long
    )

    suspend fun fetchLiveQuoteAndDepth(
        rawSymbol: String,
        forceRefresh: Boolean = false
    ): Result<LiveQuoteAndDepth> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanSymbol = BistStockCatalog.normalizeSymbol(rawSymbol)
            require(cleanSymbol.length in 2..8) { "Geçerli bir BIST hisse kodu girin." }
            val yahooTicker = BistStockCatalog.toYahooTicker(cleanSymbol)

            val oneMinuteChart = runCatching {
                fetchRawChart(
                    yahooTicker = yahooTicker,
                    range = "1d",
                    interval = "1m",
                    forceRefresh = forceRefresh,
                    ttlMillis = 4_000L
                )
            }.getOrNull()

            val (chart, resolution) = if (oneMinuteChart != null && oneMinuteChart.candles.size >= 8) {
                oneMinuteChart to DepthSourceResolution.INTRADAY_1M
            } else {
                val fiveMinuteChart = fetchRawChart(
                    yahooTicker = yahooTicker,
                    range = "5d",
                    interval = "5m",
                    forceRefresh = forceRefresh,
                    ttlMillis = 15_000L
                )
                fiveMinuteChart to DepthSourceResolution.INTRADAY_5M
            }

            val depth = MarketDepthEngine.buildDepth(
                symbol = cleanSymbol,
                intradayCandles = chart.candles,
                livePrice = chart.livePrice,
                resolution = resolution,
                nowMillis = chart.fetchedAtMillis
            ) ?: error("$cleanSymbol için gün içi kademe hacim verisi oluşturulamadı.")

            LiveQuoteAndDepth(
                symbol = cleanSymbol,
                livePrice = chart.livePrice ?: chart.candles.lastOrNull()?.close,
                previousClose = chart.previousClose,
                dayHigh = chart.dayHigh,
                dayLow = chart.dayLow,
                liveVolume = chart.liveVolume,
                depth = depth,
                fetchedAtMillis = chart.fetchedAtMillis
            )
        }
    }

    suspend fun fetchMarketDepth(
        rawSymbol: String,
        forceRefresh: Boolean = false
    ): Result<MarketDepthProfile> = fetchLiveQuoteAndDepth(rawSymbol, forceRefresh).map { it.depth }

    fun clearCache() {
        chartCache.clear()
    }

    private suspend fun fetchRawChart(
        yahooTicker: String,
        range: String,
        interval: String,
        forceRefresh: Boolean,
        ttlMillis: Long = cacheTtlMillis
    ): CachedChart {
        val key = "$yahooTicker|$range|$interval"
        val now = System.currentTimeMillis()
        val staleEntry = chartCache[key]
        if (!forceRefresh && staleEntry != null && now - staleEntry.fetchedAtMillis <= ttlMillis) {
            return staleEntry
        }

        val response = try {
            networkSemaphore.withPermit {
                var lastErr: Throwable? = null
                var fetched: YahooChartResponse? = null
                val attempts = listOf(
                    primaryApi to 0L,
                    fallbackApi to 220L,
                    primaryApi to 550L
                )
                for ((api, backoffMs) in attempts) {
                    if (backoffMs > 0L) kotlinx.coroutines.delay(backoffMs)
                    try {
                        fetched = api.getChart(yahooTicker, range, interval)
                        break
                    } catch (err: Throwable) {
                        if (err is kotlinx.coroutines.CancellationException) throw err
                        lastErr = err
                    }
                }
                fetched ?: throw (lastErr ?: IllegalStateException("Piyasa verisine ulaşılamadı."))
            }
        } catch (err: Throwable) {
            if (err is kotlinx.coroutines.CancellationException) throw err
            // Graceful stale-cache fallback (up to 25 minutes old) so live screens remain stable on temporary network blips
            if (staleEntry != null && now - staleEntry.fetchedAtMillis <= 25 * 60 * 1000L) {
                return staleEntry
            }
            throw err
        }

        val errorDesc = response.chart?.error?.description
        if (errorDesc != null) {
            error("Hisse bulunamadı: $errorDesc")
        }

        val result = response.chart?.result?.firstOrNull()
            ?: error("Piyasa verisi alınamadı.")

        val timestamps = result.timestamp.orEmpty()
        val quote = result.indicators?.quote?.firstOrNull()
            ?: error("Fiyat serisi alınamadı.")

        val opens = quote.open.orEmpty()
        val highs = quote.high.orEmpty()
        val lows = quote.low.orEmpty()
        val closes = quote.close.orEmpty()
        val volumes = quote.volume.orEmpty()

        val candles = ArrayList<Candle>(timestamps.size)
        for (i in timestamps.indices) {
            val close = closes.getOrNull(i) ?: continue
            val open = opens.getOrNull(i) ?: close
            val high = highs.getOrNull(i) ?: maxOf(open, close)
            val low = lows.getOrNull(i) ?: minOf(open, close)
            val vol = volumes.getOrNull(i) ?: 0L
            if (close > 0.0 && high >= low) {
                candles.add(
                    Candle(
                        timestampSec = timestamps[i],
                        open = open,
                        high = high,
                        low = low,
                        close = close,
                        volume = vol.coerceAtLeast(0L)
                    )
                )
            }
        }

        val meta = result.meta
        val fresh = CachedChart(
            fetchedAtMillis = now,
            longName = meta?.longName ?: meta?.shortName,
            livePrice = meta?.regularMarketPrice,
            previousClose = meta?.previousClose ?: meta?.chartPreviousClose,
            dayHigh = meta?.regularMarketDayHigh,
            dayLow = meta?.regularMarketDayLow,
            liveVolume = meta?.regularMarketVolume,
            candles = candles
        )
        chartCache[key] = fresh
        return fresh
    }
}
