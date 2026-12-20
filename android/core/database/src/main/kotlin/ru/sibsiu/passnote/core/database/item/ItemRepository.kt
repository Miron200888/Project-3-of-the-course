package ru.sibsiu.passnote.core.database.item

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import ru.sibsiu.passnote.core.database.room.CardDetailsEntity
import ru.sibsiu.passnote.core.database.room.CustomFieldEntity
import ru.sibsiu.passnote.core.database.room.DocumentDetailsEntity
import ru.sibsiu.passnote.core.database.room.ItemBundle
import ru.sibsiu.passnote.core.database.room.ItemDao
import ru.sibsiu.passnote.core.database.room.ItemEntity
import ru.sibsiu.passnote.core.database.room.LoginDetailsEntity
import ru.sibsiu.passnote.core.database.room.PinDetailsEntity
import ru.sibsiu.passnote.core.database.room.SummaryRow
import ru.sibsiu.passnote.core.database.vault.OpenDatabaseProvider
import ru.sibsiu.passnote.core.database.vault.VaultClock
import ru.sibsiu.passnote.core.model.CustomField
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.ItemFilter
import ru.sibsiu.passnote.core.model.ItemSummary
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.model.VaultItem
import java.util.UUID
import javax.inject.Inject

/**
 * Записи хранилища. Пока хранилище заблокировано, потоки отдают пустые значения,
 * а изменяющие операции завершаются ошибкой.
 */
interface ItemRepository {
    /** Число неудалённых записей каждого типа. */
    fun observeCountsByType(): Flow<Map<ItemType, Int>>

    fun observeSummaries(filter: ItemFilter): Flow<List<ItemSummary>>

    /** Запись целиком; `null`, если она удалена или не существует. */
    fun observeItem(id: String): Flow<VaultItem?>

    suspend fun getItem(id: String): VaultItem?

    /**
     * Создаёт запись (если `id` пуст) или обновляет существующую.
     *
     * @return идентификатор сохранённой записи
     */
    suspend fun save(item: VaultItem): String

    suspend fun delete(id: String)

    suspend fun setFavorite(
        id: String,
        isFavorite: Boolean,
    )

    /** Отмечает, что записью только что пользовались: она попадает в «Недавние». */
    suspend fun markUsed(id: String)

    fun observeCategories(): Flow<List<String>>

    fun observeTags(): Flow<List<String>>
}

