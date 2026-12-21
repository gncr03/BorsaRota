package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.AppUpdateInfo
import com.example.data.UserSettings
import com.example.model.DailyPickJournalSnapshot
import com.example.model.RiskProfile
import com.example.ui.components.DailyPickPerformanceCard
import com.example.ui.theme.LocalMarketColors
import com.example.ui.theme.NumericLabelStyle

@Composable
fun StrategyScreen(
    settings: UserSettings,
    dailyPickJournal: DailyPickJournalSnapshot,
    hasNotificationPermission: Boolean,
    notificationStatusMessage: String?,
    availableUpdate: AppUpdateInfo?,
    isCheckingUpdate: Boolean,
    updateStatusMessage: String?,
    onOpenStock: (String) -> Unit,
    onSelectRiskProfile: (RiskProfile) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleAutoRefresh: (Boolean) -> Unit,
    onSelectAutoRefreshInterval: (Int) -> Unit,
    onToggleUpsideAlerts: (Boolean) -> Unit,
    onSelectMinUpsideAlertPct: (Double) -> Unit,
    onToggleStabilityConfirmation: (Boolean) -> Unit,
    onSendTestNotification: () -> Unit,
    onSaveUpdateManifestUrl: (String) -> Unit,
    onCheckUpdateNow: () -> Unit,
    onInstallAvailableUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "strategy_header") {
            Column {
                Text(
                    text = "Alım-Satım Stratejisi",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Risk profilinize göre tüm hisselerin alım bölgesi, zarar kes mesafesi ve satım hedefleri otomatik güncellenir.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "daily_pick_performance") {
            DailyPickPerformanceCard(
                journal = dailyPickJournal,
                onOpenStock = onOpenStock
            )
        }

        item(key = "risk_profile_selector") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RiskProfile.entries.forEach { profile ->
                    val selected = settings.riskProfile == profile
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) marketColors.bullishContainer else MaterialTheme.colorScheme.surface
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) marketColors.bullish else marketColors.cardBorder,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable { onSelectRiskProfile(profile) }
                            .testTag("risk_profile_${profile.name}")
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = profile.label,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) marketColors.bullish else MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (selected) marketColors.bullish else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = profile.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Stop: ${profile.stopAtrMultiplier}x ATR",
                                style = NumericLabelStyle,
                                color = marketColors.bearish
                            )
                            Text(
                                text = "Min R/Ö: 1:${profile.minRiskRewardTp1}",
                                style = NumericLabelStyle,
                                color = marketColors.bullish
                            )
                        }
                    }
                }
            }
        }

        item(key = "upside_alerts_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.2.dp, marketColors.bullish.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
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
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = marketColors.bullish,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Yükseliş Fırsatı Bildirimleri",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    !hasNotificationPermission -> "Bildirim için sistem izni bekleniyor"
                                    settings.upsideAlertsEnabled -> "En az %${settings.minUpsideAlertPct.toInt()}+ kararlı fırsatlarda anında haber verir"
                                    else -> "Fırsat bildirimleri kapalı"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.upsideAlertsEnabled && hasNotificationPermission,
                        onCheckedChange = onToggleUpsideAlerts,
                        modifier = Modifier.testTag("upside_alerts_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Minimum Yükseliş Potansiyeli Eşiği",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(2.0, 3.0, 4.0, 5.0).forEach { pct ->
                        val selected = kotlin.math.abs(settings.minUpsideAlertPct - pct) < 0.25
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectMinUpsideAlertPct(pct) },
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
                                .testTag("strategy_upside_pct_${pct.toInt()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = marketColors.bullishContainer,
                                selectedLabelColor = marketColors.bullish
                            )
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = marketColors.chartGrid)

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
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = marketColors.emaFast,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "İstikrar & Çoklu Teyit Filtresi",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Anlık gürültüyü eler, yalnızca güçlü ve kalıcı sinyalleri bildirir",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.requireStabilityConfirmation,
                        onCheckedChange = onToggleStabilityConfirmation,
                        modifier = Modifier.testTag("stability_confirmation_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onSendTestNotification,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("send_test_notification_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = marketColors.bullishContainer,
                        contentColor = marketColors.bullish
                    )
                ) {
                    Text(
                        text = if (hasNotificationPermission) {
                            "Bildirim Testi Gönder"
                        } else {
                            "Bildirim İzni Ver & Test Et"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                if (!notificationStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = notificationStatusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = marketColors.bullish
                    )
                }
            }
        }

        item(key = "auto_refresh_card") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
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
                            imageVector = Icons.Filled.Autorenew,
                            contentDescription = null,
                            tint = marketColors.bullish,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Otomatik Anlık Güncelleme",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (settings.autoRefreshEnabled) {
                                    "Her ${settings.autoRefreshIntervalSec} saniyede bir canlı yenilenir"
                                } else {
                                    "Yalnızca manuel yenileme aktif"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.autoRefreshEnabled,
                        onCheckedChange = onToggleAutoRefresh,
                        modifier = Modifier.testTag("auto_refresh_switch")
                    )
                }

                if (settings.autoRefreshEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5, 15, 30, 60).forEach { sec ->
                            val selected = settings.autoRefreshIntervalSec == sec
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectAutoRefreshInterval(sec) },
                                label = {
                                    Text(
                                        text = "${sec}sn",
                                        style = NumericLabelStyle.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auto_refresh_interval_$sec"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = marketColors.bullishContainer,
                                    selectedLabelColor = marketColors.bullish
                                )
                            )
                        }
                    }
                }
            }
        }

        item(key = "appearance_card") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (settings.darkTheme) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                        contentDescription = null,
                        tint = marketColors.neutral,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Koyu Terminal Teması",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (settings.darkTheme) "Gece işlem görünümü aktif" else "Açık tema aktif",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = settings.darkTheme,
                    onCheckedChange = onToggleDarkTheme,
                    modifier = Modifier.testTag("theme_dark_switch")
                )
            }
        }

        item(key = "app_update_card") {
            var draftUrl by remember(settings.updateManifestUrl) { mutableStateOf(settings.updateManifestUrl) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = marketColors.emaFast,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Uygulama Sürüm Kontrolü (BorsaRota)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Mevcut sürüm: v${BuildConfig.VERSION_NAME} (Kod: ${BuildConfig.VERSION_CODE})",
                            style = NumericLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = draftUrl,
                    onValueChange = { draftUrl = it },
                    label = { Text("version.json Adresi (HTTPS)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_manifest_url_input")
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSaveUpdateManifestUrl(draftUrl) },
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("save_update_url_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Kaydet")
                    }
                    Button(
                        onClick = {
                            if (draftUrl.trim() != settings.updateManifestUrl) {
                                onSaveUpdateManifestUrl(draftUrl)
                            }
                            onCheckUpdateNow()
                        },
                        enabled = !isCheckingUpdate,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("check_update_now_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = marketColors.bullishContainer,
                            contentColor = marketColors.bullish
                        )
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = marketColors.bullish
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = "Güncellemeyi Kontrol Et",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                if (availableUpdate != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onInstallAvailableUpdate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("strategy_install_update_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = marketColors.bullish,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(
                            text = "v${availableUpdate.latestVersionName} (Kod ${availableUpdate.latestVersionCode}) • Kaldırmadan Güncelle",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                if (!updateStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = updateStatusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = marketColors.bullish
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Her sürüm artışında (versionCode) aynı uygulama kimliği ve sabit imza sertifikası korunduğundan mevcut uygulamayı cihazdan kaldırmadan doğrudan üzerine güncelleme yapılır.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "methodology_guide") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, marketColors.cardBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = "Seviyeler Nasıl Hesaplanır?",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                GuideRow(
                    title = "Alım Bölgesi (Destek Bandı)",
                    body = "Son 20 günlük dip seviyeler, S1 pivot desteği, EMA 20/50 ortalamaları ve alt Bollinger bandının kesişiminden üretilir."
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = marketColors.chartGrid)
                GuideRow(
                    title = "1. ve 2. Satım Hedefleri",
                    body = "R1/R2 dirençleri, son 20-60 günlük tepe noktaları ve üst Bollinger bandı üzerinden minimum Risk/Ödül oranını koruyacak şekilde hesaplanır."
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = marketColors.chartGrid)
                GuideRow(
                    title = "Zarar Kes (ATR Stop-Loss)",
                    body = "Hissenin son 14 dönemlik gerçek oynaklığı (ATR) ölçülerek alım bölgesinin altına yerleştirilir; böylece piyasa gürültüsünde erken stop riski azaltılır."
                )
            }
        }

        item(key = "strategy_disclaimer") {
            LegalDisclaimerBanner()
        }

        item(key = "strategy_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GuideRow(title: String, body: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
