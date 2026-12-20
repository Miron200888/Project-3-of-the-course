package ru.sibsiu.passnote.core.database.item

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sibsiu.passnote.core.model.ItemDetails

class ItemSearchTest {
    @Test
    fun `search text is lowercase and contains title login url category and tags`() {
        val text =
            ItemSearch.searchText(
                title = " Почта Яндекса ",
                details = ItemDetails.Login(username = "Kon@Yandex.ru", password = "Секрет123", url = "Yandex.ru"),
                category = "Учёба",
                tags = listOf("Почта", "ВУЗ"),
            )

        assertEquals("почта яндекса kon@yandex.ru yandex.ru учёба почта вуз", text)
    }

    @Test
    fun `secrets never get into the search text`() {
        val login = ItemSearch.searchText("Почта", ItemDetails.Login(password = "Секрет123"), null, emptyList())
        val card =
            ItemSearch.searchText(
                "Карта",
                ItemDetails.Card(number = "4242424242424242", cvv = "987"),
                null,
                emptyList(),
            )
        val pin = ItemSearch.searchText("Домофон", ItemDetails.Pin("7391"), null, emptyList())
        val document = ItemSearch.searchText("Паспорт", ItemDetails.Document("3204 123456"), null, emptyList())

        assertFalse(login.contains("секрет"))
        assertEquals("карта", card)
        assertEquals("домофон", pin)
        assertEquals("паспорт", document)
    }

    @Test
    fun `like pattern is lowercase and wrapped in wildcards`() {
        assertEquals("%яндекс%", ItemSearch.likePattern("  ЯНДЕКС "))
        assertEquals("", ItemSearch.likePattern("   "))
    }

    @Test
    fun `like wildcards typed by the user are escaped`() {
        assertEquals("%100\\%%", ItemSearch.likePattern("100%"))
        assertEquals("%a\\_b%", ItemSearch.likePattern("a_b"))
        assertEquals("%a\\\\b%", ItemSearch.likePattern("a\\b"))
    }

    @Test
    fun `subtitle prefers the login then the last card digits`() {
        assertEquals("kon@yandex.ru", ItemSearch.subtitle("kon@yandex.ru", null))
        assertEquals("•••• 4242", ItemSearch.subtitle(null, "4242 4242 4242 4242"))
        assertEquals("•••• 4242", ItemSearch.subtitle("", "4242-4242-4242-4242"))
        assertTrue(ItemSearch.subtitle(null, "12").isEmpty())
        assertTrue(ItemSearch.subtitle(null, null).isEmpty())
    }
}
