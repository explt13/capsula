package com.capsula.app.data.model

// Цитата для вдохновения перед письмом себе в будущее.
// Отдельная модель, чтобы UI не зависел от формата JSON сервера.
data class Quote(
    val id: Int,
    val text: String,
    val author: String,
)
