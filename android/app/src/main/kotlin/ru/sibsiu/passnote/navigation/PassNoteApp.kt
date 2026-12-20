package ru.sibsiu.passnote.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ru.sibsiu.passnote.core.ui.theme.LocalDemoMode
import ru.sibsiu.passnote.feature.generator.GeneratorScreen
import ru.sibsiu.passnote.feature.home.HomeRoute
import ru.sibsiu.passnote.feature.settings.ProfileRoute
import ru.sibsiu.passnote.feature.vault.VaultNavArgs
import ru.sibsiu.passnote.feature.vault.edit.ItemEditRoute
import ru.sibsiu.passnote.feature.vault.list.VaultListRoute
import ru.sibsiu.passnote.feature.vault.view.ItemViewRoute

@Composable
fun PassNoteApp(onLockRequested: () -> Unit) {
    val demo = LocalDemoMode.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevel = TopLevelDestination.entries.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (isTopLevel) {
                PassNoteBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { destination ->
                        val route = if (destination == TopLevelDestination.VAULT) Routes.vault() else destination.route
                        navController.navigateToTopLevel(route)
                    },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier =
                Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding),
        ) {
            composable(Routes.HOME) {
                HomeRoute(
                    onOpenCategory = { type -> navController.navigateToTopLevel(Routes.vault(type)) },
                    onOpenVault = { navController.navigateToTopLevel(Routes.vault()) },
                    onAddItem = { navController.navigate(Routes.newItem()) },
                    onOpenGenerator = { navController.navigate(Routes.GENERATOR) },
                    onOpenItem = { id -> navController.navigate(Routes.viewItem(id)) },
                )
            }
            composable(route = Routes.VAULT, arguments = listOf(optionalTypeArgument())) {
                VaultListRoute(
                    onOpenItem = { id -> navController.navigate(Routes.viewItem(id)) },
                    onAddItem = { type -> navController.navigate(Routes.newItem(type)) },
                )
            }
            composable(Routes.PROFILE) {
                ProfileRoute(onLockRequested = onLockRequested)
            }
            composable(route = Routes.ITEM_NEW, arguments = listOf(optionalTypeArgument())) {
                ItemEditRoute(onClose = { navController.popBackStack() })
            }
            composable(
                route = Routes.ITEM_VIEW,
                arguments = listOf(navArgument(VaultNavArgs.ITEM_ID) { type = NavType.StringType }),
            ) {
                ItemViewRoute(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.editItem(id)) },
                )
            }
            composable(
                route = Routes.ITEM_EDIT,
                arguments = listOf(navArgument(VaultNavArgs.ITEM_ID) { type = NavType.StringType }),
            ) {
                ItemEditRoute(onClose = { navController.popBackStack() })
            }
            if (!demo) {
                composable(Routes.GENERATOR) {
                    GeneratorScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}

@Composable
private fun PassNoteBottomBar(
    currentRoute: String?,
    onSelect: (TopLevelDestination) -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = destination.route == currentRoute
                Box(
                    modifier =
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onSelect(destination) },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = stringResource(destination.labelRes),
                        modifier = Modifier.size(36.dp),
                        tint =
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                    )
                }
            }
        }
    }
}

private fun optionalTypeArgument() =
    navArgument(VaultNavArgs.TYPE) {
        type = NavType.StringType
        nullable = true
        defaultValue = null
    }

private fun NavHostController.navigateToTopLevel(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME)
        launchSingleTop = true
    }
}
