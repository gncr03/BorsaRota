package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.model.AnalysisPillar
import com.example.model.MasterDecisionReport
import com.example.model.MasterVerdict
import com.example.ui.BistFormatters
import com.example.ui.screens.ReadinessScoreRing
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle

@Composable
fun UnifiedDecisionCard(
    report: MasterDecisionReport,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val verdictAccent = when (report.verdict) {
        MasterVerdict.STRONG_OPPORTUNITY -> marketColors.bullish
        MasterVerdict.TACTICAL_BUY -> marketColors.emaFast
        MasterVerdict.WAIT_CONFIRMATION -> marketColors.neutral
        MasterVerdict.HIGH_RISK_AVOID -> marketColors.bearish
    }
    val verdictContainer = when (report.verdict) {
        MasterVerdict.STRONG_OPPORTUNITY -> marketColors.bullishContainer
        MasterVerdict.TACTICAL_BUY -> MaterialTheme.colorScheme.surfaceContainerHigh
        MasterVerdict.WAIT_CONFIRMATION -> marketColors.neutralContainer
        MasterVerdict.HIGH_RISK_AVOID -> marketColors.bearishContainer
    }

    val cardBrush = Brush.verticalGradient(
        colors = listOf(
            verdictContainer.copy(alpha = 0.45f),
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardBrush)
            .border(1.3.dp, verdictAccent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .padding(16.dp)
            .testTag("unified_decision_card")
    ) {
        // Header: Title + Data Coverage + Master Score Ring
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
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(verdictContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Analytics,
                        contentDescription = null,
                        tint = verdictAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "7 Katmanlı Veri Girdisi",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (report.activeLayerCount >= report.totalLayerCount) {
                            "${report.activeLayerCount}/${report.totalLayerCount} Katman (Fiyat + Derinlik + Şirket + Haber)"
                        } else {
                            "${report.activeLayerCount}/${report.totalLayerCount} Canlı Katman Aktif..."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (report.activeLayerCount >= 6) marketColors.bullish else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            ReadinessScoreRing(score = report.masterScore, accent = verdictAccent)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Layer Input Context Strip (feeds top Nihai Karar, does not emit a separate verdict)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, marketColors.cardBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Nihai Karara Katkı Sağlayan Katman Özeti",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Üstteki tek Nihai Karar (AL / BEKLE / SAT) bu verilerle hesaplanır.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "R/Ö ${BistFormatters.formatRiskReward(report.refinedRiskReward)}",
                style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Correlated Realistic Forecast Strip (Technical + Depth + SPK/KAP + Bilanço + İş Anlaşmaları)
        val forecastAccent = when {
            report.forecastExpectedMovePct >= 1.5 -> marketColors.bullish
            report.forecastExpectedMovePct <= -1.0 -> marketColors.bearish
            else -> marketColors.neutral
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, forecastAccent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp)
                .testTag("unified_forecast_strip")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GERÇEKÇİ KORELASYONLU TAHMİN",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${report.forecastDirectionLabel} (${BistFormatters.formatPercent(report.forecastExpectedMovePct)})",
                        style = NumericBodyStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = forecastAccent
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(forecastAccent.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Güven %${report.forecastConfidencePct}",
                        style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = forecastAccent
                    )
                }
            }
            report.fundamentalCorrelationNote?.let { note ->
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 5-Pillar Live Score Bars
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            report.pillars.forEach { pillar ->
                PillarBarRow(pillar = pillar)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Depth-Refined Action Levels (Entry / Target / Wall Stop)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UnifiedLevelTile(
                title = "Derinlikli Alım",
                value = "${BistFormatters.formatPricePlain(report.refinedEntryLow)}–${BistFormatters.formatPricePlain(report.refinedEntryHigh)}",
                accent = marketColors.bullish,
                modifier = Modifier.weight(1.15f)
            )
            UnifiedLevelTile(
                title = "Hedef 1 / 2",
                value = "${BistFormatters.formatPricePlain(report.refinedTarget1)} / ${BistFormatters.formatPricePlain(report.refinedTarget2)}",
                accent = marketColors.neutral,
                modifier = Modifier.weight(1.1f)
            )
            UnifiedLevelTile(
                title = "Duvar Stop",
                value = "${BistFormatters.formatPricePlain(report.refinedStopLoss)} ₺",
                accent = marketColors.bearish,
                modifier = Modifier.weight(0.85f)
            )
        }

        // Liquidity Walls + VWAP Strip when live depth is available
        if (report.depthIncluded) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Alış Duvarı: ${report.strongestBidWallPrice?.let { BistFormatters.formatPricePlain(it) + " ₺" } ?: "—"}",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    color = marketColors.bullish
                )
                Text(
                    text = "VWAP: ${report.vwapPrice?.let { BistFormatters.formatPricePlain(it) + " ₺" } ?: "—"}",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    color = marketColors.emaFast
                )
                Text(
                    text = "Satış Duvarı: ${report.strongestAskWallPrice?.let { BistFormatters.formatPricePlain(it) + " ₺" } ?: "—"}",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                    color = marketColors.bearish
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = marketColors.chartGrid)
        Spacer(modifier = Modifier.height(10.dp))

        // Action Briefing
        Text(
            text = report.actionBriefing,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
            color = MaterialTheme.colorScheme.onSurface
        )

        if (report.keyConfirmations.isNotEmpty() || report.riskWarnings.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            report.keyConfirmations.forEach { conf ->
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = marketColors.bullish,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = conf,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            report.riskWarnings.forEach { warn ->
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = marketColors.bearish,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = warn,
                        style = MaterialTheme.typography.labelSmall,
                        color = marketColors.bearish
                    )
                }
            }
        }
    }
}

@Composable
private fun PillarBarRow(pillar: AnalysisPillar) {
    val marketColors = LocalMarketColors.current
    val barColor = when {
        pillar.score >= 66 -> marketColors.bullish
        pillar.score >= 48 -> marketColors.neutral
        else -> marketColors.bearish
    }
    val fraction = (pillar.score / 100f).coerceIn(0.05f, 1f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = pillar.name,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = pillar.metricSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${pillar.score}",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                    color = barColor
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun UnifiedLevelTile(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(11.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
