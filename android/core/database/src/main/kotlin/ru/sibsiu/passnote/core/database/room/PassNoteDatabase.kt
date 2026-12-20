package ru.sibsiu.passnote.core.database.room

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import ru.sibsiu.passnote.core.model.ItemType
import java.util.UUID

/** Всё, что относится к одной записи и сохраняется одной транзакцией. */
class ItemBundle(
    val item: ItemEntity,
    val categoryName: String?,
    val login: LoginDetailsEntity? = null,
    val card: CardDetailsEntity? = null,
    val pin: PinDetailsEntity? = null,
    val document: DocumentDetailsEntity? = null,
    val customFields: List<CustomFieldEntity> = emptyList(),
    val tagNames: List<String> = emptyList(),
)

@Dao
abstract class ItemDao {
    @Query("SELECT type, COUNT(*) AS count FROM items WHERE is_deleted = 0 GROUP BY type")
    abstract fun observeCountsByType(): Flow<List<TypeCount>>

    /**
     * Список записей с отбором по типу, избранному, недавним и строке поиска.
     * Недавние сортируются по времени использования и ограничены [RECENT_LIMIT], остальные — по алфавиту.
     * Поиск идёт по заранее подготовленному полю `search_text` в нижнем регистре,
     * потому что `LIKE` в SQLite не умеет сравнивать кириллицу без учёта регистра.
     */
    @Query(
        """
        SELECT i.id, i.type, i.title, i.is_favorite, l.username AS username, c.number AS card_number
        FROM items i
        LEFT JOIN login_details l ON l.item_id = i.id
        LEFT JOIN card_details c ON c.item_id = i.id
        WHERE i.is_deleted = 0
          AND (:type IS NULL OR i.type = :type)
          AND (:favoritesOnly = 0 OR i.is_favorite = 1)
          AND (:recentOnly = 0 OR i.last_used_at IS NOT NULL)
          AND (:pattern = '' OR i.search_text LIKE :pattern ESCAPE '\')
        ORDER BY
          CASE WHEN :recentOnly = 1 THEN i.last_used_at END DESC,
          i.title COLLATE NOCASE ASC
        LIMIT CASE WHEN :recentOnly = 1 THEN $RECENT_LIMIT ELSE -1 END
        """,
    )
    abstract fun observeSummaries(
        type: ItemType?,
        favoritesOnly: Boolean,
        recentOnly: Boolean,
        pattern: String,
    ): Flow<List<SummaryRow>>

    @Query("SELECT * FROM items WHERE id = :id AND is_deleted = 0")
    abstract suspend fun getItem(id: String): ItemEntity?

    @Query("SELECT * FROM items WHERE id = :id")
    abstract fun observeItem(id: String): Flow<ItemEntity?>

    @Query("SELECT * FROM login_details WHERE item_id = :itemId")
    abstract suspend fun getLogin(itemId: String): LoginDetailsEntity?

    @Query("SELECT * FROM card_details WHERE item_id = :itemId")
    abstract suspend fun getCard(itemId: String): CardDetailsEntity?

    @Query("SELECT * FROM pin_details WHERE item_id = :itemId")
    abstract suspend fun getPin(itemId: String): PinDetailsEntity?

    @Query("SELECT * FROM document_details WHERE item_id = :itemId")
    abstract suspend fun getDocument(itemId: String): DocumentDetailsEntity?

    @Query("SELECT * FROM custom_fields WHERE item_id = :itemId ORDER BY position")
    abstract suspend fun getCustomFields(itemId: String): List<CustomFieldEntity>

    @Query(
        """
        SELECT t.name FROM tags t
        JOIN item_tags it ON it.tag_id = t.id
        WHERE it.item_id = :itemId
        ORDER BY t.name
        """,
    )
    abstract suspend fun getTagNames(itemId: String): List<String>

    @Query("SELECT name FROM categories WHERE id = :id")
    abstract suspend fun getCategoryName(id: String): String?

    @Query("SELECT name FROM categories ORDER BY name")
    abstract fun observeCategoryNames(): Flow<List<String>>

    @Query("SELECT name FROM tags ORDER BY name")
    abstract fun observeTagNames(): Flow<List<String>>

    @Query("UPDATE items SET is_favorite = :isFavorite, is_dirty = 1, updated_at = :now WHERE id = :id")
    abstract suspend fun setFavorite(
        id: String,
        isFavorite: Boolean,
        now: Long,
    )

    @Query("UPDATE items SET last_used_at = :now WHERE id = :id")
    abstract suspend fun markUsed(
        id: String,
        now: Long,
    )

