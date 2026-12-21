package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiPreBreakoutCandidateInput
import com.example.data.AiStockAdvisorService
import com.example.data.AppUpdateChecker
import com.example.data.AppUpdateInfo
import com.example.data.BistRepository
import com.example.data.BistStockCatalog
import com.example.data.DailyPickJournalRepository
import com.example.data.DailyPickOutcomeEvaluator
import com.example.data.DailyTopThreeEngine
import com.example.data.FinalConsensusEngine
import com.example.data.HighOpportunityEngine
import com.example.data.MarketIntelRepository
import com.example.data.MicroBotRepository
import com.example.data.MicroScalpBotEngine
import com.example.data.TechnicalAnalysisEngine
import com.example.data.UnifiedAnalysisEngine
import com.example.data.UpdateCheckResult
import com.example.data.UpsideOpportunityEngine
import com.example.data.UserPreferencesRepository
import com.example.data.UserSettings
import com.example.model.AiPreBreakoutUiState
import com.example.model.AiPredictionUiState
import com.example.model.AiStockPrediction
import com.example.model.AnalysisTimeframe
import com.example.model.BistSector
import com.example.model.BotStateSnapshot
import com.example.model.BreakoutStage
import com.example.model.CompanyFundamentals
import com.example.model.DailyPickJournalSnapshot
import com.example.model.DailyTopThreeResult
import com.example.model.DailyVerdict
import com.example.model.FinalConsensusDecision
import com.example.model.HighOpportunityFilter
import com.example.model.HighOpportunityStock
import com.example.model.MacroAndNewsSnapshot
import com.example.model.MarketDepthProfile
import com.example.model.MarketIndexQuote
import com.example.model.MasterDecisionReport
import com.example.model.MicroBotConfig
import com.example.model.PickOutcomeStatus
import com.example.model.PriceTickDirection
import com.example.model.RiskProfile
import com.example.model.SignalAction
import com.example.model.SimpleVerdict
import com.example.model.StockAnalysis
import com.example.model.UpsideOpportunity
import com.example.notifications.UpsideNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Double.safeSortKey(fallback: Double = -1e18): Double =
    if (isFinite()) this else fallback

enum class MainTab(val title: String) {
    RADAR("Radar"),
    ROBOT("Robot"),
    SCANNER("Tarayıcı"),
    FLOW("Akış"),
    STRATEGY("Strateji")
}

enum class RadarFilter(val label: String) {
    DAILY_TOP_THREE("Günün 2-3 Hissesi"),
    HIGH_OPPORTUNITY("Yüksek Fırsat"),
    DAILY_PICKS("Günlük Kazanç"),
    TOP_CANDIDATES("Yükseliş Öncesi"),
    IMMINENT("Kırılım Eşiğinde"),
    ACCUMULATION("Sessiz Birikim"),
    DIP_REVERSAL("Dip Dönüşü"),
    SQUEEZE("Sıkışma")
}

enum class FlowCategory(val label: String) {
    INFLOW("Para Girişi"),
    OUTFLOW("Para Çıkışı"),
    MOST_TRADED("En Çok İşlem")
}

enum class SignalFilter(val label: String) {
    ALL("Tümü"),
    HIGH_OPPORTUNITY("Yüksek Fırsat"),
    FAVORITES("Takip Listem"),
    BUY_OPPORTUNITY("Alım Fırsatı"),
    IN_BUY_ZONE("Alım Bölgesinde"),
    SELL_WARNING("Satım / Direnç")
}

data class BistUiState(
    val selectedTab: MainTab = MainTab.RADAR,
    val selectedRadarFilter: RadarFilter = RadarFilter.DAILY_TOP_THREE,
    val selectedHighOpportunityFilter: HighOpportunityFilter = HighOpportunityFilter.ALL,
    val selectedFlowCategory: FlowCategory = FlowCategory.INFLOW,
    val settings: UserSettings = UserSettings(),
    val bist100: MarketIndexQuote? = null,
    val dailyTopThree: DailyTopThreeResult = DailyTopThreeResult(),
    val dailyPickJournal: DailyPickJournalSnapshot = DailyPickJournalSnapshot(),
    val analyses: Map<String, StockAnalysis> = emptyMap(),
    val isScanning: Boolean = true,
    val scanError: String? = null,
    val searchQuery: String = "",
    val selectedSignalFilter: SignalFilter = SignalFilter.ALL,
    val selectedSector: BistSector = BistSector.ALL,
    val selectedSymbol: String? = null,
    val detailTimeframe: AnalysisTimeframe = AnalysisTimeframe.SWING,
    val detailAnalysis: StockAnalysis? = null,
    val isDetailLoading: Boolean = false,
    val detailError: String? = null,
    val detailDepth: MarketDepthProfile? = null,
    val isDepthLoading: Boolean = false,
    val detailDepthError: String? = null,
    val detailMasterReport: MasterDecisionReport? = null,
    val detailFundamentals: CompanyFundamentals? = null,
    val isFundamentalsLoading: Boolean = false,
    val detailAiState: AiPredictionUiState = AiPredictionUiState.Idle,
    val cachedAiPredictions: Map<String, AiStockPrediction> = emptyMap(),
    val aiPreBreakoutState: AiPreBreakoutUiState = AiPreBreakoutUiState.Idle,
    val detailPriceTickDirection: PriceTickDirection = PriceTickDirection.UNCHANGED,
    val detailLivePulseCount: Int = 0,
    val topPickDepths: Map<String, MarketDepthProfile> = emptyMap(),
    val topPickFundamentals: Map<String, CompanyFundamentals> = emptyMap(),
    val topPickMasterReports: Map<String, MasterDecisionReport> = emptyMap(),
    val macroSnapshot: MacroAndNewsSnapshot? = null,
    val isMacroLoading: Boolean = false,
    val isFullCatalogScanning: Boolean = false,
    val fullScanProcessedCount: Int = 0,
    val fullScanTotalCount: Int = 0,
    val fullScanStatusMessage: String? = null,
    val catalogTotalCount: Int = BistStockCatalog.allStocks.size,
    val upsideOpportunities: List<UpsideOpportunity> = emptyList(),
    val activeAlertBanner: UpsideOpportunity? = null,
    val hasNotificationPermission: Boolean = true,
    val lastNotificationStatusMessage: String? = null,
    val botState: BotStateSnapshot = BotStateSnapshot(),
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val updateStatusMessage: String? = null,
    val secondsUntilNextRefresh: Int = 15,
    val lastSyncedMillis: Long? = null
) {
    fun finalDecisionFor(analysis: StockAnalysis): FinalConsensusDecision {
        val master = if (analysis.symbol == selectedSymbol && detailMasterReport != null) {
            detailMasterReport
        } else {
            topPickMasterReports[analysis.symbol]
        }
        val ai = cachedAiPredictions[analysis.symbol]
        return FinalConsensusEngine.synthesize(
            analysis = analysis,
            masterReport = master,
            aiPrediction = ai
        )
    }

    val highOpportunityList: List<HighOpportunityStock>
        get() = HighOpportunityEngine.rank(
            analyses = analyses.values,
            masterReports = topPickMasterReports,
            fundamentalsBySymbol = topPickFundamentals,
            aiPredictions = cachedAiPredictions,
            minUpsidePct = 3.0
        )

    val filteredHighOpportunities: List<HighOpportunityStock>
        get() = HighOpportunityEngine.applyFilter(
            items = highOpportunityList,
            filter = selectedHighOpportunityFilter
        )

    val scannedList: List<StockAnalysis>
        get() {
            val query = searchQuery.trim().uppercase()
            if (selectedSignalFilter == SignalFilter.HIGH_OPPORTUNITY ||
                selectedSignalFilter == SignalFilter.BUY_OPPORTUNITY
            ) {
                return highOpportunityList
                    .asSequence()
                    .map { it.analysis }
                    .filter { stock ->
                        val matchesQuery = query.isEmpty() ||
                            stock.symbol.contains(query, ignoreCase = true) ||
                            stock.displayName.contains(query, ignoreCase = true)
                        val matchesSector = selectedSector == BistSector.ALL || stock.sector == selectedSector
                        matchesQuery && matchesSector
                    }
                    .toList()
            }
            return analyses.values
                .filter { stock ->
                    val matchesQuery = query.isEmpty() ||
                        stock.symbol.contains(query, ignoreCase = true) ||
                        stock.displayName.contains(query, ignoreCase = true)
                    val matchesSector = selectedSector == BistSector.ALL || stock.sector == selectedSector
                    val decision = finalDecisionFor(stock)
                    val matchesSignal = when (selectedSignalFilter) {
                        SignalFilter.ALL -> true
                        SignalFilter.HIGH_OPPORTUNITY -> true
                        SignalFilter.BUY_OPPORTUNITY -> decision.isOpportunity
                        SignalFilter.FAVORITES -> stock.symbol in settings.favoriteSymbols
                        SignalFilter.IN_BUY_ZONE ->
                            stock.tradePlan.isCurrentlyInBuyZone && decision.simpleDecision == SimpleVerdict.AL
                        SignalFilter.SELL_WARNING ->
                            decision.simpleDecision == SimpleVerdict.SAT
                    }
                    matchesQuery && matchesSector && matchesSignal
                }
                .sortedWith(
                    compareByDescending<StockAnalysis> { finalDecisionFor(it).finalScore100 }
                        .thenByDescending { it.tradePlan.isCurrentlyInBuyZone }
                        .thenBy { it.symbol }
                )
        }

    val watchlistAnalyses: List<StockAnalysis>
        get() = settings.favoriteSymbols
            .mapNotNull { analyses[it] }
            .sortedWith(
                compareByDescending<StockAnalysis> { finalDecisionFor(it).finalScore100 }
                    .thenBy { it.symbol }
            )

    val buyOpportunityCount: Int
        get() = highOpportunityList.size

    val topInflowStocks: List<StockAnalysis>
        get() = analyses.values
            .filter { it.netMoneyFlowTl.isFinite() && it.netMoneyFlowTl > 0.0 }
            .sortedWith(
                compareByDescending<StockAnalysis> { it.netMoneyFlowTl.safeSortKey() }
                    .thenBy { it.symbol }
            )

    val topOutflowStocks: List<StockAnalysis>
        get() = analyses.values
            .filter { it.netMoneyFlowTl.isFinite() && it.netMoneyFlowTl < 0.0 }
            .sortedWith(
                compareBy<StockAnalysis> { it.netMoneyFlowTl.safeSortKey(1e18) }
                    .thenBy { it.symbol }
            )

    val mostTradedStocks: List<StockAnalysis>
        get() = analyses.values
            .sortedWith(
                compareByDescending<StockAnalysis> { it.turnoverTl.safeSortKey() }
                    .thenBy { it.symbol }
            )

    val totalScannedTurnoverTl: Double
        get() = analyses.values.sumOf { if (it.turnoverTl.isFinite()) it.turnoverTl else 0.0 }

    val totalInflowTl: Double
        get() = analyses.values
            .filter { it.netMoneyFlowTl.isFinite() && it.netMoneyFlowTl > 0.0 }
            .sumOf { it.netMoneyFlowTl }

    val totalOutflowTl: Double
        get() = analyses.values
            .filter { it.netMoneyFlowTl.isFinite() && it.netMoneyFlowTl < 0.0 }
            .sumOf { kotlin.math.abs(it.netMoneyFlowTl) }

    val topDailyPicks: List<StockAnalysis>
        get() = analyses.values
            .filter { stock ->
                val d = finalDecisionFor(stock)
                d.simpleDecision == SimpleVerdict.AL && !d.isVetoed && stock.dailySetup.verdict != DailyVerdict.AVOID
            }
            .sortedWith(
                compareByDescending<StockAnalysis> { finalDecisionFor(it).finalScore100 }
                    .thenByDescending { it.dailySetup.dailyScore }
                    .thenByDescending { it.netMoneyFlowTl.safeSortKey() }
                    .thenBy { it.symbol }
            )
            .take(3)

    val radarCandidates: List<StockAnalysis>
        get() {
            val all = analyses.values.toList()
            if (selectedRadarFilter == RadarFilter.DAILY_TOP_THREE) {
                return dailyTopThree.picks.map { it.analysis }
            }
            if (selectedRadarFilter == RadarFilter.HIGH_OPPORTUNITY) {
                return filteredHighOpportunities.map { it.analysis }
            }
            if (selectedRadarFilter == RadarFilter.DAILY_PICKS) {
                return all.sortedWith(
                    compareByDescending<StockAnalysis> { it.dailySetup.verdict != DailyVerdict.AVOID }
                        .thenByDescending { it.dailySetup.dailyScore }
                        .thenByDescending { it.netMoneyFlowTl.safeSortKey() }
                        .thenBy { it.symbol }
                )
            }
            val filtered = when (selectedRadarFilter) {
                RadarFilter.DAILY_TOP_THREE -> all
                RadarFilter.HIGH_OPPORTUNITY -> all
                RadarFilter.DAILY_PICKS -> all
                RadarFilter.TOP_CANDIDATES -> {
                    val nonOverextended = all.filter { it.preBreakout.stage != BreakoutStage.OVEREXTENDED }
                    if (nonOverextended.isNotEmpty()) nonOverextended else all
                }
                RadarFilter.IMMINENT -> all.filter { it.preBreakout.stage == BreakoutStage.BREAKOUT_IMMINENT }
                RadarFilter.ACCUMULATION -> all.filter {
                    it.preBreakout.stage == BreakoutStage.SILENT_ACCUMULATION ||
                        it.preBreakout.obvAccumulationDetected
                }
                RadarFilter.DIP_REVERSAL -> all.filter {
                    it.preBreakout.stage == BreakoutStage.DIP_REVERSAL ||
                        it.preBreakout.bullishDivergenceDetected
                }
                RadarFilter.SQUEEZE -> all.filter { it.preBreakout.isSqueezeActive }
            }
            return filtered.sortedWith(
                compareByDescending<StockAnalysis> { it.preBreakout.readinessScore }
                    .thenByDescending { it.tradePlan.riskRewardTp1.safeSortKey() }
                    .thenBy { it.symbol }
            )
        }
}

class BistViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BistRepository()
    private val intelRepository = MarketIntelRepository()
    private val aiAdvisor = AiStockAdvisorService(application.applicationContext)
    private val preferences = UserPreferencesRepository(application.applicationContext)
    private val botRepository = MicroBotRepository(application.applicationContext)
    private val pickJournalRepository = DailyPickJournalRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(BistUiState())
    val uiState: StateFlow<BistUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var fullScanJob: Job? = null
    private var macroJob: Job? = null
    private var detailJob: Job? = null
    private var depthJob: Job? = null
    private var fundamentalsJob: Job? = null
    private var detailAiJob: Job? = null
    private var preBreakoutAiJob: Job? = null
    private var topPickDepthJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var evaluateOpportunitiesJob: Job? = null
    private var dailyTopThreeJob: Job? = null
    private var detailTickCounter: Int = 0
    private var marketFastTickCounter: Int = 0
    private var lastAppliedProfile: RiskProfile? = null
    private var isForeground: Boolean = true
    private var lastAutoRefreshResetAt: Long = 0L
    private var lastUpdateCheckMillis: Long = 0L
    private var dismissedUpdateVersionCode: Int = -1
    private var stabilityHistory: Map<String, UpsideOpportunityEngine.StabilityState> = emptyMap()
    private val inMemoryCooldowns = mutableMapOf<String, Long>()

    init {
        val appContext = application.applicationContext
        UpsideNotificationHelper.ensureChannel(appContext)
        _uiState.update {
            it.copy(hasNotificationPermission = UpsideNotificationHelper.hasNotificationPermission(appContext))
        }
        viewModelScope.launch {
            inMemoryCooldowns.putAll(preferences.getAlertCooldowns())
            val savedBot = botRepository.loadCurrent()
            val savedJournal = pickJournalRepository.loadCurrent()
            _uiState.update { it.copy(botState = savedBot, dailyPickJournal = savedJournal) }
            val savedSettings = preferences.getCurrentSettings()
            checkForAppUpdate(silent = true, urlOverride = savedSettings.updateManifestUrl)
            // Automatically fetch missing historical symbols so next-day TP1/Stop outcomes get graded
            gradePendingHistoricalPicks(savedJournal, savedSettings.riskProfile)
        }
        viewModelScope.launch {
            preferences.settingsFlow.collect { newSettings ->
                val profileChanged = lastAppliedProfile != null && lastAppliedProfile != newSettings.riskProfile
                lastAppliedProfile = newSettings.riskProfile
                val hasPerm = UpsideNotificationHelper.hasNotificationPermission(appContext)
                _uiState.update {
                    it.copy(
                        settings = newSettings,
                        hasNotificationPermission = hasPerm,
                        secondsUntilNextRefresh = newSettings.autoRefreshIntervalSec
                    )
                }
                UpsideNotificationHelper.syncBackgroundScanner(
                    context = appContext,
                    enabled = (newSettings.upsideAlertsEnabled || _uiState.value.botState.config.isRunning) && hasPerm
                )
                restartAutoRefreshLoop()
                if (profileChanged) {
                    reanalyzeForNewProfile(newSettings.riskProfile)
                } else if (_uiState.value.analyses.isNotEmpty()) {
                    evaluateUpsideOpportunities(triggerNotifications = false)
                }
            }
        }
        refreshMarket(forceRefresh = false)
    }

    fun setAppForeground(inForeground: Boolean) {
        if (isForeground == inForeground) return
        isForeground = inForeground
        if (inForeground) {
            val now = System.currentTimeMillis()
            val lastSync = _uiState.value.lastSyncedMillis ?: 0L
            val intervalMs = _uiState.value.settings.autoRefreshIntervalSec * 1000L
            if (_uiState.value.settings.autoRefreshEnabled && now - lastSync >= intervalMs) {
                triggerLiveTickRefresh()
            }
            if (now - lastUpdateCheckMillis >= 10 * 60 * 1000L) {
                checkForAppUpdate(silent = true)
            }
            restartAutoRefreshLoop()
        } else {
            autoRefreshJob?.cancel()
            autoRefreshJob = null
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectRadarFilter(filter: RadarFilter) {
        _uiState.update { it.copy(selectedRadarFilter = filter) }
    }

    fun selectHighOpportunityFilter(filter: HighOpportunityFilter) {
        _uiState.update { it.copy(selectedHighOpportunityFilter = filter) }
    }

    fun selectFlowCategory(category: FlowCategory) {
        _uiState.update { it.copy(selectedFlowCategory = category) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectSignalFilter(filter: SignalFilter) {
        _uiState.update { it.copy(selectedSignalFilter = filter) }
    }

    fun selectSector(sector: BistSector) {
        _uiState.update { it.copy(selectedSector = sector) }
    }

    fun setAutoRefreshEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoRefreshEnabled(enabled)
        }
    }

    fun setAutoRefreshIntervalSec(seconds: Int) {
        viewModelScope.launch {
            preferences.setAutoRefreshIntervalSec(seconds)
        }
    }

    private fun activeRefreshIntervalSec(): Int {
        val userSec = _uiState.value.settings.autoRefreshIntervalSec.coerceAtLeast(5)
        return if (_uiState.value.selectedSymbol != null) {
            minOf(userSec, 5)
        } else {
            userSec
        }
    }

    private fun restartAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        val settings = _uiState.value.settings
        if (!settings.autoRefreshEnabled || !isForeground) {
            return
        }
        val interval = activeRefreshIntervalSec()
        lastAutoRefreshResetAt = System.currentTimeMillis()
        autoRefreshJob = viewModelScope.launch {
            var remaining = interval
            _uiState.update { it.copy(secondsUntilNextRefresh = remaining) }
            while (isActive) {
                delay(1_000L)
                if (!isForeground || !_uiState.value.settings.autoRefreshEnabled) break
                val busy = _uiState.value.isScanning ||
                    _uiState.value.isFullCatalogScanning ||
                    _uiState.value.isDetailLoading
                if (busy) continue
                remaining -= 1
                if (remaining <= 0) {
                    _uiState.update { it.copy(secondsUntilNextRefresh = 0) }
                    triggerLiveTickRefresh()
                    remaining = activeRefreshIntervalSec()
                }
                _uiState.update { it.copy(secondsUntilNextRefresh = remaining) }
            }
        }
    }

    private fun triggerLiveTickRefresh() {
        val activeSymbol = _uiState.value.selectedSymbol
        if (activeSymbol != null) {
            detailTickCounter += 1
            // Every 5s stream fresh live price + depth; every 6th tick (~30s) also refresh full indicator history
            loadMarketDepth(activeSymbol, forceRefresh = true, silent = true)
            if (detailTickCounter % 6 == 0) {
                loadDetail(activeSymbol, _uiState.value.detailTimeframe, forceRefresh = true, silent = true)
            }
        } else {
            marketFastTickCounter += 1
            val userSec = _uiState.value.settings.autoRefreshIntervalSec
            if (userSec <= 5 && marketFastTickCounter % 3 != 0 && _uiState.value.analyses.isNotEmpty()) {
                // Fast 5s pulse on market screens: refresh BIST 100 + Top 3 Picks live price & depth
                refreshTopPicksLivePulse()
            } else {
                refreshMarket(forceRefresh = true)
            }
        }
    }

    fun refreshMarket(forceRefresh: Boolean = true) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, scanError = null) }
            val profile = _uiState.value.settings.riskProfile

            // Fetch BIST 100 benchmark & Turkey/World macro+news in parallel
            loadMacroAndNews(forceRefresh = forceRefresh)
            repository.fetchBist100Index(forceRefresh).onSuccess { quote ->
                _uiState.update { it.copy(bist100 = quote) }
            }

            val symbolsToFetch = linkedSetOf<String>().apply {
                addAll(_uiState.value.settings.favoriteSymbols)
                addAll(BistStockCatalog.initialScanBatch)
                // Preserve any extra symbols already loaded by full catalog scan
                addAll(_uiState.value.analyses.keys.take(40))
            }

            val results = repository.analyzeBatch(
                symbols = symbolsToFetch,
                timeframe = AnalysisTimeframe.SWING,
                riskProfile = profile,
                forceRefresh = forceRefresh
            )

            val now = System.currentTimeMillis()
            if (results.isEmpty() && _uiState.value.analyses.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scanError = "Borsa İstanbul canlı verilerine şu an ulaşılamadı. İnternet bağlantınızı kontrol edip tekrar deneyin."
                    )
                }
            } else {
                _uiState.update { state ->
                    val merged = state.analyses.toMutableMap()
                    results.forEach { merged[it.symbol] = it }
                    val initialReports = state.topPickMasterReports.toMutableMap()
                    merged.values.forEach { st ->
                        val cachedDepth = state.topPickDepths[st.symbol]
                        val cachedFund = state.topPickFundamentals[st.symbol]
                        if (cachedDepth != null || cachedFund != null) {
                            initialReports[st.symbol] = UnifiedAnalysisEngine.synthesize(
                                analysis = st,
                                depth = cachedDepth,
                                fundamentals = cachedFund,
                                macro = state.macroSnapshot
                            )
                        }
                    }
                    state.copy(
                        analyses = merged,
                        topPickMasterReports = initialReports,
                        isScanning = false,
                        scanError = null,
                        lastSyncedMillis = now,
                        secondsUntilNextRefresh = activeRefreshIntervalSec()
                    )
                }
                evaluateUpsideOpportunities(triggerNotifications = true)
                enrichTopPicksWithLiveDepth(forceRefresh = forceRefresh)
            }
        }
    }

    fun scanAllBistCatalog() {
        if (_uiState.value.isFullCatalogScanning) {
            stopFullCatalogScan()
            return
        }
        // Cancel competing regular scan so network & memory remain stable
        scanJob?.cancel()
        fullScanJob?.cancel()
        fullScanJob = viewModelScope.launch {
            val missingSymbols = BistStockCatalog.allSymbols.filter { it !in _uiState.value.analyses }
            val totalToProcess = missingSymbols.size
            if (totalToProcess == 0) {
                _uiState.update {
                    it.copy(
                        isFullCatalogScanning = false,
                        fullScanStatusMessage = "Tüm BIST hisseleri zaten tarandı."
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isScanning = false,
                    isFullCatalogScanning = true,
                    fullScanProcessedCount = 0,
                    fullScanTotalCount = totalToProcess,
                    fullScanStatusMessage = null
                )
            }

            var processed = 0
            var newlyLoaded = 0
            try {
                val profile = _uiState.value.settings.riskProfile
                val batches = missingSymbols.chunked(10)
                for (batch in batches) {
                    if (!isActive) break
                    val results = try {
                        repository.analyzeBatch(
                            symbols = batch,
                            timeframe = AnalysisTimeframe.SWING,
                            riskProfile = profile,
                            forceRefresh = false,
                            isBulkScan = true
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("BistViewModel", "Bulk scan batch failed: ${e.message}")
                        emptyList()
                    }
                    processed += batch.size
                    newlyLoaded += results.size
                    _uiState.update { state ->
                        val merged = if (results.isNotEmpty()) {
                            val copyMap = state.analyses.toMutableMap()
                            results.forEach { copyMap[it.symbol] = it }
                            copyMap
                        } else {
                            state.analyses
                        }
                        state.copy(
                            analyses = merged,
                            fullScanProcessedCount = processed,
                            lastSyncedMillis = if (results.isNotEmpty()) System.currentTimeMillis() else state.lastSyncedMillis
                        )
                    }
                    // Gentle yield between batches so UI stays smooth and Yahoo Finance avoids 429 bursts
                    delay(180L)
                }
                _uiState.update {
                    it.copy(
                        fullScanStatusMessage = "Tarama tamamlandı: +$newlyLoaded hisse eklendi (Toplam ${it.analyses.size} hisse)"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BistViewModel", "Full BIST catalog scan failed unexpectedly", e)
                _uiState.update {
                    it.copy(
                        fullScanStatusMessage = "Tarama sırasında bağlantı kesildi (${it.analyses.size} hisse yüklendi). Tekrar deneyebilirsiniz."
                    )
                }
            } finally {
                _uiState.update { it.copy(isFullCatalogScanning = false) }
            }

            if (isActive && _uiState.value.analyses.isNotEmpty()) {
                evaluateUpsideOpportunities(triggerNotifications = true)
                enrichTopPicksWithLiveDepth(forceRefresh = false)
            }
        }
    }

    fun stopFullCatalogScan() {
        fullScanJob?.cancel()
        fullScanJob = null
        _uiState.update {
            it.copy(
                isFullCatalogScanning = false,
                fullScanStatusMessage = "Tarama durduruldu (${it.analyses.size} hisse yüklendi)."
            )
        }
    }

    fun runAiStockPrediction() {
        val symbol = _uiState.value.selectedSymbol ?: return
        detailAiJob?.cancel()
        detailAiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    detailAiState = AiPredictionUiState.CollectingData(
                        "$symbol için canlı fiyat, derinlik, SPK/KAP, bilanço, iş anlaşmaları ve makro veriler toplanıyor..."
                    )
                )
            }
            try {
                val stateSnap = _uiState.value
                val profile = stateSnap.settings.riskProfile
                val timeframe = stateSnap.detailTimeframe

                val (analysis, liveDepthWrap, macroSnap) = coroutineScope {
                    val analysisDeferred = async {
                        stateSnap.detailAnalysis?.takeIf { it.symbol == symbol }
                            ?: repository.analyzeStock(symbol, timeframe, profile, forceRefresh = false).getOrNull()
                    }
                    val depthDeferred = async {
                        val existing = stateSnap.detailDepth?.takeIf { it.symbol == symbol }
                            ?: stateSnap.topPickDepths[symbol]
                        if (existing != null) {
                            null to existing
                        } else {
                            val live = repository.fetchLiveQuoteAndDepth(symbol, forceRefresh = true).getOrNull()
                            live to live?.depth
                        }
                    }
                    val macroDeferred = async {
                        stateSnap.macroSnapshot
                            ?: intelRepository.fetchMacroAndNews(forceRefresh = false).getOrNull()
                    }
                    Triple(analysisDeferred.await(), depthDeferred.await(), macroDeferred.await())
                }

                val baseAnalysis = analysis
                    ?: throw IllegalStateException("$symbol için canlı piyasa verisi alınamadı.")

                val (liveTick, resolvedDepth) = liveDepthWrap
                val finalAnalysis = if (liveTick != null) {
                    patchAnalysisWithLiveTick(baseAnalysis, liveTick)
                } else {
                    baseAnalysis
                }

                val resolvedFundamentals = _uiState.value.detailFundamentals?.takeIf { it.symbol == symbol }
                    ?: _uiState.value.topPickFundamentals[symbol]
                    ?: intelRepository.fetchCompanyFundamentals(
                        rawSymbol = symbol,
                        currentPrice = finalAnalysis.currentPrice,
                        macro = macroSnap,
                        forceRefresh = false
                    ).getOrNull()

                val bist100Quote = _uiState.value.bist100
                    ?: repository.fetchBist100Index(forceRefresh = false).getOrNull()

                val masterReport = UnifiedAnalysisEngine.synthesize(
                    analysis = finalAnalysis,
                    depth = resolvedDepth,
                    fundamentals = resolvedFundamentals,
                    macro = macroSnap
                )

                _uiState.update { state ->
                    if (state.selectedSymbol != symbol) return@update state
                    state.copy(
                        detailAnalysis = finalAnalysis,
                        detailDepth = resolvedDepth ?: state.detailDepth,
                        detailFundamentals = resolvedFundamentals ?: state.detailFundamentals,
                        detailMasterReport = masterReport,
                        macroSnapshot = macroSnap ?: state.macroSnapshot,
                        bist100 = bist100Quote ?: state.bist100,
                        detailAiState = AiPredictionUiState.Analyzing(
                            "$symbol tüm veri katmanları yapay zeka ile değerlendiriliyor..."
                        )
                    )
                }

                val prediction = aiAdvisor.analyzeSingleStock(
                    analysis = finalAnalysis,
                    depth = resolvedDepth,
                    fundamentals = resolvedFundamentals,
                    macro = macroSnap,
                    masterReport = masterReport,
                    bist100 = bist100Quote
                )

                _uiState.update { state ->
                    val updatedCache = state.cachedAiPredictions + (symbol to prediction)
                    if (state.selectedSymbol == symbol) {
                        state.copy(
                            cachedAiPredictions = updatedCache,
                            detailAiState = AiPredictionUiState.Success(prediction)
                        )
                    } else {
                        state.copy(cachedAiPredictions = updatedCache)
                    }
                }
                evaluateDailyTopThreeAndJournal()
            } catch (e: TimeoutCancellationException) {
                Log.e("BistViewModel", "AI stock prediction timed out for $symbol", e)
                _uiState.update { state ->
                    if (state.selectedSymbol == symbol) {
                        state.copy(
                            detailAiState = AiPredictionUiState.Error(
                                "Yapay zeka yanıt süresi aşıldı. İnternet bağlantınızı kontrol edip tekrar deneyin."
                            )
                        )
                    } else state
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BistViewModel", "AI stock prediction failed for $symbol", e)
                _uiState.update { state ->
                    if (state.selectedSymbol == symbol) {
                        state.copy(
                            detailAiState = AiPredictionUiState.Error(
                                e.localizedMessage ?: "Yapay zeka analizi tamamlanamadı."
                            )
                        )
                    } else state
                }
            }
        }
    }

    fun runAiPreBreakoutHunter() {
        val currentAnalyses = _uiState.value.analyses.values.toList()
        if (currentAnalyses.isEmpty()) {
            _uiState.update {
                it.copy(
                    aiPreBreakoutState = AiPreBreakoutUiState.Error(
                        "Henüz canlı hisse verisi yüklenmedi. Lütfen tarama tamamlandıktan sonra tekrar deneyin."
                    )
                )
            }
            return
        }

        preBreakoutAiJob?.cancel()
        preBreakoutAiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiPreBreakoutState = AiPreBreakoutUiState.CollectingData(
                        "Taranan ${currentAnalyses.size} BIST hissesinden yükseliş öncesi adaylar seçilip canlı derinlik, SPK/KAP, bilanço ve iş anlaşmaları toplanıyor..."
                    )
                )
            }
            try {
                // Pick top 8 pre-breakout (non-overextended) candidates + 2 risk/overextended stocks for SELL warnings
                val preBreakoutPool = currentAnalyses
                    .filter { it.preBreakout.stage != BreakoutStage.OVEREXTENDED && it.preBreakout.stage != BreakoutStage.WEAK_STRUCTURE }
                    .sortedWith(
                        compareByDescending<StockAnalysis> { it.preBreakout.readinessScore }
                            .thenByDescending { if (it.preBreakout.isSqueezeActive) 1 else 0 }
                            .thenByDescending { if (it.netMoneyFlowTl > 0.0) 1 else 0 }
                            .thenByDescending { it.dailySetup.dailyScore }
                    )
                    .take(8)

                val fallbackPool = if (preBreakoutPool.size < 6) {
                    (preBreakoutPool + currentAnalyses.sortedByDescending { it.preBreakout.readinessScore })
                        .distinctBy { it.symbol }
                        .take(8)
                } else {
                    preBreakoutPool
                }

                val riskPool = currentAnalyses
                    .filter { it.symbol !in fallbackPool.map { p -> p.symbol }.toSet() }
                    .sortedWith(
                        compareByDescending<StockAnalysis> {
                            (if (it.preBreakout.stage == BreakoutStage.OVEREXTENDED) 30 else 0) +
                                (if (it.preBreakout.stage == BreakoutStage.WEAK_STRUCTURE) 25 else 0) +
                                (if (it.rsi14 >= 72.0) 20 else 0) +
                                (if (it.netMoneyFlowTl < 0.0) 15 else 0) +
                                (100 - it.score)
                        }
                    )
                    .take(2)

                val selectedStocks = (fallbackPool + riskPool).distinctBy { it.symbol }

                val stateSnap = _uiState.value
                val macroSnap = stateSnap.macroSnapshot
                    ?: intelRepository.fetchMacroAndNews(forceRefresh = false).getOrNull()
                val bist100Quote = stateSnap.bist100
                    ?: repository.fetchBist100Index(forceRefresh = false).getOrNull()

                val enrichedInputs = coroutineScope {
                    selectedStocks.map { stock ->
                        async {
                            val depth = stateSnap.topPickDepths[stock.symbol]
                                ?: repository.fetchLiveQuoteAndDepth(stock.symbol, forceRefresh = false).getOrNull()?.depth
                            val fund = stateSnap.topPickFundamentals[stock.symbol]
                                ?: intelRepository.fetchCompanyFundamentals(
                                    rawSymbol = stock.symbol,
                                    currentPrice = stock.currentPrice,
                                    macro = macroSnap,
                                    forceRefresh = false
                                ).getOrNull()
                            val master = UnifiedAnalysisEngine.synthesize(
                                analysis = stock,
                                depth = depth,
                                fundamentals = fund,
                                macro = macroSnap
                            )
                            AiPreBreakoutCandidateInput(
                                analysis = stock,
                                depth = depth,
                                fundamentals = fund,
                                masterReport = master
                            )
                        }
                    }.awaitAll()
                }

                // Cache freshly gathered depth/fundamentals/master reports back into state
                _uiState.update { state ->
                    val newDepths = state.topPickDepths.toMutableMap()
                    val newFunds = state.topPickFundamentals.toMutableMap()
                    val newMasters = state.topPickMasterReports.toMutableMap()
                    enrichedInputs.forEach { item ->
                        item.depth?.let { newDepths[item.analysis.symbol] = it }
                        item.fundamentals?.let { newFunds[item.analysis.symbol] = it }
                        item.masterReport?.let { newMasters[item.analysis.symbol] = it }
                    }
                    state.copy(
                        macroSnapshot = macroSnap ?: state.macroSnapshot,
                        bist100 = bist100Quote ?: state.bist100,
                        topPickDepths = newDepths,
                        topPickFundamentals = newFunds,
                        topPickMasterReports = newMasters,
                        aiPreBreakoutState = AiPreBreakoutUiState.Analyzing(
                            "Yapay zeka ${enrichedInputs.size} BIST hissesinin teknik, derinlik, SPK/bilanço ve iş anlaşması verilerini karşılaştırıyor..."
                        )
                    )
                }

                val result = aiAdvisor.findPreBreakoutStocks(
                    candidates = enrichedInputs,
                    macro = macroSnap,
                    bist100 = bist100Quote,
                    totalScannedUniverse = currentAnalyses.size
                )

                _uiState.update {
                    it.copy(aiPreBreakoutState = AiPreBreakoutUiState.Success(result))
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("BistViewModel", "AI pre-breakout hunter timed out", e)
                _uiState.update {
                    it.copy(
                        aiPreBreakoutState = AiPreBreakoutUiState.Error(
                            "Yapay zeka taraması zaman aşımına uğradı. Lütfen tekrar deneyin."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BistViewModel", "AI pre-breakout hunter failed", e)
                _uiState.update {
                    it.copy(
                        aiPreBreakoutState = AiPreBreakoutUiState.Error(
                            e.localizedMessage ?: "Yükseliş öncesi yapay zeka taraması tamamlanamadı."
                        )
                    )
                }
            }
        }
    }

    fun refreshMacroNews() {
        loadMacroAndNews(forceRefresh = true)
    }

    private fun loadMacroAndNews(forceRefresh: Boolean) {
        macroJob?.cancel()
        macroJob = viewModelScope.launch {
            _uiState.update { it.copy(isMacroLoading = true) }
            intelRepository.fetchMacroAndNews(forceRefresh)
                .onSuccess { snapshot ->
                    _uiState.update { state ->
                        val refreshedDetailMaster = state.detailAnalysis?.let { da ->
                            UnifiedAnalysisEngine.synthesize(
                                analysis = da,
                                depth = state.detailDepth,
                                fundamentals = state.detailFundamentals,
                                macro = snapshot
                            )
                        }
                        val refreshedTopReports = state.topPickMasterReports.toMutableMap()
                        val enrichedSymbols = state.topPickDepths.keys + state.topPickFundamentals.keys
                        enrichedSymbols.forEach { sym ->
                            state.analyses[sym]?.let { st ->
                                refreshedTopReports[sym] = UnifiedAnalysisEngine.synthesize(
                                    analysis = st,
                                    depth = state.topPickDepths[sym],
                                    fundamentals = state.topPickFundamentals[sym],
                                    macro = snapshot
                                )
                            }
                        }
                        state.copy(
                            macroSnapshot = snapshot,
                            isMacroLoading = false,
                            detailMasterReport = refreshedDetailMaster ?: state.detailMasterReport,
                            topPickMasterReports = refreshedTopReports
                        )
                    }
                }
                .onFailure {
                    _uiState.update { it.copy(isMacroLoading = false) }
                }
        }
    }

    private fun refreshTopPicksLivePulse() {
        topPickDepthJob?.cancel()
        topPickDepthJob = viewModelScope.launch {
            repository.fetchBist100Index(forceRefresh = true).onSuccess { quote ->
                _uiState.update { it.copy(bist100 = quote) }
            }
            enrichTopPicksWithLiveDepth(forceRefresh = true)
        }
    }

    private fun enrichTopPicksWithLiveDepth(forceRefresh: Boolean) {
        val currentState = _uiState.value
        val candidateSymbols = linkedSetOf<String>().apply {
            addAll(currentState.topDailyPicks.map { it.symbol })
            addAll(currentState.upsideOpportunities.take(3).map { it.symbol })
        }.take(5)
        if (candidateSymbols.isEmpty()) return
        topPickDepthJob?.cancel()
        topPickDepthJob = viewModelScope.launch {
            val macroSnapshot = _uiState.value.macroSnapshot
            val analysesSnapshot = _uiState.value.analyses
            val (livePairs, fundPairs) = coroutineScope {
                val depthDeferred = candidateSymbols.map { sym ->
                    async {
                        sym to repository.fetchLiveQuoteAndDepth(sym, forceRefresh).getOrNull()
                    }
                }
                val fundDeferred = candidateSymbols.map { sym ->
                    async {
                        val priceHint = analysesSnapshot[sym]?.currentPrice ?: 0.0
                        sym to intelRepository.fetchCompanyFundamentals(
                            rawSymbol = sym,
                            currentPrice = priceHint,
                            macro = macroSnapshot,
                            forceRefresh = false
                        ).getOrNull()
                    }
                }
                depthDeferred.awaitAll() to fundDeferred.awaitAll()
            }
            val now = System.currentTimeMillis()
            _uiState.update { state ->
                val updatedAnalyses = state.analyses.toMutableMap()
                val updatedDepths = state.topPickDepths.toMutableMap()
                val updatedFundamentals = state.topPickFundamentals.toMutableMap()
                val updatedReports = state.topPickMasterReports.toMutableMap()

                fundPairs.forEach { (sym, fund) ->
                    if (fund != null) {
                        updatedFundamentals[sym] = fund
                    }
                }
                livePairs.forEach { (sym, live) ->
                    if (live != null) {
                        updatedDepths[sym] = live.depth
                        val existing = updatedAnalyses[sym]
                        if (existing != null) {
                            updatedAnalyses[sym] = patchAnalysisWithLiveTick(existing, live)
                        }
                    }
                }
                candidateSymbols.forEach { sym ->
                    val latestAnalysis = updatedAnalyses[sym]
                    if (latestAnalysis != null) {
                        updatedReports[sym] = UnifiedAnalysisEngine.synthesize(
                            analysis = latestAnalysis,
                            depth = updatedDepths[sym],
                            fundamentals = updatedFundamentals[sym],
                            macro = state.macroSnapshot
                        )
                    }
                }
                state.copy(
                    analyses = updatedAnalyses,
                    topPickDepths = updatedDepths,
                    topPickFundamentals = updatedFundamentals,
                    topPickMasterReports = updatedReports,
                    lastSyncedMillis = now
                )
            }
            evaluateUpsideOpportunities(triggerNotifications = true)
        }
    }

    fun openStockDetail(rawSymbol: String) {
        val clean = BistStockCatalog.normalizeSymbol(rawSymbol)
        if (clean.isEmpty()) return
        val existingSwing = _uiState.value.analyses[clean]
        val existingDepth = _uiState.value.topPickDepths[clean]
            ?: _uiState.value.detailDepth?.takeIf { it.symbol == clean }
        val existingFundamentals = _uiState.value.topPickFundamentals[clean]
            ?: _uiState.value.detailFundamentals?.takeIf { it.symbol == clean }
        val macro = _uiState.value.macroSnapshot
        val initialMaster = existingSwing?.let {
            UnifiedAnalysisEngine.synthesize(it, existingDepth, existingFundamentals, macro)
        }
        val existingAi = _uiState.value.cachedAiPredictions[clean]
        detailTickCounter = 0
        detailAiJob?.cancel()
        _uiState.update {
            it.copy(
                selectedSymbol = clean,
                detailTimeframe = AnalysisTimeframe.SWING,
                detailAnalysis = existingSwing,
                detailError = null,
                detailDepth = existingDepth,
                detailDepthError = null,
                detailFundamentals = existingFundamentals,
                detailMasterReport = initialMaster,
                detailAiState = existingAi?.let { pred -> AiPredictionUiState.Success(pred) }
                    ?: AiPredictionUiState.Idle,
                detailPriceTickDirection = PriceTickDirection.UNCHANGED,
                secondsUntilNextRefresh = minOf(it.settings.autoRefreshIntervalSec, 5)
            )
        }
        restartAutoRefreshLoop()
        loadDetail(clean, AnalysisTimeframe.SWING, forceRefresh = existingSwing == null, silent = false)
        loadMarketDepth(clean, forceRefresh = true, silent = existingDepth != null)
        loadCompanyFundamentals(clean, existingSwing?.currentPrice ?: 0.0, forceRefresh = false)
    }

    fun closeStockDetail() {
        detailJob?.cancel()
        depthJob?.cancel()
        fundamentalsJob?.cancel()
        detailAiJob?.cancel()
        detailTickCounter = 0
        _uiState.update {
            it.copy(
                selectedSymbol = null,
                detailAnalysis = null,
                isDetailLoading = false,
                detailError = null,
                detailDepth = null,
                isDepthLoading = false,
                detailDepthError = null,
                detailFundamentals = null,
                isFundamentalsLoading = false,
                detailMasterReport = null,
                detailAiState = AiPredictionUiState.Idle,
                detailPriceTickDirection = PriceTickDirection.UNCHANGED
            )
        }
        restartAutoRefreshLoop()
    }

    fun changeDetailTimeframe(timeframe: AnalysisTimeframe) {
        val symbol = _uiState.value.selectedSymbol ?: return
        _uiState.update { it.copy(detailTimeframe = timeframe) }
        loadDetail(symbol, timeframe, forceRefresh = false, silent = false)
    }

    fun retryDetail() {
        val symbol = _uiState.value.selectedSymbol ?: return
        loadDetail(symbol, _uiState.value.detailTimeframe, forceRefresh = true, silent = false)
        loadMarketDepth(symbol, forceRefresh = true, silent = false)
        loadCompanyFundamentals(symbol, _uiState.value.detailAnalysis?.currentPrice ?: 0.0, forceRefresh = true)
    }

    fun refreshDepthOnly() {
        val symbol = _uiState.value.selectedSymbol ?: return
        loadMarketDepth(symbol, forceRefresh = true, silent = false)
    }

    private fun loadCompanyFundamentals(symbol: String, priceHint: Double, forceRefresh: Boolean) {
        fundamentalsJob?.cancel()
        fundamentalsJob = viewModelScope.launch {
            _uiState.update { it.copy(isFundamentalsLoading = true) }
            val effectivePrice = _uiState.value.detailAnalysis?.currentPrice
                ?: _uiState.value.analyses[symbol]?.currentPrice
                ?: priceHint
            intelRepository.fetchCompanyFundamentals(
                rawSymbol = symbol,
                currentPrice = effectivePrice,
                macro = _uiState.value.macroSnapshot,
                forceRefresh = forceRefresh
            ).onSuccess { fund ->
                _uiState.update { state ->
                    if (state.selectedSymbol != symbol) return@update state
                    val master = state.detailAnalysis?.let { da ->
                        UnifiedAnalysisEngine.synthesize(
                            analysis = da,
                            depth = state.detailDepth,
                            fundamentals = fund,
                            macro = state.macroSnapshot
                        )
                    }
                    state.copy(
                        detailFundamentals = fund,
                        topPickFundamentals = state.topPickFundamentals + (symbol to fund),
                        isFundamentalsLoading = false,
                        detailMasterReport = master ?: state.detailMasterReport,
                        topPickMasterReports = if (master != null) {
                            state.topPickMasterReports + (symbol to master)
                        } else {
                            state.topPickMasterReports
                        }
                    )
                }
            }.onFailure {
                _uiState.update { state ->
                    if (state.selectedSymbol == symbol) state.copy(isFundamentalsLoading = false) else state
                }
            }
        }
    }

    private fun loadMarketDepth(symbol: String, forceRefresh: Boolean, silent: Boolean = false) {
        depthJob?.cancel()
        depthJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isDepthLoading = true, detailDepthError = null) }
            }
            repository.fetchLiveQuoteAndDepth(symbol, forceRefresh)
                .onSuccess { live ->
                    _uiState.update { state ->
                        if (state.selectedSymbol != symbol) return@update state
                        val currentDetail = state.detailAnalysis
                        val prevPrice = currentDetail?.currentPrice
                        val freshPrice = live.livePrice
                        val tickDir = when {
                            prevPrice == null || freshPrice == null -> PriceTickDirection.UNCHANGED
                            freshPrice > prevPrice + 1e-6 -> PriceTickDirection.UP
                            freshPrice < prevPrice - 1e-6 -> PriceTickDirection.DOWN
                            else -> PriceTickDirection.UNCHANGED
                        }
                        val patchedDetail = currentDetail?.let { patchAnalysisWithLiveTick(it, live) }
                        val updatedMap = if (patchedDetail != null && state.detailTimeframe == AnalysisTimeframe.SWING) {
                            state.analyses + (symbol to patchedDetail)
                        } else {
                            state.analyses
                        }
                        val master = patchedDetail?.let {
                            UnifiedAnalysisEngine.synthesize(
                                analysis = it,
                                depth = live.depth,
                                fundamentals = state.detailFundamentals?.takeIf { f -> f.symbol == symbol },
                                macro = state.macroSnapshot
                            )
                        }
                        state.copy(
                            analyses = updatedMap,
                            detailAnalysis = patchedDetail ?: currentDetail,
                            detailDepth = live.depth,
                            detailMasterReport = master ?: state.detailMasterReport,
                            detailPriceTickDirection = tickDir,
                            detailLivePulseCount = state.detailLivePulseCount + 1,
                            topPickDepths = state.topPickDepths + (symbol to live.depth),
                            topPickMasterReports = if (master != null) {
                                state.topPickMasterReports + (symbol to master)
                            } else {
                                state.topPickMasterReports
                            },
                            isDepthLoading = false,
                            detailDepthError = null,
                            lastSyncedMillis = live.fetchedAtMillis
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { state ->
                        if (state.selectedSymbol == symbol) {
                            state.copy(
                                isDepthLoading = false,
                                detailDepthError = if (state.detailDepth == null) {
                                    err.message ?: "$symbol derinlik verisi alınamadı."
                                } else {
                                    null
                                }
                            )
                        } else {
                            state
                        }
                    }
                }
        }
    }

    private fun patchAnalysisWithLiveTick(
        existing: StockAnalysis,
        live: BistRepository.LiveQuoteAndDepth
    ): StockAnalysis {
        val newPrice = live.livePrice?.takeIf { it > 0.0 } ?: existing.currentPrice
        val prevClose = live.previousClose?.takeIf { it > 0.0 } ?: existing.previousClose
        val diff = TechnicalAnalysisEngine.roundPrice(newPrice - prevClose)
        val pct = if (prevClose > 0.0) ((newPrice - prevClose) / prevClose) * 100.0 else existing.changePercent
        val newHigh = live.dayHigh?.takeIf { it > 0.0 }?.let { maxOf(it, newPrice) }
            ?: maxOf(existing.dayHigh, newPrice)
        val newLow = live.dayLow?.takeIf { it > 0.0 }?.let { minOf(it, newPrice) }
            ?: minOf(existing.dayLow, newPrice)
        val newVol = live.liveVolume?.takeIf { it > 0L } ?: existing.volume
        val typicalPrice = (newHigh + newLow + newPrice) / 3.0
        val newTurnover = typicalPrice * newVol
        val newNetFlow = TechnicalAnalysisEngine.calculateSessionNetMoneyFlow(
            high = newHigh,
            low = newLow,
            close = newPrice,
            previousClose = prevClose,
            turnoverTl = newTurnover
        )
        val roundedPrice = TechnicalAnalysisEngine.roundPrice(newPrice)
        val validatedLevels = TechnicalAnalysisEngine.validateLevels(
            currentPrice = roundedPrice,
            atr14 = existing.atr14,
            levels = existing.levels
        )
        val validatedPlan = TechnicalAnalysisEngine.validateTradePlan(
            currentPrice = roundedPrice,
            atr14 = existing.atr14,
            plan = existing.tradePlan,
            levels = validatedLevels,
            riskProfile = existing.riskProfile
        )
        val validatedDaily = TechnicalAnalysisEngine.validateDailySetup(
            currentPrice = roundedPrice,
            atr14 = existing.atr14,
            setup = existing.dailySetup
        )
        return existing.copy(
            currentPrice = roundedPrice,
            previousClose = TechnicalAnalysisEngine.roundPrice(prevClose),
            changeAmount = diff,
            changePercent = pct,
            dayHigh = TechnicalAnalysisEngine.roundPrice(newHigh),
            dayLow = TechnicalAnalysisEngine.roundPrice(newLow),
            volume = newVol,
            turnoverTl = newTurnover,
            netMoneyFlowTl = newNetFlow,
            levels = validatedLevels,
            tradePlan = validatedPlan,
            dailySetup = validatedDaily,
            lastUpdatedMillis = live.fetchedAtMillis
        )
    }

    private fun loadDetail(
        symbol: String,
        timeframe: AnalysisTimeframe,
        forceRefresh: Boolean,
        silent: Boolean = false
    ) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isDetailLoading = true, detailError = null) }
            }
            val profile = _uiState.value.settings.riskProfile
            repository.analyzeStock(
                rawSymbol = symbol,
                timeframe = timeframe,
                riskProfile = profile,
                forceRefresh = forceRefresh
            ).onSuccess { rawAnalysis ->
                _uiState.update { state ->
                    // On weekly (LONG_TERM) view, preserve today's accurate daily previousClose & daily % change
                    // from the SWING analysis so the header doesn't display a 1-week change as today's daily change.
                    val swingRef = state.analyses[symbol]
                    val analysis = if (timeframe == AnalysisTimeframe.LONG_TERM && swingRef != null && swingRef.previousClose > 0.0) {
                        val dailyDiff = TechnicalAnalysisEngine.roundPrice(rawAnalysis.currentPrice - swingRef.previousClose)
                        val dailyPct = ((rawAnalysis.currentPrice - swingRef.previousClose) / swingRef.previousClose) * 100.0
                        rawAnalysis.copy(
                            previousClose = swingRef.previousClose,
                            changeAmount = dailyDiff,
                            changePercent = dailyPct
                        )
                    } else {
                        rawAnalysis
                    }
                    val updatedMap = if (timeframe == AnalysisTimeframe.SWING) {
                        state.analyses + (analysis.symbol to analysis)
                    } else {
                        state.analyses
                    }
                    val activeDepth = state.detailDepth?.takeIf { it.symbol == symbol }
                        ?: state.topPickDepths[symbol]
                    val activeFundamentals = state.detailFundamentals?.takeIf { it.symbol == symbol }
                        ?: state.topPickFundamentals[symbol]
                    val master = UnifiedAnalysisEngine.synthesize(
                        analysis = analysis,
                        depth = activeDepth,
                        fundamentals = activeFundamentals,
                        macro = state.macroSnapshot
                    )
                    state.copy(
                        analyses = updatedMap,
                        detailAnalysis = analysis,
                        detailMasterReport = master,
                        topPickMasterReports = state.topPickMasterReports + (symbol to master),
                        isDetailLoading = false,
                        detailError = null,
                        lastSyncedMillis = System.currentTimeMillis(),
                        secondsUntilNextRefresh = activeRefreshIntervalSec()
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDetailLoading = false,
                        detailError = if (it.detailAnalysis == null) {
                            err.message ?: "$symbol verisi alınamadı."
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    fun toggleFavorite(symbol: String) {
        viewModelScope.launch {
            preferences.toggleFavorite(symbol)
            val clean = BistStockCatalog.normalizeSymbol(symbol)
            if (clean !in _uiState.value.analyses) {
                repository.analyzeStock(
                    rawSymbol = clean,
                    timeframe = AnalysisTimeframe.SWING,
                    riskProfile = _uiState.value.settings.riskProfile
                ).onSuccess { analysis ->
                    _uiState.update { state ->
                        state.copy(analyses = state.analyses + (analysis.symbol to analysis))
                    }
                }
            }
        }
    }

    fun setRiskProfile(profile: RiskProfile) {
        viewModelScope.launch {
            preferences.setRiskProfile(profile)
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDarkTheme(enabled)
        }
    }

    fun setUpsideAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setUpsideAlertsEnabled(enabled)
            val ctx = getApplication<Application>().applicationContext
            val hasPerm = UpsideNotificationHelper.hasNotificationPermission(ctx)
            UpsideNotificationHelper.syncBackgroundScanner(ctx, enabled && hasPerm)
        }
    }

    fun setMinUpsideAlertPct(pct: Double) {
        viewModelScope.launch {
            preferences.setMinUpsideAlertPct(pct)
        }
    }

    fun setRequireStabilityConfirmation(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setRequireStabilityConfirmation(enabled)
        }
    }

    fun onNotificationPermissionChanged(granted: Boolean) {
        val ctx = getApplication<Application>().applicationContext
        _uiState.update {
            it.copy(
                hasNotificationPermission = granted,
                lastNotificationStatusMessage = if (granted) {
                    "Bildirim izni verildi — en az %${it.settings.minUpsideAlertPct.toInt()}+ fırsatlar anında bildirilecek."
                } else {
                    "Bildirim izni reddedildi. Sistem ayarlarından açabilirsiniz."
                }
            )
        }
        UpsideNotificationHelper.syncBackgroundScanner(
            context = ctx,
            enabled = granted && _uiState.value.settings.upsideAlertsEnabled
        )
        if (granted) {
            evaluateUpsideOpportunities(triggerNotifications = true)
        }
    }

    fun sendTestNotification() {
        val ctx = getApplication<Application>().applicationContext
        val topOpp = _uiState.value.upsideOpportunities.firstOrNull()
        val sent = if (topOpp != null) {
            UpsideNotificationHelper.notifyOpportunity(ctx, topOpp)
        } else {
            UpsideNotificationHelper.sendTestNotification(
                context = ctx,
                minUpsidePct = _uiState.value.settings.minUpsideAlertPct,
                sampleSymbol = _uiState.value.topDailyPicks.firstOrNull()?.symbol
            )
        }
        _uiState.update {
            it.copy(
                lastNotificationStatusMessage = if (sent) {
                    if (topOpp != null) {
                        "${topOpp.symbol} için canlı fırsat bildirimi gönderildi."
                    } else {
                        "Test bildirimi gönderildi."
                    }
                } else {
                    "Bildirim gönderilemedi — lütfen bildirim iznini onaylayın."
                }
            )
        }
    }

    fun dismissAlertBanner() {
        _uiState.update { it.copy(activeAlertBanner = null) }
    }

    private fun evaluateUpsideOpportunities(triggerNotifications: Boolean) {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.analyses.isEmpty()) return

        evaluateOpportunitiesJob?.cancel()
        evaluateOpportunitiesJob = viewModelScope.launch {
            try {
                val analysesSnapshot = stateSnapshot.analyses.values.toList()
                val masterReportsSnapshot = stateSnapshot.topPickMasterReports
                val depthsSnapshot = stateSnapshot.topPickDepths
                val fundamentalsMap = stateSnapshot.topPickFundamentals +
                    (stateSnapshot.detailFundamentals?.let { mapOf(it.symbol to it) } ?: emptyMap())
                val macroSnapshot = stateSnapshot.macroSnapshot
                val settingsSnapshot = stateSnapshot.settings
                val prevHistory = stabilityHistory
                val now = System.currentTimeMillis()

                // Run multi-layer opportunity scoring off the main thread so 500+ stock scans never freeze UI
                val result = withContext(Dispatchers.Default) {
                    UpsideOpportunityEngine.evaluate(
                        analyses = analysesSnapshot,
                        masterReports = masterReportsSnapshot,
                        depths = depthsSnapshot,
                        fundamentalsBySymbol = fundamentalsMap,
                        macro = macroSnapshot,
                        minUpsidePct = settingsSnapshot.minUpsideAlertPct,
                        requireStabilityConfirmation = settingsSnapshot.requireStabilityConfirmation,
                        previousHistory = prevHistory,
                        nowMillis = now
                    )
                }
                stabilityHistory = result.updatedHistory

                var newBannerOpportunity: UpsideOpportunity? = null
                if (triggerNotifications && settingsSnapshot.upsideAlertsEnabled && result.opportunities.isNotEmpty()) {
                    val eligible = UpsideOpportunityEngine.filterNotifyEligible(
                        opportunities = result.opportunities,
                        lastNotifiedAtBySymbol = inMemoryCooldowns,
                        nowMillis = now,
                        cooldownMillis = 30 * 60 * 1000L,
                        maxBatch = 2
                    )
                    if (eligible.isNotEmpty()) {
                        val ctx = getApplication<Application>().applicationContext
                        val sentSymbols = mutableListOf<String>()
                        for (opp in eligible) {
                            inMemoryCooldowns[opp.symbol] = now
                            sentSymbols += opp.symbol
                            if (UpsideNotificationHelper.hasNotificationPermission(ctx)) {
                                UpsideNotificationHelper.notifyOpportunity(ctx, opp)
                            }
                        }
                        newBannerOpportunity = eligible.first()
                        preferences.recordNotifiedSymbols(sentSymbols, now)
                    }
                }

                _uiState.update { current ->
                    current.copy(
                        upsideOpportunities = result.opportunities,
                        activeAlertBanner = newBannerOpportunity ?: current.activeAlertBanner
                    )
                }
                evaluateDailyTopThreeAndJournal()
                tickMicroBot()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BistViewModel", "evaluateUpsideOpportunities failed safely", e)
            }
        }
    }

    private fun evaluateDailyTopThreeAndJournal() {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.analyses.isEmpty()) return

        dailyTopThreeJob?.cancel()
        dailyTopThreeJob = viewModelScope.launch {
            try {
                val analysesMap = stateSnapshot.analyses
                val bist100 = stateSnapshot.bist100
                val aiPredictions = stateSnapshot.cachedAiPredictions
                val masterReports = stateSnapshot.topPickMasterReports
                val currentJournal = stateSnapshot.dailyPickJournal
                val now = System.currentTimeMillis()

                val (topThreeResult, updatedJournal) = withContext(Dispatchers.Default) {
                    val result = DailyTopThreeEngine.evaluate(
                        analyses = analysesMap.values,
                        bist100 = bist100,
                        aiPredictions = aiPredictions,
                        masterReports = masterReports
                    )
                    val withNewPicks = DailyPickOutcomeEvaluator.recordPicks(
                        current = currentJournal,
                        picks = result.picks,
                        nowMillis = now
                    )
                    val graded = DailyPickOutcomeEvaluator.evaluateOutcomes(
                        current = withNewPicks,
                        analysesBySymbol = analysesMap,
                        nowMillis = now
                    )
                    result to graded
                }

                _uiState.update { current ->
                    current.copy(
                        dailyTopThree = topThreeResult,
                        dailyPickJournal = updatedJournal
                    )
                }
                if (updatedJournal != currentJournal) {
                    pickJournalRepository.save(updatedJournal)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("BistViewModel", "evaluateDailyTopThreeAndJournal failed safely", e)
            }
        }
    }

    private suspend fun gradePendingHistoricalPicks(
        savedJournal: DailyPickJournalSnapshot,
        profile: RiskProfile
    ) {
        val todayKey = DailyPickOutcomeEvaluator.istanbulDateKey(System.currentTimeMillis())
        val pendingSymbols = savedJournal.records
            .filter {
                (it.status == PickOutcomeStatus.PENDING || it.status == PickOutcomeStatus.OPEN_NEXT_DAY) &&
                    it.dateKey < todayKey
            }
            .map { it.symbol }
            .distinct()
            .take(15)
        if (pendingSymbols.isEmpty()) return

        val fetched = runCatching {
            repository.analyzeBatch(
                symbols = pendingSymbols,
                timeframe = AnalysisTimeframe.SWING,
                riskProfile = profile,
                forceRefresh = false,
                isBulkScan = true
            )
        }.getOrDefault(emptyList())
        if (fetched.isEmpty()) return

        val fetchedMap = fetched.associateBy { it.symbol }
        val latestJournal = _uiState.value.dailyPickJournal
        val graded = withContext(Dispatchers.Default) {
            DailyPickOutcomeEvaluator.evaluateOutcomes(
                current = latestJournal,
                analysesBySymbol = _uiState.value.analyses + fetchedMap,
                nowMillis = System.currentTimeMillis()
            )
        }
        if (graded != latestJournal) {
            _uiState.update { it.copy(dailyPickJournal = graded) }
            pickJournalRepository.save(graded)
        }
    }

    fun setMicroBotRunning(running: Boolean) {
        val current = _uiState.value.botState
        val updated = current.copy(config = current.config.copy(isRunning = running))
        _uiState.update { it.copy(botState = updated) }
        val ctx = getApplication<Application>().applicationContext
        val hasPerm = UpsideNotificationHelper.hasNotificationPermission(ctx)
        UpsideNotificationHelper.syncBackgroundScanner(
            context = ctx,
            enabled = (running || _uiState.value.settings.upsideAlertsEnabled) && hasPerm
        )
        viewModelScope.launch {
            botRepository.save(updated)
            if (running) {
                if (_uiState.value.analyses.isNotEmpty()) {
                    tickMicroBot()
                } else {
                    refreshMarket(forceRefresh = true)
                }
            }
        }
    }

    fun updateMicroBotConfig(newConfig: MicroBotConfig) {
        val current = _uiState.value.botState
        // If no trades/positions exist yet and user adjusts starting capital, sync cash automatically
        val adjustedCash = if (current.openPositions.isEmpty() && current.closedTrades.isEmpty()) {
            newConfig.startingCapitalTl
        } else {
            current.cashBalanceTl
        }
        val updated = current.copy(config = newConfig, cashBalanceTl = adjustedCash)
        _uiState.update { it.copy(botState = updated) }
        viewModelScope.launch {
            botRepository.save(updated)
            if (newConfig.isRunning && _uiState.value.analyses.isNotEmpty()) {
                tickMicroBot()
            }
        }
    }

    fun manualCloseBotPosition(positionId: String) {
        val state = _uiState.value
        val pos = state.botState.openPositions.firstOrNull { it.id == positionId } ?: return
        val livePrice = state.analyses[pos.symbol]?.currentPrice
        val outcome = MicroScalpBotEngine.manualClosePosition(
            snapshot = state.botState,
            positionId = positionId,
            livePriceOverride = livePrice
        )
        _uiState.update { it.copy(botState = outcome.snapshot) }
        viewModelScope.launch {
            botRepository.save(outcome.snapshot)
        }
    }

    fun resetMicroBot() {
        val reset = MicroScalpBotEngine.resetLedger(_uiState.value.botState.config)
        _uiState.update { it.copy(botState = reset) }
        viewModelScope.launch {
            botRepository.save(reset)
        }
    }

    fun runMicroBotNow() {
        refreshMarket(forceRefresh = true)
    }

    fun checkForAppUpdate(silent: Boolean = false, urlOverride: String? = null) {
        if (_uiState.value.isCheckingUpdate) return
        val targetUrl = urlOverride ?: _uiState.value.settings.updateManifestUrl
        lastUpdateCheckMillis = System.currentTimeMillis()
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isCheckingUpdate = true, updateStatusMessage = null) }
            }
            when (val result = AppUpdateChecker.checkForUpdate(manifestUrl = targetUrl)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val shouldShowPopup = !silent || result.info.latestVersionCode > dismissedUpdateVersionCode
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = result.info,
                            showUpdateDialog = shouldShowPopup,
                            updateStatusMessage = "Yeni sürüm hazır: v${result.info.latestVersionName} (Kod ${result.info.latestVersionCode}) — kaldırmadan doğrudan güncellenir."
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            showUpdateDialog = false,
                            updateStatusMessage = if (silent) it.updateStatusMessage else "Uygulamanız güncel (v${result.currentVersionName} • Kod ${result.currentVersionCode})."
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = if (silent) it.updateStatusMessage else result.message
                        )
                    }
                }
            }
        }
    }

    fun showUpdatePrompt() {
        if (_uiState.value.availableUpdate != null) {
            _uiState.update { it.copy(showUpdateDialog = true) }
        }
    }

    fun dismissUpdateDialog() {
        val code = _uiState.value.availableUpdate?.latestVersionCode ?: -1
        if (code > 0) {
            dismissedUpdateVersionCode = code
        }
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun setUpdateManifestUrl(url: String) {
        val clean = url.trim().ifBlank { AppUpdateChecker.DEFAULT_VERSION_JSON_URL }
        if (!clean.startsWith("https://", ignoreCase = true)) {
            _uiState.update {
                it.copy(updateStatusMessage = "Adres https:// ile başlamalıdır.")
            }
            return
        }
        viewModelScope.launch {
            preferences.setUpdateManifestUrl(clean)
            _uiState.update {
                it.copy(updateStatusMessage = "version.json adresi kaydedildi.")
            }
        }
    }

    private fun tickMicroBot() {
        val state = _uiState.value
        if (state.analyses.isEmpty()) return
        val bot = state.botState
        if (!bot.config.isRunning && bot.openPositions.isEmpty()) return

        try {
            val fundamentalsMap = state.topPickFundamentals +
                (state.detailFundamentals?.let { mapOf(it.symbol to it) } ?: emptyMap())
            val outcome = MicroScalpBotEngine.processLiveTick(
                snapshot = bot,
                analyses = state.analyses,
                masterReports = state.topPickMasterReports,
                depths = state.topPickDepths,
                macro = state.macroSnapshot,
                fundamentalsBySymbol = fundamentalsMap
            )
            if (outcome.snapshot != bot) {
                _uiState.update { it.copy(botState = outcome.snapshot) }
                val ctx = getApplication<Application>().applicationContext
                if (UpsideNotificationHelper.hasNotificationPermission(ctx)) {
                    outcome.newlyOpened.forEach { UpsideNotificationHelper.notifyBotTradeOpened(ctx, it) }
                    outcome.newlyClosed.forEach { UpsideNotificationHelper.notifyBotTradeClosed(ctx, it) }
                }
                viewModelScope.launch {
                    botRepository.save(outcome.snapshot)
                }
            }
        } catch (e: Exception) {
            Log.e("BistViewModel", "tickMicroBot failed safely", e)
        }
    }

    private fun reanalyzeForNewProfile(profile: RiskProfile) {
        val loadedSymbols = _uiState.value.analyses.keys.toList()
        if (loadedSymbols.isNotEmpty()) {
            viewModelScope.launch {
                val isLarge = loadedSymbols.size > 40
                for (chunk in loadedSymbols.chunked(20)) {
                    val updated = repository.analyzeBatch(
                        symbols = chunk,
                        timeframe = AnalysisTimeframe.SWING,
                        riskProfile = profile,
                        forceRefresh = false,
                        isBulkScan = isLarge
                    )
                    if (updated.isNotEmpty()) {
                        _uiState.update { state ->
                            val map = state.analyses.toMutableMap()
                            updated.forEach { map[it.symbol] = it }
                            state.copy(analyses = map)
                        }
                    }
                }
                evaluateUpsideOpportunities(triggerNotifications = false)
            }
        }
        val activeSymbol = _uiState.value.selectedSymbol
        if (activeSymbol != null) {
            loadDetail(activeSymbol, _uiState.value.detailTimeframe, forceRefresh = false)
        }
    }
}
