package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.HighOpportunityFilter
import com.example.model.HighOpportunityStock
import com.example.ui.BistFormatters
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle

@Composable
fun HighOpportunityCategoryHeader(
    allItems: List<HighOpportunityStock>,
    selectedFilter: HighOpportunityFilter,
    onSelectFilter: (HighOpportunityFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val totalCount = allItems.size
    val inBuyZoneCount = allItems.count { it.isInBuyZone }
    val avgUpsidePct = allItems
        .take(10)
        .map { it.upsideTp1Pct }
        .takeIf { it.isNotEmpty() }
        ?.average()

    val gradient = Brush.linearGradient(
        colors = listOf(
            marketColors.bullishContainer.copy(alpha = 0.90f),
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .border(1.2.dp, marketColors.bullish.copy(alpha = 0.50f), RoundedCornerShape(20.dp))
            .testTag("high_opportunity_category_header")
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(marketColors.bullish.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = marketColors.bullish,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Yüksek Alım Fırsatı & Potansiyel",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Yalnızca nihai kararı AL olan, skoru 75 üzeri en güçlü fırsatlar (0–10)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OpportunityKpiTile(
                label = "Yüksek Fırsat",
                value = "$totalCount Hisse",
                accent = marketColors.bullish,
                modifier = Modifier.weight(1f)
            )
            OpportunityKpiTile(
                label = "Alım Bölgesinde",
                value = "$inBuyZoneCount Hisse",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1f)
            )
            OpportunityKpiTile(
                label = "Ort. TP1 Pot.",
                value = avgUpsidePct?.let { BistFormatters.formatPercent(it) } ?: "-",
                accent = marketColors.emaFast,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HighOpportunityFilter.entries.forEach { filter ->
                val isSelected = selectedFilter == filter
                val matchCount = when (filter) {
                    HighOpportunityFilter.ALL -> allItems.size
                    HighOpportunityFilter.UPSIDE_5 -> allItems.count { it.upsideTp1Pct >= 5.0 }
                    HighOpportunityFilter.UPSIDE_8 -> allItems.count { it.upsideTp1Pct >= 8.0 }
                    HighOpportunityFilter.UPSIDE_12 -> allItems.count { it.upsideTp1Pct >= 12.0 }
                    HighOpportunityFilter.IN_BUY_ZONE -> allItems.count { it.isInBuyZone }
                }
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectFilter(filter) },
                    label = {
                        Text(
                            text = "${filter.label} ($matchCount)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    },
                    modifier = Modifier.testTag("high_opp_filter_${filter.name}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = marketColors.bullish,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }
    }
}

@Composable
private fun OpportunityKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
            .padding(horizontal = 9.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = NumericBodyStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HighOpportunityStockCard(
    rank: Int,
    item: HighOpportunityStock,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val isUp = item.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish
    val isTopTier = item.opportunityScore >= 75 || item.isInBuyZone
    val scoreAccent = when {
        item.opportunityScore >= 78 -> marketColors.bullish
        item.opportunityScore >= 66 -> marketColors.emaFast
        else -> marketColors.neutral
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (isTopTier) 1.3.dp else 1.dp,
                color = if (isTopTier) marketColors.bullish.copy(alpha = 0.55f) else marketColors.cardBorder,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .testTag("high_opp_card_${item.symbol}")
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OpportunityScoreRing(
                score = item.opportunityScore,
                rank = rank,
                accent = scoreAccent
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = item.bistTier,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "${item.displayName} • ${item.sector.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(marketColors.bullishContainer)
                        .border(1.dp, marketColors.bullish.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Pot. ${BistFormatters.formatPercent(item.upsideTp1Pct)}",
                        style = NumericLabelStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                        color = marketColors.bullish
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = BistFormatters.formatTl(item.currentPrice),
                        style = NumericTitleStyle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = BistFormatters.formatPercent(item.changePercent),
                        style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = changeColor
                    )
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("high_opp_fav_${item.symbol}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (isFavorite) "Takip listesinden çıkar" else "Takip listesine ekle",
                    tint = if (isFavorite) marketColors.neutral else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SimpleVerdictBadge(
                verdict = item.finalDecision,
                score100 = item.opportunityScore
            )

            item.highlights.forEach { tag ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = marketColors.emaFast,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1.2f)) {
                Text(
                    text = "Alım Bandı",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${BistFormatters.formatPricePlain(item.buyZoneLow)}–${BistFormatters.formatPricePlain(item.buyZoneHigh)}",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bullish,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "TP1 (${BistFormatters.formatPercent(item.upsideTp1Pct)})",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${BistFormatters.formatPricePlain(item.target1)} ₺",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.neutral
                )
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "TP2 (${BistFormatters.formatPercent(item.upsideTp2Pct)})",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${BistFormatters.formatPricePlain(item.target2)} ₺",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.emaFast
                )
            }
            Column(modifier = Modifier.weight(0.85f), horizontalAlignment = Alignment.End) {
                Text(
                    text = "Stop",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${BistFormatters.formatPricePlain(item.stopLoss)} ₺",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bearish
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        StockFlowVolumeStrip(
            turnoverTl = item.turnoverTl,
            netMoneyFlowTl = item.netMoneyFlowTl,
            volumeLots = item.analysis.volume,
            fiveDayMoneyFlowTl = item.analysis.fiveDayMoneyFlowTl,
            modifier = Modifier.testTag("high_opp_flow_volume_${item.symbol}")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "R/Ö ${BistFormatters.formatRiskReward(item.riskReward)} • RSI ${item.analysis.rsi14.toInt()} • MFI ${item.analysis.mfi14.toInt()}",
                style = NumericLabelStyle.copy(fontSize = 10.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Plan & AI",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = marketColors.bullish
                )
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = marketColors.bullish,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun OpportunityScoreRing(
    score: Int,
    rank: Int,
    accent: Color
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier = Modifier.size(46.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(46.dp)) {
            val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = (score.coerceIn(0, 100) / 100f) * 360f,
                useCenter = false,
                style = stroke
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = NumericLabelStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = "#$rank",
                style = NumericLabelStyle.copy(fontSize = 8.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
