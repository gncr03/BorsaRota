package com.example.data

import com.example.model.BotExitReason
import com.example.model.BotPosition
import com.example.model.BotStateSnapshot
import com.example.model.BotTradeRecord
import com.example.model.BreakoutStage
import com.example.model.CompanyFundamentals
import com.example.model.DailyVerdict
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MarketDepthProfile
import com.example.model.MasterDecisionReport
import com.example.model.MasterVerdict
import com.example.model.MicroBotConfig
import com.example.model.StockAnalysis
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic real-time 1%-2% Micro-Scalp Auto-Robot Engine tailored for small TL budgets
 * (500 TL - 10,000 TL) and Midas-compatible BIST whole-lot / tick-size order precision.
 *
 * Uses live BIST market prices for virtual paper execution + instant Midas order handoff alerts.
 */
object MicroScalpBotEngine {

    data class BotTickOutcome(
        val snapshot: BotStateSnapshot,
        val newlyOpened: List<BotPosition> = emptyList(),
        val newlyClosed: List<BotTradeRecord> = emptyList()
    )

    private const val REENTRY_COOLDOWN_MS = 10 * 60 * 1000L

    fun roundUpToBistTick(price: Double): Double {
        if (price <= 0.0) return 0.0
        val tick = MarketDepthEngine.bistTickSize(price)
        return TechnicalAnalysisEngine.roundPrice(ceil(price / tick) * tick)
    }

    fun roundDownToBistTick(price: Double): Double {
        if (price <= 0.0) return 0.0
        val tick = MarketDepthEngine.bistTickSize(price)
        return TechnicalAnalysisEngine.roundPrice(floor(price / tick) * tick).coerceAtLeast(tick)
    }

