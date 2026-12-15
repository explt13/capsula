package com.capsula.app.data

import com.capsula.app.work.SyncStatus
import com.capsula.app.work.WorkScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

// Вместо WorkManager в тестах: просто запоминает, что было запланировано.
class FakeWorkScheduler : WorkScheduler {
    var syncRequests = 0
    var periodicStarted = false
    val reminders = mutableMapOf<Long, Long>()

    override fun requestSync() {
        syncRequests++
    }

    override fun startPeriodicSync() {
        periodicStarted = true
    }

    override fun stopSync() {
        periodicStarted = false
    }

    override fun scheduleUnlockReminder(capsuleId: Long, unlockAt: Long) {
        reminders[capsuleId] = unlockAt
    }

    override val syncStatus: Flow<SyncStatus> = MutableStateFlow(SyncStatus.IDLE)
}
