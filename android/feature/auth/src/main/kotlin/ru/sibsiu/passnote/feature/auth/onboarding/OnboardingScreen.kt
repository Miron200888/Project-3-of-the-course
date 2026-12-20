package ru.sibsiu.passnote.feature.auth.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sibsiu.passnote.core.database.vault.VaultMode
import ru.sibsiu.passnote.feature.auth.R
import ru.sibsiu.passnote.feature.auth.biometric.findFragmentActivity
import ru.sibsiu.passnote.feature.auth.biometric.showBiometricPrompt
import ru.sibsiu.passnote.feature.auth.component.AuthScaffold
import ru.sibsiu.passnote.feature.auth.component.MnemonicWords
import ru.sibsiu.passnote.feature.auth.component.PasswordField
import ru.sibsiu.passnote.feature.auth.component.PrimaryButton
import ru.sibsiu.passnote.feature.auth.component.StrengthIndicator
import ru.sibsiu.passnote.feature.auth.component.WarningCard

@Composable
fun OnboardingRoute(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val biometricTitle = stringResource(R.string.auth_biometric_enroll_title)
    val biometricCancel = stringResource(R.string.auth_biometric_cancel)

    LaunchedEffect(uiState.isFinished) {
        if (uiState.isFinished) {
            onFinished()
            viewModel.onFinishedHandled()
        }
    }

    BackHandler(enabled = uiState.step != OnboardingStep.WELCOME && uiState.step != OnboardingStep.BIOMETRIC) {
        viewModel.onBack()
    }

    when (uiState.step) {
        OnboardingStep.WELCOME -> {
            WelcomeStep(onChooseLocal = viewModel::onChooseLocal, onChooseAccount = viewModel::onChooseAccount)
        }

        OnboardingStep.LOCAL_WARNING -> {
            LocalWarningStep(onBack = viewModel::onBack, onContinue = viewModel::onLocalWarningAccepted)
        }

        OnboardingStep.SEED_SHOW -> {
            SeedShowStep(
                uiState = uiState,
                onBack = viewModel::onBack,
                onWrittenDownChange = viewModel::onSeedWrittenDownChange,
                onContinue = viewModel::onSeedContinue,
            )
        }

        OnboardingStep.SEED_CONFIRM -> {
            SeedConfirmStep(
                uiState = uiState,
                onBack = viewModel::onBack,
                onInputChange = viewModel::onConfirmInputChange,
                onContinue = viewModel::onConfirmContinue,
            )
        }

        OnboardingStep.PASSWORD -> {
            PasswordStep(
                uiState = uiState,
                onBack = viewModel::onBack,
                onPasswordChange = viewModel::onPasswordChange,
                onPasswordRepeatChange = viewModel::onPasswordRepeatChange,
                onCreate = viewModel::onCreateVault,
            )
        }

        OnboardingStep.BIOMETRIC -> {
            if (!uiState.isFinished) {
                BiometricStep(
                    onEnable = {
                        val activity = context.findFragmentActivity()
                        val cipher = if (activity == null) null else viewModel.biometricEnrollCipher()
                        if (activity == null || cipher == null) {
                            viewModel.onBiometricSkipped()
                        } else {
                            showBiometricPrompt(
                                activity = activity,
                                title = biometricTitle,
                                negativeButton = biometricCancel,
                                cipher = cipher,
                                onSuccess = viewModel::onBiometricConfirmed,
                                onCancel = {},
                            )
                        }
                    },
                    onSkip = viewModel::onBiometricSkipped,
                )
            }
        }
    }
}

@Composable
private fun WelcomeStep(
    onChooseLocal: () -> Unit,
    onChooseAccount: () -> Unit,
) {
    AuthScaffold(title = stringResource(R.string.onboarding_welcome_title), onBack = null) {
        Text(stringResource(R.string.onboarding_welcome_text))

        ModeCard(
            title = stringResource(R.string.onboarding_mode_local_title),
            text = stringResource(R.string.onboarding_mode_local_text),
            button = stringResource(R.string.onboarding_mode_local_button),
            onClick = onChooseLocal,
        )
        ModeCard(
            title = stringResource(R.string.onboarding_mode_account_title),
            text = stringResource(R.string.onboarding_mode_account_text),
            button = stringResource(R.string.onboarding_mode_account_button),
            onClick = onChooseAccount,
        )
    }
}

