package com.capsula.app.data.repository

import com.capsula.app.data.local.CapsuleDao
import com.capsula.app.data.local.CapsuleEventEntity
import com.capsula.app.data.model.CapsuleEventType
import com.capsula.app.data.remote.AuthDataSource
import com.capsula.app.data.remote.CloudDataSource
import com.capsula.app.data.remote.toDto
import com.capsula.app.data.remote.toEntity
import com.capsula.app.domain.TimeProvider
import com.capsula.app.work.WorkScheduler

/**
 * Синхронизация капсул между Room (телефон) и Firestore (облако). Вызывается из CapsuleSyncWorker.
 *
 * Порядок:
 * 1. Капсулы, удалённые навсегда на телефоне, удаляются и в облаке.
 * 2. Загружаем капсулы из облака и сравниваем с локальными по remote_id:
 *    - капсулы нет на телефоне → добавляем (например, вход на новом телефоне);
 *    - в облаке версия новее (updatedAt больше) → обновляем локальную («побеждает последнее изменение»);
 *    - капсула была синхронизирована, но в облаке её больше нет → её удалили на другом устройстве, удаляем.
 * 3. Отправляем в облако всё, что изменилось на телефоне (is_synced = 0).
 * 4. Записываем в профиль время синхронизации и количество капсул.
 *
 * Если что-то падает (нет сети, ошибка сервера), исключение уходит в Worker, и WorkManager повторит попытку.
 * Шаги можно безопасно повторять: повторная загрузка той же капсулы ничего не ломает.
 */
class SyncRepository(
    private val dao: CapsuleDao,
    private val cloud: CloudDataSource,
    private val auth: AuthDataSource,
    private val workScheduler: WorkScheduler,
    private val timeProvider: TimeProvider,
) {

    // Возвращает, сколько капсул пришло из облака впервые (для уведомления). Гость: ничего не делаем.
    suspend fun sync(): SyncResult {
        val userId = auth.currentUser.value?.id ?: return SyncResult(downloaded = 0)

        // 1. Удаления.
        dao.getDeleted().forEach { deleted ->
            cloud.deleteCapsule(userId, deleted.remoteId)
            dao.removeDeleted(deleted.remoteId)
        }

        // 2. Из облака на телефон.
        val remoteCapsules = cloud.getCapsules(userId)
        val remoteIds = remoteCapsules.map { it.remoteId }.toSet()
        var downloaded = 0
        for (remote in remoteCapsules) {
            val local = dao.getByRemoteId(remote.remoteId)
            when {
                local == null -> {
                    val id = dao.insertWithEvent(
                        remote.toEntity(),
                        CapsuleEventEntity(
                            capsuleId = 0,
                            type = CapsuleEventType.DOWNLOADED,
                            timestamp = timeProvider.now(),
                            details = null,
                        ),
                    )
                    downloaded++
                    val unlockAt = remote.unlockAt
                    if (unlockAt != null && remote.openedAt == null && remote.trashedAt == null) {
                        workScheduler.scheduleUnlockReminder(id, unlockAt)
                    }
                }
                remote.updatedAt > local.updatedAt -> dao.updateCapsule(remote.toEntity(localId = local.id))
                // Иначе локальная версия такая же или новее: она уйдёт в облако на шаге 3.
            }
        }
        dao.getAll()
            .filter { it.isSynced && it.remoteId != null && it.remoteId !in remoteIds }
            .forEach { dao.deleteCapsule(it.id) }

        // 3. С телефона в облако.
        dao.getUnsynced().forEach { local ->
            cloud.uploadCapsule(userId, local.toDto())
            dao.markSynced(local.id, local.updatedAt)
        }

        // 4. Информация для профиля.
        cloud.saveSyncInfo(userId, syncedAt = timeProvider.now(), capsuleCount = dao.getAll().size)
        return SyncResult(downloaded = downloaded)
    }
}

data class SyncResult(val downloaded: Int)
