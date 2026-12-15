package com.capsula.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

// База данных приложения. Файл capsula.db хранится во внутренней памяти приложения, поэтому данные переживают перезапуск.
// Версия 1: capsules и capsule_events. Версия 2: синхронизация (remote_id, is_synced, deleted_capsules) и кэш цитат.
@Database(
    entities = [
        CapsuleEntity::class,
        CapsuleEventEntity::class,
        DeletedCapsuleEntity::class,
        QuoteEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class CapsulaDatabase : RoomDatabase() {

    abstract fun capsuleDao(): CapsuleDao

    abstract fun quoteDao(): QuoteDao

    companion object {
        private const val DATABASE_NAME = "capsula.db"

        fun build(context: Context): CapsulaDatabase =
            Room.databaseBuilder(context, CapsulaDatabase::class.java, DATABASE_NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
