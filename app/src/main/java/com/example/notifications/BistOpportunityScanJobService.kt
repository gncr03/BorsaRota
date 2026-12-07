package com.example.notifications

import android.app.job.JobParameters
import android.app.job.JobService
import com.example.data.BistRepository
import com.example.data.BistStockCatalog
import com.example.data.MarketIntelRepository
import com.example.data.UpsideOpportunityEngine
import com.example.data.UserPreferencesRepository
import com.example.model.AnalysisTimeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Play-policy compliant periodic background scanner powered by Android JobScheduler.
 * Scans favorite + top liquid BIST stocks when network is available and dispatches
 * real notifications for stable >= 2%-3%+ upside opportunities.
 */
class BistOpportunityScanJobService : JobService() {

    private var scanScope: CoroutineScope? = null
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scanScope = scope

        activeJob = scope.launch {
            try {
                val prefs = UserPreferencesRepository(appContext)
                val settings = prefs.getCurrentSettings()
                if (!settings.upsideAlertsEnabled || !UpsideNotificationHelper.hasNotificationPermission(appContext)) {
                    jobFinished(params, false)
                    return@launch
                }

                val repository = BistRepository()
                val intelRepo = MarketIntelRepository()
                repository.fetchBist100Index(forceRefresh = true)
                val macro = intelRepo.fetchMacroAndNews(forceRefresh = false).getOrNull()

                val scanSymbols = linkedSetOf<String>().apply {
                    addAll(settings.favoriteSymbols)
                    addAll(BistStockCatalog.initialScanBatch)
                }

                val analyses = repository.analyzeBatch(
                    symbols = scanSymbols,
                    timeframe = AnalysisTimeframe.SWING,
                    riskProfile = settings.riskProfile,
                    forceRefresh = true
                )

                val eval = UpsideOpportunityEngine.evaluate(
                    analyses = analyses,
                    masterReports = emptyMap(),
                    depths = emptyMap(),
                    macro = macro,
                    minUpsidePct = settings.minUpsideAlertPct,
                    requireStabilityConfirmation = settings.requireStabilityConfirmation
                )

                val cooldowns = prefs.getAlertCooldowns()
                val now = System.currentTimeMillis()
                val toNotify = UpsideOpportunityEngine.filterNotifyEligible(
                    opportunities = eval.opportunities,
                    lastNotifiedAtBySymbol = cooldowns,
                    nowMillis = now,
                    cooldownMillis = 30 * 60 * 1000L,
                    maxBatch = 2
                )

                val sentSymbols = mutableListOf<String>()
                for (opp in toNotify) {
                    if (UpsideNotificationHelper.notifyOpportunity(appContext, opp)) {
                        sentSymbols += opp.symbol
                    }
                }
                if (sentSymbols.isNotEmpty()) {
                    prefs.recordNotifiedSymbols(sentSymbols, now)
                }

                // Also tick the Micro-Scalp Auto-Robot if active in background
                val botRepo = com.example.data.MicroBotRepository(appContext)
                val botSnapshot = botRepo.loadCurrent()
                if (botSnapshot.config.isRunning) {
                    val outcome = com.example.data.MicroScalpBotEngine.processLiveTick(
                        snapshot = botSnapshot,
                        analyses = analyses.associateBy { it.symbol },
                        masterReports = emptyMap(),
                        depths = emptyMap(),
                        macro = macro,
                        nowMillis = now
                    )
                    botRepo.save(outcome.snapshot)
                    outcome.newlyOpened.forEach { UpsideNotificationHelper.notifyBotTradeOpened(appContext, it) }
                    outcome.newlyClosed.forEach { UpsideNotificationHelper.notifyBotTradeClosed(appContext, it) }
                }
            } catch (_: Exception) {
                // Swallow transient background errors gracefully; JobScheduler will retry on next window
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        scanScope?.cancel()
        activeJob = null
        scanScope = null
        return true
    }
}
