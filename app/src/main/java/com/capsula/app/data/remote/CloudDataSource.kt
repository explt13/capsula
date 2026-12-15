package com.capsula.app.data.remote

import java.io.IOException

// Удалённый источник данных пользователя (Firestore). Интерфейс нужен, чтобы репозитории
// не зависели от Firebase напрямую и чтобы в тестах можно было подставить фейк.
interface CloudDataSource {

    suspend fun getProfile(userId: String): UserDto?

    suspend fun saveProfile(userId: String, profile: UserDto)

    suspend fun updateName(userId: String, name: String)

    // Обновляет время последней синхронизации и число капсул в облаке.
    suspend fun saveSyncInfo(userId: String, syncedAt: Long, capsuleCount: Int)

    suspend fun getCapsules(userId: String): List<CapsuleDto>

    suspend fun uploadCapsule(userId: String, capsule: CapsuleDto)

    suspend fun deleteCapsule(userId: String, remoteId: String)
}

// Ошибка облака с понятным пользователю текстом. Наследуется от IOException, как и любые сетевые ошибки.
class CloudException(message: String, cause: Throwable? = null) : IOException(message, cause)
