package com.capsula.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.capsula.app.CapsulaApplication
import com.capsula.app.data.model.CapsuleStatus
import com.capsula.app.domain.Durations
import com.capsula.app.notifications.CapsulaNotifications

// Срабатывает в момент окончания отсчёта и показывает уведомление «капсула готова к открытию».
class UnlockReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val capsuleId = inputData.getLong(KEY_CAPSULE_ID, -1L)
        if (capsuleId == -1L) return Result.failure()

        val container = (applicationContext as CapsulaApplication).container
        val capsule = try {
            container.capsuleRepository.getCapsule(capsuleId)
        } catch (e: Exception) {
            return if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
        // Пока задача ждала, капсулу могли вскрыть, отложить, убрать в корзину или удалить.
        // Проверяем свежие данные из базы и уведомляем, только если она действительно готова.
        // Небольшой запас в минуту на случай, если WorkManager запустил задачу чуть раньше.
        val now = container.timeProvider.now() + Durations.MINUTE
        if (capsule != null && !capsule.isTrashed && capsule.statusAt(now) == CapsuleStatus.READY) {
            CapsulaNotifications.showCapsuleReady(applicationContext, capsule.id, capsule.title)
        }
        return Result.success()
    }

    companion object {
        const val KEY_CAPSULE_ID = "capsule_id"
    }
}
