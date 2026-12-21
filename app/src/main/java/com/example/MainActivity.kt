package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.configureAppCheck
import com.example.notifications.UpsideNotificationHelper
import com.example.ui.BistUiState
import com.example.ui.BistViewModel
import com.example.ui.MainTab
import com.example.ui.components.LiveOpportunityAlertBanner
import com.example.ui.screens.MicroBotScreen
import com.example.ui.screens.MoneyFlowScreen
import com.example.ui.screens.PreBreakoutRadarScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.StockDetailScreen
import com.example.ui.screens.StrategyScreen
import com.example.ui.theme.BistAnalizTheme
import com.example.ui.theme.LocalMarketColors

class MainActivity : ComponentActivity() {
    private var pendingOpenSymbol by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        pendingOpenSymbol = intent?.getStringExtra(UpsideNotificationHelper.EXTRA_OPEN_SYMBOL)
        enableEdgeToEdge()
        setContent {
            val viewModel: BistViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                viewModel.onNotificationPermissionChanged(granted)
            }

            // Prompt once on Android 13+ if alerts are enabled and permission not yet granted
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !UpsideNotificationHelper.hasNotificationPermission(this@MainActivity)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            // Deep-link from tapped Android notification straight into stock detail
            LaunchedEffect(pendingOpenSymbol) {
                val sym = pendingOpenSymbol
                if (!sym.isNullOrBlank()) {
                    viewModel.openStockDetail(sym)
                    pendingOpenSymbol = null
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            viewModel.setAppForeground(true)
                            viewModel.onNotificationPermissionChanged(
                                UpsideNotificationHelper.hasNotificationPermission(this@MainActivity)
                            )
                        }
                        Lifecycle.Event.ON_PAUSE -> viewModel.setAppForeground(false)
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val requestPermissionOrAction: (() -> Unit) -> Unit = { onGrantedAction ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !UpsideNotificationHelper.hasNotificationPermission(this@MainActivity)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onGrantedAction()
                }
            }