@OptIn(ExperimentalCoroutinesApi::class)
class RoomItemRepository
    @Inject
    constructor(
        private val databaseProvider: OpenDatabaseProvider,
        private val clock: VaultClock,
    ) : ItemRepository {
        override fun observeCountsByType(): Flow<Map<ItemType, Int>> =
            whenOpen(emptyMap()) { dao ->
                dao.observeCountsByType().map { counts -> counts.associate { it.type to it.count } }
            }

        override fun observeSummaries(filter: ItemFilter): Flow<List<ItemSummary>> =
            whenOpen(emptyList()) { dao ->
                dao
                    .observeSummaries(
                        type = filter.type,
                        favoritesOnly = filter.favoritesOnly,
                        recentOnly = filter.recentOnly,
                        pattern = ItemSearch.likePattern(filter.query),
                    ).map { rows -> rows.map { it.toSummary() } }
            }

        override fun observeItem(id: String): Flow<VaultItem?> =
            whenOpen(null) { dao ->
                dao.observeItem(id).map { entity -> entity?.takeUnless { it.isDeleted }?.let { load(dao, it) } }
            }

        override suspend fun getItem(id: String): VaultItem? {
            val dao = requireDao()
            return dao.getItem(id)?.let { load(dao, it) }
        }

        override suspend fun save(item: VaultItem): String {
            val dao = requireDao()
            val now = clock.nowMillis()
            val id = item.id.ifEmpty { UUID.randomUUID().toString() }
            val existing = dao.getItem(id)
            val tags = item.tags.normalized()
            val category = item.category?.trim()?.takeIf { it.isNotEmpty() }
            val details = item.details

            val entity =
                ItemEntity(
                    id = id,
                    type = item.type,
                    title = item.title.trim(),
                    note = item.note,
                    categoryId = null,
                    searchText = ItemSearch.searchText(item.title, details, category, tags),
                    isFavorite = item.isFavorite,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    lastUsedAt = existing?.lastUsedAt,
                    isDeleted = false,
                    isDirty = true,
                    serverRevision = existing?.serverRevision ?: 0,
                )

            dao.saveItem(
                ItemBundle(
                    item = entity,
                    categoryName = category,
                    login =
                        (details as? ItemDetails.Login)?.let { login ->
                            val previous = dao.getLogin(id)
                            LoginDetailsEntity(
                                itemId = id,
                                username = login.username,
                                password = login.password,
                                url = login.url,
                                passwordChangedAt =
                                    previous?.takeIf { it.password == login.password }?.passwordChangedAt ?: now,
                            )
                        },
                    card =
                        (details as? ItemDetails.Card)?.let {
                            CardDetailsEntity(id, it.number, it.expiry, it.cvv, it.holder)
                        },
                    pin = (details as? ItemDetails.Pin)?.let { PinDetailsEntity(id, it.code) },
                    document = (details as? ItemDetails.Document)?.let { DocumentDetailsEntity(id, it.content) },
                    customFields =
                        item.customFields
                            .filter { it.name.isNotBlank() || it.value.isNotBlank() }
                            .mapIndexed { position, field ->
                                CustomFieldEntity(
                                    itemId = id,
                                    name = field.name.trim(),
                                    value = field.value,
                                    isHidden = field.isHidden,
                                    position = position,
                                )
                            },
                    tagNames = tags,
                ),
            )
            return id
        }

        override suspend fun delete(id: String) {
            requireDao().deleteItem(id, clock.nowMillis())
        }

        override suspend fun setFavorite(
            id: String,
            isFavorite: Boolean,
        ) {
            requireDao().setFavorite(id, isFavorite, clock.nowMillis())
        }

        override suspend fun markUsed(id: String) {
            requireDao().markUsed(id, clock.nowMillis())
        }

        override fun observeCategories(): Flow<List<String>> = whenOpen(emptyList()) { it.observeCategoryNames() }

        override fun observeTags(): Flow<List<String>> = whenOpen(emptyList()) { it.observeTagNames() }

        private fun <T> whenOpen(
            lockedValue: T,
            query: (ItemDao) -> Flow<T>,
        ): Flow<T> =
            databaseProvider.database.flatMapLatest { database ->
                if (database == null) flowOf(lockedValue) else query(database.itemDao())
            }

        private fun requireDao(): ItemDao =
            checkNotNull(databaseProvider.database.value) { "Vault is locked" }.itemDao()

        private suspend fun load(
            dao: ItemDao,
            entity: ItemEntity,
        ): VaultItem {
            val details: ItemDetails =
                when (entity.type) {
                    ItemType.LOGIN -> {
                        dao.getLogin(entity.id).let {
                            ItemDetails.Login(
                                username = it?.username.orEmpty(),
                                password = it?.password.orEmpty(),
                                url = it?.url.orEmpty(),
                                passwordChangedAt = it?.passwordChangedAt ?: entity.createdAt,
                            )
                        }
                    }

                    ItemType.PIN -> {
                        ItemDetails.Pin(code = dao.getPin(entity.id)?.code.orEmpty())
                    }

                    ItemType.DOCUMENT -> {
                        ItemDetails.Document(content = dao.getDocument(entity.id)?.content.orEmpty())
                    }

                    ItemType.CARD -> {
                        dao.getCard(entity.id).let {
                            ItemDetails.Card(
                                number = it?.number.orEmpty(),
                                expiry = it?.expiry.orEmpty(),
                                cvv = it?.cvv.orEmpty(),
                                holder = it?.holder.orEmpty(),
                            )
                        }
                    }
                }
            return VaultItem(
                id = entity.id,
                title = entity.title,
                details = details,
                note = entity.note,
                category = entity.categoryId?.let { dao.getCategoryName(it) },
                tags = dao.getTagNames(entity.id),
                customFields = dao.getCustomFields(entity.id).map { CustomField(it.name, it.value, it.isHidden) },
                isFavorite = entity.isFavorite,
                createdAt = entity.createdAt,
                updatedAt = entity.updatedAt,
                lastUsedAt = entity.lastUsedAt,
            )
        }

        private fun SummaryRow.toSummary(): ItemSummary =
            ItemSummary(
                id = id,
                type = type,
                title = title,
                subtitle = ItemSearch.subtitle(username, cardNumber),
                isFavorite = isFavorite,
            )

        private fun List<String>.normalized(): List<String> = map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
