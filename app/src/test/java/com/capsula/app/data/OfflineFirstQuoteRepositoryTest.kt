package com.capsula.app.data

import com.capsula.app.data.local.QuoteDao
import com.capsula.app.data.local.QuoteEntity
import com.capsula.app.data.model.Quote
import com.capsula.app.data.remote.QuoteDto
import com.capsula.app.data.remote.QuotesApiService
import com.capsula.app.data.remote.QuotesResponse
import com.capsula.app.data.repository.OfflineFirstQuoteRepository
import com.capsula.app.domain.Durations
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class OfflineFirstQuoteRepositoryTest {

    // Кэш цитат в памяти вместо Room.
    private class FakeQuoteDao : QuoteDao() {
        val rows = MutableStateFlow<List<QuoteEntity>>(emptyList())

        override fun observeAll(): Flow<List<QuoteEntity>> = rows.map { list -> list.sortedBy { it.id } }

        override fun observeLastFetchedAt(): Flow<Long?> = rows.map { list -> list.maxOfOrNull { it.fetchedAt } }

        override suspend fun lastFetchedAt(): Long? = rows.value.maxOfOrNull { it.fetchedAt }

        override suspend fun insertAll(quotes: List<QuoteEntity>) {
            rows.value = rows.value.filterNot { old -> quotes.any { it.id == old.id } } + quotes
        }

        override suspend fun deleteAll() {
            rows.value = emptyList()
        }
    }

    // Фейковый API вместо Retrofit: может несколько раз подряд «падать» без сети.
    private class FakeQuotesApi : QuotesApiService {
        var failuresLeft = 0
        var calls = 0

        override suspend fun getQuotes(limit: Int, skip: Int): QuotesResponse {
            calls++
            if (failuresLeft > 0) {
                failuresLeft--
                throw IOException("no network")
            }
            return QuotesResponse(
                quotes = listOf(QuoteDto(id = 7, quote = "  Stay curious.  ", author = " Someone ")),
                total = 1,
                skip = skip,
                limit = limit,
            )
        }
    }

    private var now = 10 * Durations.DAY
    private val api = FakeQuotesApi()
    private val dao = FakeQuoteDao()
    private val repository = OfflineFirstQuoteRepository(api, dao, timeProvider = { now })

    @Test
    fun `refresh saves trimmed quotes to the cache`() = runTest {
        repository.refresh(force = false)

        assertEquals(listOf(Quote(id = 7, text = "Stay curious.", author = "Someone")), repository.quotes.first())
        assertEquals(now, repository.lastUpdated.first())
    }

    @Test
    fun `fresh cache is not refreshed again unless forced`() = runTest {
        repository.refresh(force = false)
        now += 5 * Durations.MINUTE
        repository.refresh(force = false)
        assertEquals(1, api.calls)

        repository.refresh(force = true)
        assertEquals(2, api.calls)

        now += OfflineFirstQuoteRepository.CACHE_TTL
        repository.refresh(force = false)
        assertEquals(3, api.calls)
    }

    @Test
    fun `network errors are retried`() = runTest {
        api.failuresLeft = 2
        repository.refresh(force = true)
        assertEquals(3, api.calls)
        assertEquals(1, repository.quotes.first().size)
    }

    @Test
    fun `without network the old cache stays`() = runTest {
        repository.refresh(force = true)
        api.failuresLeft = OfflineFirstQuoteRepository.MAX_ATTEMPTS
        try {
            repository.refresh(force = true)
            fail("Expected IOException")
        } catch (e: IOException) {
            // ожидаемо
        }
        assertTrue(repository.quotes.first().isNotEmpty())
    }
}
