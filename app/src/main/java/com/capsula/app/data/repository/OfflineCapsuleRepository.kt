package com.capsula.app.data.repository

import com.capsula.app.data.local.CapsuleDao
import com.capsula.app.data.local.CapsuleEntity
import com.capsula.app.data.local.CapsuleEventEntity
import com.capsula.app.data.local.toDomain
import com.capsula.app.data.model.ActivityItem
import com.capsula.app.data.model.Capsule
import com.capsula.app.data.model.CapsuleContent
import com.capsula.app.data.model.CapsuleEvent
import com.capsula.app.data.model.CapsuleEventType
import com.capsula.app.data.model.Mood
import com.capsula.app.domain.TimeFormatter
import com.capsula.app.domain.TimeProvider
import com.capsula.app.work.WorkScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Реализация репозитория поверх Room. Room — главный источник данных («offline-first»):
 * все экраны читают и пишут только локальную базу, поэтому приложение полностью работает без интернета.
 *
 * Каждое изменение капсулы сопровождается записью в историю (capsule_events),
 * и обе записи делаются в одной транзакции через методы DAO с @Transaction.
 *
 * После каждого изменения капсула помечается как несинхронизированная (is_synced = 0) и
 * планируется синхронизация с облаком (WorkManager выполнит её, когда появится интернет).
 */
