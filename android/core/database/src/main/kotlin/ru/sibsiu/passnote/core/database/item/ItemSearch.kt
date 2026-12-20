package ru.sibsiu.passnote.core.database.item

import ru.sibsiu.passnote.core.model.ItemDetails

/** Правила поиска и подписей в списке. Чистые функции без базы — их удобно тестировать. */
object ItemSearch {
    private const val VISIBLE_CARD_DIGITS = 4

    /**
     * Текст, по которому ищется запись: название, логин, адрес сайта, категория и теги
     * в нижнем регистре. Пароли, коды и заметки сюда не попадают.
     */
    fun searchText(
        title: String,
        details: ItemDetails,
        category: String?,
        tags: List<String>,
    ): String {
        val login = details as? ItemDetails.Login
        return (listOf(title, login?.username, login?.url, category) + tags)
            .filterNotNull()
            .filter { it.isNotBlank() }
            .joinToString(" ") { it.trim().lowercase() }
    }

    /**
     * Превращает строку поиска в шаблон `LIKE`. Символы `%`, `_` и `\` экранируются,
     * чтобы пользователь искал именно их, а не «любой символ».
     */
    fun likePattern(query: String): String {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return ""
        val escaped = normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return "%$escaped%"
    }

    /** Подзаголовок строки списка: логин, либо последние цифры карты, либо пусто. */
    fun subtitle(
        username: String?,
        cardNumber: String?,
    ): String {
        if (!username.isNullOrBlank()) return username
        val digits = cardNumber.orEmpty().filter { it.isDigit() }
        return if (digits.length >= VISIBLE_CARD_DIGITS) "•••• ${digits.takeLast(VISIBLE_CARD_DIGITS)}" else ""
    }
}
