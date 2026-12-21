package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ConflictEliminatedStock
import com.example.model.DailyPickJournalSnapshot
import com.example.model.DailyPickRecord
import com.example.model.DailyTopThreePick
import com.example.model.DailyTopThreeResult
import com.example.model.PickOutcomeStatus
import com.example.ui.BistFormatters
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle
import java.util.Locale

private val trLocale = Locale("tr", "TR")

@Composable
fun DailyTopThreeHeaderCard(
    result: DailyTopThreeResult,
    totalCatalogCount: Int,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val accent = if (result.bist100Blocked) marketColors.bearish else marketColors.bullish
    val gradient = Brush.linearGradient(
        colors = listOf(
            accent.copy(alpha = 0.16f),
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .border(1.2.dp, accent.copy(alpha = 0.48f), RoundedCornerShape(20.dp))
            .testTag("daily_top_three_header")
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
                        .background(accent.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterAlt,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Günün 2-3 Hissesi",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$totalCatalogCount hisse içinden 8 sert filtre + 75+ puan (en fazla 3 hisse)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // BIST 100 EMA20 Market Regime Status Pill
        val bistGateText = when {
            result.bist100Blocked -> "BIST100 < EMA20 • Piyasa Kapısı KAPALI"
            result.bist100Price != null && result.bist100Ema20 != null ->
                "BIST100 (${BistFormatters.formatIndex(result.bist100Price)}) > EMA20 (${BistFormatters.formatIndex(result.bist100Ema20)}) • AÇIK"
            else -> "BIST100 EMA20 Kontrolü Aktif"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (result.bist100Blocked) marketColors.bearishContainer else marketColors.bullishContainer
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (result.bist100Blocked) Icons.Filled.WarningAmber else Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = bistGateText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopThreeKpiTile(
                label = "Taranan",
                value = "${result.scannedCount}",
                accent = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TopThreeKpiTile(
                label = "Sert Filtre",
                value = "${result.passedHardFiltersCount}",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1f)
            )
            TopThreeKpiTile(
                label = "Seçilen (75+)",
                value = "${result.picks.size}/3",
                accent = if (result.picks.isNotEmpty()) marketColors.bullish else marketColors.bearish,
                modifier = Modifier.weight(1f)
            )
        }

        if (result.conflictEliminated.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            ConflictEliminatedStrip(items = result.conflictEliminated)
        }
    }
}

@Composable
private fun ConflictEliminatedStrip(items: List<ConflictEliminatedStock>) {
    val marketColors = LocalMarketColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(marketColors.bearishContainer.copy(alpha = 0.65f))
            .border(1.dp, marketColors.bearish.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(10.dp)
            .testTag("conflict_eliminated_strip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = marketColors.bearish,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Çelişkili sinyal — Otomatik Elenenler (${items.size})",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = marketColors.bearish
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        items.take(4).forEach { item ->
            Text(
                text = "• ${item.symbol}: ${item.technicalLabel} ↔ ${item.aiOrMasterLabel} → Nihai: ${item.finalDecision.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun DailyTopThreeEmptyCard(
    result: DailyTopThreeResult,
    totalCatalogCount: Int,
    isFullScanning: Boolean,
    onScanAllBist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.2.dp, marketColors.cardBorder, RoundedCornerShape(20.dp))
            .padding(22.dp)
            .testTag("daily_top_three_empty_card"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (result.bist100Blocked) marketColors.bearishContainer else marketColors.neutralContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = if (result.bist100Blocked) marketColors.bearish else marketColors.neutral,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = result.emptyStateTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = result.emptyStateSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!result.bist100Blocked && result.scannedCount < totalCatalogCount) {
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onScanAllBist,
                enabled = !isFullScanning,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = marketColors.bullish,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("daily_top_three_scan_all_button")
            ) {
                Text(
                    text = if (isFullScanning) {
                        "Tüm BIST Taranıyor..."
                    } else {
                        "Tüm BIST Hisselerini Tara (${result.scannedCount}/$totalCatalogCount)"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyTopThreePickCard(
    rank: Int,
    pick: DailyTopThreePick,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val isUp = pick.changePercent >= 0.0
    val changeColor = if (isUp) marketColors.bullish else marketColors.bearish

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.3.dp, marketColors.bullish.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("daily_top_three_card_${pick.symbol}")
            .padding(14.dp)
    ) {
        // Header Row: Rank + Symbol + Single Verdict (AL) + Score/100 + Favorite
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
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(marketColors.bullishContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#$rank",
                        style = NumericTitleStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold),
                        color = marketColors.bullish
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = pick.symbol,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(marketColors.bullish)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = pick.finalDecision.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Text(
                        text = pick.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${pick.score}/100",
                        style = NumericTitleStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold),
                        color = marketColors.bullish
                    )
                    Text(
                        text = "${BistFormatters.formatPricePlain(pick.currentPrice)} ₺ (${BistFormatters.formatPercent(pick.changePercent)})",
                        style = NumericLabelStyle.copy(fontSize = 11.sp),
                        color = changeColor
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("top3_fav_${pick.symbol}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) "Favoriden çıkar" else "Favoriye ekle",
                        tint = if (isFavorite) marketColors.neutral else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // One-sentence rationale
        Text(
            text = pick.oneSentenceRationale,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Tactical Levels: Alım Bandı, TP1, TP2, Stop, R/Ö
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PickMetricTile(
                label = "Alım Bandı",
                value = "${BistFormatters.formatPricePlain(pick.buyZoneLow)}–${BistFormatters.formatPricePlain(pick.buyZoneHigh)}",
                accent = marketColors.bullish,
                modifier = Modifier.weight(1.35f)
            )
            PickMetricTile(
                label = "TP1",
                value = "${BistFormatters.formatPricePlain(pick.target1)} ₺",
                accent = marketColors.bullish,
                modifier = Modifier.weight(0.95f)
            )
            PickMetricTile(
                label = "TP2",
                value = "${BistFormatters.formatPricePlain(pick.target2)} ₺",
                accent = marketColors.emaFast,
                modifier = Modifier.weight(0.95f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PickMetricTile(
                label = "Stop (-%${String.format(trLocale, "%.1f", pick.stopDistancePct)})",
                value = "${BistFormatters.formatPricePlain(pick.stopLoss)} ₺",
                accent = marketColors.bearish,
                modifier = Modifier.weight(1f)
            )
            PickMetricTile(
                label = "Risk / Ödül (R/Ö)",
                value = "1:${String.format(trLocale, "%.1f", pick.riskRewardTp1)}",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1f)
            )
            PickMetricTile(
                label = "TP1 Potansiyel",
                value = BistFormatters.formatPercent(pick.upsideTp1Pct),
                accent = marketColors.bullish,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        StockFlowVolumeStrip(
            turnoverTl = pick.analysis.turnoverTl,
            netMoneyFlowTl = pick.analysis.netMoneyFlowTl,
            volumeLots = pick.analysis.volume,
            fiveDayMoneyFlowTl = pick.analysis.fiveDayMoneyFlowTl,
            modifier = Modifier.testTag("top3_flow_volume_${pick.symbol}")
        )

        Spacer(modifier = Modifier.height(9.dp))

        // Fixed 100-Point Score Breakdown Chips
        val b = pick.breakdown
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ScoreSubChip("Trend ${b.trendPowerScore}/25")
            ScoreSubChip("Para ${b.moneyFlowRatioScore}/25")
            ScoreSubChip("Hacim ${b.volumeExpansionScore}/15")
            ScoreSubChip("RSI+MFI ${b.rsiMfiAlignmentScore}/15")
            ScoreSubChip("Direnç ${b.resistanceHeadroomScore}/10")
            ScoreSubChip("BB+OBV ${b.squeezeObvScore}/10")
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Neden seçildi
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(marketColors.bullishContainer.copy(alpha = 0.50f))
                .border(0.8.dp, marketColors.bullish.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(10.dp)
        ) {
            Text(
                text = "Neden seçildi",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = marketColors.bullish
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = pick.whySelected,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Neden elenebilir
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(marketColors.bearishContainer.copy(alpha = 0.45f))
                .border(0.8.dp, marketColors.bearish.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(10.dp)
        ) {
            Text(
                text = "Neden elenebilir",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = marketColors.bearish
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = pick.whyCouldBeEliminated,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun DailyPickPerformanceCard(
    journal: DailyPickJournalSnapshot,
    onOpenStock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val ratePct = journal.successRatePct
    val rateAccent = when {
        ratePct == null -> marketColors.neutral
        ratePct >= 55.0 -> marketColors.bullish
        ratePct >= 40.0 -> marketColors.neutral
        else -> marketColors.bearish
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.2.dp, rateAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .testTag("strategy_pick_performance_card")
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
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = rateAccent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Günün 2-3 Hissesi Başarı Oranı",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Ertesi gün TP1 / Stop sonuçları otomatik işaretlenir",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = ratePct?.let { "%${String.format(trLocale, "%.1f", it)}" } ?: "—",
                style = NumericTitleStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold),
                color = rateAccent
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TopThreeKpiTile(
                label = "Kayıtlı",
                value = "${journal.totalCount}",
                accent = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            TopThreeKpiTile(
                label = "TP1 Geldi",
                value = "${journal.tp1HitCount}",
                accent = marketColors.bullish,
                modifier = Modifier.weight(1f)
            )
            TopThreeKpiTile(
                label = "Stop Oldu",
                value = "${journal.stopHitCount}",
                accent = marketColors.bearish,
                modifier = Modifier.weight(1f)
            )
            TopThreeKpiTile(
                label = "Bekleyen",
                value = "${journal.pendingCount}",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Skor ağırlıkları (25/25/15/15/10/10) sabittir; backtest sonucu doğrulanmadan değiştirilmez.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (journal.records.isEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(12.dp)
            ) {
                Text(
                    text = "Henüz kayıtlı öneri yok. Günün 2-3 Hissesi kriterlerini (75+ puan) geçen hisseler çıktığında tarih, giriş, TP1 ve stop otomatik kaydedilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = marketColors.chartGrid)
            Spacer(modifier = Modifier.height(8.dp))
            journal.records.take(10).forEachIndexed { idx, record ->
                if (idx > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                PickJournalRow(
                    record = record,
                    onClick = { onOpenStock(record.symbol) }
                )
            }
        }
    }
}

@Composable
private fun PickJournalRow(
    record: DailyPickRecord,
    onClick: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val (statusColor, statusBg) = when (record.status) {
        PickOutcomeStatus.TP1_HIT -> marketColors.bullish to marketColors.bullishContainer
        PickOutcomeStatus.STOP_HIT -> marketColors.bearish to marketColors.bearishContainer
        PickOutcomeStatus.OPEN_NEXT_DAY -> marketColors.emaFast to MaterialTheme.colorScheme.surfaceContainerHigh
        PickOutcomeStatus.PENDING -> marketColors.neutral to marketColors.neutralContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(0.8.dp, marketColors.cardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("journal_record_${record.id}")
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = record.symbol,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "• ${record.dateKey} • ${record.score}p",
                    style = NumericLabelStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(statusBg)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                val retStr = record.realizedReturnPct?.let {
                    " (${BistFormatters.formatPercent(it)})"
                } ?: ""
                Text(
                    text = "${record.status.label}$retStr",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = statusColor
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Giriş: ${BistFormatters.formatPricePlain(record.entryPrice)} ₺  •  TP1: ${BistFormatters.formatPricePlain(record.target1)} ₺  •  Stop: ${BistFormatters.formatPricePlain(record.stopLoss)} ₺",
            style = NumericLabelStyle.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TopThreeKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 7.dp)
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
            style = NumericBodyStyle.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun PickMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(0.8.dp, marketColors.cardBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp)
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
            style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ScoreSubChip(text: String) {
    val marketColors = LocalMarketColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(0.6.dp, marketColors.cardBorder, RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = NumericLabelStyle.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
