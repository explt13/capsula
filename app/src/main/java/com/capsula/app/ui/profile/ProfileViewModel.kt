package com.capsula.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.capsula.app.data.model.UserProfile
import com.capsula.app.data.repository.AccountRepository
import com.capsula.app.data.repository.CapsuleRepository
import com.capsula.app.domain.AuthValidator
import com.capsula.app.work.SyncStatus
import com.capsula.app.work.WorkScheduler
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

// Загрузка профиля с сервера: загрузка, данные или ошибка с кнопкой Retry.
sealed interface ProfileLoad {
    data object Loading : ProfileLoad
    data class Success(val profile: UserProfile) : ProfileLoad
    data class Error(val message: String) : ProfileLoad
}

// Экран профиля для двух ролей: гость видит, что даёт аккаунт, вошедший пользователь — свой профиль.
sealed interface ProfileUiState {
    data object Loading : ProfileUiState

    // accountsAvailable = false, если в сборке нет настроек Firebase.
    data class Guest(val accountsAvailable: Boolean) : ProfileUiState

    data class SignedIn(
        val email: String,
        val profile: ProfileLoad,
        // Сколько капсул ещё не отправлено в облако.
        val unsyncedCount: Int,
        val syncStatus: SyncStatus,
    ) : ProfileUiState
}

class ProfileViewModel(
    private val accountRepository: AccountRepository,
    capsuleRepository: CapsuleRepository,
    workScheduler: WorkScheduler,
) : ViewModel() {

    private val profileLoad = MutableStateFlow<ProfileLoad>(ProfileLoad.Loading)

    val uiState: StateFlow<ProfileUiState> = combine(
        accountRepository.currentUser,
        profileLoad,
        capsuleRepository.unsyncedCount,
        workScheduler.syncStatus,
    ) { user, load, unsynced, syncStatus ->
        if (user == null) {
            ProfileUiState.Guest(accountsAvailable = accountRepository.isAvailable)
        } else {
            ProfileUiState.SignedIn(email = user.email, profile = load, unsyncedCount = unsynced, syncStatus = syncStatus)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfileUiState.Loading,
    )

    // Сообщения для snackbar.
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    init {
        // Профиль загружается, когда пользователь вошёл (в том числе сразу после входа на этом экране).
        viewModelScope.launch {
            accountRepository.currentUser
                .distinctUntilChanged { old, new -> old?.id == new?.id }
                .collect { user -> if (user != null) loadProfile() else profileLoad.value = ProfileLoad.Loading }
        }
        // После успешной синхронизации на сервере новое время и число капсул: обновляем профиль.
        viewModelScope.launch {
            workScheduler.syncStatus
                .distinctUntilChanged()
                .drop(1) // первое значение — старое состояние, оно уже учтено
                .filter { it == SyncStatus.SUCCEEDED }
                .collect { if (accountRepository.currentUser.value != null) loadProfile() }
        }
    }

    fun loadProfile() {
        viewModelScope.launch {
            // При повторной загрузке оставляем на экране старые данные, пока не придут новые.
            if (profileLoad.value !is ProfileLoad.Success) profileLoad.value = ProfileLoad.Loading
            profileLoad.value = try {
                ProfileLoad.Success(accountRepository.loadProfile())
            } catch (e: IOException) {
                ProfileLoad.Error(e.message ?: "Couldn't load your profile")
            }
        }
    }

    // Возвращает текст ошибки или null, если имя подходит (тогда диалог закрывается).
    fun updateName(name: String): String? {
        AuthValidator.nameError(name)?.let { return it }
        viewModelScope.launch {
            try {
                accountRepository.updateName(name)
                _messages.send("Name updated")
                loadProfile()
            } catch (e: IOException) {
                _messages.send(e.message ?: "Couldn't update the name")
            }
        }
        return null
    }

    fun syncNow() {
        accountRepository.syncNow()
    }

    fun signOut() {
        viewModelScope.launch {
            accountRepository.signOut()
            _messages.send("You are now using Capsula as a guest")
        }
    }
}
