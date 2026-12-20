package ru.sibsiu.passnote.feature.auth.recovery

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
import ru.sibsiu.passnote.core.crypto.Bip39
import ru.sibsiu.passnote.core.crypto.wipe
import ru.sibsiu.passnote.core.database.vault.VaultManager
import ru.sibsiu.passnote.feature.auth.onboarding.PasswordError
import javax.inject.Inject

enum class RecoveryStep {
    PHRASE,
    PASSWORD,
}

enum class PhraseError {
    INVALID_PHRASE,
    NOT_THIS_VAULT,
}

/**
 * @property input весь текст поля ввода: слова через пробел
 * @property words слова, на которые разбит [input]
 */
data class RecoveryUiState(
    val step: RecoveryStep = RecoveryStep.PHRASE,
    val input: String = "",
    val words: List<String> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val phraseError: PhraseError? = null,
    val password: String = "",
    val passwordRepeat: String = "",
    val strength: PasswordStrength = PasswordStrength.VERY_WEAK,
    val passwordError: PasswordError? = null,
    val isWorking: Boolean = false,
) {
    val isPhraseComplete: Boolean get() = words.size == Bip39.WORDS_IN_PHRASE
}

@HiltViewModel
class RecoveryViewModel
    @Inject
    constructor(
        private val vaultManager: VaultManager,
        private val bip39: Bip39,
        private val strengthEstimator: PasswordStrengthEstimator,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(RecoveryUiState())
        val uiState: StateFlow<RecoveryUiState> = _uiState.asStateFlow()

        /**
         * Поле хранит фразу целиком, слова получаются разбиением по пробелам.
         * Текст поля при наборе не переписывается: так ввод не ломается при быстром наборе и вставке.
         */
        fun onInputChange(rawInput: String) {
            val input = rawInput.lowercase()
            val words = input.splitToWords()
            val unfinishedWord = if (input.lastOrNull()?.isWhitespace() == false) words.last() else ""
            val suggestions =
                if (words.size > Bip39.WORDS_IN_PHRASE) {
                    emptyList()
                } else {
                    bip39.suggestions(unfinishedWord).filter { it != unfinishedWord }
                }
            _uiState.update {
                it.copy(
                    input = input,
                    words = words,
                    suggestions = suggestions,
                    phraseError = null,
                )
            }
        }

        /** Заменяет недописанное последнее слово выбранной подсказкой. */
        fun onSuggestionSelected(word: String) {
            val input = _uiState.value.input
            val finishedWords =
                if (input.lastOrNull()?.isWhitespace() ==
                    false
                ) {
                    input.splitToWords().dropLast(1)
                } else {
                    input.splitToWords()
                }
            onInputChange((finishedWords + word).joinToString(" ") + " ")
        }

        fun onPhraseContinue() {
            _uiState.update { state ->
                when {
                    !state.isPhraseComplete -> state
                    !bip39.isValid(state.words) -> state.copy(phraseError = PhraseError.INVALID_PHRASE)
                    else -> state.copy(step = RecoveryStep.PASSWORD)
                }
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

        fun onSubmit() {
            val state = _uiState.value
            if (state.isWorking) return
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

            _uiState.update { it.copy(isWorking = true) }
            viewModelScope.launch {
                val password = state.password.toCharArray()
                val recovered =
                    try {
                        vaultManager.resetPasswordWithMnemonic(state.words, password)
                    } finally {
                        password.wipe()
                    }
                _uiState.update {
                    if (recovered) {
                        RecoveryUiState()
                    } else {
                        it.copy(
                            isWorking = false,
                            step = RecoveryStep.PHRASE,
                            phraseError = PhraseError.NOT_THIS_VAULT,
                            password = "",
                            passwordRepeat = "",
                        )
                    }
                }
            }
        }

        /**
         * Шаг назад. При выходе с экрана введённая фраза стирается из памяти.
         *
         * @return `true`, если шаг назад обработан внутри экрана
         */
        fun onBack(): Boolean {
            if (_uiState.value.step != RecoveryStep.PASSWORD) {
                _uiState.value = RecoveryUiState()
                return false
            }
            _uiState.update { it.copy(step = RecoveryStep.PHRASE, password = "", passwordRepeat = "") }
            return true
        }

        private fun String.splitToWords(): List<String> = split(Regex("\\s+")).filter { it.isNotEmpty() }
    }