class OfflineCapsuleRepository(
    private val dao: CapsuleDao,
    private val timeProvider: TimeProvider,
    private val workScheduler: WorkScheduler,
) : CapsuleRepository {

    override val capsules: Flow<List<Capsule>> =
        dao.observeActive().map { rows -> rows.map { it.toDomain() } }

    override val trashedCapsules: Flow<List<Capsule>> =
        dao.observeTrashed().map { rows -> rows.map { it.toDomain() } }

    override val unsyncedCount: Flow<Int> = dao.observeUnsyncedCount()

    override fun observeCapsule(id: Long): Flow<Capsule?> =
        dao.observeById(id).map { it?.toDomain() }

    override fun observeHistory(capsuleId: Long): Flow<List<CapsuleEvent>> =
        dao.observeEvents(capsuleId).map { rows -> rows.map { it.toDomain() } }

    override fun observeRecentActivity(limit: Int): Flow<List<ActivityItem>> =
        dao.observeRecentActivity(limit).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getCapsule(id: Long): Capsule? = dao.getById(id)?.toDomain()

    override suspend fun saveDraft(id: Long?, content: CapsuleContent): Long {
        val now = timeProvider.now()
        if (id == null) {
            val entity = newEntity(content, now)
            return insert(entity, event(0, CapsuleEventType.DRAFT_CREATED, now))
        }
        val existing = requireDraft(id)
        update(existing.withContent(content), event(id, CapsuleEventType.DRAFT_EDITED, now))
        return id
    }

    override suspend fun seal(id: Long?, content: CapsuleContent, unlockAt: Long): Long {
        val now = timeProvider.now()
        val details = "Opens on ${TimeFormatter.dateTime(unlockAt)}"
        val sealedId = if (id == null) {
            val entity = newEntity(content, now).copy(sealedAt = now, unlockAt = unlockAt)
            insert(entity, event(0, CapsuleEventType.SEALED, now, details))
        } else {
            val existing = requireDraft(id)
            update(
                existing.withContent(content).copy(sealedAt = now, unlockAt = unlockAt),
                event(id, CapsuleEventType.SEALED, now, details),
            )
            id
        }
        workScheduler.scheduleUnlockReminder(sealedId, unlockAt)
        return sealedId
    }

    override suspend fun rename(id: Long, newTitle: String) {
        val existing = dao.getById(id) ?: return
        val title = newTitle.trim()
        if (title == existing.title) return
        update(
            existing.copy(title = title),
            event(id, CapsuleEventType.RENAMED, timeProvider.now(), "“${existing.title}” → “$title”"),
        )
    }

    override suspend fun postpone(id: Long, newUnlockAt: Long, label: String) {
        val existing = dao.getById(id) ?: return
        update(
            existing.copy(unlockAt = newUnlockAt, postponeCount = existing.postponeCount + 1),
            event(
                id,
                CapsuleEventType.POSTPONED,
                timeProvider.now(),
                "$label, now opens on ${TimeFormatter.dateTime(newUnlockAt)}",
            ),
        )
        // Старое напоминание заменяется новым (у работы уникальное имя для каждой капсулы).
        workScheduler.scheduleUnlockReminder(id, newUnlockAt)
    }

    override suspend fun markOpened(id: Long, openedAt: Long) {
        val existing = dao.getById(id) ?: return
        if (existing.openedAt != null) return
        update(existing.copy(openedAt = openedAt), event(id, CapsuleEventType.OPENED, openedAt))
    }

    override suspend fun saveReflection(id: Long, mood: Mood, reflection: String) {
        val existing = dao.getById(id) ?: return
        val type = if (existing.moodAtOpening == null) CapsuleEventType.REPLIED else CapsuleEventType.REPLY_EDITED
        update(
            existing.copy(moodAtOpening = mood, reflection = reflection.trim().ifBlank { null }),
            event(id, type, timeProvider.now(), "Feeling ${mood.label.lowercase()} ${mood.emoji}"),
        )
    }

    override suspend fun moveToTrash(id: Long) {
        val existing = dao.getById(id) ?: return
        if (existing.trashedAt != null) return
        val now = timeProvider.now()
        update(existing.copy(trashedAt = now), event(id, CapsuleEventType.TRASHED, now))
    }

    override suspend fun restoreFromTrash(id: Long) {
        val existing = dao.getById(id) ?: return
        if (existing.trashedAt == null) return
        update(existing.copy(trashedAt = null), event(id, CapsuleEventType.RESTORED, timeProvider.now()))
        // В корзине напоминание не показывается, поэтому после восстановления планируем его снова.
        val unlockAt = existing.unlockAt
        if (unlockAt != null && existing.openedAt == null) {
            workScheduler.scheduleUnlockReminder(id, unlockAt)
        }
    }

    override suspend fun deletePermanently(id: Long) {
        val existing = dao.getById(id) ?: return
        dao.deleteForever(existing, timeProvider.now())
        workScheduler.requestSync()
    }

    override suspend fun emptyTrash(): Int {
        val count = dao.deleteAllTrashedForever(timeProvider.now())
        if (count > 0) workScheduler.requestSync()
        return count
    }

    override suspend fun clearLocalData() = dao.clearAll()

    // Новая капсула + первое событие. Новой капсуле сразу выдаётся remote_id для облака.
    private suspend fun insert(entity: CapsuleEntity, firstEvent: CapsuleEventEntity): Long {
        val id = dao.insertWithEvent(entity, firstEvent)
        workScheduler.requestSync()
        return id
    }

    // Любое изменение: обновляем updated_at (по нему решаются конфликты при синхронизации),
    // помечаем капсулу несинхронизированной и просим синхронизацию.
    private suspend fun update(entity: CapsuleEntity, event: CapsuleEventEntity) {
        dao.updateWithEvent(entity.copy(updatedAt = event.timestamp, isSynced = false), event)
        workScheduler.requestSync()
    }

    private suspend fun requireDraft(id: Long): CapsuleEntity {
        val existing = checkNotNull(dao.getById(id)) { "Capsule $id does not exist" }
        check(existing.sealedAt == null) { "Capsule $id is sealed and can't be edited" }
        return existing
    }

    private fun newEntity(content: CapsuleContent, now: Long) = CapsuleEntity(
        title = content.title.trim(),
        message = content.message.trim(),
        questionForFuture = content.questionForFuture?.trim()?.ifBlank { null },
        moodAtSealing = content.mood,
        createdAt = now,
        updatedAt = now,
        sealedAt = null,
        unlockAt = null,
        openedAt = null,
        moodAtOpening = null,
        reflection = null,
        postponeCount = 0,
        trashedAt = null,
        remoteId = UUID.randomUUID().toString(),
        isSynced = false,
    )

    private fun CapsuleEntity.withContent(content: CapsuleContent) = copy(
        title = content.title.trim(),
        message = content.message.trim(),
        questionForFuture = content.questionForFuture?.trim()?.ifBlank { null },
        moodAtSealing = content.mood,
    )

    private fun event(capsuleId: Long, type: CapsuleEventType, timestamp: Long, details: String? = null) =
        CapsuleEventEntity(capsuleId = capsuleId, type = type, timestamp = timestamp, details = details)
}
