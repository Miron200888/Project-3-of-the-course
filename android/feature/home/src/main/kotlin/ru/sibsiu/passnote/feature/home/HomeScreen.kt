package ru.sibsiu.passnote.feature.home

import androidx.annotation.PluralsRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sibsiu.passnote.core.model.ItemSummary
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.ui.component.ActionCard
import ru.sibsiu.passnote.core.ui.component.CounterTile
import ru.sibsiu.passnote.core.ui.component.ItemRow
import ru.sibsiu.passnote.core.ui.component.SearchField
import ru.sibsiu.passnote.core.ui.component.icon
import ru.sibsiu.passnote.core.ui.theme.LocalDemoMode
import ru.sibsiu.passnote.core.ui.theme.PassNoteTheme

@Composable
fun HomeRoute(
    onOpenCategory: (ItemType) -> Unit,
    onOpenVault: () -> Unit,
    onAddItem: () -> Unit,
    onOpenGenerator: () -> Unit,
    onOpenItem: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        uiState = uiState,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onOpenCategory = onOpenCategory,
        onOpenVault = onOpenVault,
        onAddItem = onAddItem,
        onOpenGenerator = onOpenGenerator,
        onOpenItem = onOpenItem,
        onToggleFavorite = viewModel::onToggleFavorite,
    )
}

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onSearchQueryChange: (String) -> Unit,
    onOpenCategory: (ItemType) -> Unit,
    onOpenVault: () -> Unit,
    onAddItem: () -> Unit,
    onOpenGenerator: () -> Unit,
    onOpenItem: (String) -> Unit,
    onToggleFavorite: (ItemSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        if (LocalDemoMode.current) {
            Text(
                text = stringResource(R.string.home_brand),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp).semantics { heading() },
            )
        }
        SearchField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = stringResource(R.string.home_search_placeholder),
        )

        if (uiState.isSearching) {
            Spacer(Modifier.height(16.dp))
            SearchResults(uiState.searchResults, onOpenItem, onToggleFavorite)
            return@Column
        }

        if (LocalDemoMode.current) {
            LocalVaultOverview(
                count = uiState.counters.first { it.type == ItemType.LOGIN }.count,
                onOpenVault = onOpenVault,
                onAddItem = onAddItem,
            )
            if (uiState.recent.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.home_recent),
                    modifier = Modifier.padding(vertical = 12.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                SearchResults(uiState.recent, onOpenItem, onToggleFavorite)
            }
            return@Column
        }

        Spacer(Modifier.height(32.dp))

        Column(
            modifier = Modifier.padding(horizontal = 40.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            uiState.counters.chunked(2).forEach { rowCounters ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(40.dp),
                ) {
                    rowCounters.forEach { counter ->
                        CounterTile(
                            icon = counter.type.icon(),
                            count = counter.count,
                            label = pluralStringResource(counter.type.labelRes(), counter.count),
                            onClick = { onOpenCategory(counter.type) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(32.dp))

        Text(
            text = stringResource(R.string.home_quick_actions),
            modifier =
                Modifier
                    .padding(start = 16.dp, bottom = 8.dp)
                    .semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionCard(
                icon = Icons.Outlined.Lock,
                title = stringResource(R.string.home_action_vault_title),
                subtitle = stringResource(R.string.home_action_vault_subtitle),
                onClick = onOpenVault,
            )
            ActionCard(
                icon = Icons.Outlined.Add,
                title = stringResource(R.string.home_action_add_title),
                subtitle = stringResource(R.string.home_action_add_subtitle),
                onClick = onAddItem,
            )
            ActionCard(
                icon = Icons.Outlined.ContentPaste,
                title = stringResource(R.string.home_action_generator_title),
                subtitle = stringResource(R.string.home_action_generator_subtitle),
                onClick = onOpenGenerator,
            )
        }
    }
}

@Composable
private fun SearchResults(
    results: List<ItemSummary>,
    onOpenItem: (String) -> Unit,
    onToggleFavorite: (ItemSummary) -> Unit,
) {
    if (results.isEmpty()) {
        Text(
            text = stringResource(R.string.home_search_nothing_found),
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        results.forEach { item ->
            ItemRow(
                type = item.type,
                title = item.title,
                subtitle = item.subtitle,
                isFavorite = item.isFavorite,
                favoriteDescription =
                    stringResource(
                        if (item.isFavorite) R.string.home_favorite_remove else R.string.home_favorite_add,
                    ),
                onClick = { onOpenItem(item.id) },
                onFavoriteClick = { onToggleFavorite(item) },
            )
        }
    }
}

@PluralsRes
private fun ItemType.labelRes(): Int =
    when (this) {
        ItemType.LOGIN -> R.plurals.home_tile_logins
        ItemType.PIN -> R.plurals.home_tile_pins
        ItemType.DOCUMENT -> R.plurals.home_tile_documents
        ItemType.CARD -> R.plurals.home_tile_other
    }

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    PassNoteTheme {
        HomeScreen(
            uiState =
                HomeUiState(
                    counters =
                        listOf(
                            CategoryCounter(ItemType.LOGIN, 113),
                            CategoryCounter(ItemType.PIN, 42),
                            CategoryCounter(ItemType.DOCUMENT, 3),
                            CategoryCounter(ItemType.CARD, 0),
                        ),
                ),
            onSearchQueryChange = {},
            onOpenCategory = {},
            onOpenVault = {},
            onAddItem = {},
            onOpenGenerator = {},
            onOpenItem = {},
            onToggleFavorite = {},
        )
    }
}
