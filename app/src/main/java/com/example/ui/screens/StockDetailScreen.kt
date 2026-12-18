package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.FinalConsensusEngine
import com.example.model.AiPredictionUiState
import com.example.model.AnalysisTimeframe
import com.example.model.CompanyFundamentals
import com.example.model.ConsensusAlignment
import com.example.model.FinalConsensusDecision
import com.example.model.IndicatorReading
import com.example.model.IndicatorSignal
import com.example.model.MarketDepthProfile
import com.example.model.MasterDecisionReport
import com.example.model.PriceTickDirection
import com.example.model.StockAnalysis
import com.example.ui.BistFormatters
import com.example.ui.components.AiStockPredictionCard
import com.example.ui.components.CompanyAndNewsIntelCard
import com.example.ui.components.LiveSyncStatusPill
import com.example.ui.components.MarketDepthCard
import com.example.ui.components.MarketErrorCard
import com.example.ui.components.SignalScoreGauge
import com.example.ui.components.StockTradeChartCard
import com.example.ui.components.SupportResistanceLadder
import com.example.ui.components.UnifiedDecisionCard
import com.example.ui.components.signalAccentColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericDisplayStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle
import kotlin.math.floor

@Composable
fun StockDetailScreen(
    symbol: String,
    analysis: StockAnalysis?,
    depth: MarketDepthProfile?,
    fundamentals: CompanyFundamentals?,
    isFundamentalsLoading: Boolean,
    masterReport: MasterDecisionReport?,
    aiState: AiPredictionUiState,
    priceTickDirection: PriceTickDirection,
    livePulseCount: Int,
    isDepthLoading: Boolean,
    depthError: String?,
    selectedTimeframe: AnalysisTimeframe,
    isLoading: Boolean,
    error: String?,
    isFavorite: Boolean,
    autoRefreshEnabled: Boolean,
    secondsUntilNextRefresh: Int,
    onBack: () -> Unit,
    onSelectTimeframe: (AnalysisTimeframe) -> Unit,
    onToggleFavorite: () -> Unit,
    onRetry: () -> Unit,
    onRefreshDepth: () -> Unit,
    onRunAiPrediction: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val marketColors = LocalMarketColors.current

    Column(modifier = modifier.fillMaxSize()) {
        // Detail Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = symbol,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = analysis?.displayName ?: "Borsa İstanbul",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRetry,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("detail_refresh_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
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
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("detail_favorite_button")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (isFavorite) {
                        stringResource(R.string.action_favorite_remove)
                    } else {
                        stringResource(R.string.action_favorite_add)
                    },
                    tint = if (isFavorite) marketColors.neutral else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (analysis == null && isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = marketColors.bullish)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "$symbol canlı analiz ediliyor...",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            return
        }

        if (analysis == null && error != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                MarketErrorCard(message = error, onRetry = onRetry)
            }
            return
        }

        val data = analysis ?: return
        var isDailyTradeMode by remember(data.symbol) { mutableStateOf(true) }
        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val hasMaster = masterReport != null
        val aiItemIdx = 3
        val depthItemIdx = if (hasMaster) 5 else 4
        val chartItemIdx = if (hasMaster) 11 else 10
        val calcItemIdx = if (hasMaster) 13 else 12
        val aiPrediction = (aiState as? AiPredictionUiState.Success)?.prediction
        val finalConsensus = remember(data, masterReport, aiPrediction) {
            FinalConsensusEngine.synthesize(
                analysis = data,
                masterReport = masterReport,
                aiPrediction = aiPrediction
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. Live Flashing Price + Unified Final Consensus Gauge Hero
            item(key = "price_hero") {
                PriceAndGaugeHero(
                    analysis = data,
                    consensus = finalConsensus,
                    priceTickDirection = priceTickDirection,
                    livePulseCount = livePulseCount,
                    autoRefreshEnabled = autoRefreshEnabled,
                    isSyncing = isLoading || isDepthLoading,
                    secondsUntilNextRefresh = secondsUntilNextRefresh,
                    onRefresh = onRetry,
                    onTapAiPillar = {
                        if (!finalConsensus.includesAi) {
                            onRunAiPrediction()
                        }
                        scope.launch { listState.animateScrollToItem(aiItemIdx) }
                    }
                )
            }

            // 1. Money Flow & Trading Volume Strip
            item(key = "money_flow_strip") {
                MoneyFlowDetailStrip(analysis = data)
            }

            // 2. Quick Jump Pills (1-tap jump to AI, Derinlik, Grafik, Lot Hesap)
            item(key = "quick_jump_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = true,
                        onClick = { scope.launch { listState.animateScrollToItem(aiItemIdx) } },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = { Text("AI", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("jump_ai_chip"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    FilterChip(
                        selected = false,
                        onClick = { scope.launch { listState.animateScrollToItem(depthItemIdx) } },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = { Text("Derinlik", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("jump_depth_chip")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { scope.launch { listState.animateScrollToItem(chartItemIdx) } },
                        label = { Text("Grafik", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("jump_chart_chip")
                    )
                    FilterChip(
                        selected = false,
                        onClick = { scope.launch { listState.animateScrollToItem(calcItemIdx) } },
                        label = { Text("Lot", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        modifier = Modifier
                            .weight(0.75f)
                            .testTag("jump_calc_chip")
                    )
                }
            }

            // 3. Institutional AI Buy/Sell Prediction Card (All Live Data Synthesized)
            item(key = "ai_stock_prediction_card") {
                AiStockPredictionCard(
                    symbol = data.symbol,
                    state = aiState,
                    onRunPrediction = onRunAiPrediction
                )
            }

            // 4. Unified 7-Pillar Master Decision Engine (Price + Tech + Flow + Pre-Breakout + Depth + SPK/Bilanço + Macro)
            if (masterReport != null) {
                item(key = "unified_decision_card") {
                    UnifiedDecisionCard(report = masterReport)
                }
            }

            // 4. Continuous Live Market Depth & Kademe Analysis Card
            item(key = "market_depth_card") {
                MarketDepthCard(
                    symbol = data.symbol,
                    depth = depth,
                    isLoading = isDepthLoading,
                    error = depthError,
                    onRefresh = onRefreshDepth
                )
            }

            // 5. Company Fundamentals, 52W Range & Live Company News
            item(key = "company_intel_card") {
                CompanyAndNewsIntelCard(
                    symbol = data.symbol,
                    fundamentals = fundamentals,
                    isLoading = isFundamentalsLoading
                )
            }

            // 5. Timeframe selector chips
            item(key = "timeframe_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnalysisTimeframe.entries.forEach { tf ->
                        FilterChip(
                            selected = selectedTimeframe == tf,
                            onClick = { onSelectTimeframe(tf) },
                            label = {
                                Text(
                                    text = tf.shortLabel,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("timeframe_${tf.name}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = marketColors.bullishContainer,
                                selectedLabelColor = marketColors.bullish
                            )
                        )
                    }
                }
            }

            // 6. Daily Scalp vs Swing Plan Mode Toggle
            item(key = "trade_mode_toggle") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = isDailyTradeMode,
                        onClick = { isDailyTradeMode = true },
                        label = {
                            Text(
                                text = "Günlük İşlem (${data.dailySetup.dailyScore}/100)",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isDailyTradeMode) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_daily_trade"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = marketColors.neutralContainer,
                            selectedLabelColor = marketColors.neutral
                        )
                    )
                    FilterChip(
                        selected = !isDailyTradeMode,
                        onClick = { isDailyTradeMode = false },
                        label = {
                            Text(
                                text = "Swing / Orta Vade",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (!isDailyTradeMode) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_swing_trade"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = marketColors.bullishContainer,
                            selectedLabelColor = marketColors.bullish
                        )
                    )
                }
            }

            // 7. Actionable Buy / Sell / Stop-Loss Plan Card (Daily or Swing)
            item(key = "trade_plan_card") {
                TradePlanHeroCard(
                    analysis = data,
                    isDailyMode = isDailyTradeMode
                )
            }

            // 8. Pre-Breakout Radar & Phased Execution Plan
            item(key = "pre_breakout_card") {
                PreBreakoutDetailCard(analysis = data)
            }

            // 4. Interactive Candlestick/Line Price Chart with Buy Zone & Targets
            item(key = "trade_chart") {
                StockTradeChartCard(analysis = data)
            }

            // 5. Support & Resistance Visual Ladder
            item(key = "sr_ladder") {
                SupportResistanceLadder(analysis = data)
            }

            // 6. Interactive Position & Profit/Loss Calculator
            item(key = "position_calc") {
                PositionCalculatorCard(
                    analysis = data,
                    isDailyMode = isDailyTradeMode
                )
            }

            // 7. Technical Indicators Breakdown
            item(key = "indicators_card") {
                TechnicalIndicatorsCard(indicators = data.indicators)
            }

            // 8. Legal Disclaimer
            item(key = "legal_disclaimer") {
                LegalDisclaimerBanner()
            }

            item(key = "detail_bottom_spacer") {
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun PriceAndGaugeHero(
    analysis: StockAnalysis,
    consensus: FinalConsensusDecision,
    priceTickDirection: PriceTickDirection,
    livePulseCount: Int,
    autoRefreshEnabled: Boolean,
    isSyncing: Boolean,
    secondsUntilNextRefresh: Int,
    onRefresh: () -> Unit,
    onTapAiPillar: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val isUp = analysis.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish
    val accent = signalAccentColor(consensus.action)

    var activeFlash by remember(analysis.symbol) { mutableStateOf(PriceTickDirection.UNCHANGED) }
    LaunchedEffect(livePulseCount) {
        if (livePulseCount > 0 && priceTickDirection != PriceTickDirection.UNCHANGED) {
            activeFlash = priceTickDirection
            delay(650L)
            activeFlash = PriceTickDirection.UNCHANGED
        }
    }
    val priceFlashBg by animateColorAsState(
        targetValue = when (activeFlash) {
            PriceTickDirection.UP -> marketColors.bullishContainer
            PriceTickDirection.DOWN -> marketColors.bearishContainer
            PriceTickDirection.UNCHANGED -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 320),
        label = "live_price_flash_bg"
    )
    val priceFlashBorder by animateColorAsState(
        targetValue = when (activeFlash) {
            PriceTickDirection.UP -> marketColors.bullish.copy(alpha = 0.65f)
            PriceTickDirection.DOWN -> marketColors.bearish.copy(alpha = 0.65f)
            PriceTickDirection.UNCHANGED -> marketColors.cardBorder
        },
        animationSpec = tween(durationMillis = 320),
        label = "live_price_flash_border"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.2.dp, priceFlashBorder, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(priceFlashBg)
                        .padding(
                            horizontal = if (activeFlash != PriceTickDirection.UNCHANGED) 6.dp else 0.dp,
                            vertical = 2.dp
                        )
                ) {
                    Text(
                        text = BistFormatters.formatTl(analysis.currentPrice),
                        style = NumericDisplayStyle,
                        color = when (activeFlash) {
                            PriceTickDirection.UP -> marketColors.bullish
                            PriceTickDirection.DOWN -> marketColors.bearish
                            PriceTickDirection.UNCHANGED -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isUp) marketColors.bullishContainer else marketColors.bearishContainer
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isUp) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                            contentDescription = null,
                            tint = changeColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = BistFormatters.formatPercent(analysis.changePercent),
                            style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                            color = changeColor
                        )
                    }
                }
                Spacer(modifier = Modifier.height(7.dp))
                LiveSyncStatusPill(
                    autoRefreshEnabled = autoRefreshEnabled,
                    isSyncing = isSyncing,
                    secondsUntilNext = secondsUntilNextRefresh,
                    lastSyncedMillis = analysis.lastUpdatedMillis,
                    onClick = onRefresh
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Gün İçi: ${BistFormatters.formatPricePlain(analysis.dayLow)} – ${BistFormatters.formatPricePlain(analysis.dayHigh)} ₺",
                    style = NumericLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SignalScoreGauge(
                score = consensus.consensusScore,
                actionLabel = consensus.simpleDecision.label,
                accentColor = accent,
                subtitleText = "Skor ${consensus.finalScore100}/100",
                modifier = Modifier.testTag("hero_consensus_gauge")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = marketColors.cardBorder.copy(alpha = 0.7f))
        Spacer(modifier = Modifier.height(10.dp))

        // Unified Authoritative Consensus Strip (Single Source of Truth: AL / BEKLE / SAT)
        val alignmentColor = when (consensus.alignment) {
            ConsensusAlignment.FULL_AGREEMENT -> marketColors.bullish
            ConsensusAlignment.PARTIAL_AGREEMENT -> marketColors.neutral
            ConsensusAlignment.CONFLICT_RESOLVED -> marketColors.bearish
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.08f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("final_consensus_banner")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${consensus.sourceBadge}: ${consensus.simpleDecision.label}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.5.sp
                        ),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Güven %${consensus.confidencePct}",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (consensus.vetoReason != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(marketColors.bearishContainer)
                        .border(1.dp, marketColors.bearish.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("conflict_signal_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = marketColors.bearish,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = consensus.vetoReason,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        ),
                        color = marketColors.bearish
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = consensus.alignment.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp
                    ),
                    color = alignmentColor
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = consensus.alignmentSummary,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            val activeInputs = buildList {
                add("Teknik")
                if (consensus.masterLabel != null) add("7 Katman")
                if (consensus.includesAi) add("Yapay Zeka")
            }.joinToString(" • ")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(0.8.dp, marketColors.cardBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aktif Girdiler: $activeInputs",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!consensus.includesAi) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "AI Teyit Al",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onTapAiPillar)
                            .testTag("consensus_ai_pillar_chip")
                    )
                }
            }
        }
    }
}

@Composable
private fun MoneyFlowDetailStrip(analysis: StockAnalysis) {
    val marketColors = LocalMarketColors.current
    val flowColor = if (analysis.netMoneyFlowTl >= 0.0) marketColors.bullish else marketColors.bearish
    val flow5Color = if (analysis.fiveDayMoneyFlowTl >= 0.0) marketColors.bullish else marketColors.bearish

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "İşlem Hacmi",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = BistFormatters.formatCompactTl(analysis.turnoverTl),
                style = NumericBodyStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${BistFormatters.formatVolume(analysis.volume)} lot",
                style = NumericLabelStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (analysis.netMoneyFlowTl >= 0.0) "Para Girişi" else "Para Çıkışı",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = BistFormatters.formatSignedCompactTl(analysis.netMoneyFlowTl),
                style = NumericBodyStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = flowColor
            )
            Text(
                text = "MFI ${analysis.mfi14.toInt()}",
                style = NumericLabelStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = "5G Net Akış",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = BistFormatters.formatSignedCompactTl(analysis.fiveDayMoneyFlowTl),
                style = NumericBodyStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = flow5Color
            )
            Text(
                text = if (analysis.fiveDayMoneyFlowTl >= 0.0) "Alıcı Ağırlıklı" else "Satıcı Ağırlıklı",
                style = NumericLabelStyle.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TradePlanHeroCard(
    analysis: StockAnalysis,
    isDailyMode: Boolean
) {
    val marketColors = LocalMarketColors.current
    val plan = analysis.tradePlan
    val daily = analysis.dailySetup

    val buyLow = if (isDailyMode) daily.entryLow else plan.buyZoneLow
    val buyHigh = if (isDailyMode) daily.entryHigh else plan.buyZoneHigh
    val idealEntry = if (isDailyMode) daily.idealEntry else plan.idealEntry
    val target1 = if (isDailyMode) daily.target1 else plan.target1
    val target2 = if (isDailyMode) daily.target2 else plan.target2
    val stopLoss = if (isDailyMode) daily.stopLoss else plan.stopLoss
    val tp1Pct = if (isDailyMode) daily.target1Pct else plan.upsideTp1Pct
    val tp2Pct = if (isDailyMode) daily.target2Pct else plan.upsideTp2Pct
    val riskPct = if (isDailyMode) daily.stopRiskPct else plan.riskPct
    val rr1 = if (isDailyMode) daily.riskReward1 else plan.riskRewardTp1
    val rr2 = if (isDailyMode) daily.riskReward2 else plan.riskRewardTp2
    val statusBadge = if (isDailyMode) "Gün İçi Plan" else plan.entryStatusLabel
    val noteText = if (isDailyMode) daily.dailyNote else analysis.summaryText

    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(bgBrush)
            .border(
                1.dp,
                (if (isDailyMode) marketColors.neutral else marketColors.bullish).copy(alpha = 0.45f),
                RoundedCornerShape(22.dp)
            )
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (isDailyMode) "Günlük İşlem Planı (Kısa Vade)" else "Alım-Satım Planı (Swing)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${analysis.riskProfile.label} Profil • ${if (isDailyMode) "Gün İçi / 1-2 Gün" else analysis.timeframe.displayTitle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isDailyMode) marketColors.neutralContainer
                        else if (plan.isCurrentlyInBuyZone) marketColors.bullishContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = statusBadge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isDailyMode) marketColors.neutral
                    else if (plan.isCurrentlyInBuyZone) marketColors.bullish
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Primary Buy Zone Highlight Block
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(marketColors.bullishContainer)
                .border(1.dp, marketColors.bullish.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isDailyMode) "Günlük Giriş Bölgesi" else stringResource(R.string.label_buy_zone),
                    style = MaterialTheme.typography.labelLarge,
                    color = marketColors.bullish
                )
                Text(
                    text = if (isDailyMode) {
                        "Günlük Skor ${daily.dailyScore}/100"
                    } else if (plan.isCurrentlyInBuyZone) {
                        "Fiyat şu an bu aralıkta"
                    } else {
                        "Güncel fiyata ${BistFormatters.formatPercent(plan.distanceToBuyZonePct)}"
                    },
                    style = NumericLabelStyle,
                    color = marketColors.bullish
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${BistFormatters.formatTl(buyLow)}  —  ${BistFormatters.formatTl(buyHigh)}",
                style = NumericTitleStyle.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "İdeal Giriş Ortalaması: ${BistFormatters.formatTl(idealEntry)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Targets Row (TP1 & TP2)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlanMetricTile(
                title = if (isDailyMode) "Günlük 1. Hedef" else stringResource(R.string.label_target_1),
                price = BistFormatters.formatTl(target1),
                subtitle = "${BistFormatters.formatPercent(tp1Pct)}  •  R/Ö ${BistFormatters.formatRiskReward(rr1)}",
                accent = marketColors.bullish,
                container = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                modifier = Modifier.weight(1f)
            )
            PlanMetricTile(
                title = if (isDailyMode) "Günlük 2. Hedef" else stringResource(R.string.label_target_2),
                price = BistFormatters.formatTl(target2),
                subtitle = "${BistFormatters.formatPercent(tp2Pct)}  •  R/Ö ${BistFormatters.formatRiskReward(rr2)}",
                accent = marketColors.neutral,
                container = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Stop-Loss Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(marketColors.bearishContainer)
                .border(1.dp, marketColors.bearish.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = marketColors.bearish,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (isDailyMode) "Sıkı Günlük Stop-Loss" else stringResource(R.string.label_stop_loss),
                        style = MaterialTheme.typography.labelLarge,
                        color = marketColors.bearish
                    )
                    Text(
                        text = "Risk oranı ${BistFormatters.formatPercent(-riskPct)}",
                        style = NumericLabelStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = BistFormatters.formatTl(stopLoss),
                style = NumericTitleStyle.copy(fontWeight = FontWeight.Bold),
                color = marketColors.bearish
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = marketColors.cardBorder)
        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = noteText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PreBreakoutDetailCard(analysis: StockAnalysis) {
    val marketColors = LocalMarketColors.current
    val setup = analysis.preBreakout
    val stageAccent = stageAccentColor(setup.stage)
    val stageBg = stageContainerColor(setup.stage)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, stageAccent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .padding(16.dp)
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
                Icon(
                    imageVector = Icons.Filled.Radar,
                    contentDescription = null,
                    tint = stageAccent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Yükseliş Öncesi Radar",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = setup.stage.shortHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            ReadinessScoreRing(score = setup.readinessScore, accent = stageAccent)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Breakout Trigger + Relative Strength Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1.2f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(stageBg)
                    .padding(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = stageAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Kırılım Onay Fiyatı",
                        style = MaterialTheme.typography.labelSmall,
                        color = stageAccent
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = BistFormatters.formatTl(setup.breakoutTriggerPrice),
                    style = NumericTitleStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Mesafe: ${BistFormatters.formatPercent(setup.breakoutDistancePct)}",
                    style = NumericLabelStyle.copy(fontSize = 11.sp),
                    color = stageAccent
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(10.dp)
            ) {
                Text(
                    text = "BIST 100 Gücü",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(3.dp))
                val rs = setup.relativeStrengthVsBist100Pct
                Text(
                    text = rs?.let { BistFormatters.formatPercent(it) } ?: "—",
                    style = NumericTitleStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    color = when {
                        rs == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        rs >= 0.0 -> marketColors.bullish
                        else -> marketColors.bearish
                    }
                )
                Text(
                    text = if (setup.isSqueezeActive) "Sıkışma Aktif" else "20G Alpha",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (setup.isSqueezeActive) marketColors.neutral else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (setup.catalysts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Tespit Edilen Erken Sinyaller",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            setup.catalysts.forEach { catalyst ->
                val iconTint = if (catalyst.isPositive) marketColors.bullish else marketColors.bearish
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = if (catalyst.isPositive) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = catalyst.title,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = catalyst.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = marketColors.chartGrid)
        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Kademeli İşlem Disiplini",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        setup.executionSteps.forEach { step ->
            Text(
                text = "• $step",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun PlanMetricTile(
    title: String,
    price: String,
    subtitle: String,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = price,
            style = NumericTitleStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            color = accent
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = NumericLabelStyle.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PositionCalculatorCard(
    analysis: StockAnalysis,
    isDailyMode: Boolean
) {
    val marketColors = LocalMarketColors.current
    val idealEntry = if (isDailyMode) analysis.dailySetup.idealEntry else analysis.tradePlan.idealEntry
    val target1 = if (isDailyMode) analysis.dailySetup.target1 else analysis.tradePlan.target1
    val target2 = if (isDailyMode) analysis.dailySetup.target2 else analysis.tradePlan.target2
    val stopLoss = if (isDailyMode) analysis.dailySetup.stopLoss else analysis.tradePlan.stopLoss

    var budgetText by remember(analysis.symbol) { mutableStateOf("25000") }
    val budget = budgetText.replace(".", "").replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val lots = if (idealEntry > 0.0) floor(budget / idealEntry).toLong() else 0L
    val invested = lots * idealEntry
    val profit1 = lots * (target1 - idealEntry)
    val profit2 = lots * (target2 - idealEntry)
    val maxLoss = lots * (idealEntry - stopLoss)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Calculate,
                contentDescription = null,
                tint = marketColors.bullish,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.label_position_calculator),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = budgetText,
            onValueChange = { input ->
                budgetText = input.filter { it.isDigit() }.take(9)
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("position_budget_input"),
            label = { Text(stringResource(R.string.label_budget_tl)) },
            singleLine = true,
            suffix = { Text("₺", style = NumericBodyStyle) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = marketColors.bullish,
                unfocusedBorderColor = marketColors.cardBorder
            )
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("10000" to "10B ₺", "25000" to "25B ₺", "50000" to "50B ₺", "100000" to "100B ₺")
                .forEach { (raw, label) ->
                    FilterChip(
                        selected = budgetText == raw,
                        onClick = { budgetText = raw },
                        label = { Text(label, style = NumericLabelStyle.copy(fontSize = 11.sp)) },
                        modifier = Modifier.weight(1f)
                    )
                }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CalcMetric(
                label = stringResource(R.string.label_estimated_lots),
                value = "$lots Lot",
                sub = BistFormatters.formatTl(invested),
                color = MaterialTheme.colorScheme.onSurface
            )
            CalcMetric(
                label = stringResource(R.string.label_profit_tp1),
                value = "+${BistFormatters.formatTl(profit1)}",
                sub = "TP2: +${BistFormatters.formatTl(profit2)}",
                color = marketColors.bullish,
                align = Alignment.CenterHorizontally
            )
            CalcMetric(
                label = stringResource(R.string.label_max_risk),
                value = "-${BistFormatters.formatTl(maxLoss)}",
                sub = "Stop: ${BistFormatters.formatPricePlain(stopLoss)}",
                color = marketColors.bearish,
                align = Alignment.End
            )
        }
    }
}

@Composable
private fun CalcMetric(
    label: String,
    value: String,
    sub: String,
    color: Color,
    align: Alignment.Horizontal = Alignment.Start
) {
    Column(horizontalAlignment = align) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = NumericBodyStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            text = sub,
            style = NumericLabelStyle.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TechnicalIndicatorsCard(indicators: List<IndicatorReading>) {
    val marketColors = LocalMarketColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(R.string.label_technical_indicators),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))

        indicators.forEachIndexed { index, item ->
            val accent = when (item.signal) {
                IndicatorSignal.BULLISH -> marketColors.bullish
                IndicatorSignal.NEUTRAL -> marketColors.neutral
                IndicatorSignal.BEARISH -> marketColors.bearish
            }
            val bg = when (item.signal) {
                IndicatorSignal.BULLISH -> marketColors.bullishContainer
                IndicatorSignal.NEUTRAL -> marketColors.neutralContainer
                IndicatorSignal.BEARISH -> marketColors.bearishContainer
            }

            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.valueFormatted,
                            style = NumericBodyStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(bg)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = item.signal.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (index < indicators.lastIndex) {
                HorizontalDivider(color = marketColors.chartGrid)
            }
        }
    }
}

@Composable
fun LegalDisclaimerBanner(modifier: Modifier = Modifier) {
    val marketColors = LocalMarketColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = stringResource(R.string.disclaimer_title),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.disclaimer_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
