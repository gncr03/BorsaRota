package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.example.model.FinalConsensusDecision
import com.example.model.StockAnalysis
import com.example.ui.BistFormatters
import com.example.ui.BistUiState
import com.example.ui.FlowCategory
import com.example.ui.components.LiveSyncStatusPill
import com.example.ui.components.MarketErrorCard
import com.example.ui.components.SimpleVerdictBadge
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@Composable
fun MoneyFlowScreen(
    uiState: BistUiState,
    onSelectCategory: (FlowCategory) -> Unit,
    onOpenStock: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val activeList = when (uiState.selectedFlowCategory) {
        FlowCategory.INFLOW -> uiState.topInflowStocks
        FlowCategory.OUTFLOW -> uiState.topOutflowStocks
        FlowCategory.MOST_TRADED -> uiState.mostTradedStocks
    }

    val maxMetricValue = when (uiState.selectedFlowCategory) {
        FlowCategory.INFLOW -> activeList.maxOfOrNull { it.netMoneyFlowTl } ?: 1.0
        FlowCategory.OUTFLOW -> activeList.maxOfOrNull { abs(it.netMoneyFlowTl) } ?: 1.0
        FlowCategory.MOST_TRADED -> activeList.maxOfOrNull { it.turnoverTl } ?: 1.0
    }.coerceAtLeast(1.0)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "flow_overview_card") {
            MoneyFlowOverviewCard(
                totalTurnoverTl = uiState.totalScannedTurnoverTl,
                totalInflowTl = uiState.totalInflowTl,
                totalOutflowTl = uiState.totalOutflowTl,
                inflowCount = uiState.topInflowStocks.size,
                outflowCount = uiState.topOutflowStocks.size,
                volumeLeader = uiState.mostTradedStocks.firstOrNull(),
                isRefreshing = uiState.isScanning,
                autoRefreshEnabled = uiState.settings.autoRefreshEnabled,
                secondsUntilNextRefresh = uiState.secondsUntilNextRefresh,
                lastSyncedMillis = uiState.lastSyncedMillis,
                onRefresh = onRefresh
            )
        }

        item(key = "flow_category_selector") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowCategory.entries.forEach { category ->
                    val selected = uiState.selectedFlowCategory == category
                    val accent = when (category) {
                        FlowCategory.INFLOW -> marketColors.bullish
                        FlowCategory.OUTFLOW -> marketColors.bearish
                        FlowCategory.MOST_TRADED -> marketColors.neutral
                    }
                    val container = when (category) {
                        FlowCategory.INFLOW -> marketColors.bullishContainer
                        FlowCategory.OUTFLOW -> marketColors.bearishContainer
                        FlowCategory.MOST_TRADED -> marketColors.neutralContainer
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectCategory(category) },
                        label = {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("flow_category_${category.name}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = container,
                            selectedLabelColor = accent
                        )
                    )
                }
            }
        }

        if (uiState.scanError != null && uiState.analyses.isEmpty()) {
            item(key = "flow_error") {
                MarketErrorCard(message = uiState.scanError, onRetry = onRefresh)
            }
        } else if (uiState.isScanning && uiState.analyses.isEmpty()) {
            item(key = "flow_loading") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = marketColors.bullish)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Para girişi ve işlem hacmi hesaplanıyor...",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        } else if (activeList.isEmpty()) {
            item(key = "flow_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Bu kategoride şu an öne çıkan hisse bulunamadı",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Diğer sekmelere göz atabilir veya verileri yenileyebilirsiniz.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            itemsIndexed(
                items = activeList,
                key = { _, item -> "${uiState.selectedFlowCategory.name}_${item.symbol}" }
            ) { index, analysis ->
                FlowRankCard(
                    rank = index + 1,
                    category = uiState.selectedFlowCategory,
                    analysis = analysis,
                    finalDecision = uiState.finalDecisionFor(analysis),
                    maxMetricValue = maxMetricValue,
                    onClick = { onOpenStock(analysis.symbol) }
                )
            }
        }

        item(key = "flow_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MoneyFlowOverviewCard(
    totalTurnoverTl: Double,
    totalInflowTl: Double,
    totalOutflowTl: Double,
    inflowCount: Int,
    outflowCount: Int,
    volumeLeader: StockAnalysis?,
    isRefreshing: Boolean,
    autoRefreshEnabled: Boolean,
    secondsUntilNextRefresh: Int,
    lastSyncedMillis: Long?,
    onRefresh: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val totalFlowSum = max(totalInflowTl + totalOutflowTl, 1.0)
    val inflowRatio = (totalInflowTl / totalFlowSum).toFloat().coerceIn(0.08f, 0.92f)

    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.flow_header_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.flow_header_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("refresh_flow_button")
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

        Spacer(modifier = Modifier.height(10.dp))
        LiveSyncStatusPill(
            autoRefreshEnabled = autoRefreshEnabled,
            isSyncing = isRefreshing,
            secondsUntilNext = secondsUntilNextRefresh,
            lastSyncedMillis = lastSyncedMillis,
            onClick = onRefresh
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryStatPill(
                label = "Toplam Hacim",
                value = BistFormatters.formatCompactTl(totalTurnoverTl),
                accent = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            SummaryStatPill(
                label = "En Çok İşlem",
                value = volumeLeader?.let { "${it.symbol} (${BistFormatters.formatCompactTl(it.turnoverTl)})" } ?: "-",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1.25f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Inflow vs Outflow Balance Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Giriş ($inflowCount): +${BistFormatters.formatCompactTl(totalInflowTl)}",
                style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = marketColors.bullish
            )
            Text(
                text = "Çıkış ($outflowCount): -${BistFormatters.formatCompactTl(totalOutflowTl)}",
                style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = marketColors.bearish
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(marketColors.chartGrid)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(inflowRatio)
                    .background(marketColors.bullish)
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f - inflowRatio)
                    .background(marketColors.bearish)
            )
        }
    }
}

