package com.capsula.app.ui.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.capsula.app.data.remote.AuthException
import com.capsula.app.data.repository.AccountRepository
import com.capsula.app.domain.AuthValidation
import com.capsula.app.domain.AuthValidator
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode { SIGN_IN, SIGN_UP }

data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val validation: AuthValidation = AuthValidation(),
    val isLoading: Boolean = false,
    // Ошибка от сервера (неверный пароль, нет сети…).
    val errorMessage: String? = null,
)

// ViewModel экрана входа и регистрации (одна форма, два режима).
class AuthViewModel(
    savedStateHandle: SavedStateHandle,
    private val accountRepository: AccountRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(mode = if (savedStateHandle.get<Boolean>(ARG_SIGN_UP) == true) AuthMode.SIGN_UP else AuthMode.SIGN_IN),
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    // Одноразовое событие: вход выполнен, экран нужно закрыть.
    private val _signedIn = Channel<Unit>(Channel.BUFFERED)
    val signedIn: Flow<Unit> = _signedIn.receiveAsFlow()

    val isAvailable: Boolean get() = accountRepository.isAvailable

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value, validation = it.validation.copy(nameError = null)) }

    fun onEmailChange(value: String) = _uiState.update { it.copy(email = value, validation = it.validation.copy(emailError = null)) }

    fun onPasswordChange(value: String) =
        _uiState.update { it.copy(password = value, validation = it.validation.copy(passwordError = null)) }

    fun onConfirmChange(value: String) =
        _uiState.update { it.copy(confirmPassword = value, validation = it.validation.copy(confirmError = null)) }

    fun toggleMode() = _uiState.update {
        it.copy(
            mode = if (it.mode == AuthMode.SIGN_IN) AuthMode.SIGN_UP else AuthMode.SIGN_IN,
            validation = AuthValidation(),
            errorMessage = null,
        )
    }

    fun submit() {
        val state = _uiState.value
        if (state.isLoading) return
        // Сначала проверка на телефоне, чтобы не отправлять заведомо неверные данные на сервер.
        val validation = when (state.mode) {
            AuthMode.SIGN_IN -> AuthValidator.validateSignIn(state.email, state.password)
            AuthMode.SIGN_UP -> AuthValidator.validateSignUp(state.name, state.email, state.password, state.confirmPassword)
        }
        if (!validation.isValid) {
            _uiState.update { it.copy(validation = validation, errorMessage = null) }
            return
        }
        _uiState.update { it.copy(isLoading = true, validation = validation, errorMessage = null) }
        viewModelScope.launch {
            try {
                when (state.mode) {
                    AuthMode.SIGN_IN -> accountRepository.signIn(state.email, state.password)
                    AuthMode.SIGN_UP -> accountRepository.signUp(state.name, state.email, state.password)
                }
                _uiState.update { it.copy(isLoading = false, password = "", confirmPassword = "") }
                _signedIn.send(Unit)
            } catch (e: AuthException) {
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message) }
            }
        }
    }

    companion object {
        // Аргумент маршрута: открыть сразу в режиме регистрации.
        const val ARG_SIGN_UP = "signUp"
    }
}
