package ru.sibsiu.passnote.feature.settings

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.sibsiu.passnote.core.common.settings.ThemeMode
import ru.sibsiu.passnote.core.common.settings.ThemeSettings
import ru.sibsiu.passnote.core.ui.theme.LocalDemoMode
import ru.sibsiu.passnote.core.ui.theme.PassNoteTheme

@Composable
fun ProfileRoute(
    onLockRequested: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val themeSettings by viewModel.themeSettings.collectAsStateWithLifecycle()
    ProfileScreen(
        themeSettings = themeSettings,
        isDynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onDynamicColorChange = viewModel::onDynamicColorChange,
        onLockRequested = onLockRequested,
    )
}

@Composable
fun ProfileScreen(
    themeSettings: ThemeSettings,
    isDynamicColorAvailable: Boolean,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onLockRequested: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.profile_appearance),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                Column(modifier = Modifier.selectableGroup()) {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(
                                        selected = themeSettings.themeMode == mode,
                                        role = Role.RadioButton,
                                        onClick = { onThemeModeSelected(mode) },
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = themeSettings.themeMode == mode, onClick = null)
                            Text(stringResource(mode.labelRes()))
                        }
                    }
                }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .toggleable(
                                value = themeSettings.dynamicColor,
                                enabled = isDynamicColorAvailable,
                                role = Role.Switch,
                                onValueChange = onDynamicColorChange,
                            ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.profile_dynamic_color))
                        Text(
                            text =
                                stringResource(
                                    if (isDynamicColorAvailable) {
                                        R.string.profile_dynamic_color_hint
                                    } else {
                                        R.string.profile_dynamic_color_unavailable
                                    },
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = themeSettings.dynamicColor,
                        onCheckedChange = null,
                        enabled = isDynamicColorAvailable,
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onLockRequested,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            shape = MaterialTheme.shapes.small,
        ) {
            Text(stringResource(R.string.profile_lock))
        }

        Text(
            text = stringResource(if (LocalDemoMode.current) R.string.beta_lock_hint else R.string.profile_placeholder),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@StringRes
private fun ThemeMode.labelRes(): Int =
    when (this) {
        ThemeMode.SYSTEM -> R.string.profile_theme_system
        ThemeMode.LIGHT -> R.string.profile_theme_light
        ThemeMode.DARK -> R.string.profile_theme_dark
    }

@Preview(showBackground = true)
@Composable
private fun ProfileScreenPreview() {
    PassNoteTheme {
        ProfileScreen(
            themeSettings = ThemeSettings(),
            isDynamicColorAvailable = true,
            onThemeModeSelected = {},
            onDynamicColorChange = {},
            onLockRequested = {},
        )
    }
}
