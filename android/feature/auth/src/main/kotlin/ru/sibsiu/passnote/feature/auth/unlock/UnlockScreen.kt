package ru.sibsiu.passnote.feature.auth.unlock

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.feature.auth.R
import ru.sibsiu.passnote.feature.auth.biometric.findFragmentActivity
import ru.sibsiu.passnote.feature.auth.biometric.showBiometricPrompt
import ru.sibsiu.passnote.feature.auth.component.AuthScaffold
import ru.sibsiu.passnote.feature.auth.component.PasswordField
import ru.sibsiu.passnote.feature.auth.component.PrimaryButton
import ru.sibsiu.passnote.feature.auth.onboarding.LinkButton

private const val MILLIS_IN_SECOND = 1000L

@Composable
fun UnlockRoute(
    onForgotPassword: () -> Unit,
    viewModel: UnlockViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricTitle = stringResource(R.string.auth_biometric_unlock_title)
    val biometricCancel = stringResource(R.string.auth_biometric_use_password)

    val launchBiometric: () -> Unit = {
        scope.launch {
            val activity = context.findFragmentActivity()
            val cipher = viewModel.biometricCipher()
            if (activity != null && cipher != null) {
                showBiometricPrompt(
                    activity = activity,
                    title = biometricTitle,
                    negativeButton = biometricCancel,
                    cipher = cipher,
                    onSuccess = viewModel::onBiometricConfirmed,
                    onCancel = {},
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        if (uiState.isBiometricEnabled) launchBiometric()
    }

    UnlockScreen(
        uiState = uiState,
        onPasswordChange = viewModel::onPasswordChange,
        onUnlock = viewModel::onUnlock,
        onBiometric = launchBiometric,
        onForgotPassword = onForgotPassword,
    )
}

@Composable
fun UnlockScreen(
    uiState: UnlockUiState,
    onPasswordChange: (String) -> Unit,
    onUnlock: () -> Unit,
    onBiometric: () -> Unit,
    onForgotPassword: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val secondsLeft = rememberSecondsLeft(uiState.lockedUntilMillis)
    val isThrottled = secondsLeft > 0

    AuthScaffold(title = stringResource(R.string.unlock_title), onBack = null, modifier = modifier) {
        Text(stringResource(R.string.unlock_text))

        PasswordField(
            value = uiState.password,
            onValueChange = onPasswordChange,
            label = stringResource(R.string.auth_master_password),
            isError = uiState.isWrongPassword,
            supportingText = if (uiState.isWrongPassword) stringResource(R.string.unlock_wrong_password) else null,
            enabled = !uiState.isUnlocking && !isThrottled,
        )

        if (isThrottled) {
            Text(
                text = pluralStringResource(R.plurals.unlock_throttled, secondsLeft, secondsLeft),
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (uiState.isUnlocking) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            PrimaryButton(
                text = stringResource(R.string.unlock_button),
                onClick = onUnlock,
                enabled = !isThrottled && uiState.password.isNotEmpty(),
            )
        }

        if (uiState.isBiometricEnabled) {
            OutlinedButton(
                onClick = onBiometric,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(imageVector = Icons.Outlined.Fingerprint, contentDescription = null)
                Text(text = stringResource(R.string.unlock_biometric_button))
            }
        }

        if (uiState.canRecoverWithSeed) {
            LinkButton(
                text = stringResource(R.string.unlock_forgot_password),
                onClick = onForgotPassword,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        } else {
            Text(
                text = stringResource(R.string.unlock_no_recovery),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun rememberSecondsLeft(lockedUntilMillis: Long): Int {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(lockedUntilMillis) {
        now = System.currentTimeMillis()
        while (now < lockedUntilMillis) {
            delay(MILLIS_IN_SECOND)
            now = System.currentTimeMillis()
        }
    }

    val millisLeft = lockedUntilMillis - now
    return if (millisLeft <= 0) 0 else ((millisLeft + MILLIS_IN_SECOND - 1) / MILLIS_IN_SECOND).toInt()
}
