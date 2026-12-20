package ru.sibsiu.passnote.feature.vault.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sibsiu.passnote.core.model.CustomField
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.VaultItem
import ru.sibsiu.passnote.core.ui.theme.PassNoteTheme
import ru.sibsiu.passnote.feature.vault.R

private const val HIDDEN_VALUE = "••••••••"

/** Одна строка на экране просмотра. [key] отличает поля друг от друга при показе секретов. */
private data class FieldLine(
    val key: String,
    val label: String,
    val value: String,
    val isSecret: Boolean = false,
)

@Composable
fun ItemViewRoute(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: ItemViewViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isClosed) {
        if (uiState.isClosed) onBack()
    }

    ItemViewScreen(
        uiState = uiState,
        onBack = onBack,
        onEdit = { uiState.item?.let { onEdit(it.id) } },
        onToggleFavorite = viewModel::onToggleFavorite,
        onToggleReveal = viewModel::onToggleReveal,
        onCopy = viewModel::onCopy,
        onDeleteRequested = viewModel::onDeleteRequested,
        onDeleteDismissed = viewModel::onDeleteDismissed,
        onDeleteConfirmed = viewModel::onDeleteConfirmed,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemViewScreen(
    uiState: ItemViewUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleReveal: (String) -> Unit,
    onCopy: (String) -> Unit,
    onDeleteRequested: () -> Unit,
    onDeleteDismissed: () -> Unit,
    onDeleteConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = uiState.item
    val snackbarHostState = remember { SnackbarHostState() }
    val copiedMessage = stringResource(R.string.item_view_copied)

    LaunchedEffect(uiState.copyCount) {
        if (uiState.copyCount > 0) snackbarHostState.showSnackbar(copiedMessage)
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = item?.title.orEmpty(),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.item_edit_back))
                    }
                },
                actions = {
                    if (item != null) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                imageVector = if (item.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                contentDescription =
                                    stringResource(
                                        if (item.isFavorite) {
                                            R.string.vault_favorite_remove
                                        } else {
                                            R.string.vault_favorite_add
                                        },
                                    ),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Outlined.Edit, stringResource(R.string.item_view_edit))
                        }
                        IconButton(onClick = onDeleteRequested) {
                            Icon(Icons.Outlined.Delete, stringResource(R.string.item_view_delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (item != null) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                fieldLines(item).forEach { line ->
                    FieldCard(
                        line = line,
                        isRevealed = line.key in uiState.revealedFields,
                        onToggleReveal = { onToggleReveal(line.key) },
                        onCopy = { onCopy(line.value) },
                    )
                }
            }
        }
    }

    if (uiState.isDeleteDialogVisible) {
        AlertDialog(
            onDismissRequest = onDeleteDismissed,
            title = { Text(stringResource(R.string.item_view_delete_title)) },
            text = { Text(stringResource(R.string.item_view_delete_text)) },
            confirmButton = {
                TextButton(onClick = onDeleteConfirmed) { Text(stringResource(R.string.item_view_delete)) }
            },
            dismissButton = {
                TextButton(onClick = onDeleteDismissed) { Text(stringResource(R.string.item_view_cancel)) }
            },
        )
    }
}

@Composable
private fun fieldLines(item: VaultItem): List<FieldLine> {
    val lines = mutableListOf<FieldLine>()
    when (val details = item.details) {
        is ItemDetails.Login -> {
            lines += FieldLine("username", stringResource(R.string.item_edit_field_username), details.username)
            lines += FieldLine("password", stringResource(R.string.item_edit_field_password), details.password, true)
            lines += FieldLine("url", stringResource(R.string.item_edit_field_url), details.url)
        }

        is ItemDetails.Card -> {
            lines += FieldLine("number", stringResource(R.string.item_edit_field_card_number), details.number, true)
            lines += FieldLine("expiry", stringResource(R.string.item_edit_field_card_expiry), details.expiry)
            lines += FieldLine("cvv", stringResource(R.string.item_edit_field_card_cvv), details.cvv, true)
            lines += FieldLine("holder", stringResource(R.string.item_edit_field_card_holder), details.holder)
        }

        is ItemDetails.Pin -> {
            lines += FieldLine("code", stringResource(R.string.item_edit_field_pin_code), details.code, true)
        }

        is ItemDetails.Document -> {
            lines += FieldLine("content", stringResource(R.string.item_edit_field_document_content), details.content)
        }
    }
    item.customFields.forEachIndexed { index, field ->
        lines += FieldLine("custom$index", field.name, field.value, field.isHidden)
    }
    lines += FieldLine("note", stringResource(R.string.item_edit_field_comment), item.note)
    lines += FieldLine("category", stringResource(R.string.item_edit_field_category), item.category.orEmpty())
    lines += FieldLine("tags", stringResource(R.string.item_edit_field_tags), item.tags.joinToString(", "))
    return lines.filter { it.value.isNotEmpty() }
}

@Composable
private fun FieldCard(
    line: FieldLine,
    isRevealed: Boolean,
    onToggleReveal: () -> Unit,
    onCopy: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = line.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (line.isSecret && !isRevealed) HIDDEN_VALUE else line.value,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (line.isSecret) {
                IconButton(onClick = onToggleReveal) {
                    Icon(
                        imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription =
                            stringResource(
                                if (isRevealed) R.string.item_view_hide else R.string.item_view_show,
                                line.label,
                            ),
                    )
                }
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.item_view_copy, line.label),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ItemViewScreenPreview() {
    PassNoteTheme {
        ItemViewScreen(
            uiState =
                ItemViewUiState(
                    item =
                        VaultItem(
                            id = "1",
                            title = "Почта Яндекса",
                            details = ItemDetails.Login("kon@yandex.ru", "secret", "yandex.ru"),
                            note = "Основная почта",
                            tags = listOf("почта", "учёба"),
                            customFields = listOf(CustomField("Кодовое слово", "самовар", isHidden = true)),
                        ),
                ),
            onBack = {},
            onEdit = {},
            onToggleFavorite = {},
            onToggleReveal = {},
            onCopy = {},
            onDeleteRequested = {},
            onDeleteDismissed = {},
            onDeleteConfirmed = {},
        )
    }
}
