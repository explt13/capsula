package com.capsula.app.ui.inspire

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.capsula.app.data.repository.QuoteRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

// ViewModel экрана Inspire. Цитаты приходят из Room через Flow, а сеть только обновляет кэш.
class InspireViewModel(
    private val repository: QuoteRepository,
) : ViewModel() {

    private data class RefreshState(val isRefreshing: Boolean = false, val errorMessage: String? = null)

    private val refreshState = MutableStateFlow(RefreshState())
    private var refreshJob: Job? = null

    val uiState: StateFlow<InspireUiState> = combine(
        repository.quotes,
        repository.lastUpdated,
        refreshState,
    ) { quotes, lastUpdated, refresh ->
        InspireUiState(
            quotes = quotes,
            isLoading = false,
            isRefreshing = refresh.isRefreshing,
            errorMessage = refresh.errorMessage,
            lastUpdated = lastUpdated,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InspireUiState(),
    )

    // Вызывается каждый раз, когда пользователь открывает экран: обновляет кэш, только если он устарел.
    fun onScreenVisible() = refresh(force = false)

    // Кнопка обновления и Retry: всегда новый запрос.
    fun onRefreshClick() = refresh(force = true)

    private fun refresh(force: Boolean) {
        // Если запрос уже идёт, второй не нужен.
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            refreshState.value = RefreshState(isRefreshing = true)
            val error = try {
                repository.refresh(force)
                null
            } catch (e: IOException) {
                "No internet connection. Check your network and try again."
            } catch (e: HttpException) {
                "Server error ${e.code()}. Please try again later."
            }
            refreshState.value = RefreshState(isRefreshing = false, errorMessage = error)
        }
    }
}
