package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CompanyFundamentals
import com.example.model.DisclosureCategory
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MacroQuote
import com.example.model.MarketNewsItem
import com.example.model.NewsScope
import com.example.model.NewsSentiment
import com.example.ui.BistFormatters
import com.example.ui.screens.ReadinessScoreRing
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import java.util.Locale

@Composable
fun MacroNewsPulseCard(
    snapshot: MacroAndNewsSnapshot?,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    var selectedScope by remember { mutableStateOf(NewsScope.TURKEY) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(20.dp))
            .padding(16.dp)
            .testTag("macro_news_pulse_card")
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
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(marketColors.neutralContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Public,
                        contentDescription = null,
                        tint = marketColors.neutral,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Türkiye & Dünya Piyasa Gündemi",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = snapshot?.macroRegimeLabel ?: "Canlı makro & haber akışı yükleniyor...",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = when {
                            snapshot == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            snapshot.macroScore >= 60 -> marketColors.bullish
                            snapshot.macroScore >= 46 -> marketColors.neutral
                            else -> marketColors.bearish
                        }
                    )
                }
            }

            if (snapshot != null) {
                ReadinessScoreRing(
                    score = snapshot.macroScore,
                    accent = when {
                        snapshot.macroScore >= 60 -> marketColors.bullish
                        snapshot.macroScore >= 46 -> marketColors.neutral
                        else -> marketColors.bearish
                    }
                )
            } else {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(48.dp)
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
                            contentDescription = "Makro Yenile",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (snapshot == null) return

        // Live Global & Turkey Macro Quotes Row
        if (snapshot.allQuotes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                snapshot.allQuotes.forEach { quote ->
                    MacroQuoteChip(quote = quote)
                }
            }
        }

        // Positive & Negative Macro Factors
        if (snapshot.positiveFactors.isNotEmpty() || snapshot.negativeFactors.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            snapshot.positiveFactors.take(2).forEach { factor ->
                ConditionRow(text = factor, isPositive = true)
            }
            snapshot.negativeFactors.take(2).forEach { factor ->
                ConditionRow(text = factor, isPositive = false)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Turkey vs World News Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedScope == NewsScope.TURKEY,
                onClick = { selectedScope = NewsScope.TURKEY },
                label = {
                    Text(
                        text = "Türkiye (${snapshot.turkeyNewsScore})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selectedScope == NewsScope.TURKEY) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("macro_news_turkey_tab"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = marketColors.bullishContainer,
                    selectedLabelColor = marketColors.bullish
                )
            )
            FilterChip(
                selected = selectedScope == NewsScope.GLOBAL,
                onClick = { selectedScope = NewsScope.GLOBAL },
                label = {
                    Text(
                        text = "Dünya (${snapshot.globalNewsScore})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selectedScope == NewsScope.GLOBAL) FontWeight.Bold else FontWeight.Medium
                        )
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("macro_news_global_tab"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = marketColors.neutralContainer,
                    selectedLabelColor = marketColors.neutral
                )
            )
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("macro_news_refresh_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = marketColors.bullish
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Haberleri Yenile",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        val activeNews = if (selectedScope == NewsScope.TURKEY) snapshot.turkeyNews else snapshot.globalNews
        if (activeNews.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                activeNews.take(4).forEachIndexed { idx, news ->
                    NewsHeadlineRow(news = news)
                    if (idx < minOf(activeNews.size, 4) - 1) {
                        HorizontalDivider(color = marketColors.chartGrid)
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroQuoteChip(quote: MacroQuote) {
    val marketColors = LocalMarketColors.current
    val isGood = if (quote.isRiskGauge) quote.changePercent <= 0.0 else quote.changePercent >= 0.0
    val pctColor = if (isGood) marketColors.bullish else marketColors.bearish

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = quote.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${BistFormatters.formatPricePlain(quote.price)}${quote.unitSuffix}",
            style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = BistFormatters.formatPercent(quote.changePercent),
            style = NumericLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = pctColor
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompanyAndNewsIntelCard(
    symbol: String,
    fundamentals: CompanyFundamentals?,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(20.dp))
            .padding(16.dp)
            .testTag("company_intel_card")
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
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(marketColors.bullishContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Apartment,
                        contentDescription = null,
                        tint = marketColors.bullish,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "SPK/KAP, Bilanço & İş Anlaşmaları",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = fundamentals?.let {
                            val exp = if (it.isExporter) " • Döviz/İhracat Gelirli" else ""
                            "${it.sector.label} • ${it.bistTier}$exp"
                        } ?: "$symbol SPK, bilanço ve iş anlaşması verileri yükleniyor...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (fundamentals != null) {
                ReadinessScoreRing(
                    score = fundamentals.fundamentalScore,
                    accent = when {
                        fundamentals.fundamentalScore >= 62 -> marketColors.bullish
                        fundamentals.fundamentalScore >= 48 -> marketColors.neutral
                        else -> marketColors.bearish
                    }
                )
            } else if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = marketColors.bullish
                )
            }
        }

        val data = fundamentals ?: return

        // 3-Pillar SPK/KAP • Kâr/Zarar • İş Anlaşmaları Summary Tiles
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("company_spk_financial_deals_grid"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val spkColor = when {
                data.hasSpkWarning || data.spkKapScore < 42 -> marketColors.bearish
                data.spkKapScore >= 58 -> marketColors.bullish
                else -> marketColors.neutral
            }
            val finColor = when {
                data.isNetLossCompany || data.financialHealthScore < 42 -> marketColors.bearish
                data.financialHealthScore >= 60 -> marketColors.bullish
                else -> marketColors.neutral
            }
            val dealColor = when {
                data.businessDealsScore >= 58 -> marketColors.bullish
                data.businessDealsScore < 42 -> marketColors.bearish
                else -> marketColors.neutral
            }
            FundamentalPillarTile(
                title = "SPK / KAP",
                score = data.spkKapScore,
                status = data.spkStatusLabel,
                accent = spkColor,
                modifier = Modifier.weight(1f)
            )
            FundamentalPillarTile(
                title = "Kâr / Zarar",
                score = data.financialHealthScore,
                status = data.profitLossStatusLabel,
                accent = finColor,
                modifier = Modifier.weight(1f)
            )
            FundamentalPillarTile(
                title = "İş Anlaşması",
                score = data.businessDealsScore,
                status = data.businessDealsSummary,
                accent = dealColor,
                modifier = Modifier.weight(1f)
            )
        }

        // 52-Week Range Bar
        if (data.fiftyTwoWeekLow != null && data.fiftyTwoWeekHigh != null && data.fiftyTwoWeekPositionPct != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "52H Dip: ${BistFormatters.formatTl(data.fiftyTwoWeekLow)}",
                        style = NumericLabelStyle.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Konum %${data.fiftyTwoWeekPositionPct.toInt()}",
                        style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                        color = marketColors.emaFast
                    )
                    Text(
                        text = "52H Zirve: ${BistFormatters.formatTl(data.fiftyTwoWeekHigh)}",
                        style = NumericLabelStyle.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    val posFraction = (data.fiftyTwoWeekPositionPct / 100.0).toFloat().coerceIn(0.04f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(posFraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(marketColors.emaFast)
                    )
                }
            }
        }

        // Real Financial Statement & Valuation Pills (when returned by Yahoo quoteSummary)
        val metricPills = buildList {
            data.netIncomeTl?.let {
                add((if (it >= 0.0) "Net Kâr" else "Net Zarar") to BistFormatters.formatSignedCompactTl(it))
            }
            data.totalRevenueTl?.takeIf { it > 0.0 }?.let {
                add("Hasılat" to BistFormatters.formatCompactTl(it))
            }
            data.earningsGrowthPct?.let {
                add("Kâr Büyümesi" to BistFormatters.formatPercent(it))
            }
            data.revenueGrowthPct?.let {
                add("Gelir Büyümesi" to BistFormatters.formatPercent(it))
            }
            data.profitMarginPct?.let {
                add("Net Marj" to BistFormatters.formatPercent(it, includeSign = false))
            }
            data.ebitdaMarginPct?.let {
                add("FAVÖK Marjı" to BistFormatters.formatPercent(it, includeSign = false))
            }
            data.trailingPe?.takeIf { it > 0.0 }?.let {
                add("F/K" to "${String.format(Locale("tr", "TR"), "%.1f", it)}x")
            }
            data.priceToBook?.takeIf { it > 0.0 }?.let {
                add("PD/DD" to "${String.format(Locale("tr", "TR"), "%.2f", it)}x")
            }
            data.returnOnEquityPct?.let {
                add("ROE" to "%${it.toInt()}")
            }
            data.debtToEquity?.takeIf { it >= 0.0 }?.let {
                add("Borç/Özkaynak" to "${String.format(Locale("tr", "TR"), "%.0f", it)}%")
            }
            data.marketCapTl?.takeIf { it > 0.0 }?.let {
                add("Piyasa Değeri" to BistFormatters.formatCompactTl(it))
            }
            data.dividendYieldPct?.takeIf { it > 0.0 }?.let {
                add("Temettü" to "%${String.format(Locale("tr", "TR"), "%.1f", it)}")
            }
            data.analystTargetPrice?.takeIf { it > 0.0 }?.let {
                add("Analist Hedef" to BistFormatters.formatTl(it))
            }
        }

        if (metricPills.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                metricPills.forEach { (label, value) ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = value,
                            style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Positive & Negative Company Conditions
        if (data.positiveConditions.isNotEmpty() || data.negativeConditions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Olumlu & Olumsuz Şirket Durumları",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            data.positiveConditions.forEach { item ->
                ConditionRow(text = item, isPositive = true)
            }
            data.negativeConditions.forEach { item ->
                ConditionRow(text = item, isPositive = false)
            }
        }

        // Company-Specific Live News
        if (data.companyNews.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$symbol Canlı Haberleri",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Haber Puanı ${data.companyNewsScore}/100",
                    style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = when {
                        data.companyNewsScore >= 58 -> marketColors.bullish
                        data.companyNewsScore >= 44 -> marketColors.neutral
                        else -> marketColors.bearish
                    }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                data.companyNews.take(6).forEachIndexed { idx, news ->
                    NewsHeadlineRow(news = news)
                    if (idx < minOf(data.companyNews.size, 6) - 1) {
                        HorizontalDivider(color = marketColors.chartGrid)
                    }
                }
            }
        }
    }
}

@Composable
private fun FundamentalPillarTile(
    title: String,
    score: Int,
    status: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$score",
                style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = accent
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = accent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ConditionRow(
    text: String,
    isPositive: Boolean
) {
    val marketColors = LocalMarketColors.current
    val tint = if (isPositive) marketColors.bullish else marketColors.bearish
    Row(
        modifier = Modifier.padding(vertical = 2.5.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = if (isPositive) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isPositive) MaterialTheme.colorScheme.onSurface else marketColors.bearish
        )
    }
}

@Composable
private fun NewsHeadlineRow(news: MarketNewsItem) {
    val marketColors = LocalMarketColors.current
    val badgeColor = when (news.sentiment) {
        NewsSentiment.POSITIVE -> marketColors.bullish
        NewsSentiment.NEUTRAL -> marketColors.neutral
        NewsSentiment.NEGATIVE -> marketColors.bearish
    }
    val badgeBg = when (news.sentiment) {
        NewsSentiment.POSITIVE -> marketColors.bullishContainer
        NewsSentiment.NEUTRAL -> marketColors.neutralContainer
        NewsSentiment.NEGATIVE -> marketColors.bearishContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = news.sentiment.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = badgeColor
                    )
                }
                if (news.category != DisclosureCategory.GENERAL) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = news.category.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = marketColors.emaFast,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = news.source,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (news.publishedLabel.isNotBlank()) {
                Text(
                    text = news.publishedLabel,
                    style = NumericLabelStyle.copy(fontSize = 9.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = news.title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
