package com.capsula.app.data.remote

import com.capsula.app.data.model.AuthUser
import kotlinx.coroutines.flow.StateFlow

// Удалённый источник для входа и регистрации (Firebase Authentication).
interface AuthDataSource {

    // false, если в сборке нет google-services.json: тогда приложение работает только в режиме гостя.
    val isAvailable: Boolean

    // Текущий пользователь. Firebase сам хранит сессию на устройстве, поэтому после перезапуска
    // приложения здесь сразу будет пользователь, который вошёл раньше.
    val currentUser: StateFlow<AuthUser?>

    suspend fun signUp(email: String, password: String): AuthUser

    suspend fun signIn(email: String, password: String): AuthUser

    fun signOut()
}

// Ошибка входа или регистрации с текстом, который можно показать пользователю.
class AuthException(message: String, cause: Throwable? = null) : Exception(message, cause)
