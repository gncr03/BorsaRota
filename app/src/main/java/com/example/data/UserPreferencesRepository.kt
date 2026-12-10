package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.RiskProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.bistDataStore: DataStore<Preferences> by preferencesDataStore(name = "bist_analiz_prefs")

data class UserSettings(
    val favoriteSymbols: Set<String> = BistStockCatalog.defaultWatchlist,
    val riskProfile: RiskProfile = RiskProfile.BALANCED,
    val darkTheme: Boolean = true,
    val autoRefreshEnabled: Boolean = true,
    val autoRefreshIntervalSec: Int = 15,
    val upsideAlertsEnabled: Boolean = true,
    val minUpsideAlertPct: Double = 2.0,
    val requireStabilityConfirmation: Boolean = true,
    val updateManifestUrl: String = AppUpdateChecker.DEFAULT_VERSION_JSON_URL
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val FAVORITES = stringSetPreferencesKey("favorite_symbols")
        val FAVORITES_INITIALIZED = booleanPreferencesKey("favorites_initialized")
        val RISK_PROFILE = stringPreferencesKey("risk_profile")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_REFRESH_ENABLED = booleanPreferencesKey("auto_refresh_enabled")
        val AUTO_REFRESH_INTERVAL_SEC = intPreferencesKey("auto_refresh_interval_sec")
        val UPSIDE_ALERTS_ENABLED = booleanPreferencesKey("upside_alerts_enabled")
        val MIN_UPSIDE_ALERT_PCT = doublePreferencesKey("min_upside_alert_pct")
        val REQUIRE_STABILITY_CONFIRMATION = booleanPreferencesKey("require_stability_confirmation")
        val ALERT_COOLDOWN_MAP = stringPreferencesKey("alert_cooldown_map")
        val UPDATE_MANIFEST_URL = stringPreferencesKey("update_manifest_url")
    }

    val settingsFlow: Flow<UserSettings> = context.bistDataStore.data.map { prefs ->
        val initialized = prefs[Keys.FAVORITES_INITIALIZED] ?: false
        val favorites = if (initialized) {
            prefs[Keys.FAVORITES] ?: emptySet()
        } else {
            BistStockCatalog.defaultWatchlist
        }
        val profileName = prefs[Keys.RISK_PROFILE]
        val profile = RiskProfile.entries.firstOrNull { it.name == profileName } ?: RiskProfile.BALANCED
        val darkTheme = prefs[Keys.DARK_THEME] ?: true
        val autoRefreshEnabled = prefs[Keys.AUTO_REFRESH_ENABLED] ?: true
        val intervalSec = (prefs[Keys.AUTO_REFRESH_INTERVAL_SEC] ?: 15).coerceIn(5, 120)
        val upsideAlertsEnabled = prefs[Keys.UPSIDE_ALERTS_ENABLED] ?: true
        val minUpsideAlertPct = (prefs[Keys.MIN_UPSIDE_ALERT_PCT] ?: 2.0).coerceIn(2.0, 10.0)
        val requireStability = prefs[Keys.REQUIRE_STABILITY_CONFIRMATION] ?: true
        val updateUrl = prefs[Keys.UPDATE_MANIFEST_URL]
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: AppUpdateChecker.DEFAULT_VERSION_JSON_URL
        UserSettings(
            favoriteSymbols = favorites,
            riskProfile = profile,
            darkTheme = darkTheme,
            autoRefreshEnabled = autoRefreshEnabled,
            autoRefreshIntervalSec = intervalSec,
            upsideAlertsEnabled = upsideAlertsEnabled,
            minUpsideAlertPct = minUpsideAlertPct,
            requireStabilityConfirmation = requireStability,
            updateManifestUrl = updateUrl
        )
    }

    suspend fun getCurrentSettings(): UserSettings = settingsFlow.first()

    suspend fun getAlertCooldowns(): Map<String, Long> {
        val raw = context.bistDataStore.data.first()[Keys.ALERT_COOLDOWN_MAP].orEmpty()
        if (raw.isBlank()) return emptyMap()
        return buildMap {
            raw.split(",").forEach { entry ->
                val parts = entry.split(":")
                if (parts.size == 2) {
                    val sym = parts[0].trim()
                    val ts = parts[1].trim().toLongOrNull()
                    if (sym.isNotEmpty() && ts != null) put(sym, ts)
                }
            }
        }
    }

    suspend fun recordNotifiedSymbols(symbols: Collection<String>, nowMillis: Long = System.currentTimeMillis()) {
        if (symbols.isEmpty()) return
        context.bistDataStore.edit { prefs ->
            val raw = prefs[Keys.ALERT_COOLDOWN_MAP].orEmpty()
            val map = linkedMapOf<String, Long>()
            val cutoff = nowMillis - 24 * 60 * 60 * 1000L
            raw.split(",").forEach { entry ->
                val parts = entry.split(":")
                if (parts.size == 2) {
                    val sym = parts[0].trim()
                    val ts = parts[1].trim().toLongOrNull()
                    if (sym.isNotEmpty() && ts != null && ts >= cutoff) map[sym] = ts
                }
            }
            symbols.forEach { map[it] = nowMillis }
            prefs[Keys.ALERT_COOLDOWN_MAP] = map.entries.joinToString(",") { "${it.key}:${it.value}" }
        }
    }

    suspend fun toggleFavorite(symbol: String) {
        val clean = BistStockCatalog.normalizeSymbol(symbol)
        if (clean.isEmpty()) return
        context.bistDataStore.edit { prefs ->
            val initialized = prefs[Keys.FAVORITES_INITIALIZED] ?: false
            val current = if (initialized) {
                (prefs[Keys.FAVORITES] ?: emptySet()).toMutableSet()
            } else {
                BistStockCatalog.defaultWatchlist.toMutableSet()
            }
            if (!current.add(clean)) {
                current.remove(clean)
            }
            prefs[Keys.FAVORITES] = current
            prefs[Keys.FAVORITES_INITIALIZED] = true
        }
    }

    suspend fun setRiskProfile(profile: RiskProfile) {
        context.bistDataStore.edit { prefs ->
            prefs[Keys.RISK_PROFILE] = profile.name
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.bistDataStore.edit { prefs ->
            prefs[Keys.DARK_THEME] = enabled
        }
    }

    suspend fun setAutoRefreshEnabled(enabled: Boolean) {
        context.bistDataStore.edit { prefs ->
            prefs[Keys.AUTO_REFRESH_ENABLED] = enabled
        }
    }

    suspend fun setAutoRefreshIntervalSec(seconds: Int) {
        context.bistDataStore.edit { prefs ->
            prefs[Keys.AUTO_REFRESH_INTERVAL_SEC] = seconds.coerceIn(5, 120)
        }
    }

    suspend fun setUpsideAlertsEnabled(enabled: Boolean) {
        context.bistDataStore.edit { prefs ->
            prefs[Keys.UPSIDE_ALERTS_ENABLED] = enabled
        }
    }

    suspend fun setMinUpsideAlertPct(pct: Double) {
        context.bistDataStore.edit { prefs ->
            prefs[Keys.MIN_UPSIDE_ALERT_PCT] = pct.coerceIn(2.0, 10.0)
        }
    }

    suspend fun setRequireStabilityConfirmation(enabled: Boolean) {
        context.bistDataStore.edit { prefs ->
            prefs[Keys.REQUIRE_STABILITY_CONFIRMATION] = enabled
        }
    }

    suspend fun setUpdateManifestUrl(url: String) {
        val clean = url.trim().ifBlank { AppUpdateChecker.DEFAULT_VERSION_JSON_URL }
        if (!clean.startsWith("https://", ignoreCase = true)) return
        context.bistDataStore.edit { prefs ->
            prefs[Keys.UPDATE_MANIFEST_URL] = clean
        }
    }
}
