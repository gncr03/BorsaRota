package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BotStateSnapshot
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.microBotDataStore: DataStore<Preferences> by preferencesDataStore(name = "bist_micro_bot_store")

class MicroBotRepository(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder().build()
    private val adapter = moshi.adapter(BotStateSnapshot::class.java)

    private object Keys {
        val BOT_SNAPSHOT_JSON = stringPreferencesKey("bot_snapshot_json")
    }

    val botStateFlow: Flow<BotStateSnapshot> = context.microBotDataStore.data.map { prefs ->
        val raw = prefs[Keys.BOT_SNAPSHOT_JSON]
        if (raw.isNullOrBlank()) {
            BotStateSnapshot()
        } else {
            runCatching { adapter.fromJson(raw) }.getOrNull() ?: BotStateSnapshot()
        }
    }

    suspend fun loadCurrent(): BotStateSnapshot = botStateFlow.first()

    suspend fun save(snapshot: BotStateSnapshot) {
        val json = runCatching { adapter.toJson(snapshot) }.getOrNull() ?: return
        context.microBotDataStore.edit { prefs ->
            prefs[Keys.BOT_SNAPSHOT_JSON] = json
        }
    }
}
