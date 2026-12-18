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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.model.AiPreBreakoutPick
import com.example.model.AiPreBreakoutScanResult
import com.example.model.AiPreBreakoutUiState
import com.example.model.AiPredictionUiState
import com.example.model.AiStockPrediction
import com.example.model.AiTradeAction
import com.example.ui.BistFormatters
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle

@Composable
private fun aiActionColors(action: AiTradeAction): Pair<Color, Color> {
    val marketColors = LocalMarketColors.current
    return when (action) {
        AiTradeAction.STRONG_BUY -> marketColors.bullish to marketColors.bullishContainer
        AiTradeAction.BUY -> marketColors.bullish to marketColors.bullishContainer.copy(alpha = 0.72f)
        AiTradeAction.HOLD -> marketColors.neutral to marketColors.neutralContainer
        AiTradeAction.SELL -> marketColors.bearish to marketColors.bearishContainer.copy(alpha = 0.72f)
        AiTradeAction.STRONG_SELL -> marketColors.bearish to marketColors.bearishContainer
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiStockPredictionCard(
    symbol: String,
    state: AiPredictionUiState,
    onRunPrediction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val gradient = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .border(1.3.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .testTag("ai_stock_prediction_card")
            .padding(16.dp)
    ) {
        // Header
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
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Yapay Zeka Analiz Girdisi",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$symbol için tüm canlı veriler üstteki Nihai Karara aktarılır",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (state is AiPredictionUiState.Success) {
                OutlinedButton(
                    onClick = onRunPrediction,
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("refresh_ai_stock_prediction_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Yeniden analiz et",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state) {
            is AiPredictionUiState.Idle -> {
                Text(
                    text = "Canlı fiyat, teknik indikatörler, para akışı, canlı derinlik/VWAP, SPK/KAP raporları, kâr-zarar bilançosu, iş anlaşmaları ve Türkiye/Dünya makro verilerini tek seferde toplayıp profesyonel AL/SAT ve yükseliş öncesi tahmini üretir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRunPrediction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("run_ai_stock_prediction_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tüm Verileri Topla & AI Tahmini Al",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            is AiPredictionUiState.CollectingData -> {
                AiLoadingBox(
                    title = "1/2 • Canlı Veriler Toplanıyor",
                    subtitle = state.statusText
                )
            }

            is AiPredictionUiState.Analyzing -> {
                AiLoadingBox(
                    title = "2/2 • Yapay Zeka Analiz Ediyor",
                    subtitle = state.statusText
                )
            }

            is AiPredictionUiState.Error -> {
                AiErrorBox(
                    message = state.message,
                    onRetry = onRunPrediction,
                    retryTag = "retry_ai_stock_prediction_button"
                )
            }

            is AiPredictionUiState.Success -> {
                AiSingleStockResultContent(prediction = state.prediction)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Yapay zeka tahmini canlı verilerin analizine dayalı bilgilendirme amaçlıdır; yatırım tavsiyesi değildir.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiSingleStockResultContent(prediction: AiStockPrediction) {
    val marketColors = LocalMarketColors.current
    val (accent, container) = aiActionColors(prediction.action)

    // AI Input Metrics Card (feeds the single top Nihai Karar; never displays a separate competing verdict badge)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI KATMAN GİRDİSİ",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Üstteki tek Nihai Karara dahil edildi",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Güven %${prediction.confidencePct}",
                    style = NumericTitleStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Beklenti: ${BistFormatters.formatPercent(prediction.expectedMovePct)}",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (prediction.expectedMovePct >= 0.0) marketColors.bullish else marketColors.bearish
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiPillStat(
                label = "Yükseliş Öncesi",
                value = "%${prediction.preBreakoutProbabilityPct}",
                accent = if (prediction.preBreakoutProbabilityPct >= 65) marketColors.bullish else marketColors.neutral,
                modifier = Modifier.weight(1f)
            )
            AiPillStat(
                label = "Risk",
                value = prediction.riskLevel,
                accent = when (prediction.riskLevel) {
                    "Düşük" -> marketColors.bullish
                    "Yüksek" -> marketColors.bearish
                    else -> marketColors.neutral
                },
                modifier = Modifier.weight(0.9f)
            )
            AiPillStat(
                label = "Vade",
                value = prediction.horizonLabel,
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1.2f)
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Tactical Entry / Targets / Stop Grid (context-aware for Buy vs Sell verdicts)
    val isBearishVerdict = prediction.action == AiTradeAction.SELL ||
        prediction.action == AiTradeAction.STRONG_SELL
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AiLevelTile(
            label = if (isBearishVerdict) "Alt Destek / İzleme" else "AI Giriş Bandı",
            value = "${BistFormatters.formatPricePlain(prediction.entryLow)}–${BistFormatters.formatPricePlain(prediction.entryHigh)}",
            accent = if (isBearishVerdict) marketColors.neutral else marketColors.bullish,
            modifier = Modifier.weight(1.15f)
        )
        AiLevelTile(
            label = if (isBearishVerdict) "Tepki Direnci 1" else "1. Hedef",
            value = "${BistFormatters.formatPricePlain(prediction.target1)} ₺",
            accent = if (isBearishVerdict) marketColors.bearish else marketColors.neutral,
            modifier = Modifier.weight(0.95f)
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AiLevelTile(
            label = if (isBearishVerdict) "Ana Direnç / Satış" else "2. Hedef",
            value = "${BistFormatters.formatPricePlain(prediction.target2)} ₺",
            accent = if (isBearishVerdict) marketColors.bearish else marketColors.emaFast,
            modifier = Modifier.weight(1.15f)
        )
        AiLevelTile(
            label = if (isBearishVerdict) "Kritik Destek / Stop" else "Stop-Loss",
            value = "${BistFormatters.formatPricePlain(prediction.stopLoss)} ₺",
            accent = marketColors.bearish,
            modifier = Modifier.weight(0.95f)
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    // Executive Summary
    Text(
        text = "Kurumsal AI Değerlendirmesi",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = prediction.executiveSummary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface
    )

    Spacer(modifier = Modifier.height(10.dp))

    // SPK / Bilanço / İş Anlaşması Correlation Box
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Gavel,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "SPK / Bilanço / İş Anlaşması Etkisi",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = prediction.spkFinancialDealImpact,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (prediction.bullishFactors.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Destekleyen Faktörler",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = marketColors.bullish
        )
        Spacer(modifier = Modifier.height(4.dp))
        prediction.bullishFactors.forEach { factor ->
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
                    text = factor,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (prediction.riskFactors.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Riskler ve Dikkat Noktaları",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = marketColors.bearish
        )
        Spacer(modifier = Modifier.height(4.dp))
        prediction.riskFactors.forEach { risk ->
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
                    text = risk,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
    HorizontalDivider(color = marketColors.cardBorder)
    Spacer(modifier = Modifier.height(8.dp))

    // Action Plan
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = Icons.Filled.Shield,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(
                text = "Taktik Uygulama Planı",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = prediction.actionPlan,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (prediction.dataLayersUsed.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            prediction.dataLayersUsed.forEach { layer ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = layer,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun AiPreBreakoutHunterCard(
    state: AiPreBreakoutUiState,
    analyzedStockCount: Int,
    onRunHunter: () -> Unit,
    onOpenStock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            marketColors.bullishContainer.copy(alpha = 0.25f),
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .border(1.4.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .testTag("ai_prebreakout_hunter_card")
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
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Yapay Zeka Yükseliş Öncesi Bulucu",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Sıkışma, sessiz birikim, derinlik ve SPK/bilanço ile ralli öncesi AL/SAT tespiti",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (state is AiPreBreakoutUiState.Success) {
                OutlinedButton(
                    onClick = onRunHunter,
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("refresh_ai_prebreakout_hunter_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Yeniden tara",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state) {
            is AiPreBreakoutUiState.Idle -> {
                Text(
                    text = "Taranan $analyzedStockCount canlı BIST hissesinden henüz zirveye gitmemiş, Bollinger sıkışması, OBV birikimi, para girişi, canlı derinlik ve SPK/bilanço/iş anlaşması destekli yükseliş öncesi fırsatları yapay zeka ile bulur.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onRunHunter,
                    enabled = analyzedStockCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("run_ai_prebreakout_hunter_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Yükseliş Öncesini Yapay Zeka ile Bul",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            is AiPreBreakoutUiState.CollectingData -> {
                AiLoadingBox(
                    title = "1/2 • Çoklu Hisse Canlı Verileri Toplanıyor",
                    subtitle = state.statusText
                )
            }

            is AiPreBreakoutUiState.Analyzing -> {
                AiLoadingBox(
                    title = "2/2 • Yapay Zeka Yükseliş Öncesini Seçiyor",
                    subtitle = state.statusText
                )
            }

            is AiPreBreakoutUiState.Error -> {
                AiErrorBox(
                    message = state.message,
                    onRetry = onRunHunter,
                    retryTag = "retry_ai_prebreakout_hunter_button"
                )
            }

            is AiPreBreakoutUiState.Success -> {
                AiPreBreakoutResultContent(
                    result = state.result,
                    onOpenStock = onOpenStock
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Yapay zeka taraması bilgilendirme amaçlıdır; yatırım tavsiyesi değildir.",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun AiPreBreakoutResultContent(
    result: AiPreBreakoutScanResult,
    onOpenStock: (String) -> Unit
) {
    val marketColors = LocalMarketColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(12.dp)
    ) {
        Text(
            text = "Piyasa & Yükseliş Öncesi Özeti",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = result.marketOutlook,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Kullanılan Veri: ${result.dataLayersSummary}",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (result.topPreBreakoutPicks.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.TrendingUp,
                contentDescription = null,
                tint = marketColors.bullish,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Yükseliş Öncesi Öne Çıkan Adaylar",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        result.topPreBreakoutPicks.forEachIndexed { index, pick ->
            AiPreBreakoutPickItemCard(
                rank = index + 1,
                pick = pick,
                onClick = { onOpenStock(pick.symbol) }
            )
            if (index < result.topPreBreakoutPicks.lastIndex) {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (result.sellWarnings.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = marketColors.bearish,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "AI SAT / Uzak Dur Uyarıları",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = marketColors.bearish
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        result.sellWarnings.forEach { warn ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(marketColors.bearishContainer.copy(alpha = 0.55f))
                    .border(1.dp, marketColors.bearish.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clickable { onOpenStock(warn.symbol) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = warn.symbol,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(marketColors.bearish.copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = warn.action.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = marketColors.bearish
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = warn.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "${warn.symbol} detayına git",
                    tint = marketColors.bearish,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AiPreBreakoutPickItemCard(
    rank: Int,
    pick: AiPreBreakoutPick,
    onClick: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val (accent, badgeBg) = aiActionColors(pick.action)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("ai_prebreakout_pick_${pick.symbol}")
            .padding(12.dp)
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
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#$rank",
                        style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                        color = accent
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = pick.symbol,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = pick.action.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = accent
                            )
                        }
                    }
                    Text(
                        text = "${pick.stageLabel} • Hazırlık ${pick.preBreakoutScore}/100 • Güven %${pick.confidencePct}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = BistFormatters.formatTl(pick.currentPrice),
                    style = NumericBodyStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Potansiyel ${BistFormatters.formatPercent(pick.expectedUpsidePct)}",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bullish
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Kırılım Tetik", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${BistFormatters.formatPricePlain(pick.triggerPrice)} ₺",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(modifier = Modifier.weight(1.1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Giriş / Hedef", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${BistFormatters.formatPricePlain(pick.entryLow)} → ${BistFormatters.formatPricePlain(pick.target1)}",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                    color = marketColors.bullish
                )
            }
            Column(modifier = Modifier.weight(0.8f), horizontalAlignment = Alignment.End) {
                Text("Stop", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${BistFormatters.formatPricePlain(pick.stopLoss)} ₺",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                    color = marketColors.bearish
                )
            }
        }

        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = pick.whyBeforeRally,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Risk: ${pick.keyRisk}",
            style = MaterialTheme.typography.labelSmall,
            color = marketColors.bearish
        )
    }
}

@Composable
private fun AiLoadingBox(
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            strokeWidth = 2.5.dp,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AiErrorBox(
    message: String,
    onRetry: () -> Unit,
    retryTag: String
) {
    val marketColors = LocalMarketColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(marketColors.bearishContainer.copy(alpha = 0.65f))
            .border(1.dp, marketColors.bearish.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = marketColors.bearish,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .testTag(retryTag),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Tekrar Dene", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AiPillStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = NumericLabelStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AiLevelTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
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
            style = NumericBodyStyle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
