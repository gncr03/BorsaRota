package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BistRepository
import com.example.data.BistStockCatalog
import com.example.data.UserPreferencesRepository
import com.example.data.UserSettings
import com.example.model.AnalysisTimeframe
import com.example.model.BistSector
import com.example.model.BreakoutStage
import com.example.model.DailyVerdict
import com.example.model.MarketIndexQuote
import com.example.model.RiskProfile
import com.example.model.SignalAction
import com.example.model.StockAnalysis
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MainTab(val title: String) {
    RADAR("Radar"),
    SCANNER("Tarayıcı"),
    FLOW("Akış"),
    WATCHLIST("Takip"),
    STRATEGY("Strateji")
}

enum class RadarFilter(val label: String) {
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
    BUY_OPPORTUNITY("Alım Sinyali"),
    IN_BUY_ZONE("Alım Bölgesinde"),
    SELL_WARNING("Satım / Direnç")
}

data class BistUiState(
    val selectedTab: MainTab = MainTab.RADAR,
    val selectedRadarFilter: RadarFilter = RadarFilter.DAILY_PICKS,
    val selectedFlowCategory: FlowCategory = FlowCategory.INFLOW,
    val settings: UserSettings = UserSettings(),
    val bist100: MarketIndexQuote? = null,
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
    val secondsUntilNextRefresh: Int = 30,
    val lastSyncedMillis: Long? = null
) {
    val scannedList: List<StockAnalysis>
        get() {
            val query = searchQuery.trim().uppercase()
            return analyses.values
                .filter { stock ->
                    val matchesQuery = query.isEmpty() ||
                        stock.symbol.contains(query, ignoreCase = true) ||
                        stock.displayName.contains(query, ignoreCase = true)
                    val matchesSector = selectedSector == BistSector.ALL || stock.sector == selectedSector
                    val matchesSignal = when (selectedSignalFilter) {
                        SignalFilter.ALL -> true
                        SignalFilter.BUY_OPPORTUNITY ->
                            stock.action == SignalAction.STRONG_BUY || stock.action == SignalAction.BUY
                        SignalFilter.IN_BUY_ZONE -> stock.tradePlan.isCurrentlyInBuyZone
                        SignalFilter.SELL_WARNING ->
                            stock.action == SignalAction.SELL ||
                                stock.action == SignalAction.STRONG_SELL ||
                                stock.tradePlan.isCurrentlyAtSellTarget
                    }
                    matchesQuery && matchesSector && matchesSignal
                }
                .sortedWith(
                    compareByDescending<StockAnalysis> { it.tradePlan.isCurrentlyInBuyZone }
                        .thenByDescending { it.score }
                )
        }

    val watchlistAnalyses: List<StockAnalysis>
        get() = settings.favoriteSymbols
            .mapNotNull { analyses[it] }
            .sortedByDescending { it.score }

    val buyOpportunityCount: Int
        get() = analyses.values.count {
            it.action == SignalAction.STRONG_BUY ||
                it.action == SignalAction.BUY ||
                it.tradePlan.isCurrentlyInBuyZone
        }

    val topInflowStocks: List<StockAnalysis>
        get() = analyses.values
            .filter { it.netMoneyFlowTl > 0.0 }
            .sortedByDescending { it.netMoneyFlowTl }

    val topOutflowStocks: List<StockAnalysis>
        get() = analyses.values
            .filter { it.netMoneyFlowTl < 0.0 }
            .sortedBy { it.netMoneyFlowTl }

    val mostTradedStocks: List<StockAnalysis>
        get() = analyses.values
            .sortedByDescending { it.turnoverTl }

    val totalScannedTurnoverTl: Double
        get() = analyses.values.sumOf { it.turnoverTl }

    val totalInflowTl: Double
        get() = analyses.values.filter { it.netMoneyFlowTl > 0.0 }.sumOf { it.netMoneyFlowTl }

    val totalOutflowTl: Double
        get() = analyses.values.filter { it.netMoneyFlowTl < 0.0 }.sumOf { kotlin.math.abs(it.netMoneyFlowTl) }

    val topDailyPicks: List<StockAnalysis>
        get() {
            val all = analyses.values.toList()
            val clean = all.filter { it.dailySetup.verdict != DailyVerdict.AVOID }
            val pool = if (clean.isNotEmpty()) clean else all
            return pool.sortedWith(
                compareByDescending<StockAnalysis> { it.dailySetup.dailyScore }
                    .thenByDescending { it.netMoneyFlowTl }
                    .thenByDescending { it.turnoverTl }
            ).take(3)
        }

    val radarCandidates: List<StockAnalysis>
        get() {
            val all = analyses.values.toList()
            if (selectedRadarFilter == RadarFilter.DAILY_PICKS) {
                return all.sortedWith(
                    compareByDescending<StockAnalysis> { it.dailySetup.verdict != DailyVerdict.AVOID }
                        .thenByDescending { it.dailySetup.dailyScore }
                        .thenByDescending { it.netMoneyFlowTl }
                )
            }
            val filtered = when (selectedRadarFilter) {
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
                    .thenByDescending { it.tradePlan.riskRewardTp1 }
            )
        }
}

class BistViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BistRepository()
    private val preferences = UserPreferencesRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(BistUiState())
    val uiState: StateFlow<BistUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var detailJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var lastAppliedProfile: RiskProfile? = null
    private var isForeground: Boolean = true
    private var lastAutoRefreshResetAt: Long = 0L

    init {
        viewModelScope.launch {
            preferences.settingsFlow.collect { newSettings ->
                val profileChanged = lastAppliedProfile != null && lastAppliedProfile != newSettings.riskProfile
                lastAppliedProfile = newSettings.riskProfile
                _uiState.update {
                    it.copy(
                        settings = newSettings,
                        secondsUntilNextRefresh = newSettings.autoRefreshIntervalSec
                    )
                }
                restartAutoRefreshLoop()
                if (profileChanged) {
                    reanalyzeForNewProfile(newSettings.riskProfile)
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

    private fun restartAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        val settings = _uiState.value.settings
        if (!settings.autoRefreshEnabled || !isForeground) {
            return
        }
        val interval = settings.autoRefreshIntervalSec.coerceAtLeast(15)
        lastAutoRefreshResetAt = System.currentTimeMillis()
        autoRefreshJob = viewModelScope.launch {
            var remaining = interval
            _uiState.update { it.copy(secondsUntilNextRefresh = remaining) }
            while (isActive) {
                delay(1_000L)
                if (!isForeground || !_uiState.value.settings.autoRefreshEnabled) break
                val busy = _uiState.value.isScanning || _uiState.value.isDetailLoading
                if (busy) continue
                remaining -= 1
                if (remaining <= 0) {
                    _uiState.update { it.copy(secondsUntilNextRefresh = 0) }
                    triggerLiveTickRefresh()
                    remaining = _uiState.value.settings.autoRefreshIntervalSec.coerceAtLeast(15)
                }
                _uiState.update { it.copy(secondsUntilNextRefresh = remaining) }
            }
        }
    }

    private fun triggerLiveTickRefresh() {
        val activeSymbol = _uiState.value.selectedSymbol
        if (activeSymbol != null) {
            loadDetail(activeSymbol, _uiState.value.detailTimeframe, forceRefresh = true)
        } else {
            refreshMarket(forceRefresh = true)
        }
    }

    fun refreshMarket(forceRefresh: Boolean = true) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, scanError = null) }
            val profile = _uiState.value.settings.riskProfile

            // Fetch BIST 100 benchmark first so every stock gets live 20-day Relative Strength (Alpha)
            repository.fetchBist100Index(forceRefresh).onSuccess { quote ->
                _uiState.update { it.copy(bist100 = quote) }
            }

            val symbolsToFetch = linkedSetOf<String>().apply {
                addAll(_uiState.value.settings.favoriteSymbols)
                addAll(BistStockCatalog.initialScanBatch)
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
                    state.copy(
                        analyses = merged,
                        isScanning = false,
                        scanError = null,
                        lastSyncedMillis = now,
                        secondsUntilNextRefresh = state.settings.autoRefreshIntervalSec
                    )
                }
            }
        }
    }

    fun openStockDetail(rawSymbol: String) {
        val clean = BistStockCatalog.normalizeSymbol(rawSymbol)
        if (clean.isEmpty()) return
        val existingSwing = _uiState.value.analyses[clean]
        _uiState.update {
            it.copy(
                selectedSymbol = clean,
                detailTimeframe = AnalysisTimeframe.SWING,
                detailAnalysis = existingSwing,
                detailError = null
            )
        }
        loadDetail(clean, AnalysisTimeframe.SWING, forceRefresh = existingSwing == null)
    }

    fun closeStockDetail() {
        detailJob?.cancel()
        _uiState.update {
            it.copy(
                selectedSymbol = null,
                detailAnalysis = null,
                isDetailLoading = false,
                detailError = null
            )
        }
    }

    fun changeDetailTimeframe(timeframe: AnalysisTimeframe) {
        val symbol = _uiState.value.selectedSymbol ?: return
        _uiState.update { it.copy(detailTimeframe = timeframe) }
        loadDetail(symbol, timeframe, forceRefresh = false)
    }

    fun retryDetail() {
        val symbol = _uiState.value.selectedSymbol ?: return
        loadDetail(symbol, _uiState.value.detailTimeframe, forceRefresh = true)
    }

    private fun loadDetail(
        symbol: String,
        timeframe: AnalysisTimeframe,
        forceRefresh: Boolean
    ) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _uiState.update { it.copy(isDetailLoading = true, detailError = null) }
            val profile = _uiState.value.settings.riskProfile
            repository.analyzeStock(
                rawSymbol = symbol,
                timeframe = timeframe,
                riskProfile = profile,
                forceRefresh = forceRefresh
            ).onSuccess { analysis ->
                _uiState.update { state ->
                    val updatedMap = if (timeframe == AnalysisTimeframe.SWING) {
                        state.analyses + (analysis.symbol to analysis)
                    } else {
                        state.analyses
                    }
                    state.copy(
                        analyses = updatedMap,
                        detailAnalysis = analysis,
                        isDetailLoading = false,
                        detailError = null,
                        lastSyncedMillis = System.currentTimeMillis(),
                        secondsUntilNextRefresh = state.settings.autoRefreshIntervalSec
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDetailLoading = false,
                        detailError = err.message ?: "$symbol verisi alınamadı."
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

    private fun reanalyzeForNewProfile(profile: RiskProfile) {
        val loadedSymbols = _uiState.value.analyses.keys.toList()
        if (loadedSymbols.isNotEmpty()) {
            viewModelScope.launch {
                val updated = repository.analyzeBatch(
                    symbols = loadedSymbols,
                    timeframe = AnalysisTimeframe.SWING,
                    riskProfile = profile,
                    forceRefresh = false
                )
                if (updated.isNotEmpty()) {
                    _uiState.update { state ->
                        val map = state.analyses.toMutableMap()
                        updated.forEach { map[it.symbol] = it }
                        state.copy(analyses = map)
                    }
                }
            }
        }
        val activeSymbol = _uiState.value.selectedSymbol
        if (activeSymbol != null) {
            loadDetail(activeSymbol, _uiState.value.detailTimeframe, forceRefresh = false)
        }
    }
}
