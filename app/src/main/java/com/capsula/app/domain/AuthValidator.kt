package com.capsula.app.domain

data class AuthValidation(
    val nameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmError: String? = null,
) {
    val isValid: Boolean
        get() = listOf(nameError, emailError, passwordError, confirmError).all { it == null }
}

// Проверка форм входа и регистрации до запроса к серверу: пользователь сразу видит, что исправить.
object AuthValidator {
    const val PASSWORD_MIN_LENGTH = 6 // минимум Firebase Authentication
    const val NAME_MAX_LENGTH = 40

    private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun validateSignIn(email: String, password: String): AuthValidation = AuthValidation(
        emailError = emailError(email),
        passwordError = if (password.isEmpty()) "Enter your password" else null,
    )

    fun validateSignUp(name: String, email: String, password: String, confirm: String): AuthValidation =
        AuthValidation(
            nameError = nameError(name),
            emailError = emailError(email),
            passwordError = when {
                password.length < PASSWORD_MIN_LENGTH -> "Use at least $PASSWORD_MIN_LENGTH characters"
                password.isBlank() -> "The password can't be only spaces"
                else -> null
            },
            confirmError = if (confirm != password) "Passwords don't match" else null,
        )

    fun nameError(name: String): String? = when {
        name.isBlank() -> "Enter your name"
        name.trim().length > NAME_MAX_LENGTH -> "Keep the name under $NAME_MAX_LENGTH characters"
        else -> null
    }

    fun emailError(email: String): String? = when {
        email.isBlank() -> "Enter your email"
        !EMAIL_REGEX.matches(email.trim()) -> "This doesn't look like an email address"
        else -> null
    }
}
