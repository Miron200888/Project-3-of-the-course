package ru.sibsiu.passnote.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.common.settings.ThemeMode
import ru.sibsiu.passnote.core.common.settings.ThemeSettings
import ru.sibsiu.passnote.core.common.settings.ThemeSettingsRepository
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel
    @Inject
    constructor(
        private val themeSettingsRepository: ThemeSettingsRepository,
    ) : ViewModel() {
        val themeSettings: StateFlow<ThemeSettings> =
            themeSettingsRepository.settings.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = ThemeSettings(),
            )

        fun onThemeModeSelected(mode: ThemeMode) {
            viewModelScope.launch { themeSettingsRepository.setThemeMode(mode) }
        }

        fun onDynamicColorChange(enabled: Boolean) {
            viewModelScope.launch { themeSettingsRepository.setDynamicColor(enabled) }
        }
    }
