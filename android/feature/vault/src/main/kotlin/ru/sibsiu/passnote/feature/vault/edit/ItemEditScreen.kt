package ru.sibsiu.passnote.feature.vault.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.ui.theme.LocalDemoMode
import ru.sibsiu.passnote.core.ui.theme.PassNoteTheme
import ru.sibsiu.passnote.feature.vault.R
import ru.sibsiu.passnote.feature.vault.titleRes

@Composable
fun ItemEditRoute(
    onClose: () -> Unit,
    viewModel: ItemEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) onClose()
    }

    ItemEditScreen(
        uiState = uiState,
        onBack = onClose,
        onSave = viewModel::onSave,
        onTabSelected = viewModel::onTabSelected,
        onTypeChange = viewModel::onTypeChange,
        onValueChange = viewModel::onValueChange,
        onToggleSecretVisibility = viewModel::onToggleSecretVisibility,
        onFavoriteChange = viewModel::onFavoriteChange,
        onAddCustomField = viewModel::onAddCustomField,
        onCustomFieldChange = viewModel::onCustomFieldChange,
        onRemoveCustomField = viewModel::onRemoveCustomField,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemEditScreen(
    uiState: ItemEditUiState,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onTabSelected: (ItemEditTab) -> Unit,
    onTypeChange: (ItemType) -> Unit,
    onValueChange: (EditField, String) -> Unit,
    onToggleSecretVisibility: () -> Unit,
    onFavoriteChange: (Boolean) -> Unit,
    onAddCustomField: () -> Unit,
    onCustomFieldChange: (Int, CustomFieldInput) -> Unit,
    onRemoveCustomField: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text =
                            stringResource(
                                if (uiState.isEditing) R.string.item_edit_title_edit else R.string.item_edit_title_new,
                            ),
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.item_edit_back))
                    }
                },
                actions = {
                    IconButton(onClick = onSave) {
                        Icon(Icons.Outlined.Check, stringResource(R.string.item_edit_save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
        ) {
            if (!LocalDemoMode.current) {
                ItemEditTabs(selectedTab = uiState.selectedTab, onTabSelected = onTabSelected)
            }

            OutlinedCard(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                shape = MaterialTheme.shapes.extraSmall,
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (uiState.selectedTab) {
                        ItemEditTab.MAIN -> {
                            MainFields(uiState, onValueChange, onToggleSecretVisibility)
                        }

                        ItemEditTab.EXTRA -> {
                            ExtraFields(
                                uiState = uiState,
                                onTypeChange = onTypeChange,
                                onValueChange = onValueChange,
                                onFavoriteChange = onFavoriteChange,
                                onAddCustomField = onAddCustomField,
                                onCustomFieldChange = onCustomFieldChange,
                                onRemoveCustomField = onRemoveCustomField,
                            )
                        }
                    }

                    Button(
                        onClick = onSave,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.extraSmall,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary,
                            ),
                    ) {
                        Text(stringResource(R.string.item_edit_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemEditTabs(
    selectedTab: ItemEditTab,
    onTabSelected: (ItemEditTab) -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.selectableGroup()) {
            ItemEditTabItem(
                icon = Icons.Outlined.Lock,
                label = stringResource(R.string.item_edit_tab_main),
                selected = selectedTab == ItemEditTab.MAIN,
                onClick = { onTabSelected(ItemEditTab.MAIN) },
                modifier = Modifier.weight(1f),
            )
            ItemEditTabItem(
                icon = Icons.Outlined.Settings,
                label = stringResource(R.string.item_edit_tab_extra),
                selected = selectedTab == ItemEditTab.EXTRA,
                onClick = { onTabSelected(ItemEditTab.EXTRA) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ItemEditTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color =
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier =
            modifier
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(40.dp), tint = color)
        Text(text = label, color = color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MainFields(
    uiState: ItemEditUiState,
    onValueChange: (EditField, String) -> Unit,
    onToggleSecretVisibility: () -> Unit,
) {
    FormField(
        uiState = uiState,
        field = EditField.TITLE,
        label = R.string.item_edit_field_title,
        hint = R.string.item_edit_field_title_hint,
        onValueChange = onValueChange,
        error = if (uiState.isTitleError) R.string.item_edit_field_title_error else null,
    )

    when (uiState.type) {
        ItemType.LOGIN -> {
            FormField(
                uiState = uiState,
                field = EditField.USERNAME,
                label = R.string.item_edit_field_username,
                hint = R.string.item_edit_field_username_hint,
                onValueChange = onValueChange,
                keyboardType = KeyboardType.Email,
            )
            FormField(
                uiState = uiState,
                field = EditField.PASSWORD,
                label = R.string.item_edit_field_password,
                hint = R.string.item_edit_field_password_hint,
                onValueChange = onValueChange,
                keyboardType = KeyboardType.Password,
                onToggleSecretVisibility = onToggleSecretVisibility,
            )
        }

        ItemType.CARD -> {
            FormField(
                uiState = uiState,
                field = EditField.CARD_NUMBER,
                label = R.string.item_edit_field_card_number,
                hint = R.string.item_edit_field_card_number_hint,
                onValueChange = onValueChange,
                keyboardType = KeyboardType.Number,
            )
            FormField(
                uiState = uiState,
                field = EditField.CARD_EXPIRY,
                label = R.string.item_edit_field_card_expiry,
                hint = R.string.item_edit_field_card_expiry_hint,
                onValueChange = onValueChange,
            )
            FormField(
                uiState = uiState,
                field = EditField.CARD_CVV,
                label = R.string.item_edit_field_card_cvv,
                hint = R.string.item_edit_field_card_cvv_hint,
                onValueChange = onValueChange,
                keyboardType = KeyboardType.NumberPassword,
                onToggleSecretVisibility = onToggleSecretVisibility,
            )
            FormField(
                uiState = uiState,
                field = EditField.CARD_HOLDER,
                label = R.string.item_edit_field_card_holder,
                hint = R.string.item_edit_field_card_holder_hint,
                onValueChange = onValueChange,
            )
        }

        ItemType.PIN -> {
            FormField(
                uiState = uiState,
                field = EditField.PIN_CODE,
                label = R.string.item_edit_field_pin_code,
                hint = R.string.item_edit_field_pin_code_hint,
                onValueChange = onValueChange,
                keyboardType = KeyboardType.Password,
                onToggleSecretVisibility = onToggleSecretVisibility,
            )
        }

        ItemType.DOCUMENT -> {
            FormField(
                uiState = uiState,
                field = EditField.DOCUMENT_CONTENT,
                label = R.string.item_edit_field_document_content,
                hint = R.string.item_edit_field_document_content_hint,
                onValueChange = onValueChange,
                minLines = 4,
            )
        }
    }

    FormField(
        uiState = uiState,
        field = EditField.NOTE,
        label = R.string.item_edit_field_comment,
        hint = R.string.item_edit_field_comment_hint,
        onValueChange = onValueChange,
        minLines = 3,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtraFields(
    uiState: ItemEditUiState,
    onTypeChange: (ItemType) -> Unit,
    onValueChange: (EditField, String) -> Unit,
    onFavoriteChange: (Boolean) -> Unit,
    onAddCustomField: () -> Unit,
    onCustomFieldChange: (Int, CustomFieldInput) -> Unit,
    onRemoveCustomField: (Int) -> Unit,
) {
    LabeledBlock(label = stringResource(R.string.item_edit_field_type)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ItemType.entries.forEach { type ->
                FilterChip(
                    selected = uiState.type == type,
                    onClick = { onTypeChange(type) },
                    enabled = !uiState.isEditing || uiState.type == type,
                    label = { Text(stringResource(type.titleRes())) },
                )
            }
        }
    }

    if (uiState.type == ItemType.LOGIN) {
        FormField(
            uiState = uiState,
            field = EditField.URL,
            label = R.string.item_edit_field_url,
            hint = R.string.item_edit_field_url_hint,
            onValueChange = onValueChange,
            keyboardType = KeyboardType.Uri,
        )
    }

    FormField(
        uiState = uiState,
        field = EditField.CATEGORY,
        label = R.string.item_edit_field_category,
        hint = R.string.item_edit_field_category_hint,
        onValueChange = onValueChange,
    )
    if (uiState.categorySuggestions.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.categorySuggestions.forEach { category ->
                SuggestionChip(
                    onClick = { onValueChange(EditField.CATEGORY, category) },
                    label = { Text(category) },
                )
            }
        }
    }

    FormField(
        uiState = uiState,
        field = EditField.TAGS,
        label = R.string.item_edit_field_tags,
        hint = R.string.item_edit_field_tags_hint,
        onValueChange = onValueChange,
    )

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = uiState.isFavorite, role = Role.Switch, onValueChange = onFavoriteChange)
                .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = stringResource(R.string.item_edit_field_favorite), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = uiState.isFavorite, onCheckedChange = null)
    }

    LabeledBlock(label = stringResource(R.string.item_edit_custom_fields)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            uiState.customFields.forEachIndexed { index, field ->
                CustomFieldEditor(
                    field = field,
                    onChange = { onCustomFieldChange(index, it) },
                    onRemove = { onRemoveCustomField(index) },
                )
            }
            OutlinedButton(onClick = onAddCustomField, shape = MaterialTheme.shapes.extraSmall) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                Text(stringResource(R.string.item_edit_custom_field_add))
            }
        }
    }
}

@Composable
private fun CustomFieldEditor(
    field: CustomFieldInput,
    onChange: (CustomFieldInput) -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = field.name,
                onValueChange = { onChange(field.copy(name = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.item_edit_custom_field_name)) },
                singleLine = true,
                shape = MaterialTheme.shapes.extraSmall,
            )
            OutlinedTextField(
                value = field.value,
                onValueChange = { onChange(field.copy(value = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.item_edit_custom_field_value)) },
                singleLine = true,
                shape = MaterialTheme.shapes.extraSmall,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .toggleable(
                                value = field.isHidden,
                                role = Role.Checkbox,
                                onValueChange = { onChange(field.copy(isHidden = it)) },
                            ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(checked = field.isHidden, onCheckedChange = null)
                    Text(stringResource(R.string.item_edit_custom_field_hidden))
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Outlined.Delete, stringResource(R.string.item_edit_custom_field_remove))
                }
            }
        }
    }
}

/**
 * Поле формы с подписью сверху, как на наброске.
 * Если передан [onToggleSecretVisibility], поле считается секретным: текст скрыт, справа «глаз».
 */
@Composable
private fun FormField(
    uiState: ItemEditUiState,
    field: EditField,
    @StringRes label: Int,
    @StringRes hint: Int,
    onValueChange: (EditField, String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    minLines: Int = 1,
    @StringRes error: Int? = null,
    onToggleSecretVisibility: (() -> Unit)? = null,
) {
    val isSecret = onToggleSecretVisibility != null
    val isHidden = isSecret && !uiState.isSecretVisible

    LabeledBlock(label = stringResource(label)) {
        OutlinedTextField(
            value = uiState.value(field),
            onValueChange = { onValueChange(field, it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(hint)) },
            isError = error != null,
            supportingText = error?.let { { Text(stringResource(it)) } },
            singleLine = minLines == 1,
            minLines = minLines,
            visualTransformation = if (isHidden) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            trailingIcon =
                onToggleSecretVisibility?.let { toggle ->
                    {
                        IconButton(onClick = toggle) {
                            Icon(
                                imageVector = if (isHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription =
                                    stringResource(
                                        if (isHidden) {
                                            R.string.item_edit_secret_show
                                        } else {
                                            R.string.item_edit_secret_hide
                                        },
                                    ),
                            )
                        }
                    }
                },
            shape = MaterialTheme.shapes.extraSmall,
        )
    }
}

@Composable
private fun LabeledBlock(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        content()
    }
}

@Preview(showBackground = true)
@Composable
private fun ItemEditScreenPreview() {
    PassNoteTheme {
        ItemEditScreen(
            uiState = ItemEditUiState(),
            onBack = {},
            onSave = {},
            onTabSelected = {},
            onTypeChange = {},
            onValueChange = { _, _ -> },
            onToggleSecretVisibility = {},
            onFavoriteChange = {},
            onAddCustomField = {},
            onCustomFieldChange = { _, _ -> },
            onRemoveCustomField = {},
        )
    }
}
