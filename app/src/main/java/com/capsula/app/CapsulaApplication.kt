package com.capsula.app

import android.app.Application
import com.capsula.app.di.AppContainer
import com.capsula.app.notifications.CapsulaNotifications

class CapsulaApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(context = this)
        CapsulaNotifications.createChannels(this)
        // Сессия Firebase сохраняется между запусками: если пользователь уже вошёл,
        // проверяем, что периодическая синхронизация запланирована (KEEP не создаёт дубликат).
        if (container.authDataSource.currentUser.value != null) {
            container.workScheduler.startPeriodicSync()
        }
    }
}
