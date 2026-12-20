package ru.sibsiu.passnote.core.common.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

interface ThemeSettingsRepository {
    val settings: Flow<ThemeSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setDynamicColor(enabled: Boolean)
}

class DataStoreThemeSettingsRepository
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : ThemeSettingsRepository {
        override val settings: Flow<ThemeSettings> =
            dataStore.data.map { preferences ->
                ThemeSettings(
                    themeMode =
                        ThemeMode.entries.firstOrNull { it.name == preferences[THEME_MODE] }
                            ?: ThemeMode.SYSTEM,
                    dynamicColor = preferences[DYNAMIC_COLOR] ?: false,
                )
            }

        override suspend fun setThemeMode(mode: ThemeMode) {
            dataStore.edit { it[THEME_MODE] = mode.name }
        }

        override suspend fun setDynamicColor(enabled: Boolean) {
            dataStore.edit { it[DYNAMIC_COLOR] = enabled }
        }

        private companion object {
            val THEME_MODE = stringPreferencesKey("theme_mode")
            val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        }
    }
