package com.capsula.app.data.repository

import com.capsula.app.data.model.AuthUser
import com.capsula.app.data.model.UserProfile
import com.capsula.app.data.remote.AuthDataSource
import com.capsula.app.data.remote.CloudDataSource
import com.capsula.app.data.remote.UserDto
import com.capsula.app.domain.TimeProvider
import com.capsula.app.work.WorkScheduler
import kotlinx.coroutines.flow.StateFlow
import java.io.IOException

/**
 * Аккаунт пользователя: регистрация, вход, выход и профиль.
 * Объединяет Firebase Auth (AuthDataSource), Firestore (CloudDataSource), локальные капсулы и фоновые задачи.
 *
 * Роли: currentUser == null — гость (капсулы только на телефоне), иначе — вошедший пользователь
 * (облачная копия капсул, синхронизация между устройствами, профиль).
 */
class AccountRepository(
    private val auth: AuthDataSource,
    private val cloud: CloudDataSource,
    private val capsuleRepository: CapsuleRepository,
    private val workScheduler: WorkScheduler,
    private val timeProvider: TimeProvider,
) {
    val isAvailable: Boolean get() = auth.isAvailable

    val currentUser: StateFlow<AuthUser?> get() = auth.currentUser

    // Регистрация: аккаунт в Firebase Auth + документ профиля в Firestore.
    // Капсулы, написанные в режиме гостя, остаются и уходят в облако при первой синхронизации.
    suspend fun signUp(name: String, email: String, password: String): AuthUser {
        val user = auth.signUp(email.trim(), password)
        try {
            cloud.saveProfile(
                user.id,
                UserDto(
                    name = name.trim(),
                    email = user.email,
                    createdAt = timeProvider.now(),
                    lastSyncAt = null,
                    capsuleCount = 0,
                ),
            )
        } catch (e: IOException) {
            // Аккаунт уже создан, а профиль не сохранился (например, пропала сеть).
            // Не мешаем входу: loadProfile создаст профиль при первом открытии экрана.
        }
        startSync()
        return user
    }

    suspend fun signIn(email: String, password: String): AuthUser {
        val user = auth.signIn(email.trim(), password)
        startSync()
        return user
    }

    // Выход: останавливаем синхронизацию и убираем капсулы с телефона (их копия в облаке).
    // Следующий человек на этом телефоне начинает как гость с пустым хранилищем.
    suspend fun signOut() {
        workScheduler.stopSync()
        capsuleRepository.clearLocalData()
        auth.signOut()
    }

    // Профиль с сервера. Если документа нет (например, регистрация прервалась), создаём его.
    suspend fun loadProfile(): UserProfile {
        val user = checkNotNull(currentUser.value) { "Not signed in" }
        val dto = cloud.getProfile(user.id) ?: UserDto(
            name = user.email.substringBefore('@'),
            email = user.email,
            createdAt = timeProvider.now(),
            lastSyncAt = null,
            capsuleCount = 0,
        ).also { cloud.saveProfile(user.id, it) }
        return dto.toProfile()
    }

    suspend fun updateName(name: String) {
        val user = checkNotNull(currentUser.value) { "Not signed in" }
        cloud.updateName(user.id, name.trim())
    }

    fun syncNow() = workScheduler.requestSync()

    private fun startSync() {
        workScheduler.startPeriodicSync()
        workScheduler.requestSync()
    }
}

private fun UserDto.toProfile() = UserProfile(
    name = name,
    email = email,
    memberSince = createdAt,
    lastSyncAt = lastSyncAt,
    capsulesInCloud = capsuleCount,
)
