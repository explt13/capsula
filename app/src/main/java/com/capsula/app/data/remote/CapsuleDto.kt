package com.capsula.app.data.remote

import com.capsula.app.data.local.CapsuleEntity
import com.capsula.app.data.model.Mood

// Капсула в том виде, в котором она хранится в Firestore (users/{uid}/capsules/{remoteId}).
// Это сетевой DTO: отдельный от CapsuleEntity (Room) и Capsule (модель для UI).
// Настроения хранятся строками (имя enum), время — миллисекундами.
data class CapsuleDto(
    val remoteId: String,
    val title: String,
    val message: String,
    val questionForFuture: String?,
    val moodAtSealing: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val sealedAt: Long?,
    val unlockAt: Long?,
    val openedAt: Long?,
    val moodAtOpening: String?,
    val reflection: String?,
    val postponeCount: Int,
    val trashedAt: Long?,
)

// Профиль пользователя в Firestore (users/{uid}).
data class UserDto(
    val name: String,
    val email: String,
    val createdAt: Long,
    val lastSyncAt: Long?,
    val capsuleCount: Int,
)

fun CapsuleEntity.toDto(): CapsuleDto = CapsuleDto(
    remoteId = checkNotNull(remoteId) { "Capsule $id has no remote id" },
    title = title,
    message = message,
    questionForFuture = questionForFuture,
    moodAtSealing = moodAtSealing?.name,
    createdAt = createdAt,
    updatedAt = updatedAt,
    sealedAt = sealedAt,
    unlockAt = unlockAt,
    openedAt = openedAt,
    moodAtOpening = moodAtOpening?.name,
    reflection = reflection,
    postponeCount = postponeCount,
    trashedAt = trashedAt,
)

// localId = 0 — новая строка (Room сам выдаст id), иначе обновление существующей.
fun CapsuleDto.toEntity(localId: Long = 0): CapsuleEntity = CapsuleEntity(
    id = localId,
    title = title,
    message = message,
    questionForFuture = questionForFuture,
    moodAtSealing = moodAtSealing.toMood(),
    createdAt = createdAt,
    updatedAt = updatedAt,
    sealedAt = sealedAt,
    unlockAt = unlockAt,
    openedAt = openedAt,
    moodAtOpening = moodAtOpening.toMood(),
    reflection = reflection,
    postponeCount = postponeCount,
    trashedAt = trashedAt,
    remoteId = remoteId,
    // Данные только что пришли из облака, значит в облаке они уже есть.
    isSynced = true,
)

private fun String?.toMood(): Mood? = this?.let { name -> Mood.entries.firstOrNull { it.name == name } }
