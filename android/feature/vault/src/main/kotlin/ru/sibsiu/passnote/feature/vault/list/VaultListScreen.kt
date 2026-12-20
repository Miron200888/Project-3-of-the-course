package ru.sibsiu.passnote.feature.vault.list

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sibsiu.passnote.core.model.ItemSummary
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.ui.component.ItemRow
import ru.sibsiu.passnote.core.ui.component.SearchField
import ru.sibsiu.passnote.core.ui.theme.LocalDemoMode
import ru.sibsiu.passnote.core.ui.theme.PassNoteTheme
import ru.sibsiu.passnote.feature.vault.R

@Composable
fun VaultListRoute(
    onOpenItem: (String) -> Unit,
    onAddItem: (ItemType?) -> Unit,
    viewModel: VaultListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    VaultListScreen(
        uiState = uiState,
        onQueryChange = viewModel::onQueryChange,
        onSectionSelected = viewModel::onSectionSelected,
        onOpenItem = onOpenItem,
        onToggleFavorite = viewModel::onToggleFavorite,
        onAddItem = { onAddItem(uiState.section.type) },
    )
}

@Composable
fun VaultListScreen(
    uiState: VaultListUiState,
    onQueryChange: (String) -> Unit,
    onSectionSelected: (VaultSection) -> Unit,
    onOpenItem: (String) -> Unit,
    onToggleFavorite: (ItemSummary) -> Unit,
    onAddItem: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            SearchField(
                value = uiState.query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.vault_search_placeholder),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )

            Row(
                modifier =
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val demo = LocalDemoMode.current
                VaultSection.entries.filter { !demo || it.type == null }.forEach { section ->
                    FilterChip(
                        selected = uiState.section == section,
                        onClick = { onSectionSelected(section) },
                        label = { Text(stringResource(section.labelRes())) },
                    )
                }
            }

            if (uiState.items.isEmpty()) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text =
                            stringResource(
                                if (uiState.query.isBlank()) R.string.vault_empty else R.string.vault_nothing_found,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(uiState.items, key = { it.id }) { item ->
                        ItemRow(
                            type = item.type,
                            title = item.title,
                            subtitle = item.subtitle,
                            isFavorite = item.isFavorite,
                            favoriteDescription =
                                stringResource(
                                    if (item.isFavorite) {
                                        R.string.vault_favorite_remove
                                    } else {
                                        R.string.vault_favorite_add
                                    },
                                ),
                            onClick = { onOpenItem(item.id) },
                            onFavoriteClick = { onToggleFavorite(item) },
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onAddItem,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary,
        ) {
            Icon(imageVector = Icons.Outlined.Add, contentDescription = stringResource(R.string.vault_add_item))
        }
    }
}

@StringRes
private fun VaultSection.labelRes(): Int =
    when (this) {
        VaultSection.ALL -> R.string.vault_section_all
        VaultSection.FAVORITES -> R.string.vault_section_favorites
        VaultSection.RECENT -> R.string.vault_section_recent
        VaultSection.LOGIN -> R.string.vault_category_logins
        VaultSection.PIN -> R.string.vault_category_pins
        VaultSection.DOCUMENT -> R.string.vault_category_documents
        VaultSection.CARD -> R.string.vault_category_other
    }

@Preview(showBackground = true)
@Composable
private fun VaultListScreenPreview() {
    PassNoteTheme {
        VaultListScreen(
            uiState =
                VaultListUiState(
                    items =
                        listOf(
                            ItemSummary("1", ItemType.LOGIN, "Почта Яндекса", "kon@yandex.ru", isFavorite = true),
                            ItemSummary("2", ItemType.CARD, "Карта Сбера", "•••• 4242", isFavorite = false),
                        ),
                ),
            onQueryChange = {},
            onSectionSelected = {},
            onOpenItem = {},
            onToggleFavorite = {},
            onAddItem = {},
        )
    }
}
