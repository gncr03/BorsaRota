package com.example.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class MicroBotConfig(
    val isRunning: Boolean = false,
    val startingCapitalTl: Double = 2_500.0,
    val perTradeBudgetTl: Double = 1_000.0,
    val takeProfitPct: Double = 1.5,
    val stopLossPct: Double = 1.0,
    val maxConcurrentPositions: Int = 2,
    val commissionPct: Double = 0.0, // Midas BIST 0% komisyon varsayılan
    val trailingProtectEnabled: Boolean = true
)

@JsonClass(generateAdapter = true)
data class BotPosition(
    val id: String,
    val symbol: String,
    val displayName: String,
    val quantityLots: Int,
    val entryPrice: Double,
    val currentPrice: Double,
    val targetSellPrice: Double,
    val stopLossPrice: Double,
    val highestSeenPrice: Double,
    val trailingActivated: Boolean = false,
    val openedAtMillis: Long,
    val entryReason: String
) {
    val costTl: Double get() = entryPrice * quantityLots
    val currentValueTl: Double get() = currentPrice * quantityLots
    val unrealizedPnlTl: Double get() = (currentPrice - entryPrice) * quantityLots
    val unrealizedPnlPct: Double
        get() = if (entryPrice > 0.0) ((currentPrice - entryPrice) / entryPrice) * 100.0 else 0.0

    val targetProfitPct: Double
        get() = if (entryPrice > 0.0) ((targetSellPrice - entryPrice) / entryPrice) * 100.0 else 0.0

    val progressToTarget: Float
        get() {
            val span = (targetSellPrice - entryPrice).coerceAtLeast(0.01)
            return ((currentPrice - entryPrice) / span).toFloat().coerceIn(0f, 1f)
        }
}

enum class BotExitReason(val label: String) {
    TAKE_PROFIT("KÂR AL"),
    TRAILING_PROTECT("KÂR KORUMA"),
    STOP_LOSS("ZARAR KES"),
    MANUAL("MANUEL")
}

@JsonClass(generateAdapter = true)
data class BotTradeRecord(
    val id: String,
    val symbol: String,
    val displayName: String,
    val quantityLots: Int,
    val entryPrice: Double,
    val exitPrice: Double,
    val grossPnlTl: Double,
    val commissionTl: Double,
    val netPnlTl: Double,
    val netPnlPct: Double,
    val exitReasonName: String,
    val openedAtMillis: Long,
    val closedAtMillis: Long
) {
    val exitReason: BotExitReason
        get() = BotExitReason.entries.firstOrNull { it.name == exitReasonName } ?: BotExitReason.MANUAL
}

@JsonClass(generateAdapter = true)
data class BotStateSnapshot(
    val config: MicroBotConfig = MicroBotConfig(),
    val cashBalanceTl: Double = 2_500.0,
    val openPositions: List<BotPosition> = emptyList(),
    val closedTrades: List<BotTradeRecord> = emptyList(),
    val recentEvents: List<String> = emptyList()
) {
    val investedCostTl: Double get() = openPositions.sumOf { it.costTl }
    val openMarketValueTl: Double get() = openPositions.sumOf { it.currentValueTl }
    val totalEquityTl: Double get() = cashBalanceTl + openMarketValueTl
    val totalPnlTl: Double get() = totalEquityTl - config.startingCapitalTl
    val totalPnlPct: Double
        get() = if (config.startingCapitalTl > 0.0) (totalPnlTl / config.startingCapitalTl) * 100.0 else 0.0
    val realizedPnlTl: Double get() = closedTrades.sumOf { it.netPnlTl }
    val winCount: Int get() = closedTrades.count { it.netPnlTl > 0.0 }
    val lossCount: Int get() = closedTrades.count { it.netPnlTl <= 0.0 }
    val winRatePct: Double
        get() = if (closedTrades.isNotEmpty()) (winCount.toDouble() / closedTrades.size.toDouble()) * 100.0 else 0.0
}
