package com.capsula.app.data.repository

import com.capsula.app.data.local.QuoteDao
import com.capsula.app.data.local.toDomain
import com.capsula.app.data.model.Quote
import com.capsula.app.data.remote.QuotesApiService
import com.capsula.app.data.remote.toEntity
import com.capsula.app.domain.Durations
import com.capsula.app.domain.TimeProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.IOException
import kotlin.random.Random

// Репозиторий цитат: ViewModel получает данные отсюда и не знает ни про Retrofit, ни про Room.
interface QuoteRepository {

    // Цитаты из кэша (Room). Обновляются сами, когда refresh сохраняет новую порцию.
    val quotes: Flow<List<Quote>>

    // Когда кэш последний раз обновлялся из сети (null — кэш пуст).
    val lastUpdated: Flow<Long?>

    // Загружает новую порцию из сети и сохраняет в кэш.
    // force = false: если кэш свежий (моложе CACHE_TTL), запрос не делается.
    // Ошибки сети (IOException) и HTTP (HttpException) пробрасываются: их показывает ViewModel.
    suspend fun refresh(force: Boolean)
}

/**
 * Offline-first: экран всегда показывает то, что лежит в Room, а сеть только обновляет кэш.
 * Без интернета пользователь видит цитаты, загруженные раньше.
 */
class OfflineFirstQuoteRepository(
    private val api: QuotesApiService,
    private val dao: QuoteDao,
    private val timeProvider: TimeProvider,
    private val random: Random = Random.Default,
) : QuoteRepository {

    override val quotes: Flow<List<Quote>> = dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override val lastUpdated: Flow<Long?> = dao.observeLastFetchedAt()

    override suspend fun refresh(force: Boolean) {
        val lastFetchedAt = dao.lastFetchedAt()
        if (!force && lastFetchedAt != null && timeProvider.now() - lastFetchedAt < CACHE_TTL) {
            // Кэш свежий: лишний запрос не нужен.
            return
        }
        // Случайный skip: каждый раз другая страница из ~1450 цитат.
        val response = retryOnNetworkError {
            api.getQuotes(limit = PAGE_SIZE, skip = random.nextInt(MAX_SKIP + 1))
        }
        // Пустой ответ не затирает кэш.
        if (response.quotes.isEmpty()) throw IOException("The server returned no quotes")
        val now = timeProvider.now()
        dao.replaceAll(response.quotes.map { it.toEntity(fetchedAt = now) })
    }

    // Повтор запроса при сетевой ошибке: 3 попытки с паузой 1 с и 2 с.
    // Ошибки HTTP (например 404) не повторяем: повтор их не исправит.
    private suspend fun <T> retryOnNetworkError(block: suspend () -> T): T {
        var pause = 1_000L
        repeat(MAX_ATTEMPTS - 1) {
            try {
                return block()
            } catch (e: IOException) {
                delay(pause)
                pause *= 2
            }
        }
        return block()
    }

    companion object {
        const val PAGE_SIZE = 20
        const val MAX_SKIP = 1400
        const val MAX_ATTEMPTS = 3
        const val CACHE_TTL = 30 * Durations.MINUTE
    }
}
