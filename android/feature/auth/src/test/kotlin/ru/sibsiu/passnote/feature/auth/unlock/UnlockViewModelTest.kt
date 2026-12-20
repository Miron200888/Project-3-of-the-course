package ru.sibsiu.passnote.feature.auth.unlock

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.sibsiu.passnote.core.database.vault.VaultState
import ru.sibsiu.passnote.feature.auth.GOOD_PASSWORD
import ru.sibsiu.passnote.feature.auth.MainDispatcherRule
import ru.sibsiu.passnote.feature.auth.VaultFixture
import ru.sibsiu.passnote.feature.auth.awaitState

class UnlockViewModelTest {
    @get:Rule
    internal val mainDispatcherRule = MainDispatcherRule()

    private val fixture = VaultFixture()

    private fun lockedLocalVault(): UnlockViewModel {
        runBlocking {
            fixture.manager.initialize()
            fixture.manager.createLocalVault(GOOD_PASSWORD.toCharArray())
            fixture.manager.lock()
        }
        return UnlockViewModel(fixture.manager)
    }

    private fun lockedAccountVault(): UnlockViewModel {
        runBlocking {
            fixture.manager.initialize()
            fixture.manager.createAccountVault(fixture.manager.generateMnemonic(), GOOD_PASSWORD.toCharArray())
            fixture.manager.lock()
        }
        return UnlockViewModel(fixture.manager)
    }

    @Test
    fun `correct password unlocks the vault and clears the field`() =
        runBlocking {
            val viewModel = lockedLocalVault()
            viewModel.onPasswordChange(GOOD_PASSWORD)

            viewModel.onUnlock()
            fixture.manager.state.awaitState { it is VaultState.Unlocked }
            val state = viewModel.uiState.awaitState { !it.isUnlocking }

            assertEquals("", state.password)
            assertFalse(state.isWrongPassword)
        }

    @Test
    fun `wrong password shows an error and keeps the vault locked`() =
        runBlocking {
            val viewModel = lockedLocalVault()
            viewModel.onPasswordChange("неверный пароль")

            viewModel.onUnlock()
            val state = viewModel.uiState.awaitState { it.isWrongPassword }

            assertEquals("", state.password)
            assertTrue(fixture.manager.state.value is VaultState.Locked)
        }

    @Test
    fun `fifth wrong password starts the delay shown on the screen`() =
        runBlocking {
            val viewModel = lockedLocalVault()

            repeat(5) {
                viewModel.onPasswordChange("неверный пароль $it")
                viewModel.onUnlock()
                viewModel.uiState.awaitState { state -> state.isWrongPassword && !state.isUnlocking }
            }
            val state = viewModel.uiState.awaitState { it.lockedUntilMillis > 0 }

            assertEquals(fixture.now + 30_000, state.lockedUntilMillis)
        }

    @Test
    fun `seed recovery is not offered for a local vault`() {
        val viewModel = lockedLocalVault()

        assertFalse(viewModel.uiState.value.canRecoverWithSeed)
    }

    @Test
    fun `seed recovery is offered for an account vault`() {
        val viewModel = lockedAccountVault()

        assertTrue(viewModel.uiState.value.canRecoverWithSeed)
        assertFalse(viewModel.uiState.value.isBiometricEnabled)
    }
}
