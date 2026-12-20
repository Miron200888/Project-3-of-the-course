package ru.sibsiu.passnote.feature.auth.unlock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.crypto.wipe
import ru.sibsiu.passnote.core.database.vault.UnlockResult
import ru.sibsiu.passnote.core.database.vault.VaultManager
import ru.sibsiu.passnote.core.database.vault.VaultMode
import ru.sibsiu.passnote.core.database.vault.VaultState
import javax.crypto.Cipher
import javax.inject.Inject

data class UnlockUiState(
    val password: String = "",
    val isWrongPassword: Boolean = false,
    val isUnlocking: Boolean = false,
    val lockedUntilMillis: Long = 0,
    val isBiometricEnabled: Boolean = false,
    val canRecoverWithSeed: Boolean = false,
)

@HiltViewModel
class UnlockViewModel
    @Inject
    constructor(
        private val vaultManager: VaultManager,
    ) : ViewModel() {
        private val input = MutableStateFlow(UnlockUiState())

        val uiState: StateFlow<UnlockUiState> =
            combine(input, vaultManager.state) { current, vaultState -> current.withVault(vaultState) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, input.value.withVault(vaultManager.state.value))

        private fun UnlockUiState.withVault(vaultState: VaultState): UnlockUiState {
            val locked = vaultState as? VaultState.Locked
            return copy(
                lockedUntilMillis = locked?.lockedUntilMillis ?: 0,
                isBiometricEnabled = locked?.isBiometricEnabled ?: false,
                canRecoverWithSeed = locked?.mode == VaultMode.ACCOUNT,
            )
        }

        fun onPasswordChange(password: String) {
            input.update { it.copy(password = password, isWrongPassword = false) }
        }

        fun onUnlock() {
            val state = input.value
            if (state.isUnlocking || state.password.isEmpty()) return
            input.update { it.copy(isUnlocking = true) }
            viewModelScope.launch {
                val password = state.password.toCharArray()
                val result =
                    try {
                        vaultManager.unlockWithPassword(password)
                    } finally {
                        password.wipe()
                    }
                input.update {
                    it.copy(
                        isUnlocking = false,
                        password = if (result is UnlockResult.Throttled) it.password else "",
                        isWrongPassword = result is UnlockResult.WrongPassword,
                    )
                }
            }
        }

        /** Шифр для `BiometricPrompt` или `null`, если биометрия больше недоступна. */
        suspend fun biometricCipher(): Cipher? = vaultManager.biometricUnlockCipher()

        fun onBiometricConfirmed(authorizedCipher: Cipher) {
            viewModelScope.launch {
                val unlocked = vaultManager.unlockWithBiometric(authorizedCipher)
                if (!unlocked) vaultManager.disableBiometric()
            }
        }
    }
