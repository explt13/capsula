package com.capsula.app.ui

import com.capsula.app.data.model.Quote
import com.capsula.app.data.repository.QuoteRepository
import com.capsula.app.ui.inspire.InspireUiState
import com.capsula.app.ui.inspire.InspireViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class InspireViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    // Фейковый репозиторий: либо отдаёт цитаты, либо бросает ошибку сети.
    private class FakeQuoteRepository(var fail: Boolean = false) : QuoteRepository {
        val quotes = listOf(Quote(1, "Little by little, one travels far.", "J.R.R. Tolkien"))

        override suspend fun getQuotes(limit: Int, skip: Int): List<Quote> {
            if (fail) throw IOException("no network")
            return quotes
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
    fun `starts with loading and then shows quotes`() = runTest(dispatcher) {
        val repository = FakeQuoteRepository()
        val viewModel = InspireViewModel(repository)

        assertEquals(InspireUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(InspireUiState.Success(repository.quotes), viewModel.uiState.value)
    }

    @Test
    fun `network error shows error state and retry recovers`() = runTest(dispatcher) {
        val repository = FakeQuoteRepository(fail = true)
        val viewModel = InspireViewModel(repository)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is InspireUiState.Error)

        repository.fail = false
        viewModel.loadQuotes()
        assertEquals(InspireUiState.Loading, viewModel.uiState.value)
        advanceUntilIdle()
        assertEquals(InspireUiState.Success(repository.quotes), viewModel.uiState.value)
    }
}
