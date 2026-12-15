package com.capsula.app.data.remote

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Работа с Cloud Firestore. Структура данных:
 *
 *   users/{uid}                       профиль: name, email, createdAt, lastSyncAt, capsuleCount
 *   users/{uid}/capsules/{remoteId}   капсулы пользователя
 *
 * Правила доступа (firestore.rules в корне репозитория) разрешают читать и писать
 * только в свою ветку users/{uid}, поэтому чужие капсулы недоступны.
 *
 * Документы переводятся в DTO вручную (getString/getLong), без рефлексии: так видно каждое поле.
 */
class FirestoreDataSource(
    private val firestore: FirebaseFirestore,
) : CloudDataSource {

    private fun userDoc(userId: String) = firestore.collection(USERS).document(userId)

    private fun capsules(userId: String) = userDoc(userId).collection(CAPSULES)

    override suspend fun getProfile(userId: String): UserDto? = call {
        // Source.SERVER: всегда свежие данные с сервера. Без сети будет ошибка, и экран покажет Retry.
        val doc = userDoc(userId).get(Source.SERVER).awaitWithTimeout()
        if (doc.exists()) doc.toUserDto() else null
    }

    override suspend fun saveProfile(userId: String, profile: UserDto) = call {
        userDoc(userId).set(profile.toMap()).awaitWithTimeout()
        Unit
    }

    override suspend fun updateName(userId: String, name: String) = call {
        userDoc(userId).update(FIELD_NAME, name).awaitWithTimeout()
        Unit
    }

    override suspend fun saveSyncInfo(userId: String, syncedAt: Long, capsuleCount: Int) = call {
        // merge: меняем только эти два поля, имя и почта остаются.
        userDoc(userId)
            .set(mapOf(FIELD_LAST_SYNC to syncedAt, FIELD_CAPSULE_COUNT to capsuleCount), SetOptions.merge())
            .awaitWithTimeout()
        Unit
    }

    override suspend fun getCapsules(userId: String): List<CapsuleDto> = call {
        capsules(userId).get(Source.SERVER).awaitWithTimeout().documents.map { it.toCapsuleDto() }
    }

    override suspend fun uploadCapsule(userId: String, capsule: CapsuleDto) = call {
        capsules(userId).document(capsule.remoteId).set(capsule.toMap()).awaitWithTimeout()
        Unit
    }

    override suspend fun deleteCapsule(userId: String, remoteId: String) = call {
        capsules(userId).document(remoteId).delete().awaitWithTimeout()
        Unit
    }

    // Переводит ошибки Firestore в CloudException с понятным текстом.
    private suspend fun <T> call(block: suspend () -> T): T =
        try {
            block()
        } catch (e: FirebaseFirestoreException) {
            throw CloudException(
                message = when (e.code) {
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                    -> NO_CONNECTION
                    FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    FirebaseFirestoreException.Code.UNAUTHENTICATED,
                    -> "Access denied. Please log out and sign in again."
                    else -> "Cloud error (${e.code.name}). Please try again."
                },
                cause = e,
            )
        }

    // Запись в Firestore без сети не падает, а ждёт подтверждения сервера бесконечно.
    // Ограничиваем ожидание, чтобы показать ошибку вместо вечной загрузки.
    private suspend fun <T> Task<T>.awaitWithTimeout(): T =
        try {
            withTimeout(TIMEOUT_MILLIS) { await() }
        } catch (e: TimeoutCancellationException) {
            throw CloudException(NO_CONNECTION, e)
        }

    private companion object {
        const val USERS = "users"
        const val CAPSULES = "capsules"
        const val FIELD_NAME = "name"
        const val FIELD_LAST_SYNC = "lastSyncAt"
        const val FIELD_CAPSULE_COUNT = "capsuleCount"
        const val TIMEOUT_MILLIS = 15_000L
        const val NO_CONNECTION = "No internet connection. Check your network and try again."
    }
}

private fun UserDto.toMap(): Map<String, Any?> = mapOf(
    "name" to name,
    "email" to email,
    "createdAt" to createdAt,
    "lastSyncAt" to lastSyncAt,
    "capsuleCount" to capsuleCount,
)

private fun DocumentSnapshot.toUserDto(): UserDto = UserDto(
    name = getString("name").orEmpty(),
    email = getString("email").orEmpty(),
    createdAt = getLong("createdAt") ?: 0L,
    lastSyncAt = getLong("lastSyncAt"),
    capsuleCount = getLong("capsuleCount")?.toInt() ?: 0,
)

private fun CapsuleDto.toMap(): Map<String, Any?> = mapOf(
    "title" to title,
    "message" to message,
    "questionForFuture" to questionForFuture,
    "moodAtSealing" to moodAtSealing,
    "createdAt" to createdAt,
    "updatedAt" to updatedAt,
    "sealedAt" to sealedAt,
    "unlockAt" to unlockAt,
    "openedAt" to openedAt,
    "moodAtOpening" to moodAtOpening,
    "reflection" to reflection,
    "postponeCount" to postponeCount,
    "trashedAt" to trashedAt,
)

// remoteId — это id самого документа, отдельным полем он не хранится.
private fun DocumentSnapshot.toCapsuleDto(): CapsuleDto = CapsuleDto(
    remoteId = id,
    title = getString("title").orEmpty(),
    message = getString("message").orEmpty(),
    questionForFuture = getString("questionForFuture"),
    moodAtSealing = getString("moodAtSealing"),
    createdAt = getLong("createdAt") ?: 0L,
    updatedAt = getLong("updatedAt") ?: 0L,
    sealedAt = getLong("sealedAt"),
    unlockAt = getLong("unlockAt"),
    openedAt = getLong("openedAt"),
    moodAtOpening = getString("moodAtOpening"),
    reflection = getString("reflection"),
    postponeCount = getLong("postponeCount")?.toInt() ?: 0,
    trashedAt = getLong("trashedAt"),
)
