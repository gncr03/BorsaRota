package com.example.data

import com.example.model.Candle
import com.example.model.DepthLevel
import com.example.model.DepthSourceResolution
import com.example.model.MarketDepthProfile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToLong

object MarketDepthEngine {

    /**
     * Official Borsa İstanbul (BIST) equity tick size table (Pay Piyasası Fiyat Adımları).
     */
    fun bistTickSize(price: Double): Double = when {
        price < 20.0 -> 0.01
        price < 50.0 -> 0.02
        price < 100.0 -> 0.05
        price < 250.0 -> 0.10
        price < 500.0 -> 0.25
        price < 1000.0 -> 0.50
        price < 2500.0 -> 1.00
        else -> 2.50
    }

    /**
     * Builds a 100% real-data BIST Kademe & Volume-at-Price depth profile from
     * live intraday (1m or 5m) OHLCV bars without fabricating any fake orders.
     */
    fun buildDepth(
        symbol: String,
        intradayCandles: List<Candle>,
        livePrice: Double?,
        resolution: DepthSourceResolution,
        nowMillis: Long = System.currentTimeMillis()
    ): MarketDepthProfile? {
        val allValidBars = intradayCandles.filter { it.close > 0.0 && it.high >= it.low }
        if (allValidBars.isEmpty()) return null

        // When using 5d/5m fallback outside market hours, isolate the latest trading session
        // so VWAP, POC, and Kademe walls reflect the most recent session rather than a 5-day blur.
        val validBars = if (resolution == DepthSourceResolution.INTRADAY_5M && allValidBars.size > 16) {
            val latestDay = BistRepository.tradingDayKey(allValidBars.last().timestampSec)
            val latestSession = allValidBars.filter { BistRepository.tradingDayKey(it.timestampSec) == latestDay }
            if (latestSession.size >= 8) latestSession else allValidBars.takeLast(min(96, allValidBars.size))
        } else {
            allValidBars
        }

        val lastPrice = (livePrice ?: validBars.last().close).takeIf { it > 0.0 } ?: return null
        val baseTick = bistTickSize(lastPrice)

        val sessionLow = validBars.minOf { it.low }
        val sessionHigh = validBars.maxOf { it.high }
        val totalSpan = (sessionHigh - sessionLow).coerceAtLeast(baseTick)

        // Choose a clean multiple of the official BIST tick size so the session fits ~16-24 readable kademes
        val rawTicks = totalSpan / baseTick
        val stepMultiplier = when {
            rawTicks <= 24.0 -> 1
            rawTicks <= 48.0 -> 2
            rawTicks <= 100.0 -> 4
            rawTicks <= 180.0 -> 6
            else -> max(8, round(rawTicks / 22.0).toInt())
        }
        val bucketStep = roundTick(baseTick * stepMultiplier)

        data class MutableBucket(
            var buyLots: Double = 0.0,
            var sellLots: Double = 0.0,
            var barCount: Int = 0
        )

        val buckets = HashMap<Long, MutableBucket>()
        var weightedPriceVolumeSum = 0.0
        var totalVolumeForVwap = 0.0
        var previousClose = validBars.first().open

        for (bar in validBars) {
            val vol = bar.volume.toDouble()
            val typical = (bar.high + bar.low + bar.close) / 3.0
            if (vol > 0.0) {
                weightedPriceVolumeSum += typical * vol
                totalVolumeForVwap += vol
            }

            // Close Location Value (CLV) estimates executed buy vs sell pressure within the bar
            val range = bar.high - bar.low
            val buyShare = when {
                range > 1e-9 -> ((bar.close - bar.low) / range).coerceIn(0.08, 0.92)
                bar.close > previousClose -> 0.80
                bar.close < previousClose -> 0.20
                else -> 0.50
            }
            val sellShare = 1.0 - buyShare
            previousClose = bar.close

            val lowIdx = priceToBucketIndex(bar.low, bucketStep)
            val highIdx = priceToBucketIndex(bar.high, bucketStep)
            val touchedCount = (highIdx - lowIdx + 1).coerceAtLeast(1)

            // Distribute bar's real executed lots across the price ticks it traded through,
            // weighting slightly toward the close tick where final execution settled.
            val closeIdx = priceToBucketIndex(bar.close, bucketStep)
            val effectiveVol = if (vol > 0.0) vol else 0.0

            if (touchedCount == 1L) {
                val b = buckets.getOrPut(closeIdx) { MutableBucket() }
                b.buyLots += effectiveVol * buyShare
                b.sellLots += effectiveVol * sellShare
                b.barCount += 1
            } else {
                var weightSum = 0.0
                for (idx in lowIdx..highIdx) {
                    val dist = abs(idx - closeIdx)
                    weightSum += 1.0 / (1.0 + dist * 0.45)
                }
                for (idx in lowIdx..highIdx) {
                    val dist = abs(idx - closeIdx)
                    val w = (1.0 / (1.0 + dist * 0.45)) / weightSum
                    val sliceVol = effectiveVol * w
                    val b = buckets.getOrPut(idx) { MutableBucket() }
                    b.buyLots += sliceVol * buyShare
                    b.sellLots += sliceVol * sellShare
                    b.barCount += 1
                }
            }
        }

        if (buckets.isEmpty()) return null

        val vwap = if (totalVolumeForVwap > 0.0) {
            TechnicalAnalysisEngine.roundPrice(weightedPriceVolumeSum / totalVolumeForVwap)
        } else {
            TechnicalAnalysisEngine.roundPrice(lastPrice)
        }

        val currentIdx = priceToBucketIndex(lastPrice, bucketStep)
        // Ensure current price level exists in the ladder even if live price just ticked onto it
        buckets.putIfAbsent(currentIdx, MutableBucket())

        val rawLevels = buckets.entries.map { (idx, acc) ->
            val levelPrice = roundTick(idx * bucketStep)
            val buy = acc.buyLots.roundToLong().coerceAtLeast(0L)
            val sell = acc.sellLots.roundToLong().coerceAtLeast(0L)
            val total = buy + sell
            DepthLevel(
                price = levelPrice,
                buyLots = buy,
                sellLots = sell,
                totalLots = total,
                totalTurnoverTl = total * levelPrice,
                tradeBarCount = acc.barCount,
                isCurrentPriceLevel = idx == currentIdx
            )
        }.sortedByDescending { it.price }

        val pocCandidate = rawLevels.maxByOrNull { it.totalLots }
        val pocPrice = pocCandidate?.price ?: TechnicalAnalysisEngine.roundPrice(lastPrice)

        val annotated = rawLevels.map { lvl ->
            lvl.copy(isPoc = lvl.price == pocPrice && lvl.totalLots > 0L)
        }

        val totalBuyLots = annotated.sumOf { it.buyLots }
        val totalSellLots = annotated.sumOf { it.sellLots }
        val totalLots = totalBuyLots + totalSellLots
        val buyPressurePct = if (totalLots > 0L) {
            (totalBuyLots.toDouble() / totalLots.toDouble()) * 100.0
        } else {
            50.0
        }

        // Bid side (Support / Buy demand zone): current price level and below, highest price first (top = closest to price)
        val bidLevels = annotated
            .filter { it.price <= roundTick(currentIdx * bucketStep) + 1e-6 }
            .sortedByDescending { it.price }
            .take(10)

        // Ask side (Resistance / Supply zone): strictly above current price, lowest price first (top = closest to price)
        val askLevels = annotated
            .filter { it.price > roundTick(currentIdx * bucketStep) + 1e-6 }
            .sortedBy { it.price }
            .take(10)

        // Compact ladder centered around current price (up to 16 levels sorted high -> low)
        val currentListIndex = annotated.indexOfFirst { it.isCurrentPriceLevel }.coerceAtLeast(0)
        val ladderStart = max(0, currentListIndex - 8)
        val ladderEnd = min(annotated.size, ladderStart + 16)
        val adjustedStart = max(0, ladderEnd - 16)
        val ladderLevels = annotated.subList(adjustedStart, ladderEnd)

        return MarketDepthProfile(
            symbol = symbol,
            currentPrice = TechnicalAnalysisEngine.roundPrice(lastPrice),
            tickStep = bucketStep,
            vwap = vwap,
            pocPrice = pocPrice,
            totalBuyLots = totalBuyLots,
            totalSellLots = totalSellLots,
            totalLots = totalLots,
            buyPressurePct = buyPressurePct,
            bidLevels = bidLevels,
            askLevels = askLevels,
            ladderLevels = ladderLevels,
            resolution = resolution,
            sampleBarCount = validBars.size,
            updatedAtMillis = nowMillis
        )
    }

    private fun priceToBucketIndex(price: Double, step: Double): Long {
        if (step <= 0.0) return 0L
        return round(price / step).toLong()
    }

    private fun roundTick(value: Double): Double = round(value * 100.0) / 100.0
}
