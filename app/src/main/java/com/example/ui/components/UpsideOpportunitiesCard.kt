package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.StabilityGrade
import com.example.model.UpsideOpportunity
import com.example.ui.BistFormatters
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle
import java.util.Locale

@Composable
fun LiveOpportunityAlertBanner(
    opportunity: UpsideOpportunity,
    onOpenStock: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val upsideText = String.format(Locale("tr", "TR"), "+%%%.1f", opportunity.upsideTp1Pct)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        marketColors.bullishContainer,
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                )
            )
            .border(1.4.dp, marketColors.bullish, RoundedCornerShape(16.dp))
            .clickable { onOpenStock(opportunity.symbol) }
            .testTag("live_opportunity_alert_banner")
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(marketColors.bullish.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = marketColors.bullish,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${opportunity.symbol} $upsideText Fırsat",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = marketColors.bullish
                )
                Text(
                    text = "Skor ${opportunity.masterScore}",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Hedef ${BistFormatters.formatPricePlain(opportunity.target1)} ₺ • Stop ${BistFormatters.formatPricePlain(opportunity.stopLoss)} ₺ • ${opportunity.stabilityGrade.label}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(40.dp)
                .testTag("dismiss_opportunity_banner")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Kapat",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun UpsideOpportunitiesCard(
    opportunities: List<UpsideOpportunity>,
    minUpsidePct: Double,
    alertsEnabled: Boolean,
    hasNotificationPermission: Boolean,
    onSelectMinUpside: (Double) -> Unit,
    onNotificationActionClick: () -> Unit,
    onOpenStock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    var showAll by remember { mutableStateOf(false) }
    val visibleList = if (showAll) opportunities else opportunities.take(4)

    val cardGradient = Brush.verticalGradient(
        colors = listOf(
            marketColors.bullishContainer.copy(alpha = 0.50f),
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(cardGradient)
            .border(1.3.dp, marketColors.bullish.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .testTag("upside_opportunities_card")
            .padding(16.dp)
    ) {
        // Header Row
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
                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                    contentDescription = null,
                    tint = marketColors.bullish,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "KARARLI YÜKSELİŞ FIRSATLARI",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = marketColors.bullish
                    )
                    Text(
                        text = "En az %${minUpsidePct.toInt()}+ hedef • Çoklu katman teyitli (${opportunities.size} hisse)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Notification status/action pill
            val notifActive = alertsEnabled && hasNotificationPermission
            val pillAccent = if (notifActive) marketColors.bullish else marketColors.neutral
            val pillBg = if (notifActive) marketColors.bullishContainer else marketColors.neutralContainer
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(pillBg)
                    .border(1.dp, pillAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onNotificationActionClick)
                    .testTag("upside_notif_toggle_pill")
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (notifActive) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                    contentDescription = "Bildirim Ayarı",
                    tint = pillAccent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = when {
                        !hasNotificationPermission -> "İzin Ver"
                        alertsEnabled -> "Bildirim Açık"
                        else -> "Kapalı"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = pillAccent
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Threshold Quick Selector: %2+, %3+, %4+, %5+
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(2.0, 3.0, 4.0, 5.0).forEach { pct ->
                val selected = kotlin.math.abs(minUpsidePct - pct) < 0.25
                FilterChip(
                    selected = selected,
                    onClick = { onSelectMinUpside(pct) },
                    label = {
                        Text(
                            text = "%${pct.toInt()}+",
                            style = NumericLabelStyle.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("upside_threshold_${pct.toInt()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = marketColors.bullishContainer,
                        selectedLabelColor = marketColors.bullish
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (opportunities.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
                    .padding(14.dp)
            ) {
                Text(
                    text = "Şu an en az %${minUpsidePct.toInt()}+ kararlı kriterleri karşılayan hisse bekleniyor",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Zayıf veya zirvede şişmiş hisseler bilinçli olarak elenir. Güçlü ve istikrarlı bir fırsat oluştuğunda burada listelenir ve telefonunuza bildirim gönderilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                visibleList.forEachIndexed { index, opp ->
                    if (index > 0) {
                        HorizontalDivider(color = marketColors.chartGrid)
                    }
                    UpsideOpportunityRow(
                        opportunity = opp,
                        onClick = { onOpenStock(opp.symbol) }
                    )
                }
            }

            if (opportunities.size > 4) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { showAll = !showAll }
                        .testTag("upside_toggle_expand_button")
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showAll) {
                            "Daha Az Göster"
                        } else {
                            "Tüm ${opportunities.size} Fırsatı Gör"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = marketColors.bullish
                    )
                }
            }
        }
    }
}

@Composable
private fun UpsideOpportunityRow(
    opportunity: UpsideOpportunity,
    onClick: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val isConfirmed = opportunity.stabilityGrade == StabilityGrade.CONFIRMED_STABLE
    val badgeAccent = if (isConfirmed) marketColors.bullish else marketColors.emaFast
    val badgeBg = if (isConfirmed) marketColors.bullishContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val upside1Label = String.format(Locale("tr", "TR"), "+%%%.1f", opportunity.upsideTp1Pct)
    val upside2Label = String.format(Locale("tr", "TR"), "+%%%.1f", opportunity.upsideTp2Pct)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .testTag("upside_opp_row_${opportunity.symbol}")
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = opportunity.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = badgeAccent,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (opportunity.consecutiveConfirmations >= 2) {
                                "${opportunity.stabilityGrade.label} • ${opportunity.consecutiveConfirmations}x"
                            } else {
                                opportunity.stabilityGrade.label
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = badgeAccent
                        )
                    }
                }
                Text(
                    text = "${opportunity.displayName} • Skor ${opportunity.masterScore} • İstikrar ${opportunity.stabilityScore}",
                    style = MaterialTheme.typography.labelSmall,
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
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "$upside1Label Hedef",
                        style = NumericTitleStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = marketColors.bullish
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${BistFormatters.formatTl(opportunity.currentPrice)} (${BistFormatters.formatPercent(opportunity.changePercent)})",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
            Column(modifier = Modifier.weight(1.1f)) {
                Text("Alım Bandı", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${BistFormatters.formatPricePlain(opportunity.entryLow)}–${BistFormatters.formatPricePlain(opportunity.entryHigh)}",
                    style = NumericBodyStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bullish,
                    maxLines = 1
                )
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("TP1 / TP2 ($upside2Label)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${BistFormatters.formatPricePlain(opportunity.target1)} / ${BistFormatters.formatPricePlain(opportunity.target2)}",
                    style = NumericBodyStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.neutral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(modifier = Modifier.weight(0.85f), horizontalAlignment = Alignment.End) {
                Text("Stop / R:Ö", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${BistFormatters.formatPricePlain(opportunity.stopLoss)} • ${BistFormatters.formatRiskReward(opportunity.riskReward)}",
                    style = NumericBodyStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bearish,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(7.dp))

        StockFlowVolumeStrip(
            turnoverTl = opportunity.turnoverTl,
            netMoneyFlowTl = opportunity.netMoneyFlowTl,
            modifier = Modifier.testTag("upside_flow_volume_${opportunity.symbol}")
        )

        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = opportunity.summaryReason,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
