package ru.sibsiu.passnote.feature.vault.edit

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.sibsiu.passnote.core.model.CustomField
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.model.VaultItem
import ru.sibsiu.passnote.core.testing.FakeItemRepository
import ru.sibsiu.passnote.core.testing.MainDispatcherRule
import ru.sibsiu.passnote.feature.vault.VaultNavArgs

class ItemEditViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeItemRepository()

    private fun newItemViewModel(type: ItemType? = null) =
        ItemEditViewModel(SavedStateHandle(mapOf(VaultNavArgs.TYPE to type?.name)), repository)

    private fun editViewModel(id: String) =
        ItemEditViewModel(SavedStateHandle(mapOf(VaultNavArgs.ITEM_ID to id)), repository)

    @Test
    fun `saving without a title shows an error and saves nothing`() {
        val viewModel = newItemViewModel()
        viewModel.onValueChange(EditField.PASSWORD, "secret")
        viewModel.onTabSelected(ItemEditTab.EXTRA)

        viewModel.onSave()

        val state = viewModel.uiState.value
        assertTrue(state.isTitleError)
        assertEquals(ItemEditTab.MAIN, state.selectedTab)
        assertFalse(state.isSaved)
        assertTrue(repository.savedItems.isEmpty())
    }

    @Test
    fun `typing a title clears the error`() {
        val viewModel = newItemViewModel()
        viewModel.onSave()

        viewModel.onValueChange(EditField.TITLE, "Почта Яндекса")

        assertFalse(viewModel.uiState.value.isTitleError)
    }

    @Test
    fun `login is saved with all its fields`() {
        val viewModel = newItemViewModel()
        viewModel.onValueChange(EditField.TITLE, " Почта Яндекса ")
        viewModel.onValueChange(EditField.USERNAME, "kon@yandex.ru")
        viewModel.onValueChange(EditField.PASSWORD, " пароль с пробелами ")
        viewModel.onValueChange(EditField.URL, "yandex.ru")
        viewModel.onValueChange(EditField.NOTE, "Основная почта")
        viewModel.onValueChange(EditField.CATEGORY, "Учёба")
        viewModel.onValueChange(EditField.TAGS, "почта, учёба, , почта")
        viewModel.onFavoriteChange(true)

        viewModel.onSave()

        val saved = repository.savedItems.single()
        assertTrue(viewModel.uiState.value.isSaved)
        assertEquals("Почта Яндекса", saved.title)
        assertEquals(ItemDetails.Login("kon@yandex.ru", " пароль с пробелами ", "yandex.ru"), saved.details)
        assertEquals("Основная почта", saved.note)
        assertEquals("Учёба", saved.category)
        assertEquals(listOf("почта", "учёба"), saved.tags)
        assertTrue(saved.isFavorite)
    }

    @Test
    fun `card is saved with card fields only`() {
        val viewModel = newItemViewModel(ItemType.CARD)
        viewModel.onValueChange(EditField.TITLE, "Карта Сбера")
        viewModel.onValueChange(EditField.CARD_NUMBER, "4242 4242 4242 4242")
        viewModel.onValueChange(EditField.CARD_EXPIRY, "12/29")
        viewModel.onValueChange(EditField.CARD_CVV, "123")
        viewModel.onValueChange(EditField.CARD_HOLDER, "KON TEST")

        viewModel.onSave()

        assertEquals(
            ItemDetails.Card("4242 4242 4242 4242", "12/29", "123", "KON TEST"),
            repository.savedItems.single().details,
        )
    }

    @Test
    fun `pin and document are saved with their own fields`() {
        val pin = newItemViewModel(ItemType.PIN)
        pin.onValueChange(EditField.TITLE, "Домофон")
        pin.onValueChange(EditField.PIN_CODE, "1234")
        pin.onSave()

        val document = newItemViewModel(ItemType.DOCUMENT)
        document.onValueChange(EditField.TITLE, "Паспорт")
        document.onValueChange(EditField.DOCUMENT_CONTENT, "32 04 123456")
        document.onSave()

        val details = repository.savedItems.map { it.details }
        assertTrue(ItemDetails.Pin("1234") in details)
        assertTrue(ItemDetails.Document("32 04 123456") in details)
    }

    @Test
    fun `type from the tile is preselected and can be changed for a new item`() {
        val viewModel = newItemViewModel(ItemType.PIN)
        assertEquals(ItemType.PIN, viewModel.uiState.value.type)

        viewModel.onTypeChange(ItemType.CARD)

        assertEquals(ItemType.CARD, viewModel.uiState.value.type)
    }

    @Test
    fun `custom fields can be added changed and removed`() {
        val viewModel = newItemViewModel()
        viewModel.onValueChange(EditField.TITLE, "Госуслуги")
        viewModel.onAddCustomField()
        viewModel.onAddCustomField()
        viewModel.onAddCustomField()
        viewModel.onCustomFieldChange(0, CustomFieldInput("Кодовое слово", "самовар", isHidden = true))
        viewModel.onCustomFieldChange(1, CustomFieldInput("СНИЛС", "123-456", isHidden = false))
        viewModel.onRemoveCustomField(1)

        viewModel.onSave()

        assertEquals(
            listOf(CustomField("Кодовое слово", "самовар", isHidden = true)),
            repository.savedItems.single().customFields,
        )
    }

    @Test
    fun `existing item is loaded into the form`() {
        val id =
            runBlocking {
                repository.save(
                    VaultItem(
                        title = "Почта Яндекса",
                        details = ItemDetails.Login("kon@yandex.ru", "secret", "yandex.ru"),
                        note = "Основная",
                        category = "Учёба",
                        tags = listOf("почта", "учёба"),
                        customFields = listOf(CustomField("Кодовое слово", "самовар", isHidden = true)),
                        isFavorite = true,
                    ),
                )
            }

        val state = editViewModel(id).uiState.value

        assertTrue(state.isEditing)
        assertEquals(ItemType.LOGIN, state.type)
        assertEquals("Почта Яндекса", state.value(EditField.TITLE))
        assertEquals("kon@yandex.ru", state.value(EditField.USERNAME))
        assertEquals("secret", state.value(EditField.PASSWORD))
        assertEquals("почта, учёба", state.value(EditField.TAGS))
        assertEquals("Учёба", state.value(EditField.CATEGORY))
        assertEquals(listOf(CustomFieldInput("Кодовое слово", "самовар", isHidden = true)), state.customFields)
        assertTrue(state.isFavorite)
    }

    @Test
    fun `editing updates the same item and cannot change its type`() {
        val id =
            runBlocking { repository.save(VaultItem(title = "Почта", details = ItemDetails.Login(password = "old"))) }
        val viewModel = editViewModel(id)

        viewModel.onTypeChange(ItemType.CARD)
        viewModel.onValueChange(EditField.PASSWORD, "new")
        viewModel.onSave()

        val saved = repository.savedItems.single()
        assertEquals(id, saved.id)
        assertEquals(ItemDetails.Login(password = "new"), saved.details)
    }

    @Test
    fun `existing categories are offered as suggestions`() {
        runBlocking { repository.save(VaultItem(title = "Почта", details = ItemDetails.Login(), category = "Учёба")) }

        val viewModel = newItemViewModel()

        assertEquals(listOf("Учёба"), viewModel.uiState.value.categorySuggestions)
    }

    @Test
    fun `secret is hidden by default and can be shown`() {
        val viewModel = newItemViewModel()
        assertFalse(viewModel.uiState.value.isSecretVisible)

        viewModel.onToggleSecretVisibility()

        assertTrue(viewModel.uiState.value.isSecretVisible)
    }
}
