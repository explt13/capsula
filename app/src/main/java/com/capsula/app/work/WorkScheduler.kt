package com.capsula.app.work

import kotlinx.coroutines.flow.Flow

// Фоновые задачи приложения. Репозитории и ViewModel знают только этот интерфейс,
// реализация на WorkManager — WorkManagerScheduler (в тестах подставляется фейк).
interface WorkScheduler {

    // Синхронизировать капсулы с облаком, как только будет интернет. Для гостя ничего не делает.
    fun requestSync()

    // Периодическая синхронизация (раз в несколько часов) для вошедшего пользователя.
    fun startPeriodicSync()

    // Выход из аккаунта: отменить все синхронизации.
    fun stopSync()

    // Показать уведомление «капсула готова», когда наступит unlockAt.
    fun scheduleUnlockReminder(capsuleId: Long, unlockAt: Long)

    // Состояние последней синхронизации для экрана профиля.
    val syncStatus: Flow<SyncStatus>
}

enum class SyncStatus {
    IDLE,
    // Задача ждёт выполнения условий (интернета) или своей очереди.
    WAITING,
    RUNNING,
    SUCCEEDED,
    FAILED,
}
