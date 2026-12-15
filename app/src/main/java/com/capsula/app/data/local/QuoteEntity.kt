package com.capsula.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

// Таблица quotes: кэш цитат, загруженных из REST API. Благодаря ей экран Inspire работает без интернета.
// id берётся с сервера, поэтому одна и та же цитата не сохранится дважды.
@Entity(tableName = "quotes")
data class QuoteEntity(
    @PrimaryKey
    val id: Int,
    val text: String,
    val author: String,
    // Когда цитата была загружена. По нему решаем, пора ли обновлять кэш.
    @ColumnInfo(name = "fetched_at")
    val fetchedAt: Long,
)
