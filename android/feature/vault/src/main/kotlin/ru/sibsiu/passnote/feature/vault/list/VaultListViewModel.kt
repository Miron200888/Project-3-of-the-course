package ru.sibsiu.passnote.feature.vault.list

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.database.item.ItemRepository
import ru.sibsiu.passnote.core.model.ItemFilter
import ru.sibsiu.passnote.core.model.ItemSummary
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.feature.vault.VaultNavArgs
import javax.inject.Inject

/** Раздел списка: все записи, избранное, недавние или один из типов. */
enum class VaultSection(
    val type: ItemType?,
) {
    ALL(null),
    FAVORITES(null),
    RECENT(null),
    LOGIN(ItemType.LOGIN),
    PIN(ItemType.PIN),
    DOCUMENT(ItemType.DOCUMENT),
    CARD(ItemType.CARD),
}

data class VaultListUiState(
    val query: String = "",
    val section: VaultSection = VaultSection.ALL,
    val items: List<ItemSummary> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class VaultListViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val itemRepository: ItemRepository,
    ) : ViewModel() {
        private val initialSection =
            VaultSection.entries.firstOrNull { it.type != null && it.type.name == savedStateHandle[VaultNavArgs.TYPE] }
                ?: VaultSection.ALL

        private val query = MutableStateFlow("")
        private val section = MutableStateFlow(initialSection)

        private val items =
            combine(query, section) { currentQuery, currentSection ->
                ItemFilter(
                    type = currentSection.type,
                    favoritesOnly = currentSection == VaultSection.FAVORITES,
                    recentOnly = currentSection == VaultSection.RECENT,
                    query = currentQuery,
                )
            }.flatMapLatest { filter -> itemRepository.observeSummaries(filter) }

        val uiState: StateFlow<VaultListUiState> =
            combine(query, section, items, ::VaultListUiState)
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(5_000),
                    VaultListUiState(section = initialSection),
                )

        fun onQueryChange(newQuery: String) {
            query.value = newQuery
        }

        fun onSectionSelected(newSection: VaultSection) {
            section.value = newSection
        }

        fun onToggleFavorite(item: ItemSummary) {
            viewModelScope.launch { itemRepository.setFavorite(item.id, !item.isFavorite) }
        }
    }
