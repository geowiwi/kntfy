package com.geowiwi.kntfy.extension.managers

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.geowiwi.kntfy.activity.dataStore
import com.geowiwi.kntfy.data.ConfigData
import com.geowiwi.kntfy.data.NtfyConfig
import com.geowiwi.kntfy.data.defaultConfigData
import com.geowiwi.kntfy.data.defaultNtfyConfig
import com.geowiwi.kntfy.extension.jsonWithUnknownKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber

class ConfigurationManager(
    private val context: Context,
) {
    private val preferencesKey = stringPreferencesKey("configdata")

    // Key name kept from the webhook days so existing settings survive updates.
    private val ntfyKey = stringPreferencesKey("webhook")

    suspend fun savePreferences(configDatas: MutableList<ConfigData>) {
        context.dataStore.edit { t ->
            t[preferencesKey] = Json.encodeToString(configDatas)
        }
    }

    fun loadPreferencesFlow(): Flow<List<ConfigData>> {
        return context.dataStore.data.map { settingsJson ->
            try {
                jsonWithUnknownKeys.decodeFromString<List<ConfigData>>(
                    settingsJson[preferencesKey] ?: defaultConfigData
                )
            } catch (e: Throwable) {
                Timber.e(e, "Failed to read configuration")
                jsonWithUnknownKeys.decodeFromString<List<ConfigData>>(defaultConfigData)
            }
        }.distinctUntilChanged()
    }

    suspend fun saveNtfyConfig(configs: MutableList<NtfyConfig>) {
        context.dataStore.edit { t ->
            t[ntfyKey] = Json.encodeToString(configs)
        }
    }

    fun loadNtfyConfigFlow(): Flow<List<NtfyConfig>> {
        return context.dataStore.data.map { settingsJson ->
            try {
                jsonWithUnknownKeys.decodeFromString<List<NtfyConfig>>(
                    settingsJson[ntfyKey] ?: defaultNtfyConfig
                )
            } catch (e: Throwable) {
                Timber.e(e, "Failed to read ntfy configuration")
                jsonWithUnknownKeys.decodeFromString<List<NtfyConfig>>(defaultNtfyConfig)
            }
        }.distinctUntilChanged()
    }
}
