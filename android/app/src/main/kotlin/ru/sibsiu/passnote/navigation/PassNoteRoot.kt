package ru.sibsiu.passnote.navigation

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import ru.sibsiu.passnote.core.database.vault.VaultState
import ru.sibsiu.passnote.core.ui.theme.LocalDemoMode
import ru.sibsiu.passnote.feature.auth.onboarding.LocalSetupRoute
import ru.sibsiu.passnote.feature.auth.onboarding.OnboardingRoute
import ru.sibsiu.passnote.feature.auth.recovery.RecoveryRoute
import ru.sibsiu.passnote.feature.auth.unlock.UnlockRoute

@Composable
fun PassNoteRoot(
    vaultState: VaultState,
    onLockRequested: () -> Unit,
) {
    if (LocalDemoMode.current) {
        when (vaultState) {
            VaultState.Loading -> Spacer(Modifier)
            VaultState.NotCreated -> LocalSetupRoute()
            is VaultState.Locked -> UnlockRoute(onForgotPassword = {})
            is VaultState.Unlocked -> PassNoteApp(onLockRequested = onLockRequested)
        }
        return
    }

    var isOnboarding by rememberSaveable { mutableStateOf(false) }
    var isRecovering by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(vaultState) {
        when (vaultState) {
            VaultState.NotCreated -> isOnboarding = true
            is VaultState.Locked -> isOnboarding = false
            is VaultState.Unlocked -> isRecovering = false
            VaultState.Loading -> Unit
        }
    }

    when (vaultState) {
        VaultState.Loading -> {
            Spacer(Modifier)
        }

        VaultState.NotCreated -> {
            OnboardingRoute(onFinished = { isOnboarding = false })
        }

        is VaultState.Locked -> {
            if (isRecovering) {
                RecoveryRoute(onClose = { isRecovering = false })
            } else {
                UnlockRoute(onForgotPassword = { isRecovering = true })
            }
        }

        is VaultState.Unlocked -> {
            if (isOnboarding) {
                OnboardingRoute(onFinished = { isOnboarding = false })
            } else {
                PassNoteApp(onLockRequested = onLockRequested)
            }
        }
    }
}
