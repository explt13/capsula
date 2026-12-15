package com.capsula.app.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.capsula.app.domain.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/**
 * Все фоновые задачи приложения через WorkManager. WorkManager сохраняет задачи в своей базе,
 * поэтому они выполнятся даже после закрытия приложения или перезагрузки телефона.
 *
 * - Синхронизация (CapsuleSyncWorker): только при наличии интернета (NetworkType.CONNECTED),
 *   при ошибке повтор с экспоненциальной задержкой (30 с, 60 с, 120 с…).
 * - Напоминание (UnlockReminderWorker): одноразовая задача с задержкой до момента открытия капсулы.
 */
class WorkManagerScheduler(
    context: Context,
    private val timeProvider: TimeProvider,
    // Синхронизация нужна только вошедшему пользователю.
    private val isSignedIn: () -> Boolean,
) : WorkScheduler {

    private val workManager = WorkManager.getInstance(context)

    private val networkConstraint = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    override fun requestSync() {
        if (!isSignedIn()) return
        val request = OneTimeWorkRequestBuilder<CapsuleSyncWorker>()
            .setConstraints(networkConstraint)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        // REPLACE: новая просьба заменяет старую. Синхронизацию безопасно начать заново,
        // а последняя задача увидит все изменения.
        workManager.enqueueUniqueWork(SYNC_NOW, ExistingWorkPolicy.REPLACE, request)
    }

    override fun startPeriodicSync() {
        val request = PeriodicWorkRequestBuilder<CapsuleSyncWorker>(SYNC_PERIOD_HOURS, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        // KEEP: если периодическая задача уже есть, не пересоздаём её при каждом запуске приложения.
        workManager.enqueueUniquePeriodicWork(SYNC_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun stopSync() {
        workManager.cancelUniqueWork(SYNC_NOW)
        workManager.cancelUniqueWork(SYNC_PERIODIC)
    }

    override fun scheduleUnlockReminder(capsuleId: Long, unlockAt: Long) {
        val delay = (unlockAt - timeProvider.now()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<UnlockReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(UnlockReminderWorker.KEY_CAPSULE_ID to capsuleId))
            .build()
        // Уникальное имя на капсулу: при откладывании старое напоминание заменяется новым.
        workManager.enqueueUniqueWork("unlock-$capsuleId", ExistingWorkPolicy.REPLACE, request)
    }

    override val syncStatus: Flow<SyncStatus> =
        workManager.getWorkInfosForUniqueWorkFlow(SYNC_NOW).map { infos ->
            when (infos.firstOrNull()?.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> SyncStatus.WAITING
                WorkInfo.State.RUNNING -> SyncStatus.RUNNING
                WorkInfo.State.SUCCEEDED -> SyncStatus.SUCCEEDED
                WorkInfo.State.FAILED -> SyncStatus.FAILED
                WorkInfo.State.CANCELLED, null -> SyncStatus.IDLE
            }
        }

    private companion object {
        const val SYNC_NOW = "capsule-sync"
        const val SYNC_PERIODIC = "capsule-sync-periodic"
        const val SYNC_PERIOD_HOURS = 6L
        const val BACKOFF_SECONDS = 30L
    }
}
