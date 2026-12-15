package com.capsula.app.ui.inspire

import com.capsula.app.data.model.Quote

// Состояние экрана Inspire: загрузка, данные или ошибка. sealed interface, чтобы when в UI был исчерпывающим.
sealed interface InspireUiState {
    data object Loading : InspireUiState

    data class Success(val quotes: List<Quote>) : InspireUiState

    data class Error(val message: String) : InspireUiState
}
