package com.capsula.app.data.remote

import com.capsula.app.data.local.QuoteEntity

// Data-классы под ответ API https://dummyjson.com/quotes.
// Имена полей совпадают с ключами JSON, поэтому Gson разбирает их без аннотаций.
data class QuotesResponse(
    val quotes: List<QuoteDto>,
    val total: Int,
    val skip: Int,
    val limit: Int,
)

data class QuoteDto(
    val id: Int,
    val quote: String,
    val author: String,
)

// Ответ сервера сразу сохраняется в кэш (Room). Пробелы по краям в API встречаются, поэтому trim.
fun QuoteDto.toEntity(fetchedAt: Long): QuoteEntity = QuoteEntity(
    id = id,
    text = quote.trim(),
    author = author.trim(),
    fetchedAt = fetchedAt,
)
