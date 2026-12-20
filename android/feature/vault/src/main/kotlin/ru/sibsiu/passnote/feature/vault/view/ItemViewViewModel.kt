package ru.sibsiu.passnote.feature.vault.view

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.common.clipboard.SecureClipboard
import ru.sibsiu.passnote.core.database.item.ItemRepository
import ru.sibsiu.passnote.core.model.VaultItem
import ru.sibsiu.passnote.feature.vault.VaultNavArgs
import javax.inject.Inject

/**
 * @property revealedFields ключи секретных полей, которые пользователь открыл для чтения
 * @property copyCount растёт при каждом копировании; экран показывает по нему подсказку
 * @property isClosed запись удалена или не найдена — экран нужно закрыть
 */
data class ItemViewUiState(
    val item: VaultItem? = null,
    val revealedFields: Set<String> = emptySet(),
    val copyCount: Int = 0,
    val isDeleteDialogVisible: Boolean = false,
    val isClosed: Boolean = false,
)

@HiltViewModel
class ItemViewViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val itemRepository: ItemRepository,
        private val clipboard: SecureClipboard,
    ) : ViewModel() {
        private val itemId: String = checkNotNull(savedStateHandle[VaultNavArgs.ITEM_ID])

        private val _uiState = MutableStateFlow(ItemViewUiState())
        val uiState: StateFlow<ItemViewUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch { itemRepository.markUsed(itemId) }
            viewModelScope.launch {
                itemRepository.observeItem(itemId).collect { item ->
                    _uiState.update { it.copy(item = item, isClosed = item == null) }
                }
            }
        }

        fun onToggleReveal(fieldKey: String) {
            _uiState.update { state ->
                val revealed =
                    if (fieldKey in
                        state.revealedFields
                    ) {
                        state.revealedFields - fieldKey
                    } else {
                        state.revealedFields + fieldKey
                    }
                state.copy(revealedFields = revealed)
            }
        }

        fun onCopy(value: String) {
            clipboard.copy(value)
            _uiState.update { it.copy(copyCount = it.copyCount + 1) }
            viewModelScope.launch { itemRepository.markUsed(itemId) }
        }

        fun onToggleFavorite() {
            val item = _uiState.value.item ?: return
            viewModelScope.launch { itemRepository.setFavorite(item.id, !item.isFavorite) }
        }

        fun onDeleteRequested() {
            _uiState.update { it.copy(isDeleteDialogVisible = true) }
        }

        fun onDeleteDismissed() {
            _uiState.update { it.copy(isDeleteDialogVisible = false) }
        }

        fun onDeleteConfirmed() {
            _uiState.update { it.copy(isDeleteDialogVisible = false) }
            viewModelScope.launch { itemRepository.delete(itemId) }
        }
    }
