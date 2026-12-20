package ru.sibsiu.passnote.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.database.item.ItemRepository
import ru.sibsiu.passnote.core.model.ItemFilter
import ru.sibsiu.passnote.core.model.ItemSummary
import ru.sibsiu.passnote.core.model.ItemType
import javax.inject.Inject

data class CategoryCounter(
    val type: ItemType,
    val count: Int,
)

/**
 * @property searchResults найденные записи; пусто, пока строка поиска пуста
 */
data class HomeUiState(
    val searchQuery: String = "",
    val counters: List<CategoryCounter> = TILE_ORDER.map { CategoryCounter(it, 0) },
    val searchResults: List<ItemSummary> = emptyList(),
    val recent: List<ItemSummary> = emptyList(),
) {
    val isSearching: Boolean get() = searchQuery.isNotBlank()
}

private const val RECENT_LIMIT = 3
private val TILE_ORDER = listOf(ItemType.LOGIN, ItemType.PIN, ItemType.DOCUMENT, ItemType.CARD)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val itemRepository: ItemRepository,
    ) : ViewModel() {
        private val searchQuery = MutableStateFlow("")

        private val searchResults =
            searchQuery.flatMapLatest { query ->
                if (query.isBlank()) flowOf(emptyList()) else itemRepository.observeSummaries(ItemFilter(query = query))
            }

        val uiState: StateFlow<HomeUiState> =
            combine(
                searchQuery,
                itemRepository.observeCountsByType(),
                searchResults,
                itemRepository.observeSummaries(ItemFilter(type = ItemType.LOGIN, recentOnly = true)),
            ) { query, counts, results, recent ->
                HomeUiState(
                    searchQuery = query,
                    counters = TILE_ORDER.map { type -> CategoryCounter(type, counts[type] ?: 0) },
                    searchResults = results,
                    recent = recent.take(RECENT_LIMIT),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

        fun onSearchQueryChange(query: String) {
            searchQuery.value = query
        }

        fun onToggleFavorite(item: ItemSummary) {
            viewModelScope.launch { itemRepository.setFavorite(item.id, !item.isFavorite) }
        }
    }