    fun processLiveTick(
        snapshot: BotStateSnapshot,
        analyses: Map<String, StockAnalysis>,
        masterReports: Map<String, MasterDecisionReport>,
        depths: Map<String, MarketDepthProfile>,
        macro: MacroAndNewsSnapshot?,
        fundamentalsBySymbol: Map<String, CompanyFundamentals> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): BotTickOutcome {
        if (analyses.isEmpty()) return BotTickOutcome(snapshot)

        val config = snapshot.config
        var cash = snapshot.cashBalanceTl
        val remainingOpen = mutableListOf<BotPosition>()
        val closedTrades = snapshot.closedTrades.toMutableList()
        val events = snapshot.recentEvents.toMutableList()
        val newlyClosed = mutableListOf<BotTradeRecord>()
        val newlyOpened = mutableListOf<BotPosition>()

        // 1. Mark-to-market all open positions & evaluate TP / Trailing Protect / SL exits
        for (pos in snapshot.openPositions) {
            val liveAnalysis = analyses[pos.symbol]
            val livePrice = liveAnalysis?.currentPrice?.takeIf { it > 0.0 } ?: pos.currentPrice
            val newHighest = max(pos.highestSeenPrice, livePrice)

            var updatedStop = pos.stopLossPrice
            var trailingActive = pos.trailingActivated
            if (config.trailingProtectEnabled && !trailingActive) {
                val triggerPrice = pos.entryPrice * (1.0 + (config.takeProfitPct * 0.65) / 100.0)
                if (newHighest >= triggerPrice) {
                    val breakEvenFloor = roundUpToBistTick(pos.entryPrice * 1.0015)
                    if (breakEvenFloor > updatedStop && breakEvenFloor < pos.targetSellPrice) {
                        updatedStop = breakEvenFloor
                        trailingActive = true
                        events.add(
                            0,
                            "${shortTime(nowMillis)} • ${pos.symbol} kâr koruma devreye girdi (Stop -> ${formatTr(updatedStop)} ₺)"
                        )
                    }
                }
            }

            val updatedPos = pos.copy(
                currentPrice = livePrice,
                highestSeenPrice = newHighest,
                stopLossPrice = updatedStop,
                trailingActivated = trailingActive
            )

            if (config.isRunning) {
                val exitReason: BotExitReason? = when {
                    livePrice >= updatedPos.targetSellPrice -> BotExitReason.TAKE_PROFIT
                    livePrice <= updatedPos.stopLossPrice ->
                        if (updatedPos.trailingActivated) BotExitReason.TRAILING_PROTECT else BotExitReason.STOP_LOSS
                    else -> null
                }

                if (exitReason != null) {
                    val record = closePositionInternal(updatedPos, livePrice, exitReason, config.commissionPct, nowMillis)
                    cash += (livePrice * updatedPos.quantityLots) - record.commissionTl
                    closedTrades.add(0, record)
                    newlyClosed += record
                    val sign = if (record.netPnlTl >= 0.0) "+" else ""
                    events.add(
                        0,
                        "${shortTime(nowMillis)} • ${exitReason.label}: ${record.symbol} (${record.quantityLots} lot @ ${formatTr(livePrice)} ₺ | $sign${formatTr(record.netPnlTl)} ₺)"
                    )
                    continue
                }
            }

            remainingOpen += updatedPos
        }

        // 2. If robot is active and slot + budget available, scan for best affordable 1%-2% scalp candidate
        if (config.isRunning && remainingOpen.size < config.maxConcurrentPositions) {
            val openSymbols = remainingOpen.map { it.symbol }.toSet()
            val recentlyClosedSymbols = closedTrades
                .filter { nowMillis - it.closedAtMillis < REENTRY_COOLDOWN_MS }
                .map { it.symbol }
                .toSet()

            val candidates = rankScalpCandidates(
                analyses = analyses.values,
                masterReports = masterReports,
                depths = depths,
                fundamentalsBySymbol = fundamentalsBySymbol,
                macro = macro,
                config = config,
                excludedSymbols = openSymbols + recentlyClosedSymbols
            )

            for ((analysis, report) in candidates) {
                if (remainingOpen.size >= config.maxConcurrentPositions) break
                val effectiveBudget = min(cash, config.perTradeBudgetTl)
                val price = analysis.currentPrice
                if (price <= 0.0 || effectiveBudget < price) continue

                val buyCommRate = (config.commissionPct / 100.0).coerceAtLeast(0.0)
                val maxAffordableLots = floor(effectiveBudget / (price * (1.0 + buyCommRate))).toInt()
                if (maxAffordableLots < 1) continue

                val grossCost = maxAffordableLots * price
                val entryCommission = grossCost * buyCommRate
                val totalDebit = grossCost + entryCommission
                if (totalDebit > cash + 1e-6) continue

                val targetPrice = roundUpToBistTick(price * (1.0 + config.takeProfitPct / 100.0))
                val stopPrice = roundDownToBistTick(price * (1.0 - config.stopLossPct / 100.0))
                val reason = buildEntryReason(analysis, report)

                val newPos = BotPosition(
                    id = "${analysis.symbol}_$nowMillis",
                    symbol = analysis.symbol,
                    displayName = analysis.displayName,
                    quantityLots = maxAffordableLots,
                    entryPrice = TechnicalAnalysisEngine.roundPrice(price),
                    currentPrice = TechnicalAnalysisEngine.roundPrice(price),
                    targetSellPrice = targetPrice,
                    stopLossPrice = stopPrice,
                    highestSeenPrice = TechnicalAnalysisEngine.roundPrice(price),
                    trailingActivated = false,
                    openedAtMillis = nowMillis,
                    entryReason = reason
                )

                cash -= totalDebit
                remainingOpen += newPos
                newlyOpened += newPos
                events.add(
                    0,
                    "${shortTime(nowMillis)} • OTOMATİK ALIM: ${newPos.symbol} (${newPos.quantityLots} lot @ ${formatTr(newPos.entryPrice)} ₺ | Hedef ${formatTr(targetPrice)} ₺)"
                )
            }
        }

        val updatedSnapshot = snapshot.copy(
            cashBalanceTl = TechnicalAnalysisEngine.roundPrice(cash.coerceAtLeast(0.0)),
            openPositions = remainingOpen,
            closedTrades = closedTrades.take(40),
            recentEvents = events.take(16)
        )

        return BotTickOutcome(
            snapshot = updatedSnapshot,
            newlyOpened = newlyOpened,
            newlyClosed = newlyClosed
        )
    }

