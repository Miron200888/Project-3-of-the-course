package ru.sibsiu.passnote.feature.auth.onboarding

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.sibsiu.passnote.core.common.password.PasswordStrengthEstimator
import ru.sibsiu.passnote.core.database.vault.VaultMode
import ru.sibsiu.passnote.core.database.vault.VaultState
import ru.sibsiu.passnote.feature.auth.GOOD_PASSWORD
import ru.sibsiu.passnote.feature.auth.MainDispatcherRule
import ru.sibsiu.passnote.feature.auth.VaultFixture
import ru.sibsiu.passnote.feature.auth.awaitState

class OnboardingViewModelTest {
    @get:Rule
    internal val mainDispatcherRule = MainDispatcherRule()

    private val fixture = VaultFixture()

    @Test
    fun `demo opens only a local vault even with biometrics available`() =
        runBlocking {
            val viewModel = newViewModel(isBiometricAvailable = true)
            viewModel.onPasswordChange(GOOD_PASSWORD)
            viewModel.onPasswordRepeatChange(GOOD_PASSWORD)
            viewModel.createLocalOnly()

            val state = viewModel.uiState.awaitState { it.isFinished }
            assertEquals(VaultState.Unlocked(VaultMode.LOCAL, isBiometricEnabled = false), fixture.manager.state.value)
            assertNull(fixture.storage.keys.seedWrap)
            assertTrue(state.mnemonic.isEmpty())
            assertTrue(state.password.isEmpty() && state.passwordRepeat.isEmpty())
        }

    @Test
    fun `demo requires matching master passwords`() {
        val viewModel = newViewModel()
        viewModel.onPasswordChange(GOOD_PASSWORD)
        viewModel.createLocalOnly()
        assertEquals(PasswordError.MISMATCH, viewModel.uiState.value.passwordError)
        assertEquals(VaultState.NotCreated, fixture.manager.state.value)
    }

    private fun newViewModel(isBiometricAvailable: Boolean = false): OnboardingViewModel {
        runBlocking { fixture.manager.initialize() }
        return OnboardingViewModel(fixture.manager, PasswordStrengthEstimator()) { isBiometricAvailable }
    }

    private fun OnboardingViewModel.enterPassword(
        password: String,
        repeat: String = password,
    ) {
        onPasswordChange(password)
        onPasswordRepeatChange(repeat)
        onCreateVault()
    }

    private fun OnboardingViewModel.confirmSeedCorrectly() {
        onSeedWrittenDownChange(true)
        onSeedContinue()
        uiState.value.confirmPositions.forEachIndexed { index, position ->
            onConfirmInputChange(index, " ${uiState.value.mnemonic[position].uppercase()} ")
        }
        onConfirmContinue()
    }

    @Test
    fun `local mode shows a warning before the password step`() {
        val viewModel = newViewModel()

        viewModel.onChooseLocal()
        assertEquals(OnboardingStep.LOCAL_WARNING, viewModel.uiState.value.step)

        viewModel.onLocalWarningAccepted()
        assertEquals(OnboardingStep.PASSWORD, viewModel.uiState.value.step)
    }

    @Test
    fun `local mode creates a vault without a seed phrase`() =
        runBlocking {
            val viewModel = newViewModel()
            viewModel.onChooseLocal()
            viewModel.onLocalWarningAccepted()

            viewModel.enterPassword(GOOD_PASSWORD)
            val state = viewModel.uiState.awaitState { it.isFinished }

            assertEquals(VaultState.Unlocked(VaultMode.LOCAL, isBiometricEnabled = false), fixture.manager.state.value)
            assertNull(fixture.storage.keys.seedWrap)
            assertEquals("", state.password)
        }

    @Test
    fun `account mode shows twelve words and asks to confirm three of them`() {
        val viewModel = newViewModel()

        viewModel.onChooseAccount()
        assertEquals(12, viewModel.uiState.value.mnemonic.size)

        viewModel.onSeedContinue()
        assertEquals(OnboardingStep.SEED_SHOW, viewModel.uiState.value.step)

        viewModel.onSeedWrittenDownChange(true)
        viewModel.onSeedContinue()
        assertEquals(OnboardingStep.SEED_CONFIRM, viewModel.uiState.value.step)
        assertEquals(
            3,
            viewModel.uiState.value.confirmPositions
                .distinct()
                .size,
        )
    }

    @Test
    fun `wrong confirmation words do not let the user continue`() {
        val viewModel = newViewModel()
        viewModel.onChooseAccount()
        viewModel.onSeedWrittenDownChange(true)
        viewModel.onSeedContinue()

        repeat(3) { viewModel.onConfirmInputChange(it, "неверно") }
        viewModel.onConfirmContinue()

        assertTrue(viewModel.uiState.value.isConfirmError)
        assertEquals(OnboardingStep.SEED_CONFIRM, viewModel.uiState.value.step)
    }

    @Test
    fun `account mode creates a vault that the shown phrase can recover`() =
        runBlocking {
            val viewModel = newViewModel()
            viewModel.onChooseAccount()
            val mnemonic = viewModel.uiState.value.mnemonic
            viewModel.confirmSeedCorrectly()

            viewModel.enterPassword(GOOD_PASSWORD)
            val state = viewModel.uiState.awaitState { it.isFinished }

            assertEquals(
                VaultState.Unlocked(VaultMode.ACCOUNT, isBiometricEnabled = false),
                fixture.manager.state.value,
            )
            assertTrue(state.mnemonic.isEmpty())
            fixture.manager.lock()
            assertTrue(fixture.manager.resetPasswordWithMnemonic(mnemonic, "другой-пароль-43".toCharArray()))
        }

    @Test
    fun `weak password is rejected`() {
        val viewModel = newViewModel()
        viewModel.onChooseLocal()
        viewModel.onLocalWarningAccepted()

        viewModel.enterPassword("12345678")

        assertEquals(PasswordError.TOO_WEAK, viewModel.uiState.value.passwordError)
        assertEquals(VaultState.NotCreated, fixture.manager.state.value)
    }

    @Test
    fun `different passwords are rejected`() {
        val viewModel = newViewModel()
        viewModel.onChooseLocal()
        viewModel.onLocalWarningAccepted()

        viewModel.enterPassword(GOOD_PASSWORD, repeat = "$GOOD_PASSWORD!")

        assertEquals(PasswordError.MISMATCH, viewModel.uiState.value.passwordError)
        assertEquals(VaultState.NotCreated, fixture.manager.state.value)
    }

    @Test
    fun `biometric step is offered only when biometrics are available`() =
        runBlocking {
            val viewModel = newViewModel(isBiometricAvailable = true)
            viewModel.onChooseLocal()
            viewModel.onLocalWarningAccepted()

            viewModel.enterPassword(GOOD_PASSWORD)
            val state = viewModel.uiState.awaitState { it.step == OnboardingStep.BIOMETRIC }
            assertFalse(state.isFinished)

            viewModel.onBiometricSkipped()
            assertTrue(viewModel.uiState.value.isFinished)
        }

    @Test
    fun `back from the password step in account mode returns to the phrase`() {
        val viewModel = newViewModel()
        viewModel.onChooseAccount()
        viewModel.confirmSeedCorrectly()

        viewModel.onBack()

        assertEquals(OnboardingStep.SEED_SHOW, viewModel.uiState.value.step)
    }
}
