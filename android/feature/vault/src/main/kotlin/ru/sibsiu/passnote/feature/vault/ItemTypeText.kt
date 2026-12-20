package ru.sibsiu.passnote.feature.vault

import androidx.annotation.StringRes
import ru.sibsiu.passnote.core.model.ItemType

@StringRes
internal fun ItemType.titleRes(): Int =
    when (this) {
        ItemType.LOGIN -> R.string.item_type_login
        ItemType.PIN -> R.string.item_type_pin
        ItemType.DOCUMENT -> R.string.item_type_document
        ItemType.CARD -> R.string.item_type_card
    }

@StringRes
internal fun ItemType.categoryRes(): Int =
    when (this) {
        ItemType.LOGIN -> R.string.vault_category_logins
        ItemType.PIN -> R.string.vault_category_pins
        ItemType.DOCUMENT -> R.string.vault_category_documents
        ItemType.CARD -> R.string.vault_category_other
    }
