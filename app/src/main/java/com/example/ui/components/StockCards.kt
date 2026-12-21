package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.FinalConsensusEngine
import com.example.model.FinalConsensusDecision
import com.example.model.MarketIndexQuote
import com.example.model.RiskProfile
import com.example.model.SignalAction
import com.example.model.SimpleVerdict
import com.example.model.StockAnalysis
import com.example.ui.BistFormatters
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle

@Composable
fun signalAccentColor(action: SignalAction): Color {
    val marketColors = LocalMarketColors.current
    return when (action) {
        SignalAction.STRONG_BUY, SignalAction.BUY -> marketColors.bullish
        SignalAction.HOLD -> marketColors.neutral
        SignalAction.SELL, SignalAction.STRONG_SELL -> marketColors.bearish
    }
}

@Composable
fun signalContainerColor(action: SignalAction): Color {
    val marketColors = LocalMarketColors.current
    return when (action) {
        SignalAction.STRONG_BUY, SignalAction.BUY -> marketColors.bullishContainer
        SignalAction.HOLD -> marketColors.neutralContainer
        SignalAction.SELL, SignalAction.STRONG_SELL -> marketColors.bearishContainer
    }
}

@Composable
fun simpleVerdictAccentColor(verdict: SimpleVerdict): Color {
    val marketColors = LocalMarketColors.current
    return when (verdict) {
        SimpleVerdict.AL -> marketColors.bullish
        SimpleVerdict.BEKLE -> marketColors.neutral
        SimpleVerdict.SAT -> marketColors.bearish
    }
}

@Composable
fun simpleVerdictContainerColor(verdict: SimpleVerdict): Color {
    val marketColors = LocalMarketColors.current
    return when (verdict) {
        SimpleVerdict.AL -> marketColors.bullishContainer
        SimpleVerdict.BEKLE -> marketColors.neutralContainer
        SimpleVerdict.SAT -> marketColors.bearishContainer
    }
}

@Composable
fun SimpleVerdictBadge(
    verdict: SimpleVerdict,
    score100: Int? = null,
    modifier: Modifier = Modifier
) {
    val accent = simpleVerdictAccentColor(verdict)
    val container = simpleVerdictContainerColor(verdict)
    val labelText = if (score100 != null) "${verdict.label} • $score100" else verdict.label
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(container)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = labelText,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
    }
}

@Composable
fun SignalBadge(
    action: SignalAction,
    modifier: Modifier = Modifier
) {
    val verdict = when (action) {
        SignalAction.STRONG_BUY, SignalAction.BUY -> SimpleVerdict.AL
        SignalAction.HOLD -> SimpleVerdict.BEKLE
        SignalAction.SELL, SignalAction.STRONG_SELL -> SimpleVerdict.SAT
    }
    SimpleVerdictBadge(verdict = verdict, modifier = modifier)
}

@Composable
fun LiveSyncStatusPill(
    autoRefreshEnabled: Boolean,
    isSyncing: Boolean,
    secondsUntilNext: Int,
    lastSyncedMillis: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "live_dot_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val dotColor = when {
        !autoRefreshEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isSyncing -> marketColors.neutral
        else -> marketColors.bullish
    }
    val textColor = when {
        !autoRefreshEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isSyncing -> marketColors.neutral
        else -> marketColors.bullish
    }
    val statusText = when {
        isSyncing -> "Güncelleniyor..."
        !autoRefreshEnabled -> "Manuel Mod"
        else -> "CANLI • ${secondsUntilNext}sn"
    }
    val timeSuffix = lastSyncedMillis?.let { " • ${BistFormatters.formatUpdatedTimeWithSeconds(it)}" } ?: ""

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (autoRefreshEnabled) marketColors.bullishContainer.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .border(
                1.dp,
                dotColor.copy(alpha = if (autoRefreshEnabled) 0.4f else 0.2f),
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .testTag("live_sync_status_pill")
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = if (autoRefreshEnabled) pulseAlpha else 0.7f))
        )
        Text(
            text = "$statusText$timeSuffix",
            style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
            color = textColor
        )
    }
}

