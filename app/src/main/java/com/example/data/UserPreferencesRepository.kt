package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.RiskProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bistDataStore: DataStore<Preferences> by preferencesDataStore(name = "bist_analiz_prefs")

data class UserSettings(
    val favoriteSymbols: Set<String> = BistStockCatalog.defaultWatchlist,
    val riskProfile: RiskProfile = RiskProfile.BALANCED,
    val darkTheme: Boolean = true,
    val autoRefreshEnabled: Boolean = true,
    val autoRefreshIntervalSec: Int = 30
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val FAVORITES = stringSetPreferencesKey("favorite_symbols")
        val FAVORITES_INITIALIZED = booleanPreferencesKey("favorites_initialized")
        val RISK_PROFILE = stringPreferencesKey("risk_profile")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_REFRESH_ENABLED = booleanPreferencesKey("auto_refresh_enabled")
        val AUTO_REFRESH_INTERVAL_SEC = intPreferencesKey("auto_refresh_interval_sec")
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
        val intervalSec = (prefs[Keys.AUTO_REFRESH_INTERVAL_SEC] ?: 30).coerceIn(15, 120)
        UserSettings(
            favoriteSymbols = favorites,
            riskProfile = profile,
            darkTheme = darkTheme,
            autoRefreshEnabled = autoRefreshEnabled,
            autoRefreshIntervalSec = intervalSec
        )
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
            prefs[Keys.AUTO_REFRESH_INTERVAL_SEC] = seconds.coerceIn(15, 120)
        }
    }
}
