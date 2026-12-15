package com.capsula.app.data.repository

import com.capsula.app.data.model.Quote
import com.capsula.app.data.remote.QuoteDto
import com.capsula.app.data.remote.QuotesApiService

// Репозиторий цитат: ViewModel получает данные отсюда и не знает про Retrofit.
interface QuoteRepository {
    suspend fun getQuotes(limit: Int, skip: Int): List<Quote>
}

// Реализация, которая берёт цитаты из сети через Retrofit.
// Ошибки сети (IOException) и HTTP (HttpException) не ловим здесь: их обрабатывает ViewModel.
class NetworkQuoteRepository(
    private val api: QuotesApiService,
) : QuoteRepository {

    override suspend fun getQuotes(limit: Int, skip: Int): List<Quote> =
        api.getQuotes(limit = limit, skip = skip).quotes.map { it.toQuote() }
}

fun QuoteDto.toQuote(): Quote = Quote(
    id = id,
    text = quote.trim(),
    author = author.trim(),
)
