package ru.sibsiu.passnote.feature.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import ru.sibsiu.passnote.core.common.settings.ThemeMode
import ru.sibsiu.passnote.core.common.settings.ThemeSettings
import ru.sibsiu.passnote.core.common.settings.ThemeSettingsRepository

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val repository = FakeThemeSettingsRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `selected theme mode is saved and shown`() =
        runTest {
            val viewModel = ProfileViewModel(repository)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.themeSettings.collect {} }

            viewModel.onThemeModeSelected(ThemeMode.DARK)

            assertEquals(ThemeMode.DARK, viewModel.themeSettings.value.themeMode)
        }

    @Test
    fun `dynamic color switch is saved and shown`() =
        runTest {
            val viewModel = ProfileViewModel(repository)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.themeSettings.collect {} }

            viewModel.onDynamicColorChange(true)

            assertEquals(true, viewModel.themeSettings.value.dynamicColor)
        }
}

private class FakeThemeSettingsRepository : ThemeSettingsRepository {
    private val state = MutableStateFlow(ThemeSettings())

    override val settings: Flow<ThemeSettings> = state

    override suspend fun setThemeMode(mode: ThemeMode) {
        state.update { it.copy(themeMode = mode) }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        state.update { it.copy(dynamicColor = enabled) }
    }
}
