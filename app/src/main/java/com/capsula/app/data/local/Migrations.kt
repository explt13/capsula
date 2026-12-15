package com.capsula.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Миграции базы. Без них при смене версии Room либо упадёт, либо (с fallbackToDestructiveMigration)
// удалит все капсулы пользователя. Миграция меняет схему и сохраняет данные.

// Версия 1 → 2 (End-term): синхронизация с облаком и кэш цитат.
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Новые колонки для синхронизации капсул.
        db.execSQL("ALTER TABLE capsules ADD COLUMN remote_id TEXT")
        db.execSQL("ALTER TABLE capsules ADD COLUMN is_synced INTEGER NOT NULL DEFAULT 0")
        // У старых капсул ещё нет remote_id: выдаём каждой случайный (32 hex-символа).
        db.execSQL("UPDATE capsules SET remote_id = lower(hex(randomblob(16)))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_capsules_remote_id ON capsules (remote_id)")

        // Удалённые навсегда капсулы, которые ещё нужно удалить в облаке.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS deleted_capsules (" +
                "remote_id TEXT NOT NULL, deleted_at INTEGER NOT NULL, PRIMARY KEY(remote_id))",
        )

        // Кэш цитат для экрана Inspire.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS quotes (" +
                "id INTEGER NOT NULL, text TEXT NOT NULL, author TEXT NOT NULL, fetched_at INTEGER NOT NULL, " +
                "PRIMARY KEY(id))",
        )
    }
}
