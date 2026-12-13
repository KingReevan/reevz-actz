package com.reevan.reevzactz

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.data.ActzDatabase
import com.reevan.reevzactz.data.PlanBox
import com.reevan.reevzactz.sync.CloudAct
import com.reevan.reevzactz.sync.CloudApi
import com.reevan.reevzactz.sync.CloudError
import com.reevan.reevzactz.sync.CloudSession
import com.reevan.reevzactz.sync.CloudState
import com.reevan.reevzactz.sync.CloudStore
import com.reevan.reevzactz.sync.CloudSync
import com.reevan.reevzactz.sync.CloudToken
import com.reevan.reevzactz.sync.SessionExpired
import com.reevan.reevzactz.sync.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * The sync engine against an in-memory database and a pretend cloud — the same rules as Neon's
 * (upsert by id, the cloud stamps each change, pull what changed since) without the network.
 * The real thing is checked by hand on the emulator (CLAUDE.md).
 */
@RunWith(AndroidJUnit4::class)
class CloudSyncTest {

    /** Another device's view of the cloud, and switches for trouble. */
    private class FakeCloud : CloudApi {
        val rows = LinkedHashMap<String, CloudAct>()
        private var clock = Instant.parse("2026-12-13T08:00:00Z")
        var offline = false
        var sessionEnded = false
        var expireNextJwt = false
        var tokensIssued = 0
        val signedOut = mutableListOf<String>()

        /** A change saved in the cloud, as another device would. */
        fun change(act: Act) {
            clock = clock.plusMillis(1)
            rows[act.uuid] = CloudAct(act.copy(id = 0, dirty = 0), clock.atOffset(ZoneOffset.UTC).toString())
        }

        fun text(uuid: String) = rows[uuid]?.act?.text

        override suspend fun signIn(email: String, password: String): CloudSession {
            if (offline) throw IOException()
            if (password != "right-password") throw CloudError("Wrong email or password.")
            return CloudSession("session=1", "user-1", email)
        }

        override suspend fun signUp(email: String, password: String) = signIn(email, password)

        override suspend fun signOut(cookie: String) {
            signedOut += cookie
        }

        override suspend fun token(cookie: String): CloudToken? {
            if (offline) throw IOException()
            if (sessionEnded) return null
            tokensIssued++
            return CloudToken("jwt-$tokensIssued", Instant.now().plusSeconds(900))
        }

        override suspend fun push(jwt: String, acts: List<Act>) {
            if (offline) throw IOException()
            if (expireNextJwt) {
                expireNextJwt = false
                throw SessionExpired()
            }
            acts.forEach(::change)
        }

        override suspend fun pull(jwt: String, since: String?, fromDay: LocalDate, limit: Int): List<CloudAct> {
            if (offline) throw IOException()
            val after = since?.let(OffsetDateTime::parse)
            return rows.values
                .filter { it.act.day >= fromDay && (after == null || OffsetDateTime.parse(it.updatedAt).isAfter(after)) }
                .sortedBy { OffsetDateTime.parse(it.updatedAt) }
                .take(limit)
        }
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 12, 13)
    private val tomorrow = today.plusDays(1)
    private lateinit var db: ActzDatabase
    private val dao get() = db.actDao()
    private val cloud = FakeCloud()
    private val prefs = context.getSharedPreferences("cloud-sync-test", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val writes = Mutex()
    private lateinit var sync: CloudSync

    @Before
    fun open() {
        prefs.edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, ActzDatabase::class.java).build()
        sync = CloudSync(
            api = cloud,
            store = CloudStore(prefs),
            dao = db.actDao(),
            inListOrder = { write -> writes.withLock { write(db.actDao()) } },
            scope = scope,
            today = { today },
            waitMillis = 0,
        )
    }

    @After
    fun close() {
        scope.cancel()
        db.close()
        prefs.edit().clear().commit()
    }

    /** Signs in and waits for the first sync, which signing in starts by itself, to finish. */
    private suspend fun signIn() {
        sync.signIn("me@example.com", "right-password", newAccount = false)
        withTimeout(5_000) {
            sync.state.first { it is CloudState.SignedIn && it.status is SyncStatus.Synced }
        }
    }

    private suspend fun everythingHere(): List<Act> =
        (-10L..2L).flatMap { dao.getDay(today.plusDays(it)) }

    @Test
    fun signedOut_nothingLeavesThePhone() = runBlocking {
        dao.plan(today, "Run")
        sync.sync()
        assertEquals(emptyMap<String, CloudAct>(), cloud.rows)
        assertEquals(CloudState.SignedOut(), sync.state.value)
    }

    @Test
    fun aWrongPassword_staysSignedOut() = runBlocking {
        try {
            sync.signIn("me@example.com", "wrong", newAccount = false)
            fail("signed in with a wrong password")
        } catch (e: CloudError) {
            assertEquals("Wrong email or password.", e.message)
        }
        assertEquals(false, sync.signedIn)
    }

