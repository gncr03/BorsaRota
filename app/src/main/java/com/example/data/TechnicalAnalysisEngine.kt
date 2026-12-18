package com.example.data

import com.example.model.AnalysisTimeframe
import com.example.model.BistStockInfo
import com.example.model.BreakoutStage
import com.example.model.Candle
import com.example.model.DailyTradeSetup
import com.example.model.DailyVerdict
import com.example.model.IndicatorReading
import com.example.model.IndicatorSignal
import com.example.model.PreBreakoutCatalyst
import com.example.model.PreBreakoutSetup
import com.example.model.RiskProfile
import com.example.model.SignalAction
import com.example.model.StockAnalysis
import com.example.model.SupportResistanceLevels
import com.example.model.TradePlan
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object TechnicalAnalysisEngine {

    fun analyze(
        stock: BistStockInfo,
        candles: List<Candle>,
        livePrice: Double?,
        previousCloseMeta: Double?,
        dayHighMeta: Double?,
        dayLowMeta: Double?,
        liveVolumeMeta: Long?,
        timeframe: AnalysisTimeframe,
        riskProfile: RiskProfile,
        benchmark20dReturnPct: Double? = null,
        benchmarkDailyChangePct: Double? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): StockAnalysis {
        val validCandles = candles.filter { c ->
            c.close.isFinite() && c.close > 0.0 &&
                c.open.isFinite() && c.open > 0.0 &&
                c.high.isFinite() && c.low.isFinite() &&
                c.high >= c.low
        }
        require(validCandles.size >= 15) { "Teknik analiz için en az 15 mum verisi gereklidir." }

        val latestCandleRaw = validCandles.last()
        val safeLivePrice = livePrice?.takeIf { it.isFinite() && it > 0.0 }
        val currentPrice = roundPrice(safeLivePrice ?: latestCandleRaw.close).coerceAtLeast(0.01)

        // Synchronize live price into the latest candle so RSI, MACD, EMA, Bollinger & MFI match live quote
        val syncedCandles = if (safeLivePrice != null && abs(safeLivePrice - latestCandleRaw.close) > 1e-6) {
            validCandles.dropLast(1) + latestCandleRaw.copy(
                close = currentPrice,
                high = max(latestCandleRaw.high, currentPrice),
                low = min(latestCandleRaw.low, currentPrice),
                volume = if (timeframe == AnalysisTimeframe.SWING || timeframe == AnalysisTimeframe.MEDIUM) {
                    max(latestCandleRaw.volume, liveVolumeMeta ?: 0L)
                } else {
                    latestCandleRaw.volume
                }
            )
        } else {
            validCandles
        }

        val closes = syncedCandles.map { it.close }
        val latestCandle = syncedCandles.last()
        val prevClose = roundPrice(
            previousCloseMeta?.takeIf { it > 0.0 }
                ?: BISTFallbackPrevClose(syncedCandles, timeframe)
                ?: currentPrice
        )
        val changeAmount = roundPrice(currentPrice - prevClose)
        val changePercent = if (prevClose > 0.0) ((currentPrice - prevClose) / prevClose) * 100.0 else 0.0

        val ema20Series = calculateEmaSeries(closes, 20)
        val ema50Series = calculateEmaSeries(closes, 50)
        val ema200Series = calculateEmaSeries(closes, 200)

        val ema20 = ema20Series.lastOrNull() ?: currentPrice
        val ema50 = ema50Series.lastOrNull() ?: ema20
        val ema200 = ema200Series.lastOrNull()

        val rsi14 = calculateRsi14(closes)
        val macd = calculateMacd(closes)
        val bollinger = calculateBollingerBands(closes, 20, 2.0)
        val atr14 = max(calculateAtr14(syncedCandles), currentPrice * 0.012)

        // Timeframe-accurate day high/low, volume ratio, and 5-day flow
        val intradayDayBars = if (timeframe == AnalysisTimeframe.SHORT_TERM) {
            val latestDay = BistRepository.tradingDayKey(latestCandle.timestampSec)
            syncedCandles.filter { BistRepository.tradingDayKey(it.timestampSec) == latestDay }
        } else {
            emptyList()
        }

        val rawDayHigh = dayHighMeta?.takeIf { it > 0.0 }
            ?: intradayDayBars.maxOfOrNull { it.high }
            ?: latestCandle.high
        val rawDayLow = dayLowMeta?.takeIf { it > 0.0 }
            ?: intradayDayBars.minOfOrNull { it.low }
            ?: latestCandle.low
        val effectiveDayHigh = roundPrice(max(rawDayHigh, currentPrice))
        val effectiveDayLow = roundPrice(min(rawDayLow, currentPrice))

        val latestVolume = liveVolumeMeta?.takeIf { it > 0L }
            ?: if (intradayDayBars.isNotEmpty()) intradayDayBars.sumOf { it.volume } else latestCandle.volume

        val avgVolume20: Double
        val volumeRatio: Double
        when (timeframe) {
            AnalysisTimeframe.SHORT_TERM -> {
                // Aggregate intraday 15m bars by trading day so daily volume compares apples-to-apples
                val dailyVols = syncedCandles
                    .groupBy { BistRepository.tradingDayKey(it.timestampSec) }
                    .values
                    .map { bars -> bars.sumOf { it.volume }.toDouble() }
                    .filter { it > 0.0 }
                avgVolume20 = (dailyVols.takeLast(min(5, dailyVols.size)).average().takeIf { !it.isNaN() }
                    ?: latestVolume.toDouble()).coerceAtLeast(1.0)
                volumeRatio = (latestVolume / avgVolume20).coerceIn(0.05, 12.0)
            }
            AnalysisTimeframe.LONG_TERM -> {
                // Compare this week's candle volume against 20-week average volume (not 1-day vs 1-week)
                val nonZeroWeeks = syncedCandles.takeLast(min(20, syncedCandles.size))
                    .map { it.volume.toDouble() }
                    .filter { it > 0.0 }
                avgVolume20 = (nonZeroWeeks.average().takeIf { !it.isNaN() } ?: 1.0).coerceAtLeast(1.0)
                val weeklyVol = max(latestCandle.volume, liveVolumeMeta ?: 0L).toDouble()
                volumeRatio = (weeklyVol / avgVolume20).coerceIn(0.05, 12.0)
            }
            else -> {
                val nonZeroDays = syncedCandles.takeLast(min(20, syncedCandles.size))
                    .map { it.volume.toDouble() }
                    .filter { it > 0.0 }
                avgVolume20 = (nonZeroDays.average().takeIf { !it.isNaN() } ?: 1.0).coerceAtLeast(1.0)
                volumeRatio = (latestVolume / avgVolume20).coerceIn(0.05, 12.0)
            }
        }

        val typicalPriceLatest = (effectiveDayHigh + effectiveDayLow + currentPrice) / 3.0
        val turnoverTl = typicalPriceLatest * latestVolume.toDouble()
        val netMoneyFlowTl = calculateSessionNetMoneyFlow(
            high = effectiveDayHigh,
            low = effectiveDayLow,
            close = currentPrice,
            previousClose = prevClose,
            turnoverTl = turnoverTl
        )
        val fiveDayMoneyFlowTl = if (timeframe == AnalysisTimeframe.SHORT_TERM) {
            calculateMultiDayMoneyFlow(syncedCandles, days = syncedCandles.size)
        } else {
            calculateMultiDayMoneyFlow(syncedCandles, days = 5)
        }
        val mfi14 = calculateMfi14(syncedCandles)

        val levels = validateLevels(
            currentPrice = currentPrice,
            atr14 = atr14,
            levels = calculateSupportResistance(syncedCandles, currentPrice, atr14)
        )
        val tradePlan = validateTradePlan(
            currentPrice = currentPrice,
            atr14 = atr14,
            levels = levels,
            plan = buildTradePlan(
                currentPrice = currentPrice,
                ema20 = ema20,
                ema50 = ema50,
                bollinger = bollinger,
                atr14 = atr14,
                levels = levels,
                riskProfile = riskProfile
            ),
            riskProfile = riskProfile
        )

        val indicatorBreakdown = buildIndicatorsAndScore(
            currentPrice = currentPrice,
            dayHigh = effectiveDayHigh,
            ema20 = ema20,
            ema50 = ema50,
            ema200 = ema200,
            rsi14 = rsi14,
            mfi14 = mfi14,
            macd = macd,
            bollinger = bollinger,
            atr14 = atr14,
            volumeRatio = volumeRatio,
            changePercent = changePercent,
            netMoneyFlowTl = netMoneyFlowTl,
            fiveDayMoneyFlowTl = fiveDayMoneyFlowTl,
            tradePlan = tradePlan
        )

        val preBreakout = computePreBreakoutSetup(
            candles = syncedCandles,
            closes = closes,
            currentPrice = currentPrice,
            changePercent = changePercent,
            ema20Series = ema20Series,
            ema50Series = ema50Series,
            rsi14 = rsi14,
            macd = macd,
            bollinger = bollinger,
            atr14 = atr14,
            fiveDayMoneyFlowTl = fiveDayMoneyFlowTl,
            turnoverTl = turnoverTl,
            volumeRatio = volumeRatio,
            levels = levels,
            tradePlan = tradePlan,
            benchmark20dReturnPct = benchmark20dReturnPct
        )

        val dailySetup = validateDailySetup(
            currentPrice = currentPrice,
            atr14 = atr14,
            setup = computeDailyTradeSetup(
                symbol = stock.symbol,
                closes = closes,
                currentPrice = currentPrice,
                dayHigh = effectiveDayHigh,
                dayLow = effectiveDayLow,
                changePercent = changePercent,
                ema20 = ema20,
                ema50 = ema50,
                rsi14 = rsi14,
                mfi14 = mfi14,
                macd = macd,
                atr14 = atr14,
                turnoverTl = turnoverTl,
                netMoneyFlowTl = netMoneyFlowTl,
                fiveDayMoneyFlowTl = fiveDayMoneyFlowTl,
                volumeRatio = volumeRatio,
                preBreakout = preBreakout,
                riskProfile = riskProfile,
                benchmarkDailyChangePct = benchmarkDailyChangePct
            )
        )

        val action = scoreToAction(indicatorBreakdown.score)
        val summaryText = buildTurkishSummary(
            symbol = stock.symbol,
            currentPrice = currentPrice,
            action = action,
            rsi14 = rsi14,
            ema20 = ema20,
            ema50 = ema50,
            macdHistogram = macd.histogram,
            tradePlan = tradePlan,
            preBreakout = preBreakout
        )

        return StockAnalysis(
            symbol = stock.symbol,
            displayName = stock.name,
            sector = stock.sector,
            timeframe = timeframe,
            riskProfile = riskProfile,
            currentPrice = currentPrice,
            previousClose = prevClose,
            changeAmount = changeAmount,
            changePercent = changePercent,
            dayHigh = effectiveDayHigh,
            dayLow = effectiveDayLow,
            volume = latestVolume,
            avgVolume20 = avgVolume20,
            turnoverTl = turnoverTl,
            netMoneyFlowTl = netMoneyFlowTl,
            fiveDayMoneyFlowTl = fiveDayMoneyFlowTl,
            mfi14 = mfi14,
            candles = syncedCandles,
            ema20Series = ema20Series,
            ema50Series = ema50Series,
            rsi14 = rsi14,
            macdLine = macd.macdLine,
            macdSignal = macd.signalLine,
            macdHistogram = macd.histogram,
            bollingerUpper = roundPrice(bollinger.upper),
            bollingerMiddle = roundPrice(bollinger.middle),
            bollingerLower = roundPrice(bollinger.lower),
            atr14 = roundPrice(atr14),
            score = indicatorBreakdown.score,
            action = action,
            tradePlan = tradePlan,
            levels = levels,
            indicators = indicatorBreakdown.readings,
            preBreakout = preBreakout,
            dailySetup = dailySetup,
            summaryText = summaryText,
            lastUpdatedMillis = nowMillis
        )
    }

    private fun BISTFallbackPrevClose(
        candles: List<Candle>,
        timeframe: AnalysisTimeframe
    ): Double? {
        return BistRepository.resolvePreviousTradingDayClose(
            range = timeframe.yahooRange,
            interval = timeframe.yahooInterval,
            candles = candles,
            metaPreviousClose = null,
            metaChartPreviousClose = null
        )
    }

    fun calculateEmaSeries(values: List<Double>, period: Int): List<Double?> {
        if (values.size < period || period <= 0) return List(values.size) { null }
        val result = MutableList<Double?>(values.size) { null }
        val multiplier = 2.0 / (period + 1.0)
        var ema = values.subList(0, period).average()
        result[period - 1] = ema
        for (i in period until values.size) {
            ema = (values[i] - ema) * multiplier + ema
            result[i] = ema
        }
        return result
    }

    fun calculateRsi14(closes: List<Double>, period: Int = 14): Double {
        if (closes.size <= period) return 50.0
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val delta = closes[i] - closes[i - 1]
            if (delta >= 0.0) gainSum += delta else lossSum += -delta
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        for (i in (period + 1) until closes.size) {
            val delta = closes[i] - closes[i - 1]
            val gain = if (delta > 0.0) delta else 0.0
            val loss = if (delta < 0.0) -delta else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
        }
        if (avgLoss == 0.0) return if (avgGain == 0.0) 50.0 else 100.0
        val rs = avgGain / avgLoss
        return (100.0 - (100.0 / (1.0 + rs))).coerceIn(0.0, 100.0)
    }

    data class MacdResult(
        val macdLine: Double,
        val signalLine: Double,
        val histogram: Double,
        val prevHistogram: Double
    )

    fun calculateMacd(closes: List<Double>): MacdResult {
        if (closes.size < 27) return MacdResult(0.0, 0.0, 0.0, 0.0)
        val ema12 = calculateEmaSeries(closes, 12)
        val ema26 = calculateEmaSeries(closes, 26)
        val macdSeries = mutableListOf<Double>()
        for (i in closes.indices) {
            val fast = ema12[i]
            val slow = ema26[i]
            if (fast != null && slow != null) {
                macdSeries.add(fast - slow)
            }
        }
        if (macdSeries.isEmpty()) return MacdResult(0.0, 0.0, 0.0, 0.0)
        val signalSeries = calculateEmaSeries(macdSeries, min(9, macdSeries.size))
        val latestMacd = macdSeries.last()
        val latestSignal = signalSeries.lastOrNull() ?: latestMacd
        val latestHist = latestMacd - latestSignal
        val prevMacd = macdSeries.getOrNull(macdSeries.size - 2) ?: latestMacd
        val prevSig = signalSeries.getOrNull(signalSeries.size - 2) ?: latestSignal
        val prevHist = prevMacd - prevSig
        return MacdResult(latestMacd, latestSignal, latestHist, prevHist)
    }

    data class BollingerResult(
        val upper: Double,
        val middle: Double,
        val lower: Double,
        val percentB: Double
    )

    fun calculateBollingerBands(
        closes: List<Double>,
        period: Int = 20,
        stdDevMult: Double = 2.0
    ): BollingerResult {
        val window = closes.takeLast(min(period, closes.size))
        val mean = window.average().takeIf { it.isFinite() } ?: closes.last()
        val variance = window.map { (it - mean) * (it - mean) }.average()
            .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val stdDev = sqrt(variance)
        val upper = mean + stdDevMult * stdDev
        val lower = max(0.01, mean - stdDevMult * stdDev)
        val latest = closes.last()
        val width = upper - lower
        val percentB = if (width > 1e-6) ((latest - lower) / width).coerceIn(-0.2, 1.2) else 0.5
        return BollingerResult(upper, mean, lower, percentB)
    }

    fun calculateAtr14(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size < 2) return 0.0
        val trueRanges = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            val tr = max(
                cur.high - cur.low,
                max(abs(cur.high - prevClose), abs(cur.low - prevClose))
            )
            trueRanges.add(tr)
        }
        val effectivePeriod = min(period, trueRanges.size)
        var atr = trueRanges.subList(0, effectivePeriod).average()
        for (i in effectivePeriod until trueRanges.size) {
            atr = ((atr * (effectivePeriod - 1)) + trueRanges[i]) / effectivePeriod
        }
        return atr
    }

    fun calculateSessionNetMoneyFlow(
        high: Double,
        low: Double,
        close: Double,
        previousClose: Double,
        turnoverTl: Double
    ): Double {
        if (turnoverTl <= 0.0) return 0.0
        val range = high - low
        val mfm = if (range > 1e-6) {
            (((close - low) - (high - close)) / range).coerceIn(-1.0, 1.0)
        } else {
            when {
                close > previousClose -> 0.5
                close < previousClose -> -0.5
                else -> 0.0
            }
        }
        return turnoverTl * mfm
    }

    fun calculateMultiDayMoneyFlow(candles: List<Candle>, days: Int = 5): Double {
        if (candles.isEmpty()) return 0.0
        val start = max(0, candles.size - days)
        var sum = 0.0
        for (i in start until candles.size) {
            val c = candles[i]
            val prevClose = candles.getOrNull(i - 1)?.close ?: c.open
            val typical = (c.high + c.low + c.close) / 3.0
            val turnover = typical * c.volume.toDouble()
            sum += calculateSessionNetMoneyFlow(c.high, c.low, c.close, prevClose, turnover)
        }
        return sum
    }

    fun calculateMfi14(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size <= period) return 50.0
        var positiveFlow = 0.0
        var negativeFlow = 0.0
        val start = candles.size - period
        for (i in start until candles.size) {
            val cur = candles[i]
            val prev = candles[i - 1]
            val curTp = (cur.high + cur.low + cur.close) / 3.0
            val prevTp = (prev.high + prev.low + prev.close) / 3.0
            val rawFlow = curTp * cur.volume.toDouble()
            if (curTp >= prevTp) positiveFlow += rawFlow else negativeFlow += rawFlow
        }
        if (negativeFlow <= 1e-6) return if (positiveFlow <= 1e-6) 50.0 else 100.0
        val ratio = positiveFlow / negativeFlow
        return (100.0 - (100.0 / (1.0 + ratio))).coerceIn(0.0, 100.0)
    }

    private fun calculateSupportResistance(
        candles: List<Candle>,
        currentPrice: Double,
        atr14: Double
    ): SupportResistanceLevels {
        val recent20 = candles.takeLast(min(20, candles.size))
        val recent60 = candles.takeLast(min(60, candles.size))

        val high20 = recent20.maxOf { it.high }
        val low20 = recent20.minOf { it.low }
        val high60 = recent60.maxOf { it.high }
        val low60 = recent60.minOf { it.low }

        val pivot = (high20 + low20 + currentPrice) / 3.0
        val rawS1 = (2.0 * pivot) - high20
        val rawR1 = (2.0 * pivot) - low20
        val rawS2 = pivot - (high20 - low20)
        val rawR2 = pivot + (high20 - low20)

        val s1 = min(rawS1, currentPrice - 0.35 * atr14).coerceAtLeast(low60 * 0.92)
        val s2 = min(rawS2, s1 - 0.9 * atr14).coerceAtLeast(0.01)
        val r1 = max(rawR1, currentPrice + 0.45 * atr14)
        val r2 = max(max(rawR2, high60), r1 + 1.0 * atr14)

        return SupportResistanceLevels(
            s2 = roundPrice(s2),
            s1 = roundPrice(s1),
            pivot = roundPrice(pivot),
            r1 = roundPrice(r1),
            r2 = roundPrice(r2),
            swingLow20 = roundPrice(low20),
            swingHigh20 = roundPrice(high20)
        )
    }

    private fun buildTradePlan(
        currentPrice: Double,
        ema20: Double,
        ema50: Double,
        bollinger: BollingerResult,
        atr14: Double,
        levels: SupportResistanceLevels,
        riskProfile: RiskProfile
    ): TradePlan {
        // Gather candidate structural supports at or near currentPrice
        val supportCandidates = listOf(
            levels.s1,
            levels.swingLow20,
            ema20,
            ema50,
            bollinger.lower
        ).filter { it > 0.0 && it <= currentPrice * 1.015 }

        val maxPullbackFactor = when (riskProfile) {
            RiskProfile.CONSERVATIVE -> 2.1
            RiskProfile.BALANCED -> 1.5
            RiskProfile.AGGRESSIVE -> 0.95
        }

        val nearestSupport = supportCandidates
            .filter { currentPrice - it <= atr14 * maxPullbackFactor }
            .maxOrNull()
            ?: (currentPrice - atr14 * (maxPullbackFactor * 0.55))

        val halfZone = max(atr14 * (riskProfile.buyZoneWidthAtr / 2.0), currentPrice * 0.005)
        var buyZoneLow = (nearestSupport - halfZone).coerceAtLeast(currentPrice * 0.78).coerceAtLeast(0.01)
        var buyZoneHigh = (nearestSupport + halfZone).coerceAtMost(currentPrice * 1.015)

        if (buyZoneHigh <= buyZoneLow) {
            buyZoneHigh = buyZoneLow + max(atr14 * 0.35, currentPrice * 0.008)
        }

        val idealEntry = (buyZoneLow + buyZoneHigh) / 2.0
        val stopLoss = (buyZoneLow - atr14 * riskProfile.stopAtrMultiplier)
            .coerceAtLeast(0.01)
            .coerceAtMost(buyZoneLow - max(currentPrice * 0.01, 0.02))

        val riskPerShare = max(idealEntry - stopLoss, currentPrice * 0.012)

        val resistanceCandidates = listOf(
            levels.r1,
            levels.swingHigh20,
            bollinger.upper,
            levels.r2
        ).filter { it > buyZoneHigh + riskPerShare * 0.8 }

        val minTarget1 = max(currentPrice, buyZoneHigh) + riskPerShare * riskProfile.minRiskRewardTp1
        val nearestResistance = resistanceCandidates
            .filter { it >= minTarget1 * 0.96 }
            .minOrNull()

        val target1 = max(nearestResistance ?: minTarget1, minTarget1)
        val extendedTarget = max(
            levels.r2,
            idealEntry + riskPerShare * riskProfile.target2Multiplier
        )
        val target2 = max(extendedTarget, target1 + max(atr14 * 1.25, riskPerShare * 0.85))

        val rBuyLow = roundPrice(buyZoneLow)
        val rBuyHigh = roundPrice(max(buyZoneHigh, rBuyLow + 0.02))
        val rEntry = roundPrice((rBuyLow + rBuyHigh) / 2.0)
        val rStop = roundPrice(min(stopLoss, rBuyLow - 0.02).coerceAtLeast(0.01))
        val rTarget1 = roundPrice(max(target1, rBuyHigh + 0.04))
        val rTarget2 = roundPrice(max(target2, rTarget1 + 0.04))

        val finalRisk = max(rEntry - rStop, 0.01)
        val rr1 = (rTarget1 - rEntry) / finalRisk
        val rr2 = (rTarget2 - rEntry) / finalRisk

        val upsideTp1Pct = ((rTarget1 - rEntry) / rEntry) * 100.0
        val upsideTp2Pct = ((rTarget2 - rEntry) / rEntry) * 100.0
        val riskPct = ((rEntry - rStop) / rEntry) * 100.0

        val isInBuyZone = currentPrice in (rBuyLow * 0.995)..(rBuyHigh * 1.008)
        val isAtSellTarget = currentPrice >= rTarget1 * 0.985

        val distanceToBuyZonePct = when {
            isInBuyZone -> 0.0
            currentPrice > rBuyHigh -> ((rBuyHigh - currentPrice) / currentPrice) * 100.0
            else -> ((rBuyLow - currentPrice) / currentPrice) * 100.0
        }

        val entryStatusLabel = when {
            isAtSellTarget -> "Satım Hedefinde"
            isInBuyZone -> "Alım Bölgesinde"
            currentPrice < rBuyLow -> "Destek Altında (Temkinli)"
            abs(distanceToBuyZonePct) <= 2.5 -> "Alım Bölgesine Yakın"
            else -> "Geri Çekilme Beklenebilir"
        }

        return TradePlan(
            buyZoneLow = rBuyLow,
            buyZoneHigh = rBuyHigh,
            idealEntry = rEntry,
            target1 = rTarget1,
            target2 = rTarget2,
            stopLoss = rStop,
            riskRewardTp1 = rr1,
            riskRewardTp2 = rr2,
            upsideTp1Pct = upsideTp1Pct,
            upsideTp2Pct = upsideTp2Pct,
            riskPct = riskPct,
            distanceToBuyZonePct = distanceToBuyZonePct,
            entryStatusLabel = entryStatusLabel,
            isCurrentlyInBuyZone = isInBuyZone,
            isCurrentlyAtSellTarget = isAtSellTarget
        )
    }

    /**
     * VERİ DOĞRULAMA (Rule 3a):
     * Guarantees strict structural ordering: s2 < s1 < currentPrice < r1 < r2.
     * Any invalid level is recalculated cleanly from currentPrice and ATR.
     */
    fun validateLevels(
        currentPrice: Double,
        atr14: Double,
        levels: SupportResistanceLevels
    ): SupportResistanceLevels {
        val price = roundPrice(currentPrice.coerceAtLeast(0.05))
        val safeAtr = max(if (atr14.isFinite() && atr14 > 0.0) atr14 else price * 0.02, price * 0.01)
        val minStep = max(0.01, roundPrice(price * 0.004))

        val validS1 = if (levels.s1.isFinite() && levels.s1 > 0.01 && levels.s1 < price - minStep * 0.5) {
            roundPrice(levels.s1)
        } else {
            roundPrice((price - safeAtr * 1.15).coerceAtLeast(0.02))
        }.let { if (it >= price) roundPrice((price - minStep).coerceAtLeast(0.02)) else it }

        val validS2 = if (levels.s2.isFinite() && levels.s2 > 0.01 && levels.s2 < validS1 - minStep * 0.5) {
            roundPrice(levels.s2)
        } else {
            roundPrice((validS1 - safeAtr * 1.10).coerceAtLeast(0.01))
        }.let { if (it >= validS1) roundPrice((validS1 - minStep).coerceAtLeast(0.01)) else it }

        val validR1 = if (levels.r1.isFinite() && levels.r1 > price + minStep * 0.5) {
            roundPrice(levels.r1)
        } else {
            roundPrice(price + safeAtr * 1.25)
        }.let { if (it <= price) roundPrice(price + minStep) else it }

        val validR2 = if (levels.r2.isFinite() && levels.r2 > validR1 + minStep * 0.5) {
            roundPrice(levels.r2)
        } else {
            roundPrice(validR1 + safeAtr * 1.20)
        }.let { if (it <= validR1) roundPrice(validR1 + minStep) else it }

        return levels.copy(
            s2 = validS2,
            s1 = validS1,
            pivot = if (levels.pivot.isFinite() && levels.pivot > 0.0) roundPrice(levels.pivot) else price,
            r1 = validR1,
            r2 = validR2
        )
    }

    /**
     * VERİ DOĞRULAMA (Rule 3a & 3b):
     * - stopLoss MUST be strictly < currentPrice
     * - target1 MUST be strictly > currentPrice, target2 > target1
     * - If buy zone is > 5% away from currentPrice, isCurrentlyInBuyZone MUST be false
     *   and entryStatusLabel MUST NEVER say "Alım Bölgesinde".
     */
    fun validateTradePlan(
        currentPrice: Double,
        atr14: Double,
        plan: TradePlan,
        levels: SupportResistanceLevels? = null,
        riskProfile: RiskProfile = RiskProfile.BALANCED
    ): TradePlan {
        val price = roundPrice(currentPrice.coerceAtLeast(0.05))
        val safeAtr = max(if (atr14.isFinite() && atr14 > 0.0) atr14 else price * 0.02, price * 0.01)
        val minStep = max(0.01, roundPrice(price * 0.004))

        val buyLow = roundPrice(
            if (plan.buyZoneLow.isFinite() && plan.buyZoneLow > 0.01) plan.buyZoneLow else price - safeAtr * 0.8
        ).coerceAtLeast(0.02)
        val buyHigh = roundPrice(
            max(
                if (plan.buyZoneHigh.isFinite() && plan.buyZoneHigh > 0.01) plan.buyZoneHigh else price,
                buyLow + minStep
            )
        )
        val idealEntry = roundPrice(((buyLow + buyHigh) / 2.0).coerceIn(buyLow, buyHigh))

        // Stop-loss MUST always be strictly below currentPrice (and below buyLow when intact)
        val stopWasValid = plan.stopLoss.isFinite() && plan.stopLoss > 0.01 && plan.stopLoss < price
        val validStop = if (stopWasValid) {
            roundPrice(plan.stopLoss)
        } else {
            val anchor = min(price, buyLow)
            val fallback = levels?.s1?.takeIf { it > 0.01 && it < price } ?: (anchor - safeAtr * riskProfile.stopAtrMultiplier)
            roundPrice(min(fallback, price - max(safeAtr * 0.85, minStep * 2.0)).coerceAtLeast(0.01))
        }

        // Target 1 MUST always be strictly above currentPrice, Target 2 strictly above Target 1
        val t1WasValid = plan.target1.isFinite() && plan.target1 > price
        val validT1 = if (t1WasValid) {
            roundPrice(plan.target1)
        } else {
            val fallbackR1 = levels?.r1?.takeIf { it > price } ?: (price + safeAtr * 1.8)
            roundPrice(max(fallbackR1, price + max(safeAtr * 1.4, minStep * 3.0)))
        }

        val t2WasValid = plan.target2.isFinite() && plan.target2 > validT1
        val validT2 = if (t2WasValid) {
            roundPrice(plan.target2)
        } else {
            val fallbackR2 = levels?.r2?.takeIf { it > validT1 } ?: (validT1 + safeAtr * 1.5)
            roundPrice(max(fallbackR2, validT1 + max(safeAtr * 1.1, minStep * 2.0)))
        }

        val entryAnchor = if (idealEntry > validStop && validT1 > idealEntry) idealEntry else price
        val riskDenom = max(entryAnchor - validStop, 0.01)
        val upsideTp1Pct = ((validT1 - entryAnchor) / entryAnchor) * 100.0
        val upsideTp2Pct = ((validT2 - entryAnchor) / entryAnchor) * 100.0
        val riskPct = ((entryAnchor - validStop) / entryAnchor) * 100.0
        val rr1 = ((validT1 - entryAnchor) / riskDenom).coerceAtLeast(0.0)
        val rr2 = ((validT2 - entryAnchor) / riskDenom).coerceAtLeast(0.0)

        // Distance from current price to buy zone — Rule 3b: > 5% away is NEVER "Alım Bölgesinde"
        val rawDistancePct = when {
            price in buyLow..buyHigh -> 0.0
            price > buyHigh -> ((buyHigh - price) / price) * 100.0
            else -> ((buyLow - price) / price) * 100.0
        }
        val absDistancePct = abs(rawDistancePct)
        val isFarFromBuyZone = absDistancePct > 5.0
        val isInBuyZone = !isFarFromBuyZone && (price in (buyLow * 0.995)..(buyHigh * 1.008))
        val isAtSellTarget = false

        val entryStatusLabel = when {
            isFarFromBuyZone -> "Alım Bölgesinden Uzak"
            isInBuyZone -> "Alım Bölgesinde"
            price < buyLow -> "Destek Altında (Temkinli)"
            absDistancePct <= 2.5 -> "Alım Bölgesine Yakın"
            else -> "Geri Çekilme Beklenebilir"
        }

        return plan.copy(
            buyZoneLow = buyLow,
            buyZoneHigh = buyHigh,
            idealEntry = idealEntry,
            target1 = validT1,
            target2 = validT2,
            stopLoss = validStop,
            riskRewardTp1 = rr1,
            riskRewardTp2 = rr2,
            upsideTp1Pct = upsideTp1Pct,
            upsideTp2Pct = upsideTp2Pct,
            riskPct = riskPct,
            distanceToBuyZonePct = rawDistancePct,
            entryStatusLabel = entryStatusLabel,
            isCurrentlyInBuyZone = isInBuyZone,
            isCurrentlyAtSellTarget = isAtSellTarget
        )
    }

    /**
     * Ensures DailyTradeSetup levels also strictly obey stopLoss < currentPrice < target1 < target2.
     */
    fun validateDailySetup(
        currentPrice: Double,
        atr14: Double,
        setup: DailyTradeSetup
    ): DailyTradeSetup {
        val price = roundPrice(currentPrice.coerceAtLeast(0.05))
        val safeAtr = max(if (atr14.isFinite() && atr14 > 0.0) atr14 else price * 0.018, price * 0.01)
        val minStep = max(0.01, roundPrice(price * 0.004))

        val stopValid = setup.stopLoss.isFinite() && setup.stopLoss > 0.01 && setup.stopLoss < price
        val t1Valid = setup.target1.isFinite() && setup.target1 > price
        val t2Valid = setup.target2.isFinite() && setup.target2 > setup.target1
        if (stopValid && t1Valid && t2Valid) return setup

        val validStop = if (stopValid) {
            roundPrice(setup.stopLoss)
        } else {
            roundPrice((price - max(safeAtr * 0.85, minStep * 2.0)).coerceAtLeast(0.01))
        }
        val validT1 = if (t1Valid) {
            roundPrice(setup.target1)
        } else {
            roundPrice(price + max(safeAtr * 1.15, minStep * 2.0))
        }
        val validT2 = if (t2Valid) {
            roundPrice(setup.target2)
        } else {
            roundPrice(validT1 + max(safeAtr * 0.9, minStep * 2.0))
        }

        val anchor = if (setup.idealEntry > validStop && validT1 > setup.idealEntry) setup.idealEntry else price
        val risk = max(anchor - validStop, 0.01)
        val tp1Pct = ((validT1 - anchor) / anchor) * 100.0
        val tp2Pct = ((validT2 - anchor) / anchor) * 100.0
        val stopRiskPct = ((anchor - validStop) / anchor) * 100.0
        val rr1 = ((validT1 - anchor) / risk).coerceAtLeast(0.0)
        val rr2 = ((validT2 - anchor) / risk).coerceAtLeast(0.0)

        return setup.copy(
            stopLoss = validStop,
            target1 = validT1,
            target2 = validT2,
            target1Pct = tp1Pct,
            target2Pct = tp2Pct,
            stopRiskPct = stopRiskPct,
            riskReward1 = rr1,
            riskReward2 = rr2
        )
    }

    private data class IndicatorBreakdown(
        val score: Int,
        val readings: List<IndicatorReading>
    )

    private fun buildIndicatorsAndScore(
        currentPrice: Double,
        dayHigh: Double,
        ema20: Double,
        ema50: Double,
        ema200: Double?,
        rsi14: Double,
        mfi14: Double,
        macd: MacdResult,
        bollinger: BollingerResult,
        atr14: Double,
        volumeRatio: Double,
        changePercent: Double,
        netMoneyFlowTl: Double,
        fiveDayMoneyFlowTl: Double,
        tradePlan: TradePlan
    ): IndicatorBreakdown {
        var score = 0
        val readings = mutableListOf<IndicatorReading>()

        // Detect structural trend regime so oversold oscillators never trigger false GÜÇLÜ AL in falling knives
        val isConfirmedDowntrend = currentPrice < ema20 && ema20 < ema50
        val isBelowBothEmas = currentPrice < ema20 && currentPrice < ema50
        val macdRising = macd.histogram > macd.prevHistogram

        // 1. RSI (14) — trend-aware weighting up to +/- 24
        val rsiSignal: IndicatorSignal
        val rsiNote: String
        when {
            rsi14 <= 32.0 -> {
                if (isConfirmedDowntrend) {
                    score += if (macdRising) 4 else -6
                    rsiSignal = IndicatorSignal.NEUTRAL
                    rsiNote = "Düşüş trendinde aşırı satım — dip dönüş teyidi olmadan alım riskli"
                } else {
                    score += 20
                    rsiSignal = IndicatorSignal.BULLISH
                    rsiNote = "Aşırı satım bölgesinde destekten tepki alımı potansiyeli"
                }
            }
            rsi14 <= 45.0 -> {
                if (isConfirmedDowntrend) {
                    score -= 4
                    rsiSignal = IndicatorSignal.NEUTRAL
                    rsiNote = "Zayıf momentum bölgesi, ortalamalar altında baskı sürüyor"
                } else {
                    score += 12
                    rsiSignal = IndicatorSignal.BULLISH
                    rsiNote = "Alım için sağlıklı momentum bölgesi"
                }
            }
            rsi14 < 62.0 -> {
                score += if (isConfirmedDowntrend) -2 else 5
                rsiSignal = IndicatorSignal.NEUTRAL
                rsiNote = "Dengeli momentum seyri"
            }
            rsi14 < 72.0 -> {
                score -= 10
                rsiSignal = IndicatorSignal.NEUTRAL
                rsiNote = "Yükseliş yorgunluğu, kâr satışı izlenmeli"
            }
            else -> {
                score -= 24
                rsiSignal = IndicatorSignal.BEARISH
                rsiNote = "Aşırı alım bölgesi, dirençte kâr realizasyonu riski"
            }
        }
        readings.add(
            IndicatorReading(
                name = "RSI (14)",
                valueFormatted = String.format(Locale("tr", "TR"), "%.1f", rsi14),
                signal = rsiSignal,
                note = rsiNote
            )
        )

        // 2. MACD (12, 26, 9) — weight up to +/- 22
        val macdSignal: IndicatorSignal
        val macdNote: String
        when {
            macd.histogram > 0.0 && macdRising -> {
                score += 22
                macdSignal = IndicatorSignal.BULLISH
                macdNote = "Pozitif bölgede güçlenen alım ivmesi"
            }
            macd.histogram > 0.0 -> {
                score += 10
                macdSignal = IndicatorSignal.BULLISH
                macdNote = "Sinyal çizgisi üzerinde pozitif görünüm"
            }
            macd.histogram <= 0.0 && macdRising -> {
                score += if (isConfirmedDowntrend) -4 else 4
                macdSignal = IndicatorSignal.NEUTRAL
                macdNote = "Negatif ivme zayıflıyor, dönüş onayı bekleniyor"
            }
            else -> {
                score -= 22
                macdSignal = IndicatorSignal.BEARISH
                macdNote = "Satış baskısı hakim, sinyal çizgisi altında"
            }
        }
        readings.add(
            IndicatorReading(
                name = "MACD (12,26)",
                valueFormatted = String.format(Locale("tr", "TR"), "%+.2f", macd.histogram),
                signal = macdSignal,
                note = macdNote
            )
        )

        // 3. Trend EMA 20 / EMA 50 — primary structural weight up to +/- 28
        val emaSignal: IndicatorSignal
        val emaNote: String
        when {
            currentPrice > ema20 && ema20 > ema50 -> {
                score += 26
                emaSignal = IndicatorSignal.BULLISH
                emaNote = "Fiyat EMA 20 ve EMA 50 üzerinde yükseliş trendinde"
            }
            currentPrice > ema50 -> {
                score += 10
                emaSignal = IndicatorSignal.BULLISH
                emaNote = "Orta vadeli EMA 50 desteği korunuyor"
            }
            isConfirmedDowntrend -> {
                score -= 28
                emaSignal = IndicatorSignal.BEARISH
                emaNote = "Düşüş trendi baskısı, fiyat EMA 20 ve EMA 50 altında"
            }
            else -> {
                score -= 8
                emaSignal = IndicatorSignal.NEUTRAL
                emaNote = "Yatay geçiş ve karar aşaması"
            }
        }
        readings.add(
            IndicatorReading(
                name = "EMA 20 / 50",
                valueFormatted = "${formatTlShort(ema20)} / ${formatTlShort(ema50)}",
                signal = emaSignal,
                note = emaNote
            )
        )

        // 4. Bollinger Bands (20, 2) — trend-aware weighting up to +/- 16
        val bbSignal: IndicatorSignal
        val bbNote: String
        when {
            bollinger.percentB <= 0.22 -> {
                if (isConfirmedDowntrend) {
                    score += if (macdRising) 0 else -8
                    bbSignal = IndicatorSignal.BEARISH
                    bbNote = "Düşüş trendinde alt bant baskısı — teyitsiz tepki alımı riskli"
                } else {
                    score += 14
                    bbSignal = IndicatorSignal.BULLISH
                    bbNote = "Alt banda yakın, destekten toparlanma bölgesi"
                }
            }
            bollinger.percentB >= 0.85 -> {
                score -= 16
                bbSignal = IndicatorSignal.BEARISH
                bbNote = "Üst banda dayandı, kâr satışı bölgesi"
            }
            else -> {
                score += 2
                bbSignal = IndicatorSignal.NEUTRAL
                bbNote = "Kanal ortasında dengeli fiyatlama"
            }
        }
        readings.add(
            IndicatorReading(
                name = "Bollinger %B",
                valueFormatted = "%${(bollinger.percentB * 100.0).roundToInt()}",
                signal = bbSignal,
                note = bbNote
            )
        )

        // 5. Volume Confirmation — weight up to +/- 10
        val volSignal: IndicatorSignal
        val volNote: String
        when {
            volumeRatio >= 1.35 && changePercent >= 0.0 -> {
                score += 10
                volSignal = IndicatorSignal.BULLISH
                volNote = "Ortalamanın üzerinde hacimle yükseliş onayı"
            }
            volumeRatio >= 1.35 && changePercent < 0.0 -> {
                score -= 10
                volSignal = IndicatorSignal.BEARISH
                volNote = "Yüksek hacimli satış baskısı"
            }
            else -> {
                volSignal = IndicatorSignal.NEUTRAL
                volNote = "Hacim 20 günlük ortalama civarında"
            }
        }
        readings.add(
            IndicatorReading(
                name = "Hacim Oranı",
                valueFormatted = String.format(Locale("tr", "TR"), "%.2fx", volumeRatio),
                signal = volSignal,
                note = volNote
            )
        )

        // 6. ATR Volatility
        val atrPct = (atr14 / currentPrice) * 100.0
        val atrNote = when {
            atrPct >= 4.5 -> "Yüksek oynaklık, kademeli emir önerilir"
            atrPct >= 2.2 -> "Normal BIST oynaklık bandı"
            else -> "Düşük oynaklık, sıkışma bölgesi"
        }
        readings.add(
            IndicatorReading(
                name = "ATR (14)",
                valueFormatted = "${formatTlShort(atr14)} (%${String.format(Locale("tr", "TR"), "%.1f", atrPct)})",
                signal = IndicatorSignal.NEUTRAL,
                note = atrNote
            )
        )

        // 7. MFI (14) + 5-Day Net Money Flow Alignment
        val mfiSignal: IndicatorSignal
        val mfiNote: String
        when {
            mfi14 <= 25.0 -> {
                if (isConfirmedDowntrend || fiveDayMoneyFlowTl < 0.0) {
                    score -= 6
                    mfiSignal = IndicatorSignal.BEARISH
                    mfiNote = "Para çıkışı ve zayıf alıcı ilgisi sürüyor"
                } else {
                    score += 8
                    mfiSignal = IndicatorSignal.BULLISH
                    mfiNote = "Para akışı aşırı satımda, kurumsal toplama izlenebilir"
                }
            }
            mfi14 >= 78.0 -> {
                score -= 8
                mfiSignal = IndicatorSignal.BEARISH
                mfiNote = "Yüksek para girişi sonrası doygunluk, kâr satışı riski"
            }
            mfi14 >= 55.0 -> {
                score += 6
                mfiSignal = IndicatorSignal.BULLISH
                mfiNote = "Hacim destekli pozitif para girişi"
            }
            else -> {
                mfiSignal = IndicatorSignal.NEUTRAL
                mfiNote = "Dengeli para akışı"
            }
        }
        readings.add(
            IndicatorReading(
                name = "MFI (14) Para Akışı",
                valueFormatted = String.format(Locale("tr", "TR"), "%.1f", mfi14),
                signal = mfiSignal,
                note = mfiNote
            )
        )

        // Multi-day + session net money flow reinforcement
        when {
            fiveDayMoneyFlowTl < 0.0 && netMoneyFlowTl < 0.0 -> score -= 10
            fiveDayMoneyFlowTl < 0.0 -> score -= 6
            fiveDayMoneyFlowTl > 0.0 && netMoneyFlowTl > 0.0 -> score += 8
            fiveDayMoneyFlowTl > 0.0 -> score += 4
        }

        if (ema200 != null) {
            if (currentPrice > ema200) score += 6 else score -= 6
        }

        // Trade plan zone adjustment — only reward buy zone when trend is not falling apart
        if (tradePlan.isCurrentlyInBuyZone && tradePlan.riskRewardTp1 >= 1.5) {
            if (!isConfirmedDowntrend || (macdRising && netMoneyFlowTl > 0.0 && fiveDayMoneyFlowTl >= 0.0)) {
                score += 8
            }
        } else if (tradePlan.isCurrentlyAtSellTarget) {
            score -= 10
        }

        // Hard trend-safety cap: a confirmed bearish downtrend below EMA20 & EMA50 with negative MACD
        // can NEVER produce a false BUY or STRONG_BUY signal.
        if (isConfirmedDowntrend && macd.histogram <= 0.0) {
            score = min(score, if (fiveDayMoneyFlowTl < 0.0) -16 else 8)
        } else if (isBelowBothEmas && fiveDayMoneyFlowTl < 0.0) {
            score = min(score, 12)
        }

        // Hard anti-chase & overbought veto cap: NEVER emit BUY / STRONG_BUY on chased/overbought stocks
        val distFromHighRatio = if (dayHigh > 0.0) ((dayHigh - currentPrice) / dayHigh).coerceAtLeast(0.0) else 1.0
        val nearDayHighChase = distFromHighRatio <= 0.005 && changePercent > 3.0
        if (changePercent > 4.0 || mfi14 > 78.0 || rsi14 > 72.0 || nearDayHighChase) {
            score = min(score, 10)
        }

        return IndicatorBreakdown(
            score = score.coerceIn(-100, 100),
            readings = readings
        )
    }

    private fun scoreToAction(score: Int): SignalAction = when {
        score >= 42 -> SignalAction.STRONG_BUY
        score >= 16 -> SignalAction.BUY
        score > -16 -> SignalAction.HOLD
        score > -42 -> SignalAction.SELL
        else -> SignalAction.STRONG_SELL
    }

    private fun computePreBreakoutSetup(
        candles: List<Candle>,
        closes: List<Double>,
        currentPrice: Double,
        changePercent: Double,
        ema20Series: List<Double?>,
        ema50Series: List<Double?>,
        rsi14: Double,
        macd: MacdResult,
        bollinger: BollingerResult,
        atr14: Double,
        fiveDayMoneyFlowTl: Double,
        turnoverTl: Double,
        volumeRatio: Double,
        levels: SupportResistanceLevels,
        tradePlan: TradePlan,
        benchmark20dReturnPct: Double?
    ): PreBreakoutSetup {
        val catalysts = mutableListOf<PreBreakoutCatalyst>()
        var readiness = 22

        val ema20 = ema20Series.lastOrNull() ?: currentPrice
        val ema50 = ema50Series.lastOrNull() ?: ema20
        val ema20Prev = ema20Series.getOrNull(ema20Series.size - 4) ?: ema20

        // 1. Bollinger Band Squeeze (Volatility Compression)
        val currentBwPct = if (bollinger.middle > 0.0) {
            ((bollinger.upper - bollinger.lower) / bollinger.middle) * 100.0
        } else {
            10.0
        }
        val historicalBandwidths = mutableListOf<Double>()
        if (closes.size >= 30) {
            val lookbackStart = max(20, closes.size - 60)
            for (endIdx in lookbackStart..closes.size) {
                val bb = calculateBollingerBands(closes.subList(0, endIdx), 20, 2.0)
                if (bb.middle > 0.0) {
                    historicalBandwidths.add(((bb.upper - bb.lower) / bb.middle) * 100.0)
                }
            }
        }
        val sortedBw = historicalBandwidths.sorted()
        val bwPercentile25 = sortedBw.getOrNull((sortedBw.size * 0.28).toInt()) ?: 11.5
        val isSqueezeActive = currentBwPct <= max(bwPercentile25, 8.5) && currentBwPct <= 14.5
        if (isSqueezeActive) {
            readiness += 19
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "Bollinger Sıkışması",
                    detail = "Volatilite %${String.format(Locale("tr", "TR"), "%.1f", currentBwPct)} bandına daraldı; sert yön kırılımı potansiyeli",
                    isPositive = true
                )
            )
        }

        // 2. Breakout Trigger Proximity (Coiling right beneath 20-day resistance)
        val recent15High = candles.takeLast(min(15, candles.size)).maxOf { it.high }
        val rawTrigger = max(recent15High, max(levels.r1 * 0.995, currentPrice + atr14 * 0.2))
        val breakoutTriggerPrice = roundPrice(max(rawTrigger, currentPrice * 1.005))
        val breakoutDistancePct = ((breakoutTriggerPrice - currentPrice) / currentPrice) * 100.0
        val isCoilingUnderResistance = breakoutDistancePct in 0.4..5.2 && currentPrice >= ema20 * 0.985
        if (isCoilingUnderResistance) {
            readiness += 18
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "Kırılım Eşiğinde",
                    detail = "${formatTlShort(breakoutTriggerPrice)} ₺ direncine %${String.format(Locale("tr", "TR"), "%.1f", breakoutDistancePct)} kaldı",
                    isPositive = true
                )
            )
        }

        // 3. Silent Accumulation (OBV rising while price consolidates + 5-day positive money flow)
        val obvAccumulationDetected = detectObvAccumulation(candles, fiveDayMoneyFlowTl, turnoverTl)
        if (obvAccumulationDetected) {
            readiness += 18
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "Sessiz Birikim (OBV ↑)",
                    detail = "Fiyat patlama yapmadan kurumsal hacim ve 5 günlük net para girişi birikiyor",
                    isPositive = true
                )
            )
        }

        // 4. Bullish RSI Divergence (Higher RSI low vs flat/lower price low)
        val bullishDivergence = detectBullishRsiDivergence(closes)
        if (bullishDivergence) {
            readiness += 16
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "Pozitif RSI Uyumsuzluğu",
                    detail = "Fiyat dipte taban yaparken RSI daha yüksek dip oluşturuyor (erken dönüş)",
                    isPositive = true
                )
            )
        }

        // 5. MACD Histogram turning upward from negative or fresh bullish crossover
        val macdTurningUp = macd.histogram > macd.prevHistogram && macd.histogram > -atr14 * 0.35
        if (macdTurningUp) {
            readiness += 11
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "MACD İvme Dönüşü",
                    detail = if (macd.histogram > 0.0) {
                        "Pozitif bölgede güçlenen alıcı ivmesi"
                    } else {
                        "Satış baskısı sönümleniyor, sıfır çizgisine yönelim var"
                    },
                    isPositive = true
                )
            )
        }

        // 6. EMA 20/50 Bullish Alignment or Golden Cross Convergence
        val emaGapPct = abs(ema20 - ema50) / max(ema50, 0.01) * 100.0
        val ema20Rising = ema20 > ema20Prev
        val emaConvergingBullish = (ema20 >= ema50 && currentPrice >= ema20 * 0.98 && ema20Rising) ||
            (ema20 < ema50 && emaGapPct <= 2.2 && ema20Rising && currentPrice > ema20)
        if (emaConvergingBullish) {
            readiness += 10
            catalysts.add(
                PreBreakoutCatalyst(
                    title = if (ema20 < ema50) "Altın Kesişim Yaklaşıyor" else "Trend Desteği Güçlü",
                    detail = "EMA 20 yukarı eğimli ve fiyat hareketli ortalamalarca destekleniyor",
                    isPositive = true
                )
            )
        }

        // 7. Relative Strength vs BIST 100 (20-day Alpha)
        val stock20dReturn = if (closes.size >= 21) {
            val base = closes[closes.size - 21]
            if (base > 0.0) ((currentPrice - base) / base) * 100.0 else null
        } else {
            null
        }
        val rsAlpha = if (stock20dReturn != null && benchmark20dReturnPct != null) {
            stock20dReturn - benchmark20dReturnPct
        } else {
            null
        }
        if (rsAlpha != null && rsAlpha >= 2.0) {
            readiness += 9
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "BIST 100'den Güçlü",
                    detail = "Son 20 günde endekse göre +%${String.format(Locale("tr", "TR"), "%.1f", rsAlpha)} rölatif güç (Alpha)",
                    isPositive = true
                )
            )
        } else if (rsAlpha != null && rsAlpha <= -6.0) {
            readiness -= 8
        }

        // 8. Risk/Reward & Buy Zone Bonus
        if (tradePlan.isCurrentlyInBuyZone && tradePlan.riskRewardTp1 >= 1.6) {
            readiness += 9
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "İdeal Risk / Ödül Bölgesi",
                    detail = "Fiyat destek alım bandında, ilk hedef için R/Ö oranı 1:${String.format(Locale("tr", "TR"), "%.1f", tradePlan.riskRewardTp1)}",
                    isPositive = true
                )
            )
        }

        // 9. Anti-Chase Guard (Penalize already-spiked / overbought stocks so Radar stays PRE-rally!)
        val extensionAboveEma20Pct = ((currentPrice - ema20) / max(ema20, 0.01)) * 100.0
        val isOverextended = rsi14 >= 72.0 || changePercent >= 6.8 || extensionAboveEma20Pct >= 11.5
        if (isOverextended) {
            readiness -= 28
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "Aşırı Uzama Uyarısı",
                    detail = "Yükselişin önemli bölümü gerçekleşmiş; zirveden kovalamak yerine geri çekilme beklenmeli",
                    isPositive = false
                )
            )
        }

        // 10. Structural Downtrend Guard
        val isDowntrendWeak = currentPrice < ema20 && ema20 < ema50 && !bullishDivergence && fiveDayMoneyFlowTl < 0.0
        if (isDowntrendWeak) {
            readiness -= 22
            catalysts.add(
                PreBreakoutCatalyst(
                    title = "Dağıtım / Düşüş Baskısı",
                    detail = "Ortalamaların altında ve 5 günlük net para çıkışı sürüyor",
                    isPositive = false
                )
            )
        }

        // Volume dry-up or early surge nuance
        if (volumeRatio in 1.15..2.4 && changePercent in -0.5..3.8) {
            readiness += 6
        }

        val finalScore = readiness.coerceIn(5, 98)

        val stage = when {
            isOverextended -> BreakoutStage.OVEREXTENDED
            isDowntrendWeak && finalScore < 45 -> BreakoutStage.WEAK_STRUCTURE
            (isSqueezeActive || isCoilingUnderResistance) && finalScore >= 62 -> BreakoutStage.BREAKOUT_IMMINENT
            obvAccumulationDetected && finalScore >= 56 -> BreakoutStage.SILENT_ACCUMULATION
            (bullishDivergence || rsi14 <= 38.0) && macdTurningUp && finalScore >= 48 -> BreakoutStage.DIP_REVERSAL
            ema20 >= ema50 && currentPrice >= ema50 && finalScore >= 50 -> BreakoutStage.TREND_CONTINUATION
            else -> BreakoutStage.WEAK_STRUCTURE
        }

        val executionSteps = listOf(
            "1. Kademe (%50): ${formatTlShort(tradePlan.buyZoneLow)} – ${formatTlShort(tradePlan.buyZoneHigh)} ₺ destek bandında kademeli alım.",
            "2. Kademe (%50): ${formatTlShort(breakoutTriggerPrice)} ₺ üzerinde hacimli günlük kapanışta kırılım onayıyla ekleme.",
            "Kâr & Koruma: ${formatTlShort(tradePlan.target1)} ₺ ilk hedefte %50 kâr realizasyonu, kalan lot için stop maliyet veya ${formatTlShort(tradePlan.stopLoss)} ₺ disiplininde izleme."
        )

        return PreBreakoutSetup(
            readinessScore = finalScore,
            stage = stage,
            breakoutTriggerPrice = breakoutTriggerPrice,
            breakoutDistancePct = breakoutDistancePct,
            bollingerBandwidthPct = currentBwPct,
            isSqueezeActive = isSqueezeActive,
            obvAccumulationDetected = obvAccumulationDetected,
            bullishDivergenceDetected = bullishDivergence,
            macdTurningUp = macdTurningUp,
            emaConvergingBullish = emaConvergingBullish,
            relativeStrengthVsBist100Pct = rsAlpha,
            catalysts = catalysts.take(5),
            executionSteps = executionSteps
        )
    }

    private fun detectObvAccumulation(
        candles: List<Candle>,
        fiveDayMoneyFlowTl: Double,
        turnoverTl: Double
    ): Boolean {
        if (candles.size < 20) return false
        val window = candles.takeLast(20)
        var obv = 0.0
        val obvSeries = mutableListOf<Double>()
        obvSeries.add(0.0)
        for (i in 1 until window.size) {
            val delta = when {
                window[i].close > window[i - 1].close -> window[i].volume.toDouble()
                window[i].close < window[i - 1].close -> -window[i].volume.toDouble()
                else -> 0.0
            }
            obv += delta
            obvSeries.add(obv)
        }
        val firstHalfAvgObv = obvSeries.subList(0, 10).average()
        val secondHalfAvgObv = obvSeries.subList(10, obvSeries.size).average()
        val priceChange20 = (window.last().close - window.first().close) / max(window.first().close, 0.01) * 100.0
        val obvRising = secondHalfAvgObv > firstHalfAvgObv && obvSeries.last() > obvSeries[obvSeries.size - 6]
        val moneyFlowSupportive = fiveDayMoneyFlowTl > turnoverTl * 0.12
        // Quiet accumulation: OBV & money flow rising while price hasn't gone parabolic yet
        return (obvRising && priceChange20 in -6.0..9.5) || (moneyFlowSupportive && priceChange20 in -4.0..7.5)
    }

    private fun detectBullishRsiDivergence(closes: List<Double>): Boolean {
        if (closes.size < 32) return false
        val recentCloses = closes.takeLast(18)
        val firstSlice = recentCloses.subList(0, 9)
        val secondSlice = recentCloses.subList(9, recentCloses.size)
        val low1IdxLocal = firstSlice.indices.minByOrNull { firstSlice[it] } ?: return false
        val low2IdxLocal = secondSlice.indices.minByOrNull { secondSlice[it] } ?: return false

        val low1Price = firstSlice[low1IdxLocal]
        val low2Price = secondSlice[low2IdxLocal]

        val globalIdx1 = closes.size - 18 + low1IdxLocal
        val globalIdx2 = closes.size - 18 + 9 + low2IdxLocal
        if (globalIdx1 < 15 || globalIdx2 <= globalIdx1) return false

        val rsi1 = calculateRsi14(closes.subList(0, globalIdx1 + 1))
        val rsi2 = calculateRsi14(closes.subList(0, globalIdx2 + 1))

        // Price made equal/lower low (within 1.5%) while RSI printed a clearly higher low in weak zone
        return low2Price <= low1Price * 1.015 && rsi2 >= rsi1 + 3.5 && rsi1 <= 46.0
    }

    private fun computeDailyTradeSetup(
        symbol: String,
        closes: List<Double>,
        currentPrice: Double,
        dayHigh: Double,
        dayLow: Double,
        changePercent: Double,
        ema20: Double,
        ema50: Double,
        rsi14: Double,
        mfi14: Double,
        macd: MacdResult,
        atr14: Double,
        turnoverTl: Double,
        netMoneyFlowTl: Double,
        fiveDayMoneyFlowTl: Double,
        volumeRatio: Double,
        preBreakout: PreBreakoutSetup,
        riskProfile: RiskProfile,
        benchmarkDailyChangePct: Double?
    ): DailyTradeSetup {
        val ema9 = calculateEmaSeries(closes, 9).lastOrNull() ?: currentPrice
        val reasons = mutableListOf<String>()
        var dailyScore = 25

        // Tight intraday / 1-2 day entry, stop, and targets driven by real daily ATR
        val dailyMoveUnit = atr14.coerceIn(currentPrice * 0.014, currentPrice * 0.055)
        val stopFactor = when (riskProfile) {
            RiskProfile.CONSERVATIVE -> 0.72
            RiskProfile.BALANCED -> 0.58
            RiskProfile.AGGRESSIVE -> 0.45
        }
        val entryLow = roundPrice(max(currentPrice - dailyMoveUnit * 0.36, dayLow * 0.996).coerceAtLeast(0.01))
        val entryHigh = roundPrice(max(currentPrice + dailyMoveUnit * 0.08, entryLow + 0.02))
        val idealEntry = roundPrice((entryLow + entryHigh) / 2.0)

        val rawStop = entryLow - dailyMoveUnit * stopFactor
        val stopLoss = roundPrice(min(rawStop, entryLow - max(currentPrice * 0.008, 0.02)).coerceAtLeast(0.01))
        val dailyRisk = max(idealEntry - stopLoss, currentPrice * 0.008)

        val rrFloor1 = when (riskProfile) {
            RiskProfile.CONSERVATIVE -> 1.55
            RiskProfile.BALANCED -> 1.75
            RiskProfile.AGGRESSIVE -> 2.0
        }
        val target1 = roundPrice(max(idealEntry + dailyRisk * rrFloor1, entryHigh + dailyMoveUnit * 0.65))
        val target2 = roundPrice(max(target1 + dailyMoveUnit * 0.65, idealEntry + dailyRisk * (rrFloor1 + 1.15)))

        val tp1Pct = ((target1 - idealEntry) / idealEntry) * 100.0
        val tp2Pct = ((target2 - idealEntry) / idealEntry) * 100.0
        val stopRiskPct = ((idealEntry - stopLoss) / idealEntry) * 100.0
        val rr1 = (target1 - idealEntry) / dailyRisk
        val rr2 = (target2 - idealEntry) / dailyRisk

        // 1. Liquidity & Active Volume Gate (Essential for BIST daily trading!)
        when {
            turnoverTl >= 1_000_000_000.0 && volumeRatio >= 1.15 -> {
                dailyScore += 18
                reasons.add("Yüksek likidite ve ortalamanın %${((volumeRatio - 1.0) * 100.0).roundToInt()} üzerinde hacim")
            }
            turnoverTl >= 300_000_000.0 -> {
                dailyScore += 11
                reasons.add("Gün içi rahat giriş-çıkış için güçlü TL işlem hacmi")
            }
            turnoverTl < 60_000_000.0 -> {
                dailyScore -= 12
            }
        }

        // 2. Intraday Buyer Control & Net Money Inflow
        val dayRange = max(dayHigh - dayLow, 0.001)
        val closeInDayRange = ((currentPrice - dayLow) / dayRange).coerceIn(0.0, 1.0)
        if (netMoneyFlowTl > 0.0 && closeInDayRange >= 0.58) {
            dailyScore += 17
            reasons.add("Gün içi net para girişi ve alıcıların güçlü kontrolü")
        } else if (netMoneyFlowTl < 0.0 && closeInDayRange < 0.35) {
            dailyScore -= 16
        }

        // 3. Short-term Trend & Momentum Alignment (EMA 9 > EMA 20, healthy RSI, rising MACD)
        if (currentPrice >= ema9 * 0.992 && ema9 >= ema20 * 0.995) {
            dailyScore += 13
            reasons.add("Fiyat EMA 9 ve EMA 20 kısa vade trendi üzerinde")
        } else if (currentPrice < ema20 && ema20 < ema50) {
            dailyScore -= 12
        }

        if (rsi14 in 44.0..66.0 && macd.histogram >= macd.prevHistogram) {
            dailyScore += 12
            reasons.add("RSI (${rsi14.roundToInt()}) aşırı alıma girmeden pozitif momentumda")
        } else if (rsi14 > 74.0) {
            dailyScore -= 18
        }

        // 4. Intraday Relative Strength vs BIST 100
        val intradayAlpha = benchmarkDailyChangePct?.let { changePercent - it }
        if (intradayAlpha != null && intradayAlpha >= 0.8 && changePercent in 0.0..5.2) {
            dailyScore += 11
            reasons.add("Bugün BIST 100'den +%${String.format(Locale("tr", "TR"), "%.1f", intradayAlpha)} daha güçlü")
        } else if (intradayAlpha != null && intradayAlpha <= -2.2) {
            dailyScore -= 10
        }

        // 5. Pre-Breakout / Volatility Sweet Spot Bonus
        val atrPct = (atr14 / currentPrice) * 100.0
        if (atrPct in 1.8..5.6) {
            dailyScore += 6
        }
        if (preBreakout.readinessScore >= 65 && preBreakout.stage != BreakoutStage.OVEREXTENDED) {
            dailyScore += 11
            reasons.add("${preBreakout.stage.label} (${preBreakout.readinessScore}/100) kırılım desteği")
        }
        if (fiveDayMoneyFlowTl > 0.0 && mfi14 in 45.0..75.0) {
            dailyScore += 6
        }

        // 6. Anti-Chase Guard for Daily Trades (Never suggest chasing +6.2%+ daily surges near ceiling!)
        val isChaseRisk = changePercent >= 6.2 || rsi14 >= 74.0
        if (isChaseRisk) {
            dailyScore -= 26
        }

        val finalDailyScore = dailyScore.coerceIn(5, 98)
        val verdict = when {
            isChaseRisk -> DailyVerdict.AVOID
            finalDailyScore >= 72 && netMoneyFlowTl >= 0.0 -> DailyVerdict.TOP_PICK
            finalDailyScore >= 58 -> DailyVerdict.STRONG_DAILY
            finalDailyScore >= 44 -> DailyVerdict.WATCH
            else -> DailyVerdict.AVOID
        }

        if (reasons.isEmpty()) {
            reasons.add(
                if (isChaseRisk) {
                    "Gün içinde sert yükseldiği için geri çekilme beklenmeli"
                } else {
                    "Sıkı stop (${formatTlShort(stopLoss)} ₺) ile 1:${String.format(Locale("tr", "TR"), "%.1f", rr1)} günlük risk/ödül planı"
                }
            )
        }

        val dailyNote = when (verdict) {
            DailyVerdict.TOP_PICK ->
                "$symbol bugünkü likidite, para girişi ve kısa vade momentumuyla gün içi en dengeli kurulumu sunuyor. ${formatTlShort(entryLow)}–${formatTlShort(entryHigh)} ₺ bandı giriş, ${formatTlShort(target1)} ₺ ilk günlük kâr al, ${formatTlShort(stopLoss)} ₺ sıkı stop olarak takip edilebilir."
            DailyVerdict.STRONG_DAILY ->
                "$symbol günlük işlem için pozitif momentum taşıyor. ${formatTlShort(stopLoss)} ₺ altı kapanışlarda stop disiplini korunarak ${formatTlShort(target1)} ₺ hedefi izlenebilir."
            DailyVerdict.WATCH ->
                "$symbol şu an bekleme/izleme bölgesinde; gün içi hacimli para girişi teyidi olmadan acele edilmemeli."
            DailyVerdict.AVOID ->
                "$symbol bugün kısa vade risk/ödül açısından temkin gerektiriyor; zirveden kovalamak veya zayıf tahtada işlem açmak yerine destek teyidi beklenmeli."
        }

        return DailyTradeSetup(
            dailyScore = finalDailyScore,
            verdict = verdict,
            entryLow = entryLow,
            entryHigh = entryHigh,
            idealEntry = idealEntry,
            target1 = target1,
            target2 = target2,
            stopLoss = stopLoss,
            target1Pct = tp1Pct,
            target2Pct = tp2Pct,
            stopRiskPct = stopRiskPct,
            riskReward1 = rr1,
            riskReward2 = rr2,
            intradayAlphaVsBist100Pct = intradayAlpha,
            reasons = reasons.take(3),
            dailyNote = dailyNote
        )
    }

    private fun buildTurkishSummary(
        symbol: String,
        currentPrice: Double,
        action: SignalAction,
        rsi14: Double,
        ema20: Double,
        ema50: Double,
        macdHistogram: Double,
        tradePlan: TradePlan,
        preBreakout: PreBreakoutSetup
    ): String {
        val stageNote = "${preBreakout.stage.label} (Hazırlık Skoru: ${preBreakout.readinessScore}/100)."
        val trendPart = when {
            currentPrice > ema20 && ema20 > ema50 -> "$symbol yükseliş trendinde işlem görüyor"
            currentPrice < ema20 && ema20 < ema50 -> "$symbol kısa-orta vadeli ortalamaların altında baskı altında"
            else -> "$symbol konsolidasyon bölgesinde güç topluyor"
        }
        val zonePart = when {
            tradePlan.isCurrentlyInBuyZone ->
                "Fiyat şu an ${formatTlShort(tradePlan.buyZoneLow)} – ${formatTlShort(tradePlan.buyZoneHigh)} ₺ alım bölgesinin içinde."
            tradePlan.isCurrentlyAtSellTarget ->
                "Fiyat ${formatTlShort(tradePlan.target1)} ₺ ilk satım hedefine ulaştı; kademeli kâr realizasyonu değerlendirilebilir."
            currentPrice > tradePlan.buyZoneHigh ->
                "Yeni giriş için ${formatTlShort(tradePlan.buyZoneLow)} – ${formatTlShort(tradePlan.buyZoneHigh)} ₺ desteğine çekilme veya ${formatTlShort(preBreakout.breakoutTriggerPrice)} ₺ üzeri hacimli kırılım takip edilebilir."
            else ->
                "Fiyat destek bandının altında; ${formatTlShort(tradePlan.stopLoss)} ₺ zarar kes disiplini korunmalı."
        }
        val momentumPart = when {
            preBreakout.isSqueezeActive -> "Bollinger sıkışması yakında sert hareket sinyali veriyor."
            rsi14 <= 35.0 -> "RSI (${String.format(Locale("tr", "TR"), "%.0f", rsi14)}) aşırı satıma yakın."
            rsi14 >= 70.0 -> "RSI (${String.format(Locale("tr", "TR"), "%.0f", rsi14)}) aşırı alım bölgesinde."
            macdHistogram > 0.0 -> "MACD pozitif ivmeyi destekliyor."
            else -> "MACD momentumu dönüş arıyor."
        }
        return "$stageNote $trendPart. $momentumPart $zonePart"
    }

    private fun formatTlShort(value: Double): String {
        return String.format(Locale("tr", "TR"), "%.2f", value)
    }

    fun roundPrice(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return kotlin.math.round(value * 100.0) / 100.0
    }
}