@Composable
fun Bist100HeaderCard(
    bist100: MarketIndexQuote?,
    buyCount: Int,
    totalScanned: Int,
    riskProfile: RiskProfile,
    isRefreshing: Boolean,
    autoRefreshEnabled: Boolean,
    secondsUntilNextRefresh: Int,
    lastSyncedMillis: Long?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(marketColors.bullish)
                    )
                    Text(
                        text = stringResource(R.string.label_bist100),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = riskProfile.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (bist100 != null) {
                    val isUp = bist100.changePercent >= 0.0
                    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = BistFormatters.formatIndex(bist100.price),
                            style = NumericTitleStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isUp) marketColors.bullishContainer else marketColors.bearishContainer
                                )
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isUp) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                                contentDescription = null,
                                tint = changeColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = BistFormatters.formatPercent(bist100.changePercent),
                                style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                                color = changeColor
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Canlı veri yükleniyor...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("refresh_market_button")
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = marketColors.bullish
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.action_refresh),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        LiveSyncStatusPill(
            autoRefreshEnabled = autoRefreshEnabled,
            isSyncing = isRefreshing,
            secondsUntilNext = secondsUntilNextRefresh,
            lastSyncedMillis = lastSyncedMillis,
            onClick = onRefresh
        )

        if (totalScanned > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$totalScanned BIST hissesi analiz edildi",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$buyCount Alım Fırsatı",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (buyCount > 0) marketColors.bullish else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun StockScanCard(
    analysis: StockAnalysis,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    finalDecision: FinalConsensusDecision? = null,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val decision = finalDecision ?: FinalConsensusEngine.synthesize(analysis = analysis)
    val isUp = analysis.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish
    val plan = analysis.tradePlan

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (decision.isOpportunity) {
                    marketColors.bullish.copy(alpha = 0.50f)
                } else {
                    marketColors.cardBorder
                },
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .testTag("stock_card_${analysis.symbol}")
            .padding(14.dp)
    ) {
        // Top Row: Symbol, Name, Price, Star
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = analysis.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SimpleVerdictBadge(
                        verdict = decision.simpleDecision,
                        score100 = decision.finalScore100
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = analysis.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = BistFormatters.formatTl(analysis.currentPrice),
                    style = NumericTitleStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = BistFormatters.formatPercent(analysis.changePercent),
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = changeColor
                )
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("favorite_toggle_${analysis.symbol}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (isFavorite) {
                        stringResource(R.string.action_favorite_remove)
                    } else {
                        stringResource(R.string.action_favorite_add)
                    },
                    tint = if (isFavorite) marketColors.neutral else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Actionable Buy / Target / Stop Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LevelColumn(
                title = "Alım Bölgesi",
                value = "${BistFormatters.formatPricePlain(plan.buyZoneLow)}–${BistFormatters.formatPricePlain(plan.buyZoneHigh)}",
                accent = marketColors.bullish,
                modifier = Modifier.weight(1.25f)
            )
            LevelColumn(
                title = "Satım Hedefi",
                value = "${BistFormatters.formatPricePlain(plan.target1)} ₺",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1f),
                alignment = Alignment.CenterHorizontally
            )
            LevelColumn(
                title = "Zarar Kes",
                value = "${BistFormatters.formatPricePlain(plan.stopLoss)} ₺",
                accent = marketColors.bearish,
                modifier = Modifier.weight(0.95f),
                alignment = Alignment.End
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Money Inflow/Outflow & Trading Volume Strip
        StockFlowVolumeStrip(
            turnoverTl = analysis.turnoverTl,
            netMoneyFlowTl = analysis.netMoneyFlowTl,
            volumeLots = analysis.volume,
            fiveDayMoneyFlowTl = analysis.fiveDayMoneyFlowTl,
            modifier = Modifier.testTag("stock_flow_volume_${analysis.symbol}")
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Bottom Status & Risk/Reward metadata
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusText = decision.vetoReason ?: plan.entryStatusLabel
            val statusColor = when {
                decision.vetoReason != null -> marketColors.bearish
                plan.isCurrentlyInBuyZone -> marketColors.bullish
                plan.isCurrentlyAtSellTarget -> marketColors.neutral
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "RSI ${analysis.rsi14.toInt()} • MFI ${analysis.mfi14.toInt()} • R/Ö ${BistFormatters.formatRiskReward(plan.riskRewardTp1)}",
                style = NumericLabelStyle.copy(fontSize = 10.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun StockFlowVolumeStrip(
    turnoverTl: Double,
    netMoneyFlowTl: Double,
    volumeLots: Long? = null,
    fiveDayMoneyFlowTl: Double? = null,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val safeTurnover = if (turnoverTl.isFinite()) turnoverTl.coerceAtLeast(0.0) else 0.0
    val safeFlow = if (netMoneyFlowTl.isFinite()) netMoneyFlowTl else 0.0
    val isInflow = safeFlow >= 0.0
    val flowColor = if (isInflow) marketColors.bullish else marketColors.bearish
    val flowContainer = if (isInflow) marketColors.bullishContainer.copy(alpha = 0.45f)
    else marketColors.bearishContainer.copy(alpha = 0.45f)
    val flowTitle = if (isInflow) "Para Girişi" else "Para Çıkışı"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
            .border(0.8.dp, marketColors.cardBorder, RoundedCornerShape(11.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Trading Volume (TL + optional lot)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "İşlem Hacmi",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = BistFormatters.formatCompactTl(safeTurnover),
                    style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (volumeLots != null && volumeLots > 0L) {
                    Text(
                        text = "(${BistFormatters.formatVolume(volumeLots)} lot)",
                        style = NumericLabelStyle.copy(fontSize = 9.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right: Net Money Inflow / Outflow (+ optional 5-day flow)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(flowContainer)
                .border(0.8.dp, flowColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isInflow) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                contentDescription = flowTitle,
                tint = flowColor,
                modifier = Modifier.size(13.dp)
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = flowTitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = flowColor.copy(alpha = 0.9f)
                )
                val flowMain = BistFormatters.formatSignedCompactTl(safeFlow)
                val flow5Suffix = fiveDayMoneyFlowTl
                    ?.takeIf { it.isFinite() }
                    ?.let { " • 5G ${BistFormatters.formatSignedCompactTl(it)}" }
                    .orEmpty()
                Text(
                    text = "$flowMain$flow5Suffix",
                    style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = flowColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LevelColumn(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    alignment: Alignment.Horizontal = Alignment.Start
) {
    Column(modifier = modifier, horizontalAlignment = alignment) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = NumericBodyStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MarketErrorCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(marketColors.bearishContainer)
            .border(1.dp, marketColors.bearish.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = marketColors.bearish,
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.error_network_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier.testTag("retry_fetch_button")
        ) {
            Text(stringResource(R.string.action_retry))
        }
    }
}
