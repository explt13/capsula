package com.capsula.app.data

import com.capsula.app.data.model.Quote
import com.capsula.app.data.remote.QuoteDto
import com.capsula.app.data.remote.QuotesApiService
import com.capsula.app.data.remote.QuotesResponse
import com.capsula.app.data.repository.NetworkQuoteRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkQuoteRepositoryTest {

    // Фейковый API вместо Retrofit: запоминает параметры запроса и отдаёт заранее заданный ответ.
    private class FakeQuotesApi : QuotesApiService {
        var lastLimit = -1
        var lastSkip = -1

        override suspend fun getQuotes(limit: Int, skip: Int): QuotesResponse {
            lastLimit = limit
            lastSkip = skip
            return QuotesResponse(
                quotes = listOf(QuoteDto(id = 7, quote = "  Stay curious.  ", author = " Someone ")),
                total = 1,
                skip = skip,
                limit = limit,
            )
        }
    }

    @Test
    fun `dto from the api is mapped to a trimmed quote`() = runTest {
        val api = FakeQuotesApi()
        val repository = NetworkQuoteRepository(api)

        val quotes = repository.getQuotes(limit = 20, skip = 40)

        assertEquals(listOf(Quote(id = 7, text = "Stay curious.", author = "Someone")), quotes)
        assertEquals(20, api.lastLimit)
        assertEquals(40, api.lastSkip)
    }
}
