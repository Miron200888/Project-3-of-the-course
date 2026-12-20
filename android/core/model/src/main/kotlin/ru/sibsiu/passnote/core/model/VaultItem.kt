package ru.sibsiu.passnote.core.model

/** Поля записи, которые зависят от её типа. */
sealed interface ItemDetails {
    val type: ItemType

    data class Login(
        val username: String = "",
        val password: String = "",
        val url: String = "",
        val passwordChangedAt: Long = 0,
    ) : ItemDetails {
        override val type: ItemType get() = ItemType.LOGIN
    }

    data class Pin(
        val code: String = "",
    ) : ItemDetails {
        override val type: ItemType get() = ItemType.PIN
    }

    data class Document(
        val content: String = "",
    ) : ItemDetails {
        override val type: ItemType get() = ItemType.DOCUMENT
    }

    data class Card(
        val number: String = "",
        val expiry: String = "",
        val cvv: String = "",
        val holder: String = "",
    ) : ItemDetails {
        override val type: ItemType get() = ItemType.CARD
    }
}

data class CustomField(
    val name: String,
    val value: String,
    val isHidden: Boolean,
)

/**
 * Запись хранилища целиком, со всеми секретами.
 *
 * @property id UUID записи; пустая строка у ещё не сохранённой записи
 * @property category название категории или `null`
 */
data class VaultItem(
    val id: String = "",
    val title: String,
    val details: ItemDetails,
    val note: String = "",
    val category: String? = null,
    val tags: List<String> = emptyList(),
    val customFields: List<CustomField> = emptyList(),
    val isFavorite: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val lastUsedAt: Long? = null,
) {
    val type: ItemType get() = details.type
}

/** Строка списка записей. Секретов не содержит. */
data class ItemSummary(
    val id: String,
    val type: ItemType,
    val title: String,
    val subtitle: String,
    val isFavorite: Boolean,
)

/** Условия отбора записей для списка. Пустой фильтр — все записи по алфавиту. */
data class ItemFilter(
    val type: ItemType? = null,
    val favoritesOnly: Boolean = false,
    val recentOnly: Boolean = false,
    val query: String = "",
)
