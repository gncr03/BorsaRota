package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MicroScalpBotEngine
import com.example.model.BotExitReason
import com.example.model.BotPosition
import com.example.model.BotStateSnapshot
import com.example.model.BotTradeRecord
import com.example.model.MicroBotConfig
import com.example.notifications.UpsideNotificationHelper
import com.example.ui.BistFormatters
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericLabelStyle
import com.example.ui.theme.NumericTitleStyle
import java.util.Locale
import kotlin.math.abs

@Composable
fun MicroBotScreen(
    botState: BotStateSnapshot,
    isScanning: Boolean,
    analyzedCount: Int,
    onToggleRunning: (Boolean) -> Unit,
    onUpdateConfig: (MicroBotConfig) -> Unit,
    onManualClosePosition: (String) -> Unit,
    onRunBotNow: () -> Unit,
    onResetBot: () -> Unit,
    onOpenStock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val marketColors = LocalMarketColors.current
    val config = botState.config
    var clipboardFeedback by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "bot_hero_card") {
            MicroBotHeroCard(
                botState = botState,
                isScanning = isScanning,
                analyzedCount = analyzedCount,
                onToggleRunning = onToggleRunning,
                onRunBotNow = onRunBotNow
            )
        }

        item(key = "midas_transparency_note") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, marketColors.cardBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = marketColors.emaFast,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Midas, SPK ve aracı kurum güvenlik kuralları gereği dış uygulamalardan otomatik emir doldurmaya izin vermez. 'Midas'ı Aç' düğmesi Midas'ı hisse bağlantısıyla açmayı dener, hisse kodunu aramaya yapıştırmak üzere panoya kopyalar ve Midas'tan çıkmadan Lot / Alış / Hedef kopyalayabilmeniz için bildirim çubuğuna hızlı tuşlar ekler.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!clipboardFeedback.isNullOrBlank()) {
            item(key = "bot_clipboard_feedback") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(marketColors.bullishContainer)
                        .border(1.dp, marketColors.bullish.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = clipboardFeedback.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = marketColors.bullish
                    )
                }
            }
        }

        item(key = "bot_open_positions_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Açık Robot Pozisyonları (${botState.openPositions.size}/${config.maxConcurrentPositions})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Nakit: ${BistFormatters.formatTl(botState.cashBalanceTl)}",
                    style = NumericLabelStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = marketColors.bullish
                )
            }
        }

        if (botState.openPositions.isEmpty()) {
            item(key = "bot_no_open_positions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.SmartToy,
                        contentDescription = null,
                        tint = if (config.isRunning) marketColors.bullish else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (config.isRunning) {
                            "Robot Aktif — Küçük Tutara Uygun %${formatPct(config.takeProfitPct)} Fırsat Aranıyor"
                        } else {
                            "Robot Şu An Beklemede"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (config.isRunning) {
                            "Bütçenize (${BistFormatters.formatTl(config.perTradeBudgetTl)}) uygun tam lot alınabilen likit BIST hissesi bulunduğunda otomatik giriş açılır ve bildirim gelir."
                        } else {
                            "Yukarıdaki 'Robotu Başlat' düğmesine basarak canlı BIST fiyatlarıyla otomatik %1–%2 al-sat takibini başlatabilirsiniz."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(botState.openPositions, key = { it.id }) { pos ->
                BotOpenPositionCard(
                    position = pos,
                    onOpenStock = { onOpenStock(pos.symbol) },
                    onCopyMidasTicket = {
                        val ticket = MicroScalpBotEngine.formatMidasOrderTicket(pos)
                        copyToClipboard(context, ticket)
                        clipboardFeedback = "${pos.symbol} Midas emir kartı panoya kopyalandı (${pos.quantityLots} lot • Hedef ${BistFormatters.formatPricePlain(pos.targetSellPrice)} ₺)."
                    },
                    onLaunchMidas = {
                        copyToClipboard(context, pos.symbol, label = "Midas Hisse Kodu")
                        val notifPosted = UpsideNotificationHelper.notifyMidasOrderSheet(context, pos)
                        val launched = launchMidasApp(context, pos.symbol)
                        clipboardFeedback = when {
                            launched && notifPosted ->
                                "Midas açıldı • '${pos.symbol}' kodu panoya kopyalandı; bildirim çubuğundan tek dokunuşla Lot (${pos.quantityLots}), Alış ve Hedef kopyalayabilirsiniz."
                            launched ->
                                "Midas açıldı • '${pos.symbol}' hisse kodu panoya kopyalandı (Midas aramasına yapıştırabilirsiniz)."
                            else ->
                                "'${pos.symbol}' panoya kopyalandı (Midas uygulaması cihazda bulunamadı, Midas hisse sayfası açıldı)."
                        }
                    },
                    onManualClose = { onManualClosePosition(pos.id) }
                )
            }
        }

        item(key = "bot_config_card") {
            MicroBotSettingsCard(
                config = config,
                hasOpenPositions = botState.openPositions.isNotEmpty(),
                onUpdateConfig = onUpdateConfig,
                onResetBot = onResetBot
            )
        }

        if (botState.closedTrades.isNotEmpty()) {
            item(key = "bot_closed_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tamamlanan İşlemler (${botState.closedTrades.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Başarı %${botState.winRatePct.toInt()} (${botState.winCount}K / ${botState.lossCount}Z)",
                        style = NumericLabelStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = if (botState.realizedPnlTl >= 0.0) marketColors.bullish else marketColors.bearish
                    )
                }
            }

            items(botState.closedTrades.take(15), key = { it.id }) { trade ->
                BotClosedTradeRow(
                    trade = trade,
                    onClick = { onOpenStock(trade.symbol) }
                )
            }
        }

        if (botState.recentEvents.isNotEmpty()) {
            item(key = "bot_event_log") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "Canlı Robot İşlem Günlüğü",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    botState.recentEvents.take(8).forEachIndexed { idx, line ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = marketColors.chartGrid
                            )
                        }
                        Text(
                            text = line,
                            style = NumericLabelStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "bot_disclaimer") {
            LegalDisclaimerBanner()
        }

        item(key = "bot_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MicroBotHeroCard(
    botState: BotStateSnapshot,
    isScanning: Boolean,
    analyzedCount: Int,
    onToggleRunning: (Boolean) -> Unit,
    onRunBotNow: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val running = botState.config.isRunning
    val pnlPositive = botState.totalPnlTl >= 0.0
    val pnlColor = if (pnlPositive) marketColors.bullish else marketColors.bearish
    val accent = if (running) marketColors.bullish else marketColors.neutral

    val gradient = Brush.linearGradient(
        colors = listOf(
            if (running) marketColors.bullishContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.surface
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .border(1.3.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .testTag("micro_bot_hero_card")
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
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.SmartToy,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Midas Mikro Al-Sat Robotu",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (running) {
                                "AKTİF • +%${formatPct(botState.config.takeProfitPct)} Hedef • $analyzedCount BIST Hisse"
                            } else {
                                "BEKLEMEDE • Küçük Tutar (%1–%2) Modu"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // KPI 3-column strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BotKpiBox(
                label = "Toplam Varlık",
                value = BistFormatters.formatTl(botState.totalEquityTl),
                accent = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1.1f)
            )
            BotKpiBox(
                label = "Net Kâr / Zarar",
                value = "${if (pnlPositive) "+" else ""}${BistFormatters.formatTl(botState.totalPnlTl)}",
                accent = pnlColor,
                modifier = Modifier.weight(1f)
            )
            BotKpiBox(
                label = "Getiri / İşlem",
                value = "${BistFormatters.formatPercent(botState.totalPnlPct)} (${botState.closedTrades.size})",
                accent = pnlColor,
                modifier = Modifier.weight(0.95f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onToggleRunning(!running) },
                modifier = Modifier
                    .weight(1.4f)
                    .testTag("micro_bot_master_toggle"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) marketColors.bearish else marketColors.bullish,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = if (running) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (running) "Robotu Durdur" else "Robotu Başlat",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            OutlinedButton(
                onClick = onRunBotNow,
                enabled = !isScanning,
                modifier = Modifier
                    .weight(1f)
                    .testTag("micro_bot_run_now_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Tara",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
private fun BotKpiBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f))
            .padding(horizontal = 9.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = NumericBodyStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BotOpenPositionCard(
    position: BotPosition,
    onOpenStock: () -> Unit,
    onCopyMidasTicket: () -> Unit,
    onLaunchMidas: () -> Unit,
    onManualClose: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val isProfit = position.unrealizedPnlTl >= 0.0
    val pnlAccent = if (isProfit) marketColors.bullish else marketColors.bearish
    val pnlBg = if (isProfit) marketColors.bullishContainer else marketColors.bearishContainer

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.2.dp, pnlAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .testTag("bot_open_pos_${position.symbol}")
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenStock),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = position.symbol,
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
                            text = "${position.quantityLots} Lot • ${BistFormatters.formatTl(position.costTl)}",
                            style = NumericLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (position.trailingActivated) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Kâr Koruma Aktif",
                            tint = marketColors.bullish,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = position.entryReason,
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
                        .background(pnlBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${if (isProfit) "+" else ""}${BistFormatters.formatTl(position.unrealizedPnlTl)} (${BistFormatters.formatPercent(position.unrealizedPnlPct)})",
                        style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = pnlAccent
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Anlık ${BistFormatters.formatTl(position.currentPrice)}",
                    style = NumericLabelStyle.copy(fontSize = 10.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Progress to 1%-2% Take-Profit bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Kâr Al Hedefine İlerleme",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "%${(position.progressToTarget * 100).toInt()} / +%${formatPct(position.targetProfitPct)}",
                style = NumericLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                color = marketColors.bullish
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { position.progressToTarget },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = marketColors.bullish,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Exact BIST tick prices for Midas limit orders
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Giriş Fiyatı", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = BistFormatters.formatTl(position.entryPrice),
                    style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Hedef Satış (TP)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = BistFormatters.formatTl(position.targetSellPrice),
                    style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = marketColors.bullish
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (position.trailingActivated) "Kâr Koruma Stop" else "Zarar Kes (SL)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = BistFormatters.formatTl(position.stopLossPrice),
                    style = NumericBodyStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = if (position.trailingActivated) marketColors.neutral else marketColors.bearish
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Midas Handoff Action Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCopyMidasTicket,
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("bot_copy_midas_${position.symbol}"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Emri Kopyala", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
            Button(
                onClick = onLaunchMidas,
                modifier = Modifier
                    .weight(1.05f)
                    .testTag("bot_open_midas_${position.symbol}"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = marketColors.bullishContainer,
                    contentColor = marketColors.bullish
                )
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Midas'ı Aç", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
            }
            OutlinedButton(
                onClick = onManualClose,
                modifier = Modifier
                    .weight(0.75f)
                    .testTag("bot_close_pos_${position.symbol}"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Kapat",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = marketColors.bearish
                )
            }
        }
    }
}

@Composable
private fun MicroBotSettingsCard(
    config: MicroBotConfig,
    hasOpenPositions: Boolean,
    onUpdateConfig: (MicroBotConfig) -> Unit,
    onResetBot: () -> Unit
) {
    val marketColors = LocalMarketColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Text(
            text = "Küçük Tutar & %1–%2 Robot Ayarları",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(10.dp))
        Text("İşlem Başına Tutar (Küçük Rakam)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(500.0, 1_000.0, 2_500.0, 5_000.0).forEach { amount ->
                val selected = abs(config.perTradeBudgetTl - amount) < 1.0
                FilterChip(
                    selected = selected,
                    onClick = {
                        val updatedCapital = maxOf(config.startingCapitalTl, amount)
                        onUpdateConfig(config.copy(perTradeBudgetTl = amount, startingCapitalTl = updatedCapital))
                    },
                    label = {
                        Text(
                            text = "${amount.toInt()}₺",
                            style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                            maxLines = 1
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bot_budget_${amount.toInt()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = marketColors.bullishContainer,
                        selectedLabelColor = marketColors.bullish
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Kâr Al Hedefi (%1 – %2,5)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1.0, 1.5, 2.0, 2.5).forEach { tp ->
                val selected = abs(config.takeProfitPct - tp) < 0.05
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateConfig(config.copy(takeProfitPct = tp)) },
                    label = {
                        Text(
                            text = "%${formatPct(tp)}",
                            style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                            maxLines = 1
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bot_tp_${(tp * 10).toInt()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = marketColors.bullishContainer,
                        selectedLabelColor = marketColors.bullish
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Zarar Kes (Sıkı Stop-Loss)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.8, 1.0, 1.5, 2.0).forEach { sl ->
                val selected = abs(config.stopLossPct - sl) < 0.05
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateConfig(config.copy(stopLossPct = sl)) },
                    label = {
                        Text(
                            text = "-%${formatPct(sl)}",
                            style = NumericLabelStyle.copy(fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                            maxLines = 1
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bot_sl_${(sl * 10).toInt()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = marketColors.bearishContainer,
                        selectedLabelColor = marketColors.bearish
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Maks. Eşzamanlı Hisse", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3).forEach { maxPos ->
                        val selected = config.maxConcurrentPositions == maxPos
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateConfig(config.copy(maxConcurrentPositions = maxPos)) },
                            label = { Text("$maxPos", style = NumericLabelStyle) },
                            modifier = Modifier.testTag("bot_max_pos_$maxPos"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = marketColors.bullishContainer,
                                selectedLabelColor = marketColors.bullish
                            )
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Midas Komisyon", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.0 to "%0", 0.04 to "%0,04").forEach { (rate, label) ->
                        val selected = abs(config.commissionPct - rate) < 0.005
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdateConfig(config.copy(commissionPct = rate)) },
                            label = { Text(label, style = NumericLabelStyle.copy(fontSize = 10.5.sp)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = marketColors.bullishContainer,
                                selectedLabelColor = marketColors.bullish
                            )
                        )
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = marketColors.chartGrid)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Otomatik Kâr Koruma (Trailing)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Hedefin %65'ine ulaşınca stop otomatik kâra çekilir",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = config.trailingProtectEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(trailingProtectEnabled = it)) },
                modifier = Modifier.testTag("bot_trailing_switch")
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onResetBot,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bot_reset_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (hasOpenPositions) {
                    "Sanal Portföyü Sıfırla (${BistFormatters.formatTl(config.startingCapitalTl)})"
                } else {
                    "Sermayeyi ${BistFormatters.formatTl(config.startingCapitalTl)} Olarak Sıfırla"
                },
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun BotClosedTradeRow(
    trade: BotTradeRecord,
    onClick: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val isProfit = trade.netPnlTl >= 0.0
    val accent = when (trade.exitReason) {
        BotExitReason.TAKE_PROFIT -> marketColors.bullish
        BotExitReason.TRAILING_PROTECT -> marketColors.neutral
        BotExitReason.STOP_LOSS -> marketColors.bearish
        BotExitReason.MANUAL -> if (isProfit) marketColors.bullish else marketColors.bearish
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, marketColors.cardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = trade.symbol,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = trade.exitReason.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        color = accent
                    )
                }
            }
            Text(
                text = "${trade.quantityLots} Lot • ${BistFormatters.formatPricePlain(trade.entryPrice)} -> ${BistFormatters.formatPricePlain(trade.exitPrice)} ₺",
                style = NumericLabelStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${if (isProfit) "+" else ""}${BistFormatters.formatTl(trade.netPnlTl)}",
                style = NumericTitleStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = if (isProfit) marketColors.bullish else marketColors.bearish
            )
            Text(
                text = BistFormatters.formatPercent(trade.netPnlPct),
                style = NumericLabelStyle.copy(fontSize = 10.5.sp),
                color = if (isProfit) marketColors.bullish else marketColors.bearish
            )
        }
    }
}

private fun formatPct(v: Double): String {
    return if (abs(v - v.toInt()) < 0.01) {
        v.toInt().toString()
    } else {
        String.format(Locale("tr", "TR"), "%.1f", v)
    }
}

private fun copyToClipboard(context: Context, text: String, label: String = "Midas Emir Kartı") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

internal val MIDAS_PACKAGE_CANDIDATES = listOf(
    "com.getmidas.app",
    "com.getmidas.midas"
)

internal fun buildMidasStockWebUrl(symbol: String): String {
    val slug = symbol.trim()
        .removeSuffix(".IS")
        .lowercase(Locale.US)
        .filter { it.isLetterOrDigit() }
    return if (slug.isNotEmpty()) {
        "https://www.getmidas.com/canli-borsa/$slug-hisse/"
    } else {
        "https://www.getmidas.com/canli-borsa/"
    }
}

internal fun resolveMidasLaunchIntent(context: Context, symbol: String? = null): Intent? {
    val pm = context.packageManager
    val stockUrl = symbol?.takeIf { it.isNotBlank() }?.let { buildMidasStockWebUrl(it) }

    // 1. If the installed Midas app explicitly declares an Android App Link for the stock page,
    //    target it directly inside Midas so login routes straight to the selected stock.
    if (stockUrl != null) {
        val stockUri = Uri.parse(stockUrl)
        for (pkg in MIDAS_PACKAGE_CANDIDATES) {
            val stockAppLinkIntent = Intent(Intent.ACTION_VIEW, stockUri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (stockAppLinkIntent.resolveActivity(pm) != null) {
                return stockAppLinkIntent
            }
        }
    }

    // 2. Otherwise launch the installed Midas app cleanly.
    for (pkg in MIDAS_PACKAGE_CANDIDATES) {
        val directLaunch = pm.getLaunchIntentForPackage(pkg)
        if (directLaunch != null) {
            return directLaunch.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val mainLauncherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (mainLauncherIntent.resolveActivity(pm) != null) {
            return mainLauncherIntent
        }
    }
    return null
}

private fun launchMidasApp(context: Context, symbol: String): Boolean {
    val launchIntent = resolveMidasLaunchIntent(context, symbol)
    if (launchIntent != null) {
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }
    return runCatching {
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(buildMidasStockWebUrl(symbol))).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(webIntent)
        false
    }.getOrDefault(false)
}