    /** Сохраняет запись со всеми связанными строками. Либо сохраняется всё, либо ничего. */
    @Transaction
    open suspend fun saveItem(bundle: ItemBundle) {
        val itemId = bundle.item.id
        val categoryId = bundle.categoryName?.let { name -> findOrCreateCategory(name) }
        upsertItem(bundle.item.copy(categoryId = categoryId))

        deleteLogin(itemId)
        deleteCard(itemId)
        deletePin(itemId)
        deleteDocument(itemId)
        bundle.login?.let { upsertLogin(it) }
        bundle.card?.let { upsertCard(it) }
        bundle.pin?.let { upsertPin(it) }
        bundle.document?.let { upsertDocument(it) }

        deleteCustomFields(itemId)
        insertCustomFields(bundle.customFields)

        deleteItemTags(itemId)
        bundle.tagNames.forEach { name -> insertItemTag(ItemTagEntity(itemId, findOrCreateTag(name))) }

        deleteUnusedCategories()
        deleteUnusedTags()
    }

    /**
     * Удаляет запись: секреты стираются сразу, а сама строка остаётся пустой «надгробной»
     * отметкой, чтобы синхронизация могла сообщить об удалении серверу.
     */
    @Transaction
    open suspend fun deleteItem(
        id: String,
        now: Long,
    ) {
        deleteLogin(id)
        deleteCard(id)
        deletePin(id)
        deleteDocument(id)
        deleteCustomFields(id)
        deleteItemTags(id)
        markDeleted(id, now)
        deleteUnusedCategories()
        deleteUnusedTags()
    }

    private suspend fun findOrCreateCategory(name: String): String =
        getCategoryId(name) ?: UUID.randomUUID().toString().also { insertCategory(CategoryEntity(it, name)) }

    private suspend fun findOrCreateTag(name: String): String =
        getTagId(name) ?: UUID.randomUUID().toString().also { insertTag(TagEntity(it, name)) }

    @Upsert
    protected abstract suspend fun upsertItem(item: ItemEntity)

    @Upsert
    protected abstract suspend fun upsertLogin(login: LoginDetailsEntity)

    @Upsert
    protected abstract suspend fun upsertCard(card: CardDetailsEntity)

    @Upsert
    protected abstract suspend fun upsertPin(pin: PinDetailsEntity)

    @Upsert
    protected abstract suspend fun upsertDocument(document: DocumentDetailsEntity)

    @Insert
    protected abstract suspend fun insertCustomFields(fields: List<CustomFieldEntity>)

    @Insert
    protected abstract suspend fun insertCategory(category: CategoryEntity)

    @Insert
    protected abstract suspend fun insertTag(tag: TagEntity)

    @Insert
    protected abstract suspend fun insertItemTag(itemTag: ItemTagEntity)

    @Query("SELECT id FROM categories WHERE name = :name")
    protected abstract suspend fun getCategoryId(name: String): String?

    @Query("SELECT id FROM tags WHERE name = :name")
    protected abstract suspend fun getTagId(name: String): String?

    @Query("DELETE FROM login_details WHERE item_id = :itemId")
    protected abstract suspend fun deleteLogin(itemId: String)

    @Query("DELETE FROM card_details WHERE item_id = :itemId")
    protected abstract suspend fun deleteCard(itemId: String)

    @Query("DELETE FROM pin_details WHERE item_id = :itemId")
    protected abstract suspend fun deletePin(itemId: String)

    @Query("DELETE FROM document_details WHERE item_id = :itemId")
    protected abstract suspend fun deleteDocument(itemId: String)

    @Query("DELETE FROM custom_fields WHERE item_id = :itemId")
    protected abstract suspend fun deleteCustomFields(itemId: String)

    @Query("DELETE FROM item_tags WHERE item_id = :itemId")
    protected abstract suspend fun deleteItemTags(itemId: String)

    @Query(
        """
        UPDATE items
        SET is_deleted = 1, is_dirty = 1, title = '', note = '', search_text = '',
            category_id = NULL, is_favorite = 0, last_used_at = NULL, updated_at = :now
        WHERE id = :id
        """,
    )
    protected abstract suspend fun markDeleted(
        id: String,
        now: Long,
    )

    @Query("DELETE FROM categories WHERE id NOT IN (SELECT category_id FROM items WHERE category_id IS NOT NULL)")
    protected abstract suspend fun deleteUnusedCategories()

    @Query("DELETE FROM tags WHERE id NOT IN (SELECT tag_id FROM item_tags)")
    protected abstract suspend fun deleteUnusedTags()

    companion object {
        const val RECENT_LIMIT = 20
    }
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM account WHERE id = ${AccountEntity.SINGLE_ROW_ID}")
    suspend fun get(): AccountEntity?

    @Upsert
    suspend fun upsert(account: AccountEntity)
}

@Database(
    entities = [
        ItemEntity::class,
        LoginDetailsEntity::class,
        CardDetailsEntity::class,
        PinDetailsEntity::class,
        DocumentDetailsEntity::class,
        CustomFieldEntity::class,
        CategoryEntity::class,
        TagEntity::class,
        ItemTagEntity::class,
        AccountEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class PassNoteDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao

    abstract fun accountDao(): AccountDao

    companion object {
        const val FILE_NAME = "vault.db"
    }
}
