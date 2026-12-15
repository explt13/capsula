package com.capsula.app.data.model

// Пользователь, который сейчас вошёл в аккаунт. null в AccountRepository означает режим гостя.
data class AuthUser(
    val id: String,
    val email: String,
)

// Профиль пользователя, загруженный из Firestore (документ users/{uid}).
data class UserProfile(
    val name: String,
    val email: String,
    val memberSince: Long,
    // Когда капсулы последний раз синхронизировались с облаком (null — ещё ни разу).
    val lastSyncAt: Long?,
    // Сколько капсул лежит в облаке после последней синхронизации.
    val capsulesInCloud: Int,
)
