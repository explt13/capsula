package com.capsula.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

// DAO для кэша цитат. Экран читает только из Room (Flow), а сеть лишь обновляет эту таблицу.
@Dao
abstract class QuoteDao {

    @Query("SELECT * FROM quotes ORDER BY id")
    abstract fun observeAll(): Flow<List<QuoteEntity>>

    @Query("SELECT MAX(fetched_at) FROM quotes")
    abstract fun observeLastFetchedAt(): Flow<Long?>

    @Query("SELECT MAX(fetched_at) FROM quotes")
    abstract suspend fun lastFetchedAt(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(quotes: List<QuoteEntity>)

    @Query("DELETE FROM quotes")
    abstract suspend fun deleteAll()

    // Старая порция заменяется новой в одной транзакции: экран не увидит пустой список между удалением и вставкой.
    @Transaction
    open suspend fun replaceAll(quotes: List<QuoteEntity>) {
        deleteAll()
        insertAll(quotes)
    }
}
