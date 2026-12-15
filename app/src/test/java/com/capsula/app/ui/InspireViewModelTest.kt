package com.capsula.app.ui

import com.capsula.app.data.model.Quote
import com.capsula.app.data.repository.QuoteRepository
import com.capsula.app.ui.inspire.InspireViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class InspireViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    // Фейковый репозиторий: кэш в памяти, refresh либо кладёт цитаты в кэш, либо бросает ошибку сети.
    private class FakeQuoteRepository(var fail: Boolean = false) : QuoteRepository {
        val fresh = listOf(Quote(1, "Little by little, one travels far.", "J.R.R. Tolkien"))
        override val quotes = MutableStateFlow<List<Quote>>(emptyList())
        override val lastUpdated = MutableStateFlow<Long?>(null)

        override suspend fun refresh(force: Boolean) {
            if (fail) throw IOException("no network")
            quotes.value = fresh
            lastUpdated.value = 1L
        }
    }

    // viewModelScope работает на Dispatchers.Main, в тестах подменяем его тестовым диспетчером.
    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `opening the screen loads quotes into the state`() = runTest(dispatcher) {
        val repository = FakeQuoteRepository()
        val viewModel = InspireViewModel(repository)
        // stateIn с WhileSubscribed работает, пока кто-то подписан (на экране это делает Compose).
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onScreenVisible()

        val state = viewModel.uiState.value
        assertEquals(repository.fresh, state.quotes)
        assertFalse(state.isRefreshing)
        assertNull(state.errorMessage)
    }

    @Test
    fun `offline keeps cached quotes and shows an error, retry clears it`() = runTest(dispatcher) {
        val repository = FakeQuoteRepository()
        val viewModel = InspireViewModel(repository)
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.onScreenVisible()

        repository.fail = true
        viewModel.onRefreshClick()
        assertEquals(repository.fresh, viewModel.uiState.value.quotes)
        assertNotNull(viewModel.uiState.value.errorMessage)

        repository.fail = false
        viewModel.onRefreshClick()
        assertNull(viewModel.uiState.value.errorMessage)
    }
}
