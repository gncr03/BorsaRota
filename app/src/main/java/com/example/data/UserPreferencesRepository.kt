package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
    val darkTheme: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val FAVORITES = stringSetPreferencesKey("favorite_symbols")
        val FAVORITES_INITIALIZED = booleanPreferencesKey("favorites_initialized")
        val RISK_PROFILE = stringPreferencesKey("risk_profile")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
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
        UserSettings(
            favoriteSymbols = favorites,
            riskProfile = profile,
            darkTheme = darkTheme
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
}
