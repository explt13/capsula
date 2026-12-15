package com.capsula.app.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.capsula.app.CapsulaApplication
import com.capsula.app.notifications.CapsulaNotifications

// Фоновая синхронизация капсул с Firestore. Запускается WorkManager, только когда есть интернет.
class CapsuleSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as CapsulaApplication).container
        return try {
            val result = container.syncRepository.sync()
            if (result.downloaded > 0) {
                // Например, вход на новом телефоне: капсулы вернулись из облака.
                CapsulaNotifications.showCapsulesRestored(applicationContext, result.downloaded)
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Sync failed, attempt ${runAttemptCount + 1}", e)
            // Несколько раз повторяем (WorkManager подождёт по backoff), потом сдаёмся до следующего запроса.
            if (runAttemptCount < MAX_ATTEMPTS - 1) Result.retry() else Result.failure()
        }
    }

    private companion object {
        const val TAG = "CapsuleSyncWorker"
        const val MAX_ATTEMPTS = 3
    }
}