    fun manualClosePosition(
        snapshot: BotStateSnapshot,
        positionId: String,
        livePriceOverride: Double? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): BotTickOutcome {
        val targetPos = snapshot.openPositions.firstOrNull { it.id == positionId }
            ?: return BotTickOutcome(snapshot)
        val exitPrice = livePriceOverride?.takeIf { it > 0.0 } ?: targetPos.currentPrice
        val record = closePositionInternal(
            pos = targetPos,
            exitPrice = exitPrice,
            reason = BotExitReason.MANUAL,
            commissionPct = snapshot.config.commissionPct,
            nowMillis = nowMillis
        )
        val proceeds = (exitPrice * targetPos.quantityLots) - record.commissionTl
        val sign = if (record.netPnlTl >= 0.0) "+" else ""
        val events = listOf(
            "${shortTime(nowMillis)} • MANUEL KAPATMA: ${record.symbol} (${record.quantityLots} lot @ ${formatTr(exitPrice)} ₺ | $sign${formatTr(record.netPnlTl)} ₺)"
        ) + snapshot.recentEvents

        val updated = snapshot.copy(
            cashBalanceTl = TechnicalAnalysisEngine.roundPrice((snapshot.cashBalanceTl + proceeds).coerceAtLeast(0.0)),
            openPositions = snapshot.openPositions.filterNot { it.id == positionId },
            closedTrades = (listOf(record) + snapshot.closedTrades).take(40),
            recentEvents = events.take(16)
        )
        return BotTickOutcome(snapshot = updated, newlyClosed = listOf(record))
    }

    fun resetLedger(config: MicroBotConfig, nowMillis: Long = System.currentTimeMillis()): BotStateSnapshot {
        return BotStateSnapshot(
            config = config.copy(isRunning = false),
            cashBalanceTl = config.startingCapitalTl,
            openPositions = emptyList(),
            closedTrades = emptyList(),
            recentEvents = listOf(
                "${shortTime(nowMillis)} • Sanal robot portföyü ${formatTr(config.startingCapitalTl)} ₺ ile sıfırlandı."
            )
        )
    }

    fun formatMidasOrderTicket(pos: BotPosition): String {
        val tr = Locale("tr", "TR")
        return buildString {
            appendLine("MİDAS MİKRO AL-SAT EMİR KARTI")
            appendLine("Hisse: ${pos.symbol} (${pos.displayName})")
            appendLine("Adet: ${pos.quantityLots} Lot (Tutar: ${String.format(tr, "%.2f ₺", pos.costTl)})")
            appendLine("Giriş / Limit Alım: ${String.format(tr, "%.2f ₺", pos.entryPrice)}")
            appendLine("Kâr Al Satış Limiti: ${String.format(tr, "%.2f ₺", pos.targetSellPrice)} (+%${String.format(tr, "%.1f", pos.targetProfitPct)})")
            appendLine("Zarar Kes (Stop): ${String.format(tr, "%.2f ₺", pos.stopLossPrice)}")
            append("Not: ${pos.entryReason}")
        }
    }

