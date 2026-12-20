package ru.sibsiu.passnote.core.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import ru.sibsiu.passnote.core.database.item.ItemRepository
import ru.sibsiu.passnote.core.database.item.ItemSearch
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.ItemFilter
import ru.sibsiu.passnote.core.model.ItemSummary
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.model.VaultItem

/** Хранит записи в памяти и повторяет правила настоящего репозитория. Только для тестов. */
class FakeItemRepository : ItemRepository {
    private val items = MutableStateFlow<Map<String, VaultItem>>(emptyMap())
    private var nextId = 1

    var now = 1_000L

    val savedItems: List<VaultItem> get() = items.value.values.toList()

    override fun observeCountsByType(): Flow<Map<ItemType, Int>> =
        items.map { all -> all.values.groupingBy { it.type }.eachCount() }

    override fun observeSummaries(filter: ItemFilter): Flow<List<ItemSummary>> =
        items.map { all ->
            val query = filter.query.trim().lowercase()
            val matching =
                all.values
                    .filter { filter.type == null || it.type == filter.type }
                    .filter { !filter.favoritesOnly || it.isFavorite }
                    .filter { !filter.recentOnly || it.lastUsedAt != null }
                    .filter { item ->
                        query.isEmpty() ||
                            ItemSearch.searchText(item.title, item.details, item.category, item.tags).contains(query)
                    }
            val sorted =
                if (filter.recentOnly) {
                    matching.sortedByDescending { it.lastUsedAt }
                } else {
                    matching.sortedBy { it.title.lowercase() }
                }
            sorted.map { it.toSummary() }
        }

    override fun observeItem(id: String): Flow<VaultItem?> = items.map { it[id] }

    override suspend fun getItem(id: String): VaultItem? = items.value[id]

    override suspend fun save(item: VaultItem): String {
        val id = item.id.ifEmpty { "item-${nextId++}" }
        val existing = items.value[id]
        val saved =
            item.copy(
                id = id,
                title = item.title.trim(),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                lastUsedAt = existing?.lastUsedAt,
            )
        items.value = items.value + (id to saved)
        return id
    }

    override suspend fun delete(id: String) {
        items.value = items.value - id
    }

    override suspend fun setFavorite(
        id: String,
        isFavorite: Boolean,
    ) {
        update(id) { it.copy(isFavorite = isFavorite) }
    }

    override suspend fun markUsed(id: String) {
        update(id) { it.copy(lastUsedAt = now) }
    }

    override fun observeCategories(): Flow<List<String>> =
        items.map { all ->
            all.values
                .mapNotNull { it.category }
                .distinct()
                .sorted()
        }

    override fun observeTags(): Flow<List<String>> =
        items.map { all ->
            all.values
                .flatMap { it.tags }
                .distinct()
                .sorted()
        }

    private fun update(
        id: String,
        change: (VaultItem) -> VaultItem,
    ) {
        val item = items.value[id] ?: return
        items.value = items.value + (id to change(item))
    }

    private fun VaultItem.toSummary(): ItemSummary {
        val login = details as? ItemDetails.Login
        val card = details as? ItemDetails.Card
        return ItemSummary(id, type, title, ItemSearch.subtitle(login?.username, card?.number), isFavorite)
    }
}
