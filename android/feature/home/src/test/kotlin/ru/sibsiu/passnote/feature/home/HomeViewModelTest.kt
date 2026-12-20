package ru.sibsiu.passnote.feature.home

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.sibsiu.passnote.core.model.ItemDetails
import ru.sibsiu.passnote.core.model.ItemType
import ru.sibsiu.passnote.core.model.VaultItem
import ru.sibsiu.passnote.core.testing.FakeItemRepository
import ru.sibsiu.passnote.core.testing.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeItemRepository()

    @Test
    fun `home shows at most three recently opened logins in order`() =
        runTest {
            val viewModel = collectedViewModel()
            repeat(4) { index ->
                val id = repository.save(VaultItem(title = index.toString(), details = ItemDetails.Login()))
                repository.now++
                repository.markUsed(id)
            }
            repository.markUsed(repository.save(VaultItem(title = "Card", details = ItemDetails.Card())))
            val titles =
                viewModel.uiState.value.recent
                    .map { it.title }
            assertEquals(listOf("3", "2", "1"), titles)
        }

    private fun TestScope.collectedViewModel(): HomeViewModel {
        val viewModel = HomeViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun `tiles follow the mockup order and show zero for empty vault`() =
        runTest {
            val viewModel = collectedViewModel()

            assertEquals(
                listOf(
                    CategoryCounter(ItemType.LOGIN, 0),
                    CategoryCounter(ItemType.PIN, 0),
                    CategoryCounter(ItemType.DOCUMENT, 0),
                    CategoryCounter(ItemType.CARD, 0),
                ),
                viewModel.uiState.value.counters,
            )
        }

    @Test
    fun `tiles count saved items by type`() =
        runTest {
            val viewModel = collectedViewModel()

            repository.save(VaultItem(title = "Почта", details = ItemDetails.Login()))
            repository.save(VaultItem(title = "Госуслуги", details = ItemDetails.Login()))
            repository.save(VaultItem(title = "Паспорт", details = ItemDetails.Document()))

            val counts =
                viewModel.uiState.value.counters
                    .map { it.count }
            assertEquals(listOf(2, 0, 1, 0), counts)
        }

    @Test
    fun `typing a query shows matching items instead of tiles`() =
        runTest {
            val viewModel = collectedViewModel()
            repository.save(VaultItem(title = "Почта Яндекса", details = ItemDetails.Login(username = "kon")))
            repository.save(VaultItem(title = "Карта Сбера", details = ItemDetails.Card()))
            assertFalse(viewModel.uiState.value.isSearching)

            viewModel.onSearchQueryChange("яндекс")

            assertTrue(viewModel.uiState.value.isSearching)
            assertEquals(
                listOf("Почта Яндекса"),
                viewModel.uiState.value.searchResults
                    .map { it.title },
            )
        }

    @Test
    fun `clearing the query hides the results`() =
        runTest {
            val viewModel = collectedViewModel()
            repository.save(VaultItem(title = "Почта Яндекса", details = ItemDetails.Login()))
            viewModel.onSearchQueryChange("почта")

            viewModel.onSearchQueryChange("")

            assertTrue(
                viewModel.uiState.value.searchResults
                    .isEmpty(),
            )
        }
}
