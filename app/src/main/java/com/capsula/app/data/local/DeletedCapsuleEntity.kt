package com.capsula.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

// Таблица deleted_capsules: капсулы, удалённые навсегда на этом устройстве.
// Сама строка капсулы уже удалена, а здесь остаётся её remote_id, чтобы при следующей
// синхронизации удалить капсулу и в облаке. После этого запись отсюда тоже удаляется.
@Entity(tableName = "deleted_capsules")
data class DeletedCapsuleEntity(
    @PrimaryKey
    @ColumnInfo(name = "remote_id")
    val remoteId: String,
    @ColumnInfo(name = "deleted_at")
    val deletedAt: Long,
)
