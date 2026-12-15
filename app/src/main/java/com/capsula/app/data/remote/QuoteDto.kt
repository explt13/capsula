package com.capsula.app.data.remote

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
