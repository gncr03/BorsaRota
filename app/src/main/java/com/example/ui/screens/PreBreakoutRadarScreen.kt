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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.model.DailyVerdict
import com.example.model.FinalConsensusDecision
import com.example.model.HighOpportunityFilter
import com.example.model.MarketDepthProfile
import com.example.model.MasterDecisionReport
import com.example.model.StockAnalysis
import com.example.ui.BistFormatters
import com.example.ui.BistUiState
import com.example.ui.RadarFilter
import com.example.ui.components.AiPreBreakoutHunterCard
import com.example.ui.components.DailyTopThreeEmptyCard
import com.example.ui.components.DailyTopThreeHeaderCard
import com.example.ui.components.DailyTopThreePickCard
import com.example.ui.components.HighOpportunityCategoryHeader
import com.example.ui.components.HighOpportunityStockCard
import com.example.ui.components.LiveSyncStatusPill
import com.example.ui.components.MacroNewsPulseCard
import com.example.ui.components.MarketErrorCard
import com.example.ui.components.SimpleVerdictBadge
import com.example.ui.components.StockFlowVolumeStrip
import com.example.ui.components.UpsideOpportunitiesCard
import com.example.ui.components.simpleVerdictAccentColor
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle
import java.util.Locale

@Composable
fun PreBreakoutRadarScreen(
    uiState: BistUiState,
    onSelectFilter: (RadarFilter) -> Unit,
    onSelectHighOpportunityFilter: (HighOpportunityFilter) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenStock: (String) -> Unit,
    onRefresh: () -> Unit,
    onRefreshMacroNews: () -> Unit,
    onScanAllBist: () -> Unit,
    onRunAiPreBreakoutHunter: () -> Unit,
    onSelectMinUpside: (Double) -> Unit,
    onNotificationActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val candidates = uiState.radarCandidates
    val highOpportunityAll = uiState.highOpportunityList
    val highOpportunityFiltered = uiState.filteredHighOpportunities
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
                highOpportunityCount = highOpportunityAll.size,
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
                onRefresh = onRefresh,
                onOpenHighOpportunities = { onSelectFilter(RadarFilter.HIGH_OPPORTUNITY) }
            )
        }

        item(key = "ai_prebreakout_hunter") {
            AiPreBreakoutHunterCard(
                state = uiState.aiPreBreakoutState,
                analyzedStockCount = uiState.analyses.size,
                onRunHunter = onRunAiPreBreakoutHunter,
                onOpenStock = onOpenStock
            )
        }

        if (uiState.analyses.isNotEmpty()) {
            item(key = "upside_opportunities_section") {
                UpsideOpportunitiesCard(
                    opportunities = uiState.upsideOpportunities,
                    minUpsidePct = uiState.settings.minUpsideAlertPct,
                    alertsEnabled = uiState.settings.upsideAlertsEnabled,
                    hasNotificationPermission = uiState.hasNotificationPermission,
                    onSelectMinUpside = onSelectMinUpside,
                    onNotificationActionClick = onNotificationActionClick,
                    onOpenStock = onOpenStock
                )
            }
        }

        if (uiState.topDailyPicks.isNotEmpty()) {
            item(key = "daily_top_pick_spotlight") {
                DailyTopPickSpotlightCard(
                    topPicks = uiState.topDailyPicks,
                    masterReports = uiState.topPickMasterReports,
                    depths = uiState.topPickDepths,
                    decisionFor = { uiState.finalDecisionFor(it) },
                    onOpenStock = onOpenStock
                )
            }
        }

        item(key = "macro_news_pulse") {
            MacroNewsPulseCard(
                snapshot = uiState.macroSnapshot,
                isLoading = uiState.isMacroLoading,
                onRefresh = onRefreshMacroNews
            )
        }

        if (uiState.analyses.size < uiState.catalogTotalCount || uiState.fullScanStatusMessage != null) {
            item(key = "radar_full_scan_cta") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, marketColors.bullish.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onScanAllBist)
                        .testTag("radar_scan_all_bist_button")
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (uiState.isFullCatalogScanning) {
                                val progressHint = if (uiState.fullScanTotalCount > 0) {
                                    " • ${uiState.fullScanProcessedCount}/${uiState.fullScanTotalCount}"
                                } else {
                                    ""
                                }
                                "Tüm BIST Taranıyor (${uiState.analyses.size} Hisse$progressHint) • Durdur"
                            } else {
                                "Tüm BIST Hisselerini Tara (${uiState.analyses.size}/${uiState.catalogTotalCount} Hisse)"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = marketColors.bullish
                        )
                        Text(
                            text = uiState.fullScanStatusMessage
                                ?: "Yıldız, Ana ve Alt Pazar dahil tüm Borsa İstanbul hisselerinde yüksek fırsat ve yükseliş öncesini tara",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (uiState.isFullCatalogScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = marketColors.bullish
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = marketColors.bullish,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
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
                    val chipLabel = when (filter) {
                        RadarFilter.DAILY_TOP_THREE -> "${filter.label} (${uiState.dailyTopThree.picks.size}/3)"
                        RadarFilter.HIGH_OPPORTUNITY -> if (highOpportunityAll.isNotEmpty()) {
                            "${filter.label} (${highOpportunityAll.size})"
                        } else {
                            filter.label
                        }
                        else -> filter.label
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = {
                            Text(
                                text = chipLabel,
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

        if (uiState.selectedRadarFilter == RadarFilter.DAILY_TOP_THREE && uiState.analyses.isNotEmpty()) {
            item(key = "daily_top_three_header") {
                DailyTopThreeHeaderCard(
                    result = uiState.dailyTopThree,
                    totalCatalogCount = uiState.catalogTotalCount
                )
            }
        }

        if (uiState.selectedRadarFilter == RadarFilter.HIGH_OPPORTUNITY && uiState.analyses.isNotEmpty()) {
            item(key = "high_opportunity_header") {
                HighOpportunityCategoryHeader(
                    allItems = highOpportunityAll,
                    selectedFilter = uiState.selectedHighOpportunityFilter,
                    onSelectFilter = onSelectHighOpportunityFilter
                )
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
        } else if (uiState.selectedRadarFilter == RadarFilter.DAILY_TOP_THREE) {
            if (uiState.dailyTopThree.picks.isEmpty()) {
                item(key = "daily_top_three_empty") {
                    DailyTopThreeEmptyCard(
                        result = uiState.dailyTopThree,
                        totalCatalogCount = uiState.catalogTotalCount,
                        isFullScanning = uiState.isFullCatalogScanning,
                        onScanAllBist = onScanAllBist
                    )
                }
            } else {
                itemsIndexed(
                    items = uiState.dailyTopThree.picks,
                    key = { _, pick -> "daily_top_three_${pick.symbol}" }
                ) { index, pick ->
                    DailyTopThreePickCard(
                        rank = index + 1,
                        pick = pick,
                        isFavorite = pick.symbol in uiState.settings.favoriteSymbols,
                        onClick = { onOpenStock(pick.symbol) },
                        onToggleFavorite = { onToggleFavorite(pick.symbol) }
                    )
                }
            }
        } else if (uiState.selectedRadarFilter == RadarFilter.HIGH_OPPORTUNITY) {
            if (highOpportunityFiltered.isEmpty()) {
                item(key = "high_opp_empty") {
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
                            text = "Şu an uygun yüksek alım fırsatı yok (0)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Yalnızca nihai kararı AL olan, veto kuralına takılmayan ve skoru 75 üzeri hisseler bu listede gösterilir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.selectedHighOpportunityFilter != HighOpportunityFilter.ALL) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { onSelectHighOpportunityFilter(HighOpportunityFilter.ALL) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = marketColors.bullish,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Text("Tüm Fırsatları Göster (%3+)")
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = highOpportunityFiltered,
                    key = { _, item -> "high_opp_${uiState.selectedHighOpportunityFilter.name}_${item.symbol}" }
                ) { index, item ->
                    HighOpportunityStockCard(
                        rank = index + 1,
                        item = item,
                        isFavorite = item.symbol in uiState.settings.favoriteSymbols,
                        onClick = { onOpenStock(item.symbol) },
                        onToggleFavorite = { onToggleFavorite(item.symbol) }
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
                        text = "Filtreyi 'Yüksek Fırsat' veya 'Yükseliş Öncesi' yaparak aktif fırsatları görebilirsiniz.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(candidates, key = { "radar_${uiState.selectedRadarFilter.name}_${it.symbol}" }) { analysis ->
                val finalDecision = uiState.finalDecisionFor(analysis)
                if (uiState.selectedRadarFilter == RadarFilter.DAILY_PICKS) {
                    DailyCandidateCard(
                        analysis = analysis,
                        finalDecision = finalDecision,
                        onClick = { onOpenStock(analysis.symbol) }
                    )
                } else {
                    PreBreakoutRadarCard(
                        analysis = analysis,
                        finalDecision = finalDecision,
                        onClick = { onOpenStock(analysis.symbol) }
                    )
                }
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
    highOpportunityCount: Int,
    highReadinessCount: Int,
    squeezeCount: Int,
    avgUpsidePct: Double?,
    bist100Label: String?,
    isRefreshing: Boolean,
    autoRefreshEnabled: Boolean,
    secondsUntilNextRefresh: Int,
    lastSyncedMillis: Long?,
    onRefresh: () -> Unit,
    onOpenHighOpportunities: () -> Unit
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
                label = "Yüksek Fırsat",
                value = "$highOpportunityCount Hisse",
                accent = marketColors.bullish,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenHighOpportunities)
                    .testTag("hero_high_opportunity_tile")
            )
            RadarKpiTile(
                label = "Hazır / Sıkışma",
                value = "$highReadinessCount / $squeezeCount",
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
private fun DailyTopPickSpotlightCard(
    topPicks: List<StockAnalysis>,
    masterReports: Map<String, MasterDecisionReport>,
    depths: Map<String, MarketDepthProfile>,
    decisionFor: (StockAnalysis) -> FinalConsensusDecision,
    onOpenStock: (String) -> Unit
) {
    val marketColors = LocalMarketColors.current
    var selectedIdx by remember(topPicks.map { it.symbol }) { mutableIntStateOf(0) }
    val active = topPicks.getOrElse(selectedIdx) { topPicks.first() }
    val daily = active.dailySetup
    val master = masterReports[active.symbol]
    val liveDepth = depths[active.symbol]
    val activeDecision = decisionFor(active)
    val displayScore = activeDecision.finalScore100
    val isUp = active.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish

    val spotlightGradient = Brush.verticalGradient(
        colors = listOf(
            marketColors.neutralContainer.copy(alpha = 0.55f),
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(spotlightGradient)
            .border(1.4.dp, marketColors.neutral.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            .testTag("daily_top_pick_spotlight")
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = marketColors.neutral,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "GÜNÜN ÖNE ÇIKAN GÜNLÜK FIRSATI",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = marketColors.neutral
                )
            }
            SimpleVerdictBadge(
                verdict = activeDecision.simpleDecision,
                score100 = activeDecision.finalScore100
            )
        }

        if (topPicks.size > 1) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                topPicks.forEachIndexed { idx, pick ->
                    val isSelected = idx == selectedIdx
                    val chipScore = masterReports[pick.symbol]?.masterScore ?: pick.dailySetup.dailyScore
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedIdx = idx },
                        label = {
                            Text(
                                text = "#${idx + 1} ${pick.symbol} ($chipScore)",
                                style = NumericLabelStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("top_pick_tab_${idx + 1}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = marketColors.neutralContainer,
                            selectedLabelColor = marketColors.neutral
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReadinessScoreRing(
                score = displayScore,
                accent = marketColors.bullish
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = active.symbol,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = active.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = BistFormatters.formatTl(active.currentPrice),
                    style = NumericTitleStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = BistFormatters.formatPercent(active.changePercent),
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                    color = changeColor
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tight Daily Action Grid (refined with live depth walls & fundamentals when available)
        val entryLow = master?.refinedEntryLow ?: daily.entryLow
        val entryHigh = master?.refinedEntryHigh ?: daily.entryHigh
        val target1 = master?.refinedTarget1 ?: daily.target1
        val stopLoss = master?.refinedStopLoss ?: daily.stopLoss
        val rr1 = master?.refinedRiskReward ?: daily.riskReward1
        val liveTarget1Pct = if (active.currentPrice > 0.0) {
            ((target1 - active.currentPrice) / active.currentPrice) * 100.0
        } else {
            daily.target1Pct
        }
        val liveStopPct = if (active.currentPrice > 0.0) {
            ((stopLoss - active.currentPrice) / active.currentPrice) * 100.0
        } else {
            -daily.stopRiskPct
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DailySpotTile(
                label = "Günlük Alım",
                value = "${BistFormatters.formatPricePlain(entryLow)}–${BistFormatters.formatPricePlain(entryHigh)}",
                sub = if (liveDepth != null) "Derinlik Onaylı" else "Giriş Bandı",
                accent = marketColors.bullish,
                modifier = Modifier.weight(1.15f)
            )
            DailySpotTile(
                label = "Günlük Hedef",
                value = "${BistFormatters.formatPricePlain(target1)} ₺",
                sub = "${BistFormatters.formatPercent(liveTarget1Pct)} • R/Ö ${BistFormatters.formatRiskReward(rr1)}",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1f)
            )
            DailySpotTile(
                label = "Sıkı Stop",
                value = "${BistFormatters.formatPricePlain(stopLoss)} ₺",
                sub = BistFormatters.formatPercent(liveStopPct),
                accent = marketColors.bearish,
                modifier = Modifier.weight(0.85f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        StockFlowVolumeStrip(
            turnoverTl = active.turnoverTl,
            netMoneyFlowTl = active.netMoneyFlowTl,
            volumeLots = active.volume,
            fiveDayMoneyFlowTl = active.fiveDayMoneyFlowTl,
            modifier = Modifier.testTag("spotlight_flow_volume_${active.symbol}")
        )

        if (master != null) {
            Spacer(modifier = Modifier.height(8.dp))
            val forecastAccent = when {
                master.forecastExpectedMovePct >= 1.5 -> marketColors.bullish
                master.forecastExpectedMovePct <= -1.0 -> marketColors.bearish
                else -> marketColors.neutral
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tahmin: ${master.forecastDirectionLabel} (${BistFormatters.formatPercent(master.forecastExpectedMovePct)})",
                        style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                        color = forecastAccent
                    )
                    Text(
                        text = "Güven %${master.forecastConfidencePct}",
                        style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                master.fundamentalCorrelationNote?.let { note ->
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (liveDepth != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VWAP ${BistFormatters.formatPricePlain(liveDepth.vwap)} ₺",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    color = if (active.currentPrice >= liveDepth.vwap) marketColors.bullish else marketColors.bearish
                )
                Text(
                    text = "POC ${BistFormatters.formatPricePlain(liveDepth.pocPrice)} ₺",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    color = marketColors.neutral
                )
                Text(
                    text = "Alıcı %${liveDepth.buyPressurePct.toInt()}",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                    color = if (liveDepth.buyPressurePct >= 50.0) marketColors.bullish else marketColors.bearish
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        daily.reasons.forEach { reason ->
            Row(
                modifier = Modifier.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = marketColors.bullish,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = { onOpenStock(active.symbol) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_top_pick_detail_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = marketColors.bullish,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Text(
                text = "${active.symbol} Günlük Planı & Lot Hesabını Aç",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun DailySpotTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sub,
            style = NumericLabelStyle.copy(fontSize = 9.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DailyCandidateCard(
    analysis: StockAnalysis,
    finalDecision: FinalConsensusDecision,
    onClick: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val daily = analysis.dailySetup
    val isUp = analysis.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish
    val verdictAccent = simpleVerdictAccentColor(finalDecision.simpleDecision)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("daily_card_${analysis.symbol}")
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReadinessScoreRing(score = finalDecision.finalScore100, accent = verdictAccent)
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1.1f)) {
                Text("Günlük Giriş", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${BistFormatters.formatPricePlain(daily.entryLow)}–${BistFormatters.formatPricePlain(daily.entryHigh)}",
                    style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bullish
                )
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Günlük TP1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val liveDailyTp1Pct = if (analysis.currentPrice > 0.0) {
                    ((daily.target1 - analysis.currentPrice) / analysis.currentPrice) * 100.0
                } else {
                    daily.target1Pct
                }
                Text(
                    text = "${BistFormatters.formatPricePlain(daily.target1)} (${BistFormatters.formatPercent(liveDailyTp1Pct)})",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.neutral
                )
            }
            Column(modifier = Modifier.weight(0.9f), horizontalAlignment = Alignment.End) {
                Text("Sıkı Stop", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${BistFormatters.formatPricePlain(daily.stopLoss)} ₺",
                    style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bearish
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        StockFlowVolumeStrip(
            turnoverTl = analysis.turnoverTl,
            netMoneyFlowTl = analysis.netMoneyFlowTl,
            volumeLots = analysis.volume,
            fiveDayMoneyFlowTl = analysis.fiveDayMoneyFlowTl,
            modifier = Modifier.testTag("daily_flow_volume_${analysis.symbol}")
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "RSI ${analysis.rsi14.toInt()} • MFI ${analysis.mfi14.toInt()}",
                style = NumericLabelStyle.copy(fontSize = 10.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "R/Ö ${BistFormatters.formatRiskReward(daily.riskReward1)}",
                style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    finalDecision: FinalConsensusDecision,
    onClick: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val setup = analysis.preBreakout
    val plan = analysis.tradePlan
    val isUp = analysis.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish

    val stageAccent = stageAccentColor(setup.stage)
    val verdictAccent = simpleVerdictAccentColor(finalDecision.simpleDecision)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (finalDecision.isOpportunity) 1.3.dp else 1.dp,
                color = if (finalDecision.isOpportunity) marketColors.bullish.copy(alpha = 0.55f) else marketColors.cardBorder,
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
                score = finalDecision.finalScore100,
                accent = verdictAccent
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
                    SimpleVerdictBadge(
                        verdict = finalDecision.simpleDecision,
                        score100 = finalDecision.finalScore100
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
                val liveTp1Pct = if (analysis.currentPrice > 0.0) {
                    ((plan.target1 - analysis.currentPrice) / analysis.currentPrice) * 100.0
                } else {
                    plan.upsideTp1Pct
                }
                Text(
                    text = "${BistFormatters.formatPricePlain(plan.target1)} (${BistFormatters.formatPercent(liveTp1Pct)})",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.neutral,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        StockFlowVolumeStrip(
            turnoverTl = analysis.turnoverTl,
            netMoneyFlowTl = analysis.netMoneyFlowTl,
            volumeLots = analysis.volume,
            fiveDayMoneyFlowTl = analysis.fiveDayMoneyFlowTl,
            modifier = Modifier.testTag("radar_flow_volume_${analysis.symbol}")
        )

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
