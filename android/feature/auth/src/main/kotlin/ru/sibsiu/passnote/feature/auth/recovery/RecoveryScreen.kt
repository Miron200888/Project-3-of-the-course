package ru.sibsiu.passnote.feature.auth.recovery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sibsiu.passnote.core.crypto.Bip39
import ru.sibsiu.passnote.feature.auth.R
import ru.sibsiu.passnote.feature.auth.component.AuthScaffold
import ru.sibsiu.passnote.feature.auth.component.MnemonicWords
import ru.sibsiu.passnote.feature.auth.component.PasswordField
import ru.sibsiu.passnote.feature.auth.component.PrimaryButton
import ru.sibsiu.passnote.feature.auth.component.StrengthIndicator
import ru.sibsiu.passnote.feature.auth.onboarding.PasswordError

@Composable
fun RecoveryRoute(
    onClose: () -> Unit,
    viewModel: RecoveryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val onBack: () -> Unit = { if (!viewModel.onBack()) onClose() }

    BackHandler(onBack = onBack)

    when (uiState.step) {
        RecoveryStep.PHRASE -> {
            PhraseStep(
                uiState = uiState,
                onBack = onBack,
                onInputChange = viewModel::onInputChange,
                onSuggestionSelected = viewModel::onSuggestionSelected,
                onContinue = viewModel::onPhraseContinue,
            )
        }

        RecoveryStep.PASSWORD -> {
            NewPasswordStep(
                uiState = uiState,
                onBack = onBack,
                onPasswordChange = viewModel::onPasswordChange,
                onPasswordRepeatChange = viewModel::onPasswordRepeatChange,
                onSubmit = viewModel::onSubmit,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhraseStep(
    uiState: RecoveryUiState,
    onBack: () -> Unit,
    onInputChange: (String) -> Unit,
    onSuggestionSelected: (String) -> Unit,
    onContinue: () -> Unit,
) {
    var fieldValue by remember { mutableStateOf(TextFieldValue(uiState.input)) }
    if (fieldValue.text != uiState.input) {
        fieldValue = TextFieldValue(text = uiState.input, selection = TextRange(uiState.input.length))
    }

    AuthScaffold(title = stringResource(R.string.recovery_title), onBack = onBack) {
        Text(stringResource(R.string.recovery_text))

        OutlinedTextField(
            value = fieldValue,
            onValueChange = { newValue ->
                fieldValue = newValue.copy(text = newValue.text.lowercase())
                onInputChange(newValue.text)
            },
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(stringResource(R.string.recovery_words_label, uiState.words.size, Bip39.WORDS_IN_PHRASE))
            },
            minLines = 3,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                ),
            shape = MaterialTheme.shapes.small,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.suggestions.forEach { word ->
                SuggestionChip(onClick = { onSuggestionSelected(word) }, label = { Text(word) })
            }
        }

        if (uiState.words.isNotEmpty()) {
            MnemonicWords(words = uiState.words)
        }

        uiState.phraseError?.let { error ->
            Text(
                text =
                    stringResource(
                        when (error) {
                            PhraseError.INVALID_PHRASE -> R.string.recovery_error_invalid
                            PhraseError.NOT_THIS_VAULT -> R.string.recovery_error_not_this_vault
                        },
                    ),
                color = MaterialTheme.colorScheme.error,
            )
        }

        PrimaryButton(
            text = stringResource(R.string.auth_continue),
            onClick = onContinue,
            enabled = uiState.isPhraseComplete,
        )
    }
}

@Composable
private fun NewPasswordStep(
    uiState: RecoveryUiState,
    onBack: () -> Unit,
    onPasswordChange: (String) -> Unit,
    onPasswordRepeatChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    AuthScaffold(title = stringResource(R.string.recovery_password_title), onBack = onBack) {
        Text(stringResource(R.string.recovery_password_text))

        PasswordField(
            value = uiState.password,
            onValueChange = onPasswordChange,
            label = stringResource(R.string.auth_master_password),
            isError = uiState.passwordError == PasswordError.TOO_WEAK,
            supportingText =
                if (uiState.passwordError == PasswordError.TOO_WEAK) {
                    stringResource(R.string.auth_password_too_weak)
                } else {
                    null
                },
            enabled = !uiState.isWorking,
        )
        StrengthIndicator(strength = uiState.strength)
        PasswordField(
            value = uiState.passwordRepeat,
            onValueChange = onPasswordRepeatChange,
            label = stringResource(R.string.auth_master_password_repeat),
            isError = uiState.passwordError == PasswordError.MISMATCH,
            supportingText =
                if (uiState.passwordError == PasswordError.MISMATCH) {
                    stringResource(R.string.auth_password_mismatch)
                } else {
                    null
                },
            enabled = !uiState.isWorking,
        )

        if (uiState.isWorking) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            PrimaryButton(text = stringResource(R.string.recovery_password_save), onClick = onSubmit)
        }
    }
}