    @Test
    fun signingIn_sendsEverythingOnThePhone_andFetchesTheAccountsWeek() = runBlocking {
        dao.plan(today, "Run", "Read")
        dao.unsynced().forEach { dao.markSynced(it.id, it.dirty) } // as if from before signing in
        val swim = Act(day = tomorrow, position = 0, text = "Swim")
        cloud.change(swim) // planned on the desktop
        cloud.change(Act(day = today.minusDays(30), position = 0, text = "Long ago"))

        signIn()

        assertEquals(setOf("Run", "Read", "Swim", "Long ago"), cloud.rows.values.map { it.act.text }.toSet())
        assertEquals(listOf("Swim"), dao.getDay(tomorrow).map { it.text })
        assertEquals(swim.uuid, dao.getDay(tomorrow).single().uuid)
        assertEquals(setOf("Run", "Read", "Swim"), everythingHere().map { it.text }.toSet())
        assertEquals(emptyList<Act>(), dao.unsynced())
        val state = sync.state.value as CloudState.SignedIn
        assertEquals("me@example.com", state.email)
        assertTrue(state.status is SyncStatus.Synced)
    }

    @Test
    fun changesHere_goUp_removalsToo() = runBlocking {
        dao.plan(today, "Run", "Read")
        signIn()
        val (run, read) = dao.getDay(today)

        dao.toggleDone(run.id)
        dao.remove(read.id)
        sync.sync()

        assertEquals(true, cloud.rows[run.uuid]?.act?.done)
        assertEquals(true, cloud.rows[read.uuid]?.act?.deleted)
        // Once the cloud has heard, the removed row is gone from the phone.
        assertNull(dao.getByUuid(read.uuid))
        assertEquals(emptyList<Act>(), dao.unsynced())
    }

    @Test
    fun changesThere_comeDown_andAreAnnouncedForPlan() = runBlocking {
        dao.plan(today, "Run")
        signIn()
        val run = dao.getDay(today).single()
        val heard = async { withTimeout(5_000) { sync.remoteChanges.first() } }
        yield()

        cloud.change(run.copy(text = "Run 5k", done = true))
        val nap = Act(day = tomorrow, position = 0, text = "Nap")
        cloud.change(nap)
        sync.sync()

        assertEquals(listOf("Run 5k" to true), dao.getDay(today).map { it.text to it.done })
        assertEquals(listOf("Nap"), dao.getDay(tomorrow).map { it.text })
        assertEquals(setOf(run.uuid, nap.uuid), heard.await().map { it.uuid }.toSet())
        // Nothing to send back: they came from the cloud.
        assertEquals(emptyList<Act>(), dao.unsynced())

        // Removed on the desktop: gone here too.
        cloud.change(nap.copy(deleted = true))
        sync.sync()
        assertEquals(emptyList<Act>(), dao.getDay(tomorrow))
    }

    @Test
    fun theLastChangeWins() = runBlocking {
        dao.plan(today, "Run")
        signIn()
        val run = dao.getDay(today).single()

        // The desktop renames it; then, before the phone has synced, the phone renames it too.
        cloud.change(run.copy(text = "Desktop's run"))
        dao.savePlan(today, listOf(PlanBox(run.uuid, "Phone's run")))
        sync.sync()

        assertEquals("Phone's run", cloud.text(run.uuid))
        assertEquals(listOf("Phone's run"), dao.getDay(today).map { it.text })
        // Then the desktop changes it again: that's the latest now.
        cloud.change(run.copy(text = "Desktop again"))
        sync.sync()
        assertEquals(listOf("Desktop again"), dao.getDay(today).map { it.text })
    }

    @Test
    fun offline_changesWait_andGoUpLater() = runBlocking {
        signIn()
        cloud.offline = true
        dao.plan(today, "Run")
        sync.sync()

        assertEquals(SyncStatus.Offline, (sync.state.value as CloudState.SignedIn).status)
        assertEquals(listOf("Run"), dao.unsynced().map { it.text })

        cloud.offline = false
        sync.sync()
        assertEquals(listOf("Run"), cloud.rows.values.map { it.act.text })
        assertTrue((sync.state.value as CloudState.SignedIn).status is SyncStatus.Synced)
    }

    @Test
    fun aTokenIsReused_renewedWhenTurnedDown_andAnEndedSessionSignsOut() = runBlocking {
        signIn()
        dao.plan(today, "Run")
        sync.sync()
        assertEquals(1, cloud.tokensIssued)

        cloud.expireNextJwt = true
        dao.plan(today, "Read")
        sync.sync()
        assertEquals(2, cloud.tokensIssued)
        assertEquals(setOf("Run", "Read"), cloud.rows.values.map { it.act.text }.toSet())

        // Signed out elsewhere (or the session ran out): the phone signs out and keeps its plans.
        cloud.expireNextJwt = true
        cloud.sessionEnded = true
        dao.plan(today, "Cook")
        sync.sync()
        val state = sync.state.value
        assertTrue(state is CloudState.SignedOut && state.note != null)
        assertEquals(false, sync.signedIn)
        assertEquals(listOf("Run", "Read", "Cook"), dao.getDay(today).map { it.text })
    }

    @Test
    fun signingOut_keepsWhatsOnThePhone_andStopsSyncing() = runBlocking {
        dao.plan(today, "Run")
        signIn()

        sync.signOut()
        assertEquals(CloudState.SignedOut(), sync.state.value)
        withTimeout(5_000) { while (cloud.signedOut.isEmpty()) yield() }
        assertEquals(listOf("session=1"), cloud.signedOut)

        dao.plan(today, "Read")
        sync.sync()
        assertEquals(listOf("Run", "Read"), dao.getDay(today).map { it.text })
        assertEquals(listOf("Run"), cloud.rows.values.map { it.act.text })
    }
}
