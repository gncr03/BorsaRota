package com.example.ui.screens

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BreakoutStage
import com.example.model.StockAnalysis
import com.example.ui.BistFormatters
import com.example.ui.BistUiState
import com.example.ui.RadarFilter
import com.example.ui.components.LiveSyncStatusPill
import com.example.ui.components.MarketErrorCard
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle
import java.util.Locale

@Composable
fun PreBreakoutRadarScreen(
    uiState: BistUiState,
    onSelectFilter: (RadarFilter) -> Unit,
    onOpenStock: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val candidates = uiState.radarCandidates
    val highReadinessCount = uiState.analyses.values.count {
        it.preBreakout.readinessScore >= 60 && it.preBreakout.stage != BreakoutStage.OVEREXTENDED
    }
    val squeezeCount = uiState.analyses.values.count { it.preBreakout.isSqueezeActive }
    val avgUpsidePct = candidates
        .take(8)
        .map { it.tradePlan.upsideTp1Pct }
        .takeIf { it.isNotEmpty() }
        ?.average()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "radar_hero") {
            RadarHeroCard(
                highReadinessCount = highReadinessCount,
                squeezeCount = squeezeCount,
                avgUpsidePct = avgUpsidePct,
                bist100Label = uiState.bist100?.let {
                    "BIST 100 ${BistFormatters.formatIndex(it.price)} (${BistFormatters.formatPercent(it.changePercent)})"
                },
                isRefreshing = uiState.isScanning,
                autoRefreshEnabled = uiState.settings.autoRefreshEnabled,
                secondsUntilNextRefresh = uiState.secondsUntilNextRefresh,
                lastSyncedMillis = uiState.lastSyncedMillis,
                onRefresh = onRefresh
            )
        }

        item(key = "radar_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadarFilter.entries.forEach { filter ->
                    val selected = uiState.selectedRadarFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        },
                        modifier = Modifier.testTag("radar_filter_${filter.name}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = marketColors.bullishContainer,
                            selectedLabelColor = marketColors.bullish
                        )
                    )
                }
            }
        }

        if (uiState.scanError != null && uiState.analyses.isEmpty()) {
            item(key = "radar_error") {
                MarketErrorCard(message = uiState.scanError, onRetry = onRefresh)
            }
        } else if (uiState.isScanning && uiState.analyses.isEmpty()) {
            item(key = "radar_loading") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = marketColors.bullish)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Yükseliş öncesi BIST hisseleri taranıyor...",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Bollinger sıkışması, OBV birikimi, RSI uyumsuzluğu ve BIST 100 rölatif gücü ölçülüyor",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (candidates.isEmpty()) {
            item(key = "radar_empty") {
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
                        text = "Bu kategoride şu an sıkışma/birikim adayı yok",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Filtreyi 'En Güçlü Adaylar' yaparak tüm yükseliş öncesi kurulumları görebilirsiniz.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(candidates, key = { "radar_${it.symbol}" }) { analysis ->
                PreBreakoutRadarCard(
                    analysis = analysis,
                    onClick = { onOpenStock(analysis.symbol) }
                )
            }
        }

        item(key = "radar_disclaimer") {
            LegalDisclaimerBanner()
        }

        item(key = "radar_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun RadarHeroCard(
    highReadinessCount: Int,
    squeezeCount: Int,
    avgUpsidePct: Double?,
    bist100Label: String?,
    isRefreshing: Boolean,
    autoRefreshEnabled: Boolean,
    secondsUntilNextRefresh: Int,
    lastSyncedMillis: Long?,
    onRefresh: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val gradient = Brush.linearGradient(
        colors = listOf(
            marketColors.bullishContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .border(1.dp, marketColors.bullish.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(marketColors.bullish.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Radar,
                        contentDescription = null,
                        tint = marketColors.bullish,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.radar_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = bist100Label ?: stringResource(R.string.radar_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("radar_refresh_button")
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
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadarKpiTile(
                label = "Hazır Aday",
                value = "$highReadinessCount Hisse",
                accent = marketColors.bullish,
                modifier = Modifier.weight(1f)
            )
            RadarKpiTile(
                label = "Sıkışma",
                value = "$squeezeCount Squeeze",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1f)
            )
            RadarKpiTile(
                label = "Ort. TP1",
                value = avgUpsidePct?.let { BistFormatters.formatPercent(it) } ?: "-",
                accent = marketColors.emaFast,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RadarKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun PreBreakoutRadarCard(
    analysis: StockAnalysis,
    onClick: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val setup = analysis.preBreakout
    val plan = analysis.tradePlan
    val isUp = analysis.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish

    val stageAccent = stageAccentColor(setup.stage)
    val stageBg = stageContainerColor(setup.stage)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (setup.readinessScore >= 72) 1.3.dp else 1.dp,
                color = if (setup.readinessScore >= 72) stageAccent.copy(alpha = 0.55f) else marketColors.cardBorder,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .testTag("radar_card_${analysis.symbol}")
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReadinessScoreRing(
                score = setup.readinessScore,
                accent = stageAccent
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = analysis.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(stageBg)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = setup.stage.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = stageAccent
                        )
                    }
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

        if (setup.catalysts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                setup.catalysts.take(3).forEach { cat ->
                    val chipColor = if (cat.isPositive) marketColors.bullish else marketColors.bearish
                    val chipBg = if (cat.isPositive) marketColors.bullishContainer else marketColors.bearishContainer
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(chipBg)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (cat.isPositive) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = chipColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = cat.title,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = chipColor
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Pro 3-Column Execution Strip: Buy Zone -> Breakout Trigger -> Target 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1.1f)) {
                Text(
                    text = "Destek Alım",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${BistFormatters.formatPricePlain(plan.buyZoneLow)}–${BistFormatters.formatPricePlain(plan.buyZoneHigh)}",
                    style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bullish,
                    maxLines = 1
                )
            }
            Column(
                modifier = Modifier.weight(1.05f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = marketColors.emaFast,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Kırılım Tetik",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${BistFormatters.formatPricePlain(setup.breakoutTriggerPrice)} (+%${String.format(Locale("tr", "TR"), "%.1f", setup.breakoutDistancePct)})",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.emaFast,
                    maxLines = 1
                )
            }
            Column(
                modifier = Modifier.weight(0.95f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "Hedef 1",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${BistFormatters.formatPricePlain(plan.target1)} (${BistFormatters.formatPercent(plan.upsideTp1Pct)})",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.neutral,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val rsText = setup.relativeStrengthVsBist100Pct?.let {
                "BIST100 Alpha: ${BistFormatters.formatPercent(it)}"
            } ?: "Bant: %${String.format(Locale("tr", "TR"), "%.1f", setup.bollingerBandwidthPct)}"
            Text(
                text = rsText,
                style = NumericLabelStyle.copy(fontSize = 11.sp),
                color = if ((setup.relativeStrengthVsBist100Pct ?: 0.0) >= 0.0) {
                    marketColors.bullish
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = "R/Ö ${BistFormatters.formatRiskReward(plan.riskRewardTp1)}  •  Stop ${BistFormatters.formatPricePlain(plan.stopLoss)}",
                style = NumericLabelStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ReadinessScoreRing(
    score: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier = modifier.size(48.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 4.5.dp.toPx()
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = (score / 100f).coerceIn(0.05f, 1f) * 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = NumericTitleStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
fun stageAccentColor(stage: BreakoutStage): Color {
    val marketColors = LocalMarketColors.current
    return when (stage) {
        BreakoutStage.BREAKOUT_IMMINENT -> marketColors.bullish
        BreakoutStage.SILENT_ACCUMULATION -> marketColors.emaFast
        BreakoutStage.DIP_REVERSAL -> marketColors.neutral
        BreakoutStage.TREND_CONTINUATION -> marketColors.bullish
        BreakoutStage.OVEREXTENDED -> marketColors.neutral
        BreakoutStage.WEAK_STRUCTURE -> marketColors.bearish
    }
}

@Composable
fun stageContainerColor(stage: BreakoutStage): Color {
    val marketColors = LocalMarketColors.current
    return when (stage) {
        BreakoutStage.BREAKOUT_IMMINENT, BreakoutStage.TREND_CONTINUATION -> marketColors.bullishContainer
        BreakoutStage.SILENT_ACCUMULATION -> MaterialTheme.colorScheme.surfaceContainerHigh
        BreakoutStage.DIP_REVERSAL, BreakoutStage.OVEREXTENDED -> marketColors.neutralContainer
        BreakoutStage.WEAK_STRUCTURE -> marketColors.bearishContainer
    }
}
