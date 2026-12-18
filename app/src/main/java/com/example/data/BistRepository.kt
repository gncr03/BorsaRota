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
    private val maxCacheEntries = 220
    private val cacheTtlMillis = 3 * 60 * 1000L
    private val networkSemaphore = Semaphore(4)

    @Volatile
    private var cachedBist100Return20dPct: Double? = null

    @Volatile
    private var cachedBist100DailyChangePct: Double? = null

    private fun putCacheEntry(key: String, entry: CachedChart) {
        if (chartCache.size >= maxCacheEntries && !chartCache.containsKey(key)) {
            val oldestKeys = chartCache.entries
                .sortedBy { it.value.fetchedAtMillis }
                .take(40)
                .map { it.key }
            oldestKeys.forEach { chartCache.remove(it) }
        }
        chartCache[key] = entry
    }

    suspend fun fetchBist100Index(forceRefresh: Boolean = false): Result<MarketIndexQuote> =
        withContext(Dispatchers.IO) {
            runCatching {
                val response = fetchRawChart("XU100.IS", "3mo", "1d", forceRefresh)
                val last = response.candles.lastOrNull()
                    ?: error("BIST 100 verisi boş döndü.")
                val price = response.livePrice?.takeIf { it > 0.0 } ?: last.close
                val prevClose = response.previousClose?.takeIf { it > 0.0 }
                    ?: response.candles.getOrNull(response.candles.size - 2)?.close
                    ?: price
                if (response.candles.size >= 21) {
                    val base20 = response.candles[response.candles.size - 21].close
                    if (base20 > 0.0) {
                        cachedBist100Return20dPct = ((price - base20) / base20) * 100.0
                    }
                }
                val closes = response.candles.mapIndexed { idx, candle ->
                    if (idx == response.candles.lastIndex) price else candle.close
                }
                val ema20 = TechnicalAnalysisEngine.calculateEmaSeries(closes, 20)
                    .lastOrNull()
                    ?.let { TechnicalAnalysisEngine.roundPrice(it) }
                val diff = price - prevClose
                val pct = if (prevClose > 0.0) (diff / prevClose) * 100.0 else 0.0
                cachedBist100DailyChangePct = pct
                MarketIndexQuote(
                    symbol = "XU100",
                    name = "BIST 100",
                    price = TechnicalAnalysisEngine.roundPrice(price),
                    changeAmount = TechnicalAnalysisEngine.roundPrice(diff),
                    changePercent = pct,
                    ema20 = ema20
                )
            }
        }

    suspend fun analyzeStock(
        rawSymbol: String,
        timeframe: AnalysisTimeframe = AnalysisTimeframe.SWING,
        riskProfile: RiskProfile = RiskProfile.BALANCED,
        forceRefresh: Boolean = false,
        isBulkScan: Boolean = false
    ): Result<StockAnalysis> = withContext(Dispatchers.IO) {
        try {
            val cleanSymbol = BistStockCatalog.normalizeSymbol(rawSymbol)
            require(cleanSymbol.length in 2..8) { "Geçerli bir BIST hisse kodu girin (örn. THYAO)." }

            val yahooTicker = BistStockCatalog.toYahooTicker(cleanSymbol)
            val cached = fetchRawChart(
                yahooTicker = yahooTicker,
                range = timeframe.yahooRange,
                interval = timeframe.yahooInterval,
                forceRefresh = forceRefresh,
                maxAttempts = if (isBulkScan) 2 else 3
            )
            if (cached.candles.size < 15) {
                error("$cleanSymbol için yeterli geçmiş fiyat verisi bulunamadı.")
            }

            val stockInfo = BistStockCatalog.findOrCreate(cleanSymbol, cached.longName)
            Result.success(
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
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun analyzeBatch(
        symbols: Collection<String>,
        timeframe: AnalysisTimeframe = AnalysisTimeframe.SWING,
        riskProfile: RiskProfile = RiskProfile.BALANCED,
        forceRefresh: Boolean = false,
        isBulkScan: Boolean = false
    ): List<StockAnalysis> = coroutineScope {
        symbols.distinct().map { sym ->
            async(Dispatchers.IO) {
                analyzeStock(sym, timeframe, riskProfile, forceRefresh, isBulkScan).getOrNull()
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
        ttlMillis: Long = cacheTtlMillis,
        maxAttempts: Int = 3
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
                ).take(maxAttempts.coerceIn(1, 3))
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

        val rawCandles = ArrayList<Candle>(timestamps.size)
        for (i in timestamps.indices) {
            val close = closes.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: continue
            val open = opens.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: close
            val high = highs.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: maxOf(open, close)
            val low = lows.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: minOf(open, close)
            val vol = volumes.getOrNull(i) ?: 0L
            if (high >= low) {
                rawCandles.add(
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
        val gmtOffsetSec = meta?.gmtOffset ?: DEFAULT_BIST_GMT_OFFSET_SEC
        val candles = if (interval == "1d") {
            deduplicateDailyCandles(rawCandles, gmtOffsetSec)
        } else {
            rawCandles
        }

        val resolvedPrevClose = resolvePreviousTradingDayClose(
            range = range,
            interval = interval,
            candles = candles,
            metaPreviousClose = meta?.previousClose?.takeIf { it.isFinite() && it > 0.0 },
            metaChartPreviousClose = meta?.chartPreviousClose?.takeIf { it.isFinite() && it > 0.0 },
            regularMarketTimeSec = meta?.regularMarketTime,
            gmtOffsetSec = gmtOffsetSec
        )

        val fresh = CachedChart(
            fetchedAtMillis = now,
            longName = meta?.longName ?: meta?.shortName,
            livePrice = meta?.regularMarketPrice?.takeIf { it.isFinite() && it > 0.0 },
            previousClose = resolvedPrevClose,
            dayHigh = meta?.regularMarketDayHigh?.takeIf { it.isFinite() && it > 0.0 },
            dayLow = meta?.regularMarketDayLow?.takeIf { it.isFinite() && it > 0.0 },
            liveVolume = meta?.regularMarketVolume,
            candles = candles
        )
        putCacheEntry(key, fresh)
        return fresh
    }

    companion object {
        private const val DEFAULT_BIST_GMT_OFFSET_SEC = 3L * 3600L // Europe/Istanbul UTC+3

        fun tradingDayKey(timestampSec: Long, gmtOffsetSec: Long = DEFAULT_BIST_GMT_OFFSET_SEC): Long {
            return Math.floorDiv(timestampSec + gmtOffsetSec, 86_400L)
        }

        /**
         * Yahoo Finance daily charts occasionally append a duplicate trailing bar for the
         * current trading session. Merge candles sharing the same local exchange calendar day
         * so indicators and previousClose never count today twice.
         */
        fun deduplicateDailyCandles(
            candles: List<Candle>,
            gmtOffsetSec: Long = DEFAULT_BIST_GMT_OFFSET_SEC
        ): List<Candle> {
            if (candles.size <= 1) return candles
            val merged = ArrayList<Candle>(candles.size)
            for (c in candles) {
                val prev = merged.lastOrNull()
                if (prev != null && tradingDayKey(prev.timestampSec, gmtOffsetSec) == tradingDayKey(c.timestampSec, gmtOffsetSec)) {
                    merged[merged.lastIndex] = Candle(
                        timestampSec = maxOf(prev.timestampSec, c.timestampSec),
                        open = prev.open,
                        high = maxOf(prev.high, c.high),
                        low = minOf(prev.low, c.low),
                        close = c.close,
                        volume = maxOf(prev.volume, c.volume)
                    )
                } else {
                    merged.add(c)
                }
            }
            return merged
        }

        /**
         * Resolves the TRUE previous trading session's closing price.
         *
         * CRITICAL: Yahoo Finance `v8/finance/chart` sets `meta.previousClose` to null on
         * multi-day/multi-month ranges (`5d`, `3mo`, `6mo`, `1y`, `2y`) and sets
         * `meta.chartPreviousClose` to the close BEFORE the start of the entire chart range
         * (e.g., 6 months ago!). Using `chartPreviousClose` on multi-day ranges produces
         * wildly inaccurate daily change percentages.
         */
        fun resolvePreviousTradingDayClose(
            range: String,
            interval: String,
            candles: List<Candle>,
            metaPreviousClose: Double?,
            metaChartPreviousClose: Double?,
            regularMarketTimeSec: Long? = null,
            gmtOffsetSec: Long = DEFAULT_BIST_GMT_OFFSET_SEC
        ): Double? {
            if (metaPreviousClose != null && metaPreviousClose > 0.0) {
                return metaPreviousClose
            }

            // Only on a 1-day chart does chartPreviousClose actually represent yesterday's close
            if (range.equals("1d", ignoreCase = true) && metaChartPreviousClose != null && metaChartPreviousClose > 0.0) {
                return metaChartPreviousClose
            }

            if (candles.isEmpty()) {
                return metaChartPreviousClose?.takeIf { it > 0.0 }
            }

            if (interval == "1d") {
                val lastDay = tradingDayKey(candles.last().timestampSec, gmtOffsetSec)
                val marketDay = regularMarketTimeSec?.let { tradingDayKey(it, gmtOffsetSec) }
                // If live market time has rolled into a new day before the daily bar was appended,
                // candles.last() is yesterday's closing bar.
                if (marketDay != null && marketDay > lastDay) {
                    return candles.last().close
                }
                for (i in candles.size - 2 downTo 0) {
                    if (tradingDayKey(candles[i].timestampSec, gmtOffsetSec) < lastDay) {
                        return candles[i].close
                    }
                }
                return candles.getOrNull(candles.size - 2)?.close
                    ?: metaChartPreviousClose?.takeIf { it > 0.0 }
            }

            if (interval.endsWith("m") || interval.endsWith("h")) {
                val latestDay = maxOf(
                    tradingDayKey(candles.last().timestampSec, gmtOffsetSec),
                    regularMarketTimeSec?.let { tradingDayKey(it, gmtOffsetSec) } ?: Long.MIN_VALUE
                )
                for (i in candles.size - 1 downTo 0) {
                    if (tradingDayKey(candles[i].timestampSec, gmtOffsetSec) < latestDay) {
                        return candles[i].close
                    }
                }
                return metaChartPreviousClose?.takeIf { it > 0.0 } ?: candles.first().open
            }

            // Weekly / monthly fallback: previous completed bar close
            return candles.getOrNull(candles.size - 2)?.close
                ?: metaChartPreviousClose?.takeIf { it > 0.0 }
        }
    }
}