@Composable
private fun SummaryStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = NumericBodyStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FlowRankCard(
    rank: Int,
    category: FlowCategory,
    analysis: StockAnalysis,
    finalDecision: FinalConsensusDecision,
    maxMetricValue: Double,
    onClick: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val isUp = analysis.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish
    val volumeRatio = analysis.volume / max(analysis.avgVolume20, 1.0)

    val metricValue = when (category) {
        FlowCategory.INFLOW -> analysis.netMoneyFlowTl
        FlowCategory.OUTFLOW -> abs(analysis.netMoneyFlowTl)
        FlowCategory.MOST_TRADED -> analysis.turnoverTl
    }
    val barFraction = (metricValue / maxMetricValue).toFloat().coerceIn(0.06f, 1f)

    val accentColor = when (category) {
        FlowCategory.INFLOW -> marketColors.bullish
        FlowCategory.OUTFLOW -> marketColors.bearish
        FlowCategory.MOST_TRADED -> marketColors.neutral
    }
    val badgeBg = when (category) {
        FlowCategory.INFLOW -> marketColors.bullishContainer
        FlowCategory.OUTFLOW -> marketColors.bearishContainer
        FlowCategory.MOST_TRADED -> marketColors.neutralContainer
    }
    val primaryLabel = when (category) {
        FlowCategory.INFLOW -> "Günlük Net Para Girişi"
        FlowCategory.OUTFLOW -> "Günlük Net Para Çıkışı"
        FlowCategory.MOST_TRADED -> "Günlük İşlem Hacmi (TL)"
    }
    val primaryFormatted = when (category) {
        FlowCategory.INFLOW -> BistFormatters.formatSignedCompactTl(analysis.netMoneyFlowTl)
        FlowCategory.OUTFLOW -> BistFormatters.formatSignedCompactTl(analysis.netMoneyFlowTl)
        FlowCategory.MOST_TRADED -> BistFormatters.formatCompactTl(analysis.turnoverTl)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("flow_card_${category.name}_${analysis.symbol}")
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Rank Circle Badge
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (rank <= 3) badgeBg else MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "#$rank",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (rank <= 3) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(10.dp))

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
                        verdict = finalDecision.simpleDecision,
                        score100 = finalDecision.finalScore100
                    )
                }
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
                    style = NumericTitleStyle.copy(fontSize = 16.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = BistFormatters.formatPercent(analysis.changePercent),
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = changeColor
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Highlight Metric Row + Intensity Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when (category) {
                            FlowCategory.INFLOW -> Icons.Filled.ArrowUpward
                            FlowCategory.OUTFLOW -> Icons.Filled.ArrowDownward
                            FlowCategory.MOST_TRADED -> Icons.Filled.LocalFireDepartment
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = primaryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = primaryFormatted,
                    style = NumericTitleStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = accentColor
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(marketColors.chartGrid)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(barFraction)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accentColor)
                )
            }
            Spacer(modifier = Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when (category) {
                        FlowCategory.MOST_TRADED -> {
                            val flowLabel = if (analysis.netMoneyFlowTl >= 0.0) "Giriş" else "Çıkış"
                            "$flowLabel: ${BistFormatters.formatSignedCompactTl(analysis.netMoneyFlowTl)} • ${BistFormatters.formatVolume(analysis.volume)} lot"
                        }
                        else ->
                            "Hacim: ${BistFormatters.formatCompactTl(analysis.turnoverTl)} (${BistFormatters.formatVolume(analysis.volume)} lot)"
                    },
                    style = NumericLabelStyle.copy(fontSize = 11.sp),
                    color = when (category) {
                        FlowCategory.MOST_TRADED ->
                            if (analysis.netMoneyFlowTl >= 0.0) marketColors.bullish else marketColors.bearish
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = when (category) {
                        FlowCategory.MOST_TRADED ->
                            "Ort. ${String.format(Locale("tr", "TR"), "%.1fx", volumeRatio)}"
                        else ->
                            "5G: ${BistFormatters.formatSignedCompactTl(analysis.fiveDayMoneyFlowTl)}"
                    },
                    style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                    color = when (category) {
                        FlowCategory.MOST_TRADED -> accentColor
                        else -> if (analysis.fiveDayMoneyFlowTl >= 0.0) marketColors.bullish else marketColors.bearish
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Alım: ${BistFormatters.formatPricePlain(analysis.tradePlan.buyZoneLow)}–${BistFormatters.formatPricePlain(analysis.tradePlan.buyZoneHigh)} ₺",
                style = NumericLabelStyle.copy(fontSize = 11.sp),
                color = marketColors.bullish
            )
            Text(
                text = "Hedef: ${BistFormatters.formatPricePlain(analysis.tradePlan.target1)} ₺  •  MFI ${analysis.mfi14.toInt()}",
                style = NumericLabelStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