    private fun rankScalpCandidates(
        analyses: Collection<StockAnalysis>,
        masterReports: Map<String, MasterDecisionReport>,
        depths: Map<String, MarketDepthProfile>,
        fundamentalsBySymbol: Map<String, CompanyFundamentals>,
        macro: MacroAndNewsSnapshot?,
        config: MicroBotConfig,
        excludedSymbols: Set<String>
    ): List<Pair<StockAnalysis, MasterDecisionReport>> {
        val requiredUpside = (config.takeProfitPct * 0.85).coerceAtLeast(1.0)
        return analyses
            .asSequence()
            .filter { it.symbol !in excludedSymbols }
            .filter { it.currentPrice > 0.0 && it.currentPrice <= config.perTradeBudgetTl }
            .filter { it.turnoverTl >= 20_000_000.0 || it.volume >= 300_000L }
            .filter { it.changePercent in -1.5..4.5 }
            .filter { it.rsi14 in 36.0..69.0 }
            .filter { it.preBreakout.stage != BreakoutStage.OVEREXTENDED && it.dailySetup.verdict != DailyVerdict.AVOID }
            .filter { analysis ->
                val fund = fundamentalsBySymbol[analysis.symbol]
                fund == null || (!fund.hasSpkWarning && !(fund.isNetLossCompany && fund.financialHealthScore < 42))
            }
            .map { analysis ->
                val fund = fundamentalsBySymbol[analysis.symbol]
                val cachedReport = masterReports[analysis.symbol]
                val report = if (cachedReport != null && (fund == null || cachedReport.fundamentalIncluded)) {
                    cachedReport
                } else {
                    UnifiedAnalysisEngine.synthesize(
                        analysis = analysis,
                        depth = depths[analysis.symbol],
                        fundamentals = fund,
                        macro = macro
                    )
                }
                analysis to report
            }
            .filter { (analysis, report) ->
                val structuralTarget = max(report.refinedTarget1, analysis.tradePlan.target1)
                val headroomPct = ((structuralTarget - analysis.currentPrice) / analysis.currentPrice) * 100.0
                val hasBuyingSupport = analysis.netMoneyFlowTl >= 0.0 || analysis.score >= 22
                report.verdict != MasterVerdict.HIGH_RISK_AVOID &&
                    report.masterScore >= 60 &&
                    hasBuyingSupport &&
                    headroomPct >= requiredUpside
            }
            .sortedWith(
                compareByDescending<Pair<StockAnalysis, MasterDecisionReport>> { it.second.masterScore }
                    .thenByDescending { it.first.netMoneyFlowTl }
                    .thenByDescending { it.first.turnoverTl }
            )
            .toList()
    }

    private fun closePositionInternal(
        pos: BotPosition,
        exitPrice: Double,
        reason: BotExitReason,
        commissionPct: Double,
        nowMillis: Long
    ): BotTradeRecord {
        val grossPnl = (exitPrice - pos.entryPrice) * pos.quantityLots
        val commRate = (commissionPct / 100.0).coerceAtLeast(0.0)
        // Entry commission was already deducted on buy; record total round-trip commission transparently
        val exitComm = (exitPrice * pos.quantityLots) * commRate
        val entryComm = (pos.entryPrice * pos.quantityLots) * commRate
        val totalComm = entryComm + exitComm
        val netPnl = grossPnl - totalComm
        val netPct = if (pos.costTl > 0.0) (netPnl / pos.costTl) * 100.0 else 0.0

        return BotTradeRecord(
            id = "${pos.id}_closed_$nowMillis",
            symbol = pos.symbol,
            displayName = pos.displayName,
            quantityLots = pos.quantityLots,
            entryPrice = pos.entryPrice,
            exitPrice = TechnicalAnalysisEngine.roundPrice(exitPrice),
            grossPnlTl = TechnicalAnalysisEngine.roundPrice(grossPnl),
            commissionTl = TechnicalAnalysisEngine.roundPrice(totalComm),
            netPnlTl = TechnicalAnalysisEngine.roundPrice(netPnl),
            netPnlPct = netPnlPctRounded(netPct),
            exitReasonName = reason.name,
            openedAtMillis = pos.openedAtMillis,
            closedAtMillis = nowMillis
        )
    }

    private fun buildEntryReason(analysis: StockAnalysis, report: MasterDecisionReport): String {
        val parts = mutableListOf("Skor ${report.masterScore}")
        if (analysis.netMoneyFlowTl > 0.0) parts += "Net Para Girişi"
        if (analysis.preBreakout.isSqueezeActive) parts += "Sıkışma Kırılımı"
        else parts += "RSI ${analysis.rsi14.toInt()}"
        return parts.take(3).joinToString(" • ")
    }

    private fun netPnlPctRounded(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0

    private fun formatTr(v: Double): String = String.format(Locale("tr", "TR"), "%.2f", v)

    private fun shortTime(millis: Long): String {
        return SimpleDateFormat("HH:mm:ss", Locale("tr", "TR")).format(Date(millis))
    }
}
