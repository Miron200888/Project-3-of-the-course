package ru.sibsiu.passnote.feature.auth.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.common.password.PasswordStrength
import ru.sibsiu.passnote.core.common.password.PasswordStrengthEstimator
import ru.sibsiu.passnote.core.crypto.wipe
import ru.sibsiu.passnote.core.database.vault.VaultManager
import ru.sibsiu.passnote.core.database.vault.VaultMode
import ru.sibsiu.passnote.feature.auth.biometric.BiometricAvailability
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.inject.Inject

enum class OnboardingStep {
    WELCOME,
    LOCAL_WARNING,
    SEED_SHOW,
    SEED_CONFIRM,
    PASSWORD,
    BIOMETRIC,
}

enum class PasswordError {
    TOO_WEAK,
    MISMATCH,
}

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val mode: VaultMode? = null,
    val mnemonic: List<String> = emptyList(),
    val isSeedWrittenDown: Boolean = false,
    val confirmPositions: List<Int> = emptyList(),
    val confirmInputs: List<String> = emptyList(),
    val isConfirmError: Boolean = false,
    val password: String = "",
    val passwordRepeat: String = "",
    val strength: PasswordStrength = PasswordStrength.VERY_WEAK,
    val passwordError: PasswordError? = null,
    val isCreating: Boolean = false,
    val isFinished: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val vaultManager: VaultManager,
        private val strengthEstimator: PasswordStrengthEstimator,
        private val biometricAvailability: BiometricAvailability,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(OnboardingUiState())
        val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

        fun onChooseLocal() {
            _uiState.update { it.copy(mode = VaultMode.LOCAL, step = OnboardingStep.LOCAL_WARNING) }
        }

        fun onLocalWarningAccepted() {
            _uiState.update { it.copy(step = OnboardingStep.PASSWORD) }
        }

        fun onChooseAccount() {
            _uiState.update {
                it.copy(
                    mode = VaultMode.ACCOUNT,
                    step = OnboardingStep.SEED_SHOW,
                    mnemonic = vaultManager.generateMnemonic(),
                    isSeedWrittenDown = false,
                )
            }
        }

        fun onSeedWrittenDownChange(isWrittenDown: Boolean) {
            _uiState.update { it.copy(isSeedWrittenDown = isWrittenDown) }
        }

        fun onSeedContinue() {
            _uiState.update { state ->
                if (!state.isSeedWrittenDown) return@update state
                val positions =
                    state.mnemonic.indices
                        .shuffled(SecureRandom())
                        .take(WORDS_TO_CONFIRM)
                        .sorted()
                state.copy(
                    step = OnboardingStep.SEED_CONFIRM,
                    confirmPositions = positions,
                    confirmInputs = List(positions.size) { "" },
                    isConfirmError = false,
                )
            }
        }

        fun onConfirmInputChange(
            index: Int,
            value: String,
        ) {
            _uiState.update { state ->
                state.copy(
                    confirmInputs = state.confirmInputs.toMutableList().also { it[index] = value },
                    isConfirmError = false,
                )
            }
        }

        fun onConfirmContinue() {
            _uiState.update { state ->
                val isCorrect =
                    state.confirmPositions.withIndex().all { (index, position) ->
                        state.confirmInputs[index].trim().lowercase() == state.mnemonic[position]
                    }
                if (isCorrect) state.copy(step = OnboardingStep.PASSWORD) else state.copy(isConfirmError = true)
            }
        }

        fun onPasswordChange(password: String) {
            _uiState.update {
                it.copy(password = password, strength = strengthEstimator.estimate(password), passwordError = null)
            }
        }

        fun onPasswordRepeatChange(passwordRepeat: String) {
            _uiState.update { it.copy(passwordRepeat = passwordRepeat, passwordError = null) }
        }

        fun createLocalOnly() {
            if (_uiState.value.isCreating) return
            _uiState.update { it.copy(mode = VaultMode.LOCAL) }
            createVault(offerBiometrics = false)
        }

        fun onCreateVault() = createVault(offerBiometrics = true)

        private fun createVault(offerBiometrics: Boolean) {
            val state = _uiState.value
            if (state.isCreating) return
            val error =
                when {
                    !strengthEstimator.isAcceptableMasterPassword(state.password) -> PasswordError.TOO_WEAK
                    state.password != state.passwordRepeat -> PasswordError.MISMATCH
                    else -> null
                }
            if (error != null) {
                _uiState.update { it.copy(passwordError = error) }
                return
            }

            _uiState.update { it.copy(isCreating = true) }
            viewModelScope.launch {
                val password = state.password.toCharArray()
                try {
                    if (state.mode == VaultMode.ACCOUNT) {
                        vaultManager.createAccountVault(state.mnemonic, password)
                    } else {
                        vaultManager.createLocalVault(password)
                    }
                } finally {
                    password.wipe()
                }
                _uiState.update {
                    it.copy(
                        isCreating = false,
                        mnemonic = emptyList(),
                        confirmInputs = emptyList(),
                        password = "",
                        passwordRepeat = "",
                        step = OnboardingStep.BIOMETRIC,
                        isFinished = !offerBiometrics || !biometricAvailability.isAvailable(),
                    )
                }
            }
        }

        fun biometricEnrollCipher(): Cipher? =
            try {
                vaultManager.biometricEnrollCipher()
            } catch (_: Exception) {
                onBiometricSkipped()
                null
            }

        fun onBiometricConfirmed(authorizedCipher: Cipher) {
            viewModelScope.launch {
                vaultManager.enableBiometric(authorizedCipher)
                _uiState.update { it.copy(isFinished = true) }
            }
        }

        fun onBiometricSkipped() {
            _uiState.update { it.copy(isFinished = true) }
        }

        /** Онбординг закрыт: состояние сбрасывается, чтобы в памяти не оставалось следов. */
        fun onFinishedHandled() {
            _uiState.value = OnboardingUiState()
        }

        fun onBack() {
            _uiState.update { state ->
                when (state.step) {
                    OnboardingStep.LOCAL_WARNING, OnboardingStep.SEED_SHOW -> {
                        state.copy(step = OnboardingStep.WELCOME, mnemonic = emptyList())
                    }

                    OnboardingStep.SEED_CONFIRM -> {
                        state.copy(step = OnboardingStep.SEED_SHOW)
                    }

                    OnboardingStep.PASSWORD -> {
                        val previous =
                            if (state.mode ==
                                VaultMode.ACCOUNT
                            ) {
                                OnboardingStep.SEED_SHOW
                            } else {
                                OnboardingStep.LOCAL_WARNING
                            }
                        state.copy(step = previous, password = "", passwordRepeat = "", passwordError = null)
                    }

                    OnboardingStep.WELCOME, OnboardingStep.BIOMETRIC -> {
                        state
                    }
                }
            }
        }

        private companion object {
            const val WORDS_TO_CONFIRM = 3
        }
    }
