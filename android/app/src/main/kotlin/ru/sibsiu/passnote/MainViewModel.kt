package ru.sibsiu.passnote

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.common.settings.ThemeSettings
import ru.sibsiu.passnote.core.common.settings.ThemeSettingsRepository
import ru.sibsiu.passnote.core.database.vault.VaultManager
import ru.sibsiu.passnote.core.database.vault.VaultState
import javax.inject.Inject

@HiltViewModel
class MainViewModel
    @Inject
    constructor(
        themeSettingsRepository: ThemeSettingsRepository,
        private val vaultManager: VaultManager,
    ) : ViewModel() {
        val themeSettings: StateFlow<ThemeSettings> =
            themeSettingsRepository.settings.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = ThemeSettings(),
            )

        val vaultState: StateFlow<VaultState> = vaultManager.state

        init {
            viewModelScope.launch { vaultManager.initialize() }
        }

        fun onLockRequested() {
            viewModelScope.launch { vaultManager.lock() }
        }
    }
