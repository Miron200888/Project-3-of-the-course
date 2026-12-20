package ru.sibsiu.passnote.core.database.item

import android.content.Context
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import ru.sibsiu.passnote.core.database.room.PassNoteDatabase
import ru.sibsiu.passnote.core.database.vault.RoomVaultDatabase
import ru.sibsiu.passnote.core.model.CustomField
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.ItemFilter
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.model.VaultItem

/**
 * Проверяет репозиторий на настоящей базе: Room поверх SQLCipher, файл на диске устройства.
 * Запускается на эмуляторе или телефоне: `gradlew :core:database:connectedDebugAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class RoomItemRepositoryTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseKey = ByteArray(32) { it.toByte() }
    private val vaultDatabase = RoomVaultDatabase(context)
    private var now = 1_000L
    private val repository = RoomItemRepository(vaultDatabase) { now }

    @Before
    fun setUp() {
        vaultDatabase.delete()
        vaultDatabase.open(databaseKey)
    }

    @After
    fun tearDown() {
        vaultDatabase.delete()
    }

    private fun titles(filter: ItemFilter = ItemFilter()): List<String> =
        runBlocking { repository.observeSummaries(filter).first().map { it.title } }

    private fun rowCount(table: String): Int {
        val database = checkNotNull(vaultDatabase.database.value)
        database.query(SimpleSQLiteQuery("SELECT COUNT(*) FROM $table")).use { cursor ->
            cursor.moveToFirst()
            return cursor.getInt(0)
        }
    }

    @Test
    fun everyItemTypeSurvivesSaveAndLoad() =
        runBlocking {
            val items =
                listOf(
                    VaultItem(
                        title = "Почта Яндекса",
                        details = ItemDetails.Login("kon@yandex.ru", "Секрет 123", "yandex.ru"),
                        note = "Основная почта",
                        category = "Учёба",
                        tags = listOf("вуз", "почта"),
                        customFields =
                            listOf(
                                CustomField("Кодовое слово", "самовар", isHidden = true),
                                CustomField("Резервная почта", "kon@mail.ru", isHidden = false),
                            ),
                        isFavorite = true,
                    ),
                    VaultItem(
                        title = "Карта",
                        details = ItemDetails.Card("4242 4242 4242 4242", "12/29", "123", "KON"),
                    ),
                    VaultItem(title = "Домофон", details = ItemDetails.Pin("7391")),
                    VaultItem(title = "Паспорт", details = ItemDetails.Document("32 04 123456")),
                )

            items.forEach { original ->
                val id = repository.save(original)
                val loaded = checkNotNull(repository.getItem(id))

                assertEquals(original.title, loaded.title)
                assertEquals(original.note, loaded.note)
                assertEquals(original.category, loaded.category)
                assertEquals(original.tags, loaded.tags)
                assertEquals(original.customFields, loaded.customFields)
                assertEquals(original.isFavorite, loaded.isFavorite)
                when (val details = original.details) {
                    is ItemDetails.Login -> assertEquals(details.copy(passwordChangedAt = now), loaded.details)
                    else -> assertEquals(details, loaded.details)
                }
            }
        }

    @Test
    fun countsAreGroupedByType() =
        runBlocking {
            repository.save(VaultItem(title = "Почта", details = ItemDetails.Login()))
            repository.save(VaultItem(title = "Госуслуги", details = ItemDetails.Login()))
            repository.save(VaultItem(title = "Паспорт", details = ItemDetails.Document()))

            val counts = repository.observeCountsByType().first()

            assertEquals(mapOf(ItemType.LOGIN to 2, ItemType.DOCUMENT to 1), counts)
        }

    @Test
    fun listIsFilteredByTypeAndFavorites() =
        runBlocking {
            repository.save(VaultItem(title = "Яндекс", details = ItemDetails.Login()))
            repository.save(VaultItem(title = "Госуслуги", details = ItemDetails.Login(), isFavorite = true))
            repository.save(VaultItem(title = "Домофон", details = ItemDetails.Pin("1")))

            assertEquals(listOf("Госуслуги", "Домофон", "Яндекс"), titles())
            assertEquals(listOf("Госуслуги", "Яндекс"), titles(ItemFilter(type = ItemType.LOGIN)))
            assertEquals(listOf("Госуслуги"), titles(ItemFilter(favoritesOnly = true)))
        }

    @Test
    fun recentItemsAreSortedByLastUse() =
        runBlocking {
            val first = repository.save(VaultItem(title = "Первая", details = ItemDetails.Login()))
            val second = repository.save(VaultItem(title = "Вторая", details = ItemDetails.Login()))
            repository.save(VaultItem(title = "Неиспользованная", details = ItemDetails.Login()))
            now = 2_000
            repository.markUsed(first)
            now = 3_000
            repository.markUsed(second)

            assertEquals(listOf("Вторая", "Первая"), titles(ItemFilter(recentOnly = true)))
        }

    @Test
    fun searchIgnoresCaseForCyrillicAndLooksAtLoginUrlCategoryAndTags() =
        runBlocking {
            repository.save(
                VaultItem(
                    title = "Почта Яндекса",
                    details =
                        ItemDetails.Login(
                            username = "Kon@Yandex.ru",
                            password = "Тайна",
                            url = "passport.yandex.ru",
                        ),
                    category = "Учёба",
                    tags = listOf("вуз"),
                ),
            )
            repository.save(VaultItem(title = "Карта Сбера", details = ItemDetails.Card()))

            assertEquals(listOf("Почта Яндекса"), titles(ItemFilter(query = "ЯНДЕКС")))
            assertEquals(listOf("Почта Яндекса"), titles(ItemFilter(query = "kon@")))
            assertEquals(listOf("Почта Яндекса"), titles(ItemFilter(query = "passport")))
            assertEquals(listOf("Почта Яндекса"), titles(ItemFilter(query = "учёба")))
            assertEquals(listOf("Почта Яндекса"), titles(ItemFilter(query = "ВУЗ")))
            assertTrue(titles(ItemFilter(query = "тайна")).isEmpty())
        }

    @Test
    fun percentAndUnderscoreAreSearchedLiterally() =
        runBlocking {
            repository.save(VaultItem(title = "Скидка 100%", details = ItemDetails.Document()))
            repository.save(VaultItem(title = "Скидка 1000", details = ItemDetails.Document()))
            repository.save(VaultItem(title = "user_name", details = ItemDetails.Document()))
            repository.save(VaultItem(title = "username", details = ItemDetails.Document()))

            assertEquals(listOf("Скидка 100%"), titles(ItemFilter(query = "100%")))
            assertEquals(listOf("user_name"), titles(ItemFilter(query = "r_n")))
        }

    @Test
    fun updateKeepsCreationTimeAndTracksPasswordChanges() =
        runBlocking {
            val id = repository.save(VaultItem(title = "Почта", details = ItemDetails.Login(password = "первый")))
            val created = checkNotNull(repository.getItem(id))

            now = 5_000
            repository.save(created.copy(title = "Почта Яндекса"))
            val renamed = checkNotNull(repository.getItem(id))
            assertEquals(1_000L, renamed.createdAt)
            assertEquals(5_000L, renamed.updatedAt)
            assertEquals(1_000L, (renamed.details as ItemDetails.Login).passwordChangedAt)

            now = 9_000
            repository.save(renamed.copy(details = ItemDetails.Login(password = "второй")))
            val changed = checkNotNull(repository.getItem(id))
            assertEquals(9_000L, (changed.details as ItemDetails.Login).passwordChangedAt)
            assertEquals(1, rowCount("items"))
        }

    @Test
    fun deletedItemDisappearsAndItsSecretsAreErased() =
        runBlocking {
            val id =
                repository.save(
                    VaultItem(
                        title = "Почта",
                        details = ItemDetails.Login("kon", "секрет"),
                        note = "заметка",
                        tags = listOf("вуз"),
                        category = "Учёба",
                        customFields = listOf(CustomField("поле", "значение", isHidden = true)),
                    ),
                )

            repository.delete(id)

            assertNull(repository.getItem(id))
            assertNull(repository.observeItem(id).first())
            assertTrue(titles().isEmpty())
            assertTrue(repository.observeCountsByType().first().isEmpty())
            assertEquals(1, rowCount("items"))
            listOf("login_details", "custom_fields", "item_tags", "tags", "categories").forEach { table ->
                assertEquals(table, 0, rowCount(table))
            }
        }

    @Test
    fun unusedCategoriesAndTagsAreRemoved() =
        runBlocking {
            val id =
                repository.save(
                    VaultItem(title = "А", details = ItemDetails.Login(), category = "Учёба", tags = listOf("вуз")),
                )
            repository.save(
                VaultItem(
                    title = "Б",
                    details = ItemDetails.Login(),
                    category = "Учёба",
                    tags = listOf("вуз", "почта"),
                ),
            )
            assertEquals(listOf("Учёба"), repository.observeCategories().first())
            assertEquals(listOf("вуз", "почта"), repository.observeTags().first())

            val item = checkNotNull(repository.getItem(id))
            repository.save(item.copy(category = "Работа", tags = emptyList()))
            assertEquals(listOf("Работа", "Учёба"), repository.observeCategories().first())

            repository.save(item.copy(category = null, tags = emptyList()))
            assertEquals(listOf("Учёба"), repository.observeCategories().first())
        }

    @Test
    fun favoriteFlagAndObservedItemAreUpdated() =
        runBlocking {
            val id = repository.save(VaultItem(title = "Почта", details = ItemDetails.Login()))

            repository.setFavorite(id, true)

            assertTrue(checkNotNull(repository.observeItem(id).first()).isFavorite)
        }

    @Test
    fun databaseFileIsEncryptedAndOpensOnlyWithTheSameKey() =
        runBlocking {
            repository.save(
                VaultItem(title = "Очень заметное название", details = ItemDetails.Login(password = "Секрет")),
            )
            vaultDatabase.close()

            val file = context.getDatabasePath(PassNoteDatabase.FILE_NAME)
            val bytes = file.readBytes()
            assertFalse(String(bytes, Charsets.ISO_8859_1).startsWith("SQLite format 3"))
            assertFalse(String(bytes, Charsets.UTF_8).contains("Очень заметное название"))

            assertThrows(Exception::class.java) { vaultDatabase.open(ByteArray(32) { 7 }) }

            vaultDatabase.open(databaseKey)
            assertEquals(listOf("Очень заметное название"), titles())
        }

    @Test
    fun lockedVaultShowsNothingAndRejectsWrites() =
        runBlocking {
            repository.save(VaultItem(title = "Почта", details = ItemDetails.Login()))

            vaultDatabase.close()

            assertTrue(titles().isEmpty())
            assertTrue(repository.observeCountsByType().first().isEmpty())
            assertThrows(IllegalStateException::class.java) {
                runBlocking { repository.save(VaultItem(title = "Ещё", details = ItemDetails.Login())) }
            }
            assertNotEquals(0L, context.getDatabasePath(PassNoteDatabase.FILE_NAME).length())
        }
}