            BistAnalizTheme(darkTheme = uiState.settings.darkTheme) {
                BistAnalizApp(
                    uiState = uiState,
                    viewModel = viewModel,
                    onRequestPermissionOrToggleAlerts = { targetEnabled ->
                        if (targetEnabled) {
                            requestPermissionOrAction { viewModel.setUpsideAlertsEnabled(true) }
                        } else {
                            viewModel.setUpsideAlertsEnabled(false)
                        }
                    },
                    onRequestPermissionOrSendTest = {
                        requestPermissionOrAction { viewModel.sendTestNotification() }
                    }
                )

                val pendingUpdate = uiState.availableUpdate
                if (pendingUpdate != null && uiState.showUpdateDialog) {
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissUpdateDialog() },
                        title = { Text("Yeni Sürüm Hazır (v${pendingUpdate.latestVersionName})") },
                        text = {
                            Column {
                                Text(
                                    text = "Mevcut sürüm: v${pendingUpdate.currentVersionName} (Kod ${pendingUpdate.currentVersionCode})\nYeni sürüm: v${pendingUpdate.latestVersionName} (Kod ${pendingUpdate.latestVersionCode})",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = if (pendingUpdate.isDirectApkLink) {
                                        "\nDoğrulanmış APK doğrudan indirilir (GitHub sayfasına girmenize gerek kalmaz). İndirme bitince açarak mevcut uygulamayı kaldırmadan doğrudan güncelleyebilirsiniz."
                                    } else {
                                        "\nUygulamayı cihazdan kaldırmadan doğrudan üzerine kurarak güncelleyebilirsiniz; takip listeniz ve ayarlarınız korunur."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (!pendingUpdate.changelog.isNullOrBlank()) {
                                    Text(
                                        text = "\n${pendingUpdate.changelog}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(pendingUpdate.openUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { startActivity(openIntent) }
                                    viewModel.dismissUpdateDialog()
                                },
                                modifier = Modifier.testTag("update_now_button")
                            ) {
                                Text(if (pendingUpdate.isDirectApkLink) "İndir ve Güncelle" else "Şimdi Güncelle")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { viewModel.dismissUpdateDialog() },
                                modifier = Modifier.testTag("update_later_button")
                            ) {
                                Text("Daha Sonra")
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(UpsideNotificationHelper.EXTRA_OPEN_SYMBOL)?.let { sym ->
            pendingOpenSymbol = sym
        }
    }
}

@Composable
private fun BistAnalizApp(
    uiState: BistUiState,
    viewModel: BistViewModel,
    onRequestPermissionOrToggleAlerts: (Boolean) -> Unit,
    onRequestPermissionOrSendTest: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val isDetailOpen = uiState.selectedSymbol != null

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        if (isWideScreen) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = !isDetailOpen && uiState.selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (isDetailOpen) viewModel.closeStockDetail()
                                    viewModel.selectTab(tab)
                                },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.title
                                    )
                                },
                                label = { Text(tab.title) },
                                modifier = Modifier.testTag("nav_rail_${tab.name}")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        MainContentHost(
                            uiState = uiState,
                            viewModel = viewModel,
                            onRequestPermissionOrToggleAlerts = onRequestPermissionOrToggleAlerts,
                            onRequestPermissionOrSendTest = onRequestPermissionOrSendTest,
                            modifier = Modifier.widthIn(max = 760.dp)
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!isDetailOpen) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = uiState.selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.title
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.title,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_bar_${tab.name}"),
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = marketColors.bullish,
                                        selectedTextColor = marketColors.bullish,
                                        indicatorColor = marketColors.bullishContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                MainContentHost(
                    uiState = uiState,
                    viewModel = viewModel,
                    onRequestPermissionOrToggleAlerts = onRequestPermissionOrToggleAlerts,
                    onRequestPermissionOrSendTest = onRequestPermissionOrSendTest,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun MainContentHost(
    uiState: BistUiState,
    viewModel: BistViewModel,
    onRequestPermissionOrToggleAlerts: (Boolean) -> Unit,
    onRequestPermissionOrSendTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeSymbol = uiState.selectedSymbol
    val marketColors = LocalMarketColors.current
    Column(modifier = modifier) {
        val pendingUpdate = uiState.availableUpdate
        if (pendingUpdate != null && !uiState.showUpdateDialog && activeSymbol == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(marketColors.bullishContainer)
                    .border(1.dp, marketColors.bullish.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .clickable { viewModel.showUpdatePrompt() }
                    .testTag("in_app_update_banner")
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = marketColors.bullish,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Yeni sürüm v${pendingUpdate.latestVersionName} hazır • Kaldırmadan güncelle",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = marketColors.bullish
                    )
                }
                Text(
                    text = "İndir",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        val alertBanner = uiState.activeAlertBanner
        if (alertBanner != null && activeSymbol == null) {
            LiveOpportunityAlertBanner(
                opportunity = alertBanner,
                onOpenStock = { sym ->
                    viewModel.dismissAlertBanner()
                    viewModel.openStockDetail(sym)
                },
                onDismiss = { viewModel.dismissAlertBanner() }
            )
        }

        if (activeSymbol != null) {
            StockDetailScreen(
                symbol = activeSymbol,
                analysis = uiState.detailAnalysis,
                depth = uiState.detailDepth,
                fundamentals = uiState.detailFundamentals,
                isFundamentalsLoading = uiState.isFundamentalsLoading,
                masterReport = uiState.detailMasterReport,
                aiState = uiState.detailAiState,
                priceTickDirection = uiState.detailPriceTickDirection,
                livePulseCount = uiState.detailLivePulseCount,
                isDepthLoading = uiState.isDepthLoading,
                depthError = uiState.detailDepthError,
                selectedTimeframe = uiState.detailTimeframe,
                isLoading = uiState.isDetailLoading,
                error = uiState.detailError,
                isFavorite = activeSymbol in uiState.settings.favoriteSymbols,
                autoRefreshEnabled = uiState.settings.autoRefreshEnabled,
                secondsUntilNextRefresh = uiState.secondsUntilNextRefresh,
                onBack = { viewModel.closeStockDetail() },
                onSelectTimeframe = { viewModel.changeDetailTimeframe(it) },
                onToggleFavorite = { viewModel.toggleFavorite(activeSymbol) },
                onRetry = { viewModel.retryDetail() },
                onRefreshDepth = { viewModel.refreshDepthOnly() },
                onRunAiPrediction = { viewModel.runAiStockPrediction() },
                modifier = Modifier.weight(1f)
            )
        } else {
            when (uiState.selectedTab) {
                MainTab.RADAR -> PreBreakoutRadarScreen(
                    uiState = uiState,
                    onSelectFilter = viewModel::selectRadarFilter,
                    onSelectHighOpportunityFilter = viewModel::selectHighOpportunityFilter,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onOpenStock = viewModel::openStockDetail,
                    onRefresh = { viewModel.refreshMarket(forceRefresh = true) },
                    onRefreshMacroNews = { viewModel.refreshMacroNews() },
                    onScanAllBist = { viewModel.scanAllBistCatalog() },
                    onRunAiPreBreakoutHunter = { viewModel.runAiPreBreakoutHunter() },
                    onSelectMinUpside = viewModel::setMinUpsideAlertPct,
                    onNotificationActionClick = {
                        val shouldEnable = !uiState.hasNotificationPermission || !uiState.settings.upsideAlertsEnabled
                        onRequestPermissionOrToggleAlerts(shouldEnable)
                    },
                    modifier = Modifier.weight(1f)
                )

                MainTab.ROBOT -> MicroBotScreen(
                    botState = uiState.botState,
                    isScanning = uiState.isScanning,
                    analyzedCount = uiState.analyses.size,
                    onToggleRunning = { targetRun ->
                        if (targetRun) {
                            onRequestPermissionOrToggleAlerts(true)
                        }
                        viewModel.setMicroBotRunning(targetRun)
                    },
                    onUpdateConfig = viewModel::updateMicroBotConfig,
                    onManualClosePosition = viewModel::manualCloseBotPosition,
                    onRunBotNow = viewModel::runMicroBotNow,
                    onResetBot = viewModel::resetMicroBot,
                    onOpenStock = viewModel::openStockDetail,
                    modifier = Modifier.weight(1f)
                )

                MainTab.SCANNER -> ScannerScreen(
                    uiState = uiState,
                    onSearchChange = viewModel::updateSearchQuery,
                    onSignalFilterChange = viewModel::selectSignalFilter,
                    onSectorChange = viewModel::selectSector,
                    onRefresh = { viewModel.refreshMarket(forceRefresh = true) },
                    onScanAllBist = { viewModel.scanAllBistCatalog() },
                    onOpenStock = viewModel::openStockDetail,
                    onToggleFavorite = viewModel::toggleFavorite,
                    modifier = Modifier.weight(1f)
                )

                MainTab.FLOW -> MoneyFlowScreen(
                    uiState = uiState,
                    onSelectCategory = viewModel::selectFlowCategory,
                    onOpenStock = viewModel::openStockDetail,
                    onRefresh = { viewModel.refreshMarket(forceRefresh = true) },
                    modifier = Modifier.weight(1f)
                )

                MainTab.STRATEGY -> StrategyScreen(
                    settings = uiState.settings,
                    dailyPickJournal = uiState.dailyPickJournal,
                    hasNotificationPermission = uiState.hasNotificationPermission,
                    notificationStatusMessage = uiState.lastNotificationStatusMessage,
                    availableUpdate = uiState.availableUpdate,
                    isCheckingUpdate = uiState.isCheckingUpdate,
                    updateStatusMessage = uiState.updateStatusMessage,
                    onOpenStock = viewModel::openStockDetail,
                    onSelectRiskProfile = viewModel::setRiskProfile,
                    onToggleDarkTheme = viewModel::setDarkTheme,
                    onToggleAutoRefresh = viewModel::setAutoRefreshEnabled,
                    onSelectAutoRefreshInterval = viewModel::setAutoRefreshIntervalSec,
                    onToggleUpsideAlerts = onRequestPermissionOrToggleAlerts,
                    onSelectMinUpsideAlertPct = viewModel::setMinUpsideAlertPct,
                    onToggleStabilityConfirmation = viewModel::setRequireStabilityConfirmation,
                    onSendTestNotification = onRequestPermissionOrSendTest,
                    onSaveUpdateManifestUrl = viewModel::setUpdateManifestUrl,
                    onCheckUpdateNow = { viewModel.checkForAppUpdate(silent = false) },
                    onInstallAvailableUpdate = { viewModel.showUpdatePrompt() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.RADAR -> if (selected) Icons.Filled.Radar else Icons.Outlined.Radar
    MainTab.ROBOT -> if (selected) Icons.Filled.SmartToy else Icons.Outlined.SmartToy
    MainTab.SCANNER -> if (selected) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart
    MainTab.FLOW -> if (selected) Icons.Filled.SwapVert else Icons.Outlined.SwapVert
    MainTab.STRATEGY -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
}
