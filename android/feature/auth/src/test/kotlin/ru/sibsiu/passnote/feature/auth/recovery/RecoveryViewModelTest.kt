package ru.sibsiu.passnote.feature.auth.recovery

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.sibsiu.passnote.core.common.password.PasswordStrengthEstimator
import ru.sibsiu.passnote.core.database.vault.UnlockResult
import ru.sibsiu.passnote.core.database.vault.VaultState
import ru.sibsiu.passnote.feature.auth.GOOD_PASSWORD
import ru.sibsiu.passnote.feature.auth.MainDispatcherRule
import ru.sibsiu.passnote.feature.auth.VaultFixture
import ru.sibsiu.passnote.feature.auth.awaitState

class RecoveryViewModelTest {
    @get:Rule
    internal val mainDispatcherRule = MainDispatcherRule()

    private val fixture = VaultFixture()
    private val mnemonic = fixture.manager.generateMnemonic()
    private val newPassword = "новый-самовар-77"

    private fun lockedAccountVault(): RecoveryViewModel {
        runBlocking {
            fixture.manager.initialize()
            fixture.manager.createAccountVault(mnemonic, GOOD_PASSWORD.toCharArray())
            fixture.manager.lock()
        }
        return RecoveryViewModel(fixture.manager, fixture.bip39, PasswordStrengthEstimator())
    }

    @Test
    fun `typing a prefix shows dictionary suggestions`() {
        val viewModel = lockedAccountVault()

        viewModel.onInputChange("AB")

        assertEquals("ab", viewModel.uiState.value.input)
        assertEquals(listOf("abandon", "ability", "able", "about"), viewModel.uiState.value.suggestions)
    }

    @Test
    fun `suggestions are shown for the last unfinished word only`() {
        val viewModel = lockedAccountVault()

        viewModel.onInputChange("abandon zo")
        assertEquals(listOf("zone", "zoo"), viewModel.uiState.value.suggestions)

        viewModel.onInputChange("abandon zoo ")
        assertTrue(
            viewModel.uiState.value.suggestions
                .isEmpty(),
        )
    }

    @Test
    fun `tapping a suggestion replaces the unfinished word`() {
        val viewModel = lockedAccountVault()
        viewModel.onInputChange("abandon zo")

        viewModel.onSuggestionSelected("zoo")

        assertEquals("abandon zoo ", viewModel.uiState.value.input)
        assertEquals(listOf("abandon", "zoo"), viewModel.uiState.value.words)
    }

    @Test
    fun `typing word by word never duplicates words`() {
        val viewModel = lockedAccountVault()
        val typed = StringBuilder()

        "abandon zoo able ".forEach { char ->
            typed.append(char)
            viewModel.onInputChange(typed.toString())
        }

        assertEquals(listOf("abandon", "zoo", "able"), viewModel.uiState.value.words)
    }

    @Test
    fun `whole phrase can be pasted at once`() {
        val viewModel = lockedAccountVault()

        viewModel.onInputChange(mnemonic.joinToString("  ").uppercase() + "\n")

        assertEquals(mnemonic, viewModel.uiState.value.words)
        assertTrue(viewModel.uiState.value.isPhraseComplete)
    }

    @Test
    fun `editing the text updates the words`() {
        val viewModel = lockedAccountVault()
        viewModel.onInputChange("abandon zoo ")

        viewModel.onInputChange("abandon ")

        assertEquals(listOf("abandon"), viewModel.uiState.value.words)
    }

    @Test
    fun `leaving the screen erases the entered phrase`() {
        val viewModel = lockedAccountVault()
        viewModel.onInputChange("abandon zoo ")

        val handledInside = viewModel.onBack()

        assertFalse(handledInside)
        assertEquals(RecoveryUiState(), viewModel.uiState.value)
    }

    @Test
    fun `phrase with a wrong checksum is rejected before the password step`() {
        val viewModel = lockedAccountVault()
        viewModel.onInputChange(List(12) { "abandon" }.joinToString(" "))

        viewModel.onPhraseContinue()

        assertEquals(PhraseError.INVALID_PHRASE, viewModel.uiState.value.phraseError)
        assertEquals(RecoveryStep.PHRASE, viewModel.uiState.value.step)
    }

    @Test
    fun `phrase with a word outside the dictionary is rejected`() {
        val viewModel = lockedAccountVault()
        viewModel.onInputChange((mnemonic.dropLast(1) + "пароль").joinToString(" "))

        viewModel.onPhraseContinue()

        assertEquals(PhraseError.INVALID_PHRASE, viewModel.uiState.value.phraseError)
    }

    @Test
    fun `incomplete phrase cannot be continued`() {
        val viewModel = lockedAccountVault()
        viewModel.onInputChange(mnemonic.take(11).joinToString(" "))

        viewModel.onPhraseContinue()

        assertFalse(viewModel.uiState.value.isPhraseComplete)
        assertEquals(RecoveryStep.PHRASE, viewModel.uiState.value.step)
    }

    @Test
    fun `correct phrase sets a new password and opens the vault`() =
        runBlocking {
            val viewModel = lockedAccountVault()
            viewModel.onInputChange(mnemonic.joinToString(" "))
            viewModel.onPhraseContinue()
            assertEquals(RecoveryStep.PASSWORD, viewModel.uiState.value.step)

            viewModel.onPasswordChange(newPassword)
            viewModel.onPasswordRepeatChange(newPassword)
            viewModel.onSubmit()
            fixture.manager.state.awaitState { it is VaultState.Unlocked }

            fixture.manager.lock()
            assertEquals(UnlockResult.WrongPassword(0), fixture.manager.unlockWithPassword(GOOD_PASSWORD.toCharArray()))
            assertEquals(UnlockResult.Success, fixture.manager.unlockWithPassword(newPassword.toCharArray()))
        }

    @Test
    fun `valid phrase of another account is rejected`() =
        runBlocking {
            val viewModel = lockedAccountVault()
            val foreignPhrase = fixture.manager.generateMnemonic()
            viewModel.onInputChange(foreignPhrase.joinToString(" "))
            viewModel.onPhraseContinue()

            viewModel.onPasswordChange(newPassword)
            viewModel.onPasswordRepeatChange(newPassword)
            viewModel.onSubmit()
            val state = viewModel.uiState.awaitState { it.phraseError != null }

            assertEquals(PhraseError.NOT_THIS_VAULT, state.phraseError)
            assertEquals(RecoveryStep.PHRASE, state.step)
            assertFalse(fixture.database.isOpen)
        }
}