@Composable
private fun ModeCard(
    title: String,
    text: String,
    button: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text = text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PrimaryButton(text = button, onClick = onClick)
        }
    }
}

@Composable
private fun LocalWarningStep(
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    AuthScaffold(title = stringResource(R.string.onboarding_local_title), onBack = onBack) {
        Text(stringResource(R.string.onboarding_local_text))
        WarningCard(stringResource(R.string.onboarding_local_warning))
        PrimaryButton(text = stringResource(R.string.onboarding_local_continue), onClick = onContinue)
    }
}

@Composable
private fun SeedShowStep(
    uiState: OnboardingUiState,
    onBack: () -> Unit,
    onWrittenDownChange: (Boolean) -> Unit,
    onContinue: () -> Unit,
) {
    AuthScaffold(title = stringResource(R.string.onboarding_seed_title), onBack = onBack) {
        Text(stringResource(R.string.onboarding_seed_text))
        MnemonicWords(words = uiState.mnemonic)
        WarningCard(stringResource(R.string.onboarding_seed_warning))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = uiState.isSeedWrittenDown,
                        role = Role.Checkbox,
                        onValueChange = onWrittenDownChange,
                    ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Checkbox(checked = uiState.isSeedWrittenDown, onCheckedChange = null)
            Text(stringResource(R.string.onboarding_seed_written_down))
        }

        PrimaryButton(
            text = stringResource(R.string.auth_continue),
            onClick = onContinue,
            enabled = uiState.isSeedWrittenDown,
        )
    }
}

@Composable
private fun SeedConfirmStep(
    uiState: OnboardingUiState,
    onBack: () -> Unit,
    onInputChange: (Int, String) -> Unit,
    onContinue: () -> Unit,
) {
    AuthScaffold(title = stringResource(R.string.onboarding_confirm_title), onBack = onBack) {
        Text(stringResource(R.string.onboarding_confirm_text))

        uiState.confirmPositions.forEachIndexed { index, position ->
            OutlinedTextField(
                value = uiState.confirmInputs[index],
                onValueChange = { onInputChange(index, it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.onboarding_confirm_word, position + 1)) },
                isError = uiState.isConfirmError,
                singleLine = true,
                shape = MaterialTheme.shapes.small,
            )
        }

        if (uiState.isConfirmError) {
            Text(
                text = stringResource(R.string.onboarding_confirm_error),
                color = MaterialTheme.colorScheme.error,
            )
        }

        PrimaryButton(text = stringResource(R.string.auth_continue), onClick = onContinue)
    }
}

@Composable
fun LocalSetupRoute(viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PasswordStep(
        uiState = state,
        onBack = null,
        onPasswordChange = viewModel::onPasswordChange,
        onPasswordRepeatChange = viewModel::onPasswordRepeatChange,
        onCreate = viewModel::createLocalOnly,
    )
}

@Composable
private fun PasswordStep(
    uiState: OnboardingUiState,
    onBack: (() -> Unit)?,
    onPasswordChange: (String) -> Unit,
    onPasswordRepeatChange: (String) -> Unit,
    onCreate: () -> Unit,
) {
    AuthScaffold(title = stringResource(R.string.onboarding_password_title), onBack = onBack) {
        Text(
            stringResource(
                if (uiState.mode == VaultMode.ACCOUNT) {
                    R.string.onboarding_password_text_account
                } else {
                    R.string.onboarding_password_text_local
                },
            ),
        )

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
            enabled = !uiState.isCreating,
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
            enabled = !uiState.isCreating,
        )

        if (uiState.isCreating) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            PrimaryButton(text = stringResource(R.string.onboarding_password_create), onClick = onCreate)
        }
    }
}

@Composable
private fun BiometricStep(
    onEnable: () -> Unit,
    onSkip: () -> Unit,
) {
    AuthScaffold(title = stringResource(R.string.onboarding_biometric_title), onBack = null) {
        Text(stringResource(R.string.onboarding_biometric_text))
        PrimaryButton(text = stringResource(R.string.onboarding_biometric_enable), onClick = onEnable)
        OutlinedButton(
            onClick = onSkip,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            shape = MaterialTheme.shapes.small,
        ) {
            Text(stringResource(R.string.onboarding_biometric_skip))
        }
    }
}

@Composable
internal fun LinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Text(text)
    }
}
