package com.capsula.app.ui.inspire

import com.capsula.app.data.model.Quote

// Состояние экрана Inspire. Цитаты всегда из кэша (Room), поэтому список и ошибка могут быть одновременно:
// например, нет интернета, но показываем цитаты, загруженные раньше.
data class InspireUiState(
    val quotes: List<Quote> = emptyList(),
    // true, пока кэш ещё не прочитан из базы (первый кадр).
    val isLoading: Boolean = true,
    // Идёт запрос к серверу.
    val isRefreshing: Boolean = false,
    // Ошибка последнего обновления (null — всё хорошо).
    val errorMessage: String? = null,
    // Когда кэш последний раз обновлялся из сети.
    val lastUpdated: Long? = null,
)
