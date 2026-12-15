package com.capsula.app.ui.inspire

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.capsula.app.data.repository.QuoteRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException
import kotlin.random.Random

// ViewModel экрана Inspire. Загружает цитаты через репозиторий в корутине и хранит состояние в StateFlow.
// Состояние переживает поворот экрана, поэтому запрос не повторяется при каждом повороте.
class InspireViewModel(
    private val repository: QuoteRepository,
    private val random: Random = Random.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow<InspireUiState>(InspireUiState.Loading)
    val uiState: StateFlow<InspireUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadQuotes()
    }

    // Загружает новую порцию цитат. Вызывается при старте, по кнопке обновления и по кнопке Retry.
    fun loadQuotes() {
        // Если предыдущий запрос ещё идёт, отменяем его, чтобы старый ответ не перезаписал новый.
        loadJob?.cancel()
        _uiState.value = InspireUiState.Loading
        loadJob = viewModelScope.launch {
            _uiState.value = try {
                // Случайный skip: каждый раз другая страница из ~1450 цитат.
                val quotes = repository.getQuotes(limit = PAGE_SIZE, skip = random.nextInt(MAX_SKIP + 1))
                if (quotes.isEmpty()) {
                    InspireUiState.Error("The server returned no quotes. Try again.")
                } else {
                    InspireUiState.Success(quotes)
                }
            } catch (e: IOException) {
                InspireUiState.Error("No internet connection. Check your network and try again.")
            } catch (e: HttpException) {
                InspireUiState.Error("Server error ${e.code()}. Please try again later.")
            }
        }
    }

    companion object {
        const val PAGE_SIZE = 20
        const val MAX_SKIP = 1400
    }
}
