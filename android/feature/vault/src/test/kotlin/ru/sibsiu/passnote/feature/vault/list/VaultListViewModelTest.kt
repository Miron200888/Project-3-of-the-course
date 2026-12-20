package ru.sibsiu.passnote.feature.vault.list

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.model.VaultItem
import ru.sibsiu.passnote.core.testing.FakeItemRepository
import ru.sibsiu.passnote.core.testing.MainDispatcherRule
import ru.sibsiu.passnote.feature.vault.VaultNavArgs

@OptIn(ExperimentalCoroutinesApi::class)
class VaultListViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeItemRepository()

    private suspend fun fillVault() {
        repository.save(VaultItem(title = "Яндекс", details = ItemDetails.Login(username = "kon@yandex.ru")))
        repository.save(VaultItem(title = "Госуслуги", details = ItemDetails.Login(), isFavorite = true))
        repository.save(VaultItem(title = "Домофон", details = ItemDetails.Pin("1234")))
        repository.save(VaultItem(title = "Карта Сбера", details = ItemDetails.Card(number = "4242 4242 4242 4242")))
    }

    private fun TestScope.collectedViewModel(type: ItemType? = null): VaultListViewModel {
        val viewModel = VaultListViewModel(SavedStateHandle(mapOf(VaultNavArgs.TYPE to type?.name)), repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private val VaultListViewModel.titles get() = uiState.value.items.map { it.title }

    @Test
    fun `all items are shown alphabetically by default`() =
        runTest {
            fillVault()
            val viewModel = collectedViewModel()

            assertEquals(VaultSection.ALL, viewModel.uiState.value.section)
            assertEquals(listOf("Госуслуги", "Домофон", "Карта Сбера", "Яндекс"), viewModel.titles)
        }

    @Test
    fun `opening from a tile shows that type only`() =
        runTest {
            fillVault()
            val viewModel = collectedViewModel(ItemType.LOGIN)

            assertEquals(VaultSection.LOGIN, viewModel.uiState.value.section)
            assertEquals(listOf("Госуслуги", "Яндекс"), viewModel.titles)
        }

    @Test
    fun `favorites section shows starred items and the star can be toggled`() =
        runTest {
            fillVault()
            val viewModel = collectedViewModel()
            viewModel.onSectionSelected(VaultSection.FAVORITES)
            assertEquals(listOf("Госуслуги"), viewModel.titles)

            viewModel.onToggleFavorite(
                viewModel.uiState.value.items
                    .single(),
            )

            assertTrue(viewModel.titles.isEmpty())
        }

    @Test
    fun `recent section shows used items newest first`() =
        runTest {
            fillVault()
            val ids = repository.savedItems.associate { it.title to it.id }
            repository.now = 2_000
            repository.markUsed(ids.getValue("Яндекс"))
            repository.now = 3_000
            repository.markUsed(ids.getValue("Домофон"))
            val viewModel = collectedViewModel()

            viewModel.onSectionSelected(VaultSection.RECENT)

            assertEquals(listOf("Домофон", "Яндекс"), viewModel.titles)
        }

    @Test
    fun `search ignores case and looks at title and login`() =
        runTest {
            fillVault()
            val viewModel = collectedViewModel()

            viewModel.onQueryChange("ГОСУСЛ")
            assertEquals(listOf("Госуслуги"), viewModel.titles)

            viewModel.onQueryChange("kon@")
            assertEquals(listOf("Яндекс"), viewModel.titles)
            assertEquals("kon@", viewModel.uiState.value.query)
        }

    @Test
    fun `search works together with the section filter`() =
        runTest {
            fillVault()
            val viewModel = collectedViewModel(ItemType.PIN)

            viewModel.onQueryChange("яндекс")

            assertTrue(viewModel.titles.isEmpty())
        }

    @Test
    fun `card row shows only the last digits`() =
        runTest {
            fillVault()
            val viewModel = collectedViewModel(ItemType.CARD)

            assertEquals(
                "•••• 4242",
                viewModel.uiState.value.items
                    .single()
                    .subtitle,
            )
        }
}
