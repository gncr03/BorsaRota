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
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DepthLevel
import com.example.model.MarketDepthProfile
import com.example.ui.BistFormatters
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import kotlin.math.max

private enum class DepthDisplayMode(val label: String) {
    CLASSIC_BOOK("Klasik Kademe"),
    VOLUME_LADDER("Hacim Profili")
}

@Composable
fun MarketDepthCard(
    symbol: String,
    depth: MarketDepthProfile?,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    var displayMode by remember(symbol) { mutableStateOf(DepthDisplayMode.CLASSIC_BOOK) }
    var visibleLevels by remember(symbol) { mutableIntStateOf(5) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(20.dp))
            .padding(16.dp)
            .testTag("market_depth_card")
    ) {
        // Header Row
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
                        imageVector = Icons.Filled.Layers,
                        contentDescription = null,
                        tint = marketColors.bullish,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Derinlik & Kademe",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = depth?.let {
                            "${it.resolution.label} • Adım ${BistFormatters.formatPricePlain(it.tickStep)} ₺"
                        } ?: "$symbol gün içi kademe verisi",
                        style = MaterialTheme.typography.labelSmall,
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
                    .testTag("depth_refresh_button")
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
                        contentDescription = "Derinliği Yenile",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        if (depth == null && isLoading) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = marketColors.bullish
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "$symbol kademe derinliği hesaplanıyor...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return
        }

        if (depth == null) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = error ?: "$symbol için gün içi kademe verisine şu an ulaşılamadı.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("depth_retry_button")
                ) {
                    Text("Tekrar Dene", color = marketColors.bullish)
                }
            }
            return
        }

        Spacer(modifier = Modifier.height(12.dp))

        // VWAP / POC / Buy Pressure Institutional Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val aboveVwap = depth.currentPrice >= depth.vwap
            DepthSummaryTile(
                title = "VWAP (Ağ. Ort.)",
                value = BistFormatters.formatTl(depth.vwap),
                sub = if (aboveVwap) "Fiyat VWAP üstü" else "Fiyat VWAP altı",
                subColor = if (aboveVwap) marketColors.bullish else marketColors.bearish,
                modifier = Modifier.weight(1f)
            )
            DepthSummaryTile(
                title = "POC (Yoğunluk)",
                value = BistFormatters.formatTl(depth.pocPrice),
                sub = "En yüksek hacim",
                subColor = marketColors.neutral,
                modifier = Modifier.weight(1f)
            )
            val buyerDominant = depth.buyPressurePct >= 50.0
            DepthSummaryTile(
                title = "Alıcı Dengesi",
                value = "%${depth.buyPressurePct.toInt()}",
                sub = if (buyerDominant) "Alıcı baskın" else "Satıcı baskın",
                subColor = if (buyerDominant) marketColors.bullish else marketColors.bearish,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Buy vs Sell Pressure Gauge Bar
        BuySellPressureBar(
            buyPct = depth.buyPressurePct,
            totalBuyLots = depth.totalBuyLots,
            totalSellLots = depth.totalSellLots
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Mode & Depth Level Selector Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DepthDisplayMode.entries.forEach { mode ->
                FilterChip(
                    selected = displayMode == mode,
                    onClick = { displayMode = mode },
                    label = {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (displayMode == mode) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("depth_mode_${mode.name}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = marketColors.bullishContainer,
                        selectedLabelColor = marketColors.bullish
                    )
                )
            }

            if (displayMode == DepthDisplayMode.CLASSIC_BOOK) {
                Spacer(modifier = Modifier.weight(1f))
                listOf(5, 10).forEach { count ->
                    FilterChip(
                        selected = visibleLevels == count,
                        onClick = { visibleLevels = count },
                        label = {
                            Text(
                                text = "${count}K",
                                style = NumericLabelStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (visibleLevels == count) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        },
                        modifier = Modifier.testTag("depth_levels_$count"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = marketColors.neutralContainer,
                            selectedLabelColor = marketColors.neutral
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (displayMode) {
            DepthDisplayMode.CLASSIC_BOOK -> {
                ClassicOrderBookTable(
                    bidLevels = depth.bidLevels.take(visibleLevels),
                    askLevels = depth.askLevels.take(visibleLevels),
                    rowCount = visibleLevels
                )
            }

            DepthDisplayMode.VOLUME_LADDER -> {
                VolumeProfileLadderTable(levels = depth.ladderLevels)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Transparent Data Source Footnote
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "${depth.sampleBarCount} gerçek gün içi işlem barından BIST fiyat adımlarıyla oluşturulan hacim derinliğidir; ücretli aracı kurum canlı emir defteri (Level-2) değildir.",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DepthSummaryTile(
    title: String,
    value: String,
    sub: String,
    subColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 9.dp, vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = NumericBodyStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = subColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BuySellPressureBar(
    buyPct: Double,
    totalBuyLots: Long,
    totalSellLots: Long
) {
    val marketColors = LocalMarketColors.current
    val buyFraction = (buyPct / 100.0).toFloat().coerceIn(0.06f, 0.94f)
    val sellFraction = (1f - buyFraction).coerceAtLeast(0.06f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Alış: ${BistFormatters.formatVolume(totalBuyLots)} lot",
                style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = marketColors.bullish
            )
            Text(
                text = "Satış: ${BistFormatters.formatVolume(totalSellLots)} lot",
                style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = marketColors.bearish
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .weight(buyFraction)
                    .fillMaxHeight()
                    .background(marketColors.bullish)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Box(
                modifier = Modifier
                    .weight(sellFraction)
                    .fillMaxHeight()
                    .background(marketColors.bearish)
            )
        }
    }
}

@Composable
private fun ClassicOrderBookTable(
    bidLevels: List<DepthLevel>,
    askLevels: List<DepthLevel>,
    rowCount: Int
) {
    val marketColors = LocalMarketColors.current
    val actualRows = max(1, minOf(rowCount, max(bidLevels.size, askLevels.size)))
    val maxLot = max(
        1L,
        max(
            bidLevels.maxOfOrNull { it.buyLots.coerceAtLeast(it.totalLots) } ?: 1L,
            askLevels.maxOfOrNull { it.sellLots.coerceAtLeast(it.totalLots) } ?: 1L
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f))
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(14.dp))
    ) {
        // Table Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Alış Lot",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = marketColors.bullish,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Alış ₺",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = marketColors.bullish,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.95f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Satış ₺",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = marketColors.bearish,
                modifier = Modifier.weight(0.95f)
            )
            Text(
                text = "Satış Lot",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = marketColors.bearish,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(color = marketColors.cardBorder)

        for (i in 0 until actualRows) {
            val bid = bidLevels.getOrNull(i)
            val ask = askLevels.getOrNull(i)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Bid Side (Left)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (bid != null) {
                        val ratio = (bid.totalLots.toFloat() / maxLot.toFloat()).coerceIn(0.04f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .fillMaxHeight()
                                .background(marketColors.bullish.copy(alpha = if (bid.isPoc) 0.24f else 0.13f))
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = BistFormatters.formatVolume(bid.totalLots),
                                style = NumericLabelStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = BistFormatters.formatPricePlain(bid.price),
                                style = NumericBodyStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (bid.isCurrentPriceLevel || bid.isPoc) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = marketColors.bullish,
                                maxLines = 1
                            )
                        }
                    } else {
                        Text(
                            text = "—",
                            style = NumericLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.padding(end = 10.dp)
                        )
                    }
                }

                // Center Separator
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(marketColors.cardBorder)
                )

                // Ask Side (Right)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (ask != null) {
                        val ratio = (ask.totalLots.toFloat() / maxLot.toFloat()).coerceIn(0.04f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(ratio)
                                .fillMaxHeight()
                                .background(marketColors.bearish.copy(alpha = if (ask.isPoc) 0.24f else 0.13f))
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = BistFormatters.formatPricePlain(ask.price),
                                style = NumericBodyStyle.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (ask.isPoc) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = marketColors.bearish,
                                maxLines = 1
                            )
                            Text(
                                text = BistFormatters.formatVolume(ask.totalLots),
                                style = NumericLabelStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    } else {
                        Text(
                            text = "—",
                            style = NumericLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.padding(start = 10.dp)
                        )
                    }
                }
            }

            if (i < actualRows - 1) {
                HorizontalDivider(color = marketColors.chartGrid)
            }
        }
    }
}

@Composable
private fun VolumeProfileLadderTable(levels: List<DepthLevel>) {
    val marketColors = LocalMarketColors.current
    val maxLots = max(1L, levels.maxOfOrNull { it.totalLots } ?: 1L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f))
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(14.dp))
            .padding(vertical = 6.dp)
    ) {
        levels.forEachIndexed { index, level ->
            val totalRatio = (level.totalLots.toFloat() / maxLots.toFloat()).coerceIn(0.02f, 1f)
            val buyPart = if (level.totalLots > 0L) {
                (level.buyLots.toFloat() / level.totalLots.toFloat()).coerceIn(0f, 1f)
            } else {
                0.5f
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        when {
                            level.isCurrentPriceLevel -> marketColors.neutralContainer.copy(alpha = 0.55f)
                            level.isPoc -> marketColors.bullishContainer.copy(alpha = 0.35f)
                            else -> Color.Transparent
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Price + Badge
                Row(
                    modifier = Modifier.width(96.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = BistFormatters.formatPricePlain(level.price),
                        style = NumericBodyStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = if (level.isCurrentPriceLevel || level.isPoc) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = when {
                            level.isCurrentPriceLevel -> marketColors.neutral
                            level.isPoc -> marketColors.bullish
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (level.isCurrentPriceLevel) {
                        DepthTagPill("SON", marketColors.neutral, marketColors.neutralContainer)
                    } else if (level.isPoc) {
                        DepthTagPill("POC", marketColors.bullish, marketColors.bullishContainer)
                    }
                }

                // Stacked Buy/Sell Bar
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth(totalRatio)
                            .fillMaxHeight()
                    ) {
                        if (buyPart > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight(buyPart)
                                    .fillMaxHeight()
                                    .background(marketColors.bullish.copy(alpha = 0.85f))
                            )
                        }
                        if (1f - buyPart > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .weight(1f - buyPart)
                                    .fillMaxHeight()
                                    .background(marketColors.bearish.copy(alpha = 0.8f))
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Lot count
                Text(
                    text = BistFormatters.formatVolume(level.totalLots),
                    style = NumericLabelStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(56.dp),
                    maxLines = 1
                )
            }

            if (index < levels.lastIndex) {
                HorizontalDivider(
                    color = marketColors.chartGrid,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun DepthTagPill(
    text: String,
    accent: Color,
    container: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(container)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            ),
            color = accent
        )
    }
}
