package com.capsula.app.data

import com.capsula.app.data.model.AuthUser
import com.capsula.app.data.model.CapsuleContent
import com.capsula.app.data.model.CapsuleEventType
import com.capsula.app.data.model.Mood
import com.capsula.app.data.remote.AuthDataSource
import com.capsula.app.data.remote.CapsuleDto
import com.capsula.app.data.remote.CloudDataSource
import com.capsula.app.data.remote.UserDto
import com.capsula.app.data.repository.OfflineCapsuleRepository
import com.capsula.app.data.repository.SyncRepository
import com.capsula.app.domain.Durations
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRepositoryTest {

    // «Облако» в памяти вместо Firestore.
    private class FakeCloud : CloudDataSource {
        val capsules = mutableMapOf<String, CapsuleDto>()
        var lastSyncAt: Long? = null

        override suspend fun getProfile(userId: String): UserDto? = null
        override suspend fun saveProfile(userId: String, profile: UserDto) = Unit
        override suspend fun updateName(userId: String, name: String) = Unit

        override suspend fun saveSyncInfo(userId: String, syncedAt: Long, capsuleCount: Int) {
            lastSyncAt = syncedAt
        }

        override suspend fun getCapsules(userId: String): List<CapsuleDto> = capsules.values.toList()

        override suspend fun uploadCapsule(userId: String, capsule: CapsuleDto) {
            capsules[capsule.remoteId] = capsule
        }

        override suspend fun deleteCapsule(userId: String, remoteId: String) {
            capsules.remove(remoteId)
        }
    }

    private class FakeAuth(user: AuthUser?) : AuthDataSource {
        override val isAvailable = true
        override val currentUser: StateFlow<AuthUser?> = MutableStateFlow(user)
        override suspend fun signUp(email: String, password: String) = error("not used")
        override suspend fun signIn(email: String, password: String) = error("not used")
        override fun signOut() = Unit
    }

    private var now = 1_000_000L
    private val dao = FakeCapsuleDao()
    private val scheduler = FakeWorkScheduler()
    private val cloud = FakeCloud()
    private val capsules = OfflineCapsuleRepository(dao, { now }, scheduler)
    private val content = CapsuleContent("Hello", "A letter", null, Mood.GOOD)

    private fun sync(user: AuthUser? = AuthUser("uid", "a@b.com")) =
        SyncRepository(dao, cloud, FakeAuth(user), scheduler, { now })

    private fun remoteCapsule(remoteId: String, updatedAt: Long) = CapsuleDto(
        remoteId = remoteId, title = "From cloud", message = "Hi", questionForFuture = null,
        moodAtSealing = "GOOD", createdAt = 1L, updatedAt = updatedAt, sealedAt = 1L,
        unlockAt = now + Durations.DAY, openedAt = null, moodAtOpening = null, reflection = null,
        postponeCount = 0, trashedAt = null,
    )

    @Test
    fun `guest capsules are not sent anywhere`() = runTest {
        capsules.seal(null, content, unlockAt = now + Durations.HOUR)
        sync(user = null).sync()
        assertTrue(cloud.capsules.isEmpty())
        assertEquals(1, capsules.unsyncedCount.first())
    }

    @Test
    fun `local changes are uploaded and marked synced`() = runTest {
        val id = capsules.seal(null, content, unlockAt = now + Durations.HOUR)
        sync().sync()

        val remoteId = dao.getById(id)!!.remoteId!!
        assertEquals("Hello", cloud.capsules[remoteId]?.title)
        assertEquals(0, capsules.unsyncedCount.first())
        assertEquals(now, cloud.lastSyncAt)
    }

    @Test
    fun `capsules from the cloud are downloaded with a reminder`() = runTest {
        cloud.capsules["r1"] = remoteCapsule("r1", updatedAt = 5L)

        val result = sync().sync()

        assertEquals(1, result.downloaded)
        val local = dao.getByRemoteId("r1")!!
        assertEquals("From cloud", local.title)
        assertEquals(CapsuleEventType.DOWNLOADED, capsules.observeHistory(local.id).first().single().type)
        assertEquals(now + Durations.DAY, scheduler.reminders[local.id])
    }

    @Test
    fun `newer cloud version wins and deletions reach the cloud`() = runTest {
        val id = capsules.seal(null, content, unlockAt = now + Durations.HOUR)
        val sync = sync()
        sync.sync()
        val remoteId = dao.getById(id)!!.remoteId!!

        // На другом устройстве капсулу переименовали позже.
        cloud.capsules[remoteId] = cloud.capsules[remoteId]!!.copy(title = "Renamed", updatedAt = now + 10)
        sync.sync()
        assertEquals("Renamed", dao.getById(id)!!.title)

        capsules.moveToTrash(id)
        capsules.deletePermanently(id)
        sync.sync()
        assertNull(cloud.capsules[remoteId])
        assertTrue(dao.getDeleted().isEmpty())
    }
}
