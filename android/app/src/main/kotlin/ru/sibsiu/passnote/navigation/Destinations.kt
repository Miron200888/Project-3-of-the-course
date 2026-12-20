package ru.sibsiu.passnote.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import ru.sibsiu.passnote.R
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.feature.vault.VaultNavArgs

object Routes {
    const val HOME = "home"
    const val VAULT = "vault?${VaultNavArgs.TYPE}={${VaultNavArgs.TYPE}}"
    const val PROFILE = "profile"
    const val ITEM_NEW = "item/new?${VaultNavArgs.TYPE}={${VaultNavArgs.TYPE}}"
    const val ITEM_VIEW = "item/view/{${VaultNavArgs.ITEM_ID}}"
    const val ITEM_EDIT = "item/edit/{${VaultNavArgs.ITEM_ID}}"
    const val GENERATOR = "generator"

    fun vault(filter: ItemType? = null): String = "vault" + typeQuery(filter)

    fun newItem(type: ItemType? = null): String = "item/new" + typeQuery(type)

    fun viewItem(id: String): String = "item/view/$id"

    fun editItem(id: String): String = "item/edit/$id"

    private fun typeQuery(type: ItemType?): String = if (type == null) "" else "?${VaultNavArgs.TYPE}=${type.name}"
}

enum class TopLevelDestination(
    val route: String,
    val icon: ImageVector,
    @param:StringRes val labelRes: Int,
) {
    HOME(Routes.HOME, Icons.Outlined.Home, R.string.nav_home),
    VAULT(Routes.VAULT, Icons.Outlined.Lock, R.string.nav_vault),
    PROFILE(Routes.PROFILE, Icons.Outlined.Settings, R.string.nav_profile),
}
