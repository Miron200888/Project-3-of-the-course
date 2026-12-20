package ru.sibsiu.passnote.feature.vault.view

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.VaultItem
import ru.sibsiu.passnote.core.testing.FakeItemRepository
import ru.sibsiu.passnote.core.testing.FakeSecureClipboard
import ru.sibsiu.passnote.core.testing.MainDispatcherRule
import ru.sibsiu.passnote.feature.vault.VaultNavArgs

class ItemViewViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeItemRepository()
    private val clipboard = FakeSecureClipboard()

    private val itemId =
        runBlocking {
            repository.save(VaultItem(title = "Почта Яндекса", details = ItemDetails.Login("kon", "secret")))
        }

    private fun newViewModel(id: String = itemId) =
        ItemViewViewModel(SavedStateHandle(mapOf(VaultNavArgs.ITEM_ID to id)), repository, clipboard)

    @Test
    fun `item is shown with secrets hidden and marked as recently used`() {
        val state = newViewModel().uiState.value

        assertEquals("Почта Яндекса", state.item?.title)
        assertTrue(state.revealedFields.isEmpty())
        assertNotNull(state.item?.lastUsedAt)
    }

    @Test
    fun `secret field can be revealed and hidden again`() {
        val viewModel = newViewModel()

        viewModel.onToggleReveal("password")
        assertEquals(setOf("password"), viewModel.uiState.value.revealedFields)

        viewModel.onToggleReveal("password")
        assertTrue(
            viewModel.uiState.value.revealedFields
                .isEmpty(),
        )
    }

    @Test
    fun `copy puts the value into the secure clipboard`() {
        val viewModel = newViewModel()

        viewModel.onCopy("secret")

        assertEquals(listOf("secret"), clipboard.copied)
        assertEquals(1, viewModel.uiState.value.copyCount)
    }

    @Test
    fun `favorite star is toggled`() {
        val viewModel = newViewModel()

        viewModel.onToggleFavorite()

        assertTrue(
            viewModel.uiState.value.item
                ?.isFavorite == true,
        )
    }

    @Test
    fun `delete asks for confirmation first`() {
        val viewModel = newViewModel()

        viewModel.onDeleteRequested()
        assertTrue(viewModel.uiState.value.isDeleteDialogVisible)

        viewModel.onDeleteDismissed()
        assertFalse(viewModel.uiState.value.isDeleteDialogVisible)
        assertEquals(1, repository.savedItems.size)
    }

    @Test
    fun `confirmed delete removes the item and closes the screen`() {
        val viewModel = newViewModel()
        viewModel.onDeleteRequested()

        viewModel.onDeleteConfirmed()

        assertTrue(repository.savedItems.isEmpty())
        assertTrue(viewModel.uiState.value.isClosed)
    }

    @Test
    fun `missing item closes the screen`() {
        assertTrue(newViewModel(id = "нет такой записи").uiState.value.isClosed)
    }
}
