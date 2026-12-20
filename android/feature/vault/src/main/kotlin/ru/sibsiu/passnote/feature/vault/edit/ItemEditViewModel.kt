package ru.sibsiu.passnote.feature.vault.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.database.item.ItemRepository
import ru.sibsiu.passnote.core.model.CustomField
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.model.VaultItem
import ru.sibsiu.passnote.feature.vault.VaultNavArgs
import javax.inject.Inject

enum class ItemEditTab {
    MAIN,
    EXTRA,
}

/** Текстовые поля формы. Какие из них показаны, зависит от типа записи. */
enum class EditField {
    TITLE,
    USERNAME,
    PASSWORD,
    URL,
    CARD_NUMBER,
    CARD_EXPIRY,
    CARD_CVV,
    CARD_HOLDER,
    PIN_CODE,
    DOCUMENT_CONTENT,
    NOTE,
    CATEGORY,
    TAGS,
}

data class CustomFieldInput(
    val name: String = "",
    val value: String = "",
    val isHidden: Boolean = false,
)

/**
 * @property values текст каждого поля формы; отсутствующее поле считается пустым
 * @property isSecretVisible показан ли главный секрет записи: пароль, CVV или код
 */
data class ItemEditUiState(
    val isEditing: Boolean = false,
    val selectedTab: ItemEditTab = ItemEditTab.MAIN,
    val type: ItemType = ItemType.LOGIN,
    val values: Map<EditField, String> = emptyMap(),
    val isSecretVisible: Boolean = false,
    val isTitleError: Boolean = false,
    val isFavorite: Boolean = false,
    val customFields: List<CustomFieldInput> = emptyList(),
    val categorySuggestions: List<String> = emptyList(),
    val isSaved: Boolean = false,
) {
    fun value(field: EditField): String = values[field].orEmpty()
}

@HiltViewModel
class ItemEditViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val itemRepository: ItemRepository,
    ) : ViewModel() {
        private val itemId: String? = savedStateHandle[VaultNavArgs.ITEM_ID]
        private val initialType =
            ItemType.entries.firstOrNull { it.name == savedStateHandle[VaultNavArgs.TYPE] } ?: ItemType.LOGIN

        private val _uiState = MutableStateFlow(ItemEditUiState(isEditing = itemId != null, type = initialType))
        val uiState: StateFlow<ItemEditUiState> = _uiState.asStateFlow()

        init {
            if (itemId != null) {
                viewModelScope.launch { itemRepository.getItem(itemId)?.let(::showItem) }
            }
            viewModelScope.launch {
                itemRepository.observeCategories().collect { categories ->
                    _uiState.update { it.copy(categorySuggestions = categories) }
                }
            }
        }

        fun onTabSelected(tab: ItemEditTab) {
            _uiState.update { it.copy(selectedTab = tab) }
        }

        /** Тип можно выбрать только у новой записи: у сохранённой он не меняется. */
        fun onTypeChange(type: ItemType) {
            _uiState.update { if (it.isEditing) it else it.copy(type = type, isSecretVisible = false) }
        }

        fun onValueChange(
            field: EditField,
            value: String,
        ) {
            _uiState.update {
                it.copy(
                    values = it.values + (field to value),
                    isTitleError = if (field == EditField.TITLE) false else it.isTitleError,
                )
            }
        }

        fun onToggleSecretVisibility() {
            _uiState.update { it.copy(isSecretVisible = !it.isSecretVisible) }
        }

        fun onFavoriteChange(isFavorite: Boolean) {
            _uiState.update { it.copy(isFavorite = isFavorite) }
        }

        fun onAddCustomField() {
            _uiState.update { it.copy(customFields = it.customFields + CustomFieldInput()) }
        }

        fun onCustomFieldChange(
            index: Int,
            field: CustomFieldInput,
        ) {
            _uiState.update { state ->
                state.copy(customFields = state.customFields.toMutableList().also { it[index] = field })
            }
        }

        fun onRemoveCustomField(index: Int) {
            _uiState.update { state ->
                state.copy(customFields = state.customFields.filterIndexed { position, _ -> position != index })
            }
        }

        fun onSave() {
            val state = _uiState.value
            if (state.value(EditField.TITLE).isBlank()) {
                _uiState.update { it.copy(isTitleError = true, selectedTab = ItemEditTab.MAIN) }
                return
            }
            viewModelScope.launch {
                itemRepository.save(state.toItem())
                _uiState.update { it.copy(isSaved = true) }
            }
        }

        private fun showItem(item: VaultItem) {
            val values = mutableMapOf(EditField.TITLE to item.title, EditField.NOTE to item.note)
            values[EditField.CATEGORY] = item.category.orEmpty()
            values[EditField.TAGS] = item.tags.joinToString(", ")
            when (val details = item.details) {
                is ItemDetails.Login -> {
                    values[EditField.USERNAME] = details.username
                    values[EditField.PASSWORD] = details.password
                    values[EditField.URL] = details.url
                }

                is ItemDetails.Card -> {
                    values[EditField.CARD_NUMBER] = details.number
                    values[EditField.CARD_EXPIRY] = details.expiry
                    values[EditField.CARD_CVV] = details.cvv
                    values[EditField.CARD_HOLDER] = details.holder
                }

                is ItemDetails.Pin -> {
                    values[EditField.PIN_CODE] = details.code
                }

                is ItemDetails.Document -> {
                    values[EditField.DOCUMENT_CONTENT] = details.content
                }
            }
            _uiState.update { state ->
                state.copy(
                    type = item.type,
                    values = values,
                    isFavorite = item.isFavorite,
                    customFields = item.customFields.map { CustomFieldInput(it.name, it.value, it.isHidden) },
                )
            }
        }

        private fun ItemEditUiState.toItem(): VaultItem {
            val details: ItemDetails =
                when (type) {
                    ItemType.LOGIN -> {
                        ItemDetails.Login(
                            username = value(EditField.USERNAME).trim(),
                            password = value(EditField.PASSWORD),
                            url = value(EditField.URL).trim(),
                        )
                    }

                    ItemType.CARD -> {
                        ItemDetails.Card(
                            number = value(EditField.CARD_NUMBER).trim(),
                            expiry = value(EditField.CARD_EXPIRY).trim(),
                            cvv = value(EditField.CARD_CVV).trim(),
                            holder = value(EditField.CARD_HOLDER).trim(),
                        )
                    }

                    ItemType.PIN -> {
                        ItemDetails.Pin(code = value(EditField.PIN_CODE))
                    }

                    ItemType.DOCUMENT -> {
                        ItemDetails.Document(content = value(EditField.DOCUMENT_CONTENT))
                    }
                }
            return VaultItem(
                id = itemId.orEmpty(),
                title = value(EditField.TITLE).trim(),
                details = details,
                note = value(EditField.NOTE),
                category = value(EditField.CATEGORY).trim().takeIf { it.isNotEmpty() },
                tags =
                    value(EditField.TAGS)
                        .split(',')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct(),
                customFields =
                    customFields
                        .filter { it.name.isNotBlank() || it.value.isNotBlank() }
                        .map { CustomField(it.name.trim(), it.value, it.isHidden) },
                isFavorite = isFavorite,
            )
        }
    }
