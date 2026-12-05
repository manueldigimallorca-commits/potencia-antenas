package com.manuelcoso.potenciaantenas.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.manuelcoso.potenciaantenas.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val intervalSeconds = intPreferencesKey("interval_seconds")
        val minDistanceMeters = intPreferencesKey("min_distance_meters")
        val simulationMode = booleanPreferencesKey("simulation_mode")
        val preferredOperator = stringPreferencesKey("preferred_operator")
        val allowOtherOperators = booleanPreferencesKey("allow_other_operators")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            AppSettings(
                intervalSeconds = (prefs[Keys.intervalSeconds] ?: 2).coerceIn(1, 10),
                minDistanceMeters = (prefs[Keys.minDistanceMeters] ?: 10).coerceIn(0, 100),
                simulationMode = prefs[Keys.simulationMode] ?: false,
                preferredOperator = prefs[Keys.preferredOperator] ?: "Digi",
                allowOtherOperators = prefs[Keys.allowOtherOperators] ?: true,
            )
        }

    suspend fun setIntervalSeconds(value: Int) {
        context.settingsDataStore.edit { it[Keys.intervalSeconds] = value.coerceIn(1, 10) }
    }

    suspend fun setMinDistanceMeters(value: Int) {
        context.settingsDataStore.edit { it[Keys.minDistanceMeters] = value.coerceIn(0, 100) }
    }

    suspend fun setSimulationMode(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.simulationMode] = value }
    }

    suspend fun setPreferredOperator(value: String) {
        context.settingsDataStore.edit { it[Keys.preferredOperator] = value.trim() }
    }

    suspend fun setAllowOtherOperators(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.allowOtherOperators] = value }
    }
}
