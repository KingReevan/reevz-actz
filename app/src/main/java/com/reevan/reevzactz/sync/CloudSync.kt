package com.reevan.reevzactz.sync

import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.data.ActDao
import com.reevan.reevzactz.util.oldestKeptDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

/** Signed in to the cloud or not, and how the last sync went. */
sealed interface CloudState {
    /** Everything stays on this phone. [note] says why, when the session ended by itself. */
    data class SignedOut(val note: String? = null) : CloudState

    data class SignedIn(val email: String, val status: SyncStatus) : CloudState
}

sealed interface SyncStatus {
    data object Syncing : SyncStatus

    data class Synced(val at: Instant) : SyncStatus

    /** The cloud couldn't be reached; changes stay here and go up at the next sync. */
    data object Offline : SyncStatus

    data class Failed(val reason: String) : SyncStatus
}

/**
 * Cloud backup and sync (D9). Signed out, it does nothing and the app is as before. Signed in,
 * each sync sends this phone's changes (rows with `dirty` > 0, removed ones included), then
 * fetches every change made since the last one — by another device, or this one — and applies it
 * ([ActDao.applyRemote]). The cloud stamps each change with its own clock, and the last change to
 * reach it wins.
 *
 * A sync runs shortly after each change here ([syncSoon]), when the app comes on screen, and every
 * minute while it's there (MainActivity). The cloud keeps every day; the phone keeps its week.
 *
 * @param inListOrder runs a write in line with Plan's saves and Home's adds, so a pulled change and
 *   a local one can't interleave (the app's `listWrites`).
 */
class CloudSync(
    private val api: CloudApi,
    private val store: CloudStore,
    private val dao: ActDao,
    private val inListOrder: suspend (suspend (ActDao) -> List<Act>) -> List<Act>,
    private val scope: CoroutineScope,
    private val today: suspend () -> LocalDate,
    private val now: () -> Instant = Instant::now,
    private val waitMillis: Long = 1_500,
) {
    private val _state = MutableStateFlow<CloudState>(
        store.session?.let { CloudState.SignedIn(it.email, SyncStatus.Syncing) } ?: CloudState.SignedOut(),
    )
    val state: StateFlow<CloudState> = _state.asStateFlow()

    private val _remoteChanges = MutableSharedFlow<List<Act>>(extraBufferCapacity = 64)

    /** Activities changed here by a pull (another device's changes), for Plan's boxes to show. */
    val remoteChanges: SharedFlow<List<Act>> = _remoteChanges.asSharedFlow()

    val signedIn: Boolean get() = store.session != null

    /** The email last signed in with. */
    val lastEmail: String get() = store.lastEmail

    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val syncing = Mutex()
    private var token: CloudToken? = null

    init {
        scope.launch {
            for (request in requests) {
                // Gathers a burst of changes (typing on Plan) into one sync.
                delay(waitMillis)
                requests.tryReceive()
                sync()
            }
        }
    }

    /** Syncs in a moment. Does nothing while signed out. */
    fun syncSoon() {
        if (signedIn) requests.trySend(Unit)
    }

    /** Syncs now, if signed in: sends this phone's changes, then fetches the cloud's. */
    suspend fun sync() = syncing.withLock {
        val session = store.session ?: return@withLock
        show(SyncStatus.Syncing)
        val status = try {
            val jwt = jwt(session) ?: return@withLock endSession()
            try {
                pushThenPull(jwt)
            } catch (e: SessionExpired) {
                token = null
                pushThenPull(jwt(session) ?: return@withLock endSession())
            }
            SyncStatus.Synced(now())
        } catch (e: IOException) {
            SyncStatus.Offline
        } catch (e: CloudError) {
            SyncStatus.Failed(e.message.orEmpty())
        } catch (e: SessionExpired) {
            SyncStatus.Failed("The cloud turned the sign-in down. Try signing in again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncStatus.Failed("Unexpected reply from the cloud.")
        }
        show(status)
    }

    /**
     * Signs in ([newAccount]: creates the account first). Everything on this phone then goes up to
     * the account, and everything it has for the phone's week comes down, in a sync that starts at
     * once (and goes on if the screen closes). Throws [CloudError] (to show) or IOException.
     */
    suspend fun signIn(email: String, password: String, newAccount: Boolean) {
        val session = if (newAccount) api.signUp(email.trim(), password) else api.signIn(email.trim(), password)
        syncing.withLock {
            store.signedIn(session)
            token = null
            inListOrder { dao -> dao.markAllUnsynced(); emptyList() }
            _state.value = CloudState.SignedIn(session.email, SyncStatus.Syncing)
        }
        scope.launch { sync() }
    }

    /** Signs out. What's on the phone stays; it just stops syncing. */
    fun signOut() {
        val session = store.session ?: return
        store.signedOut()
        token = null
        _state.value = CloudState.SignedOut()
        scope.launch { runCatching { api.signOut(session.cookie) } }
    }

    private suspend fun pushThenPull(jwt: String) {
        for (batch in dao.unsynced().chunked(PAGE)) {
            api.push(jwt, batch)
            batch.forEach { dao.markSynced(it.id, it.dirty) }
        }
        dao.forgetSyncedRemovals()

        val oldestKept = oldestKeptDay(today())
        var since = store.cursor?.let(::pullFrom)
        do {
            val page = api.pull(jwt, since, oldestKept, PAGE)
            val changed = inListOrder { dao -> dao.applyRemote(page.map { it.act }, oldestKept) }
            if (changed.isNotEmpty()) _remoteChanges.emit(changed)
            page.lastOrNull()?.let { last ->
                since = last.updatedAt
                store.cursor = laterOf(store.cursor, last.updatedAt)
            }
        } while (page.size == PAGE)
        // Days that fell out of the week while waiting to go up can go now.
        dao.deleteBefore(oldestKept, keepUnsynced = true)
    }

    /** A JWT good for at least another minute, or null if the session has ended. */
    private suspend fun jwt(session: CloudSession): String? {
        token?.takeIf { it.expiresAt.isAfter(now().plusSeconds(60)) }?.let { return it.jwt }
        val fresh = api.token(session.cookie) ?: return null
        fresh.cookie?.let(store::renewCookie)
        token = fresh
        return fresh.jwt
    }

    private fun endSession() {
        store.signedOut()
        token = null
        _state.value = CloudState.SignedOut(note = "You were signed out. Sign in again to keep syncing.")
    }

    private fun show(status: SyncStatus) {
        val session = store.session ?: return
        _state.value = CloudState.SignedIn(session.email, status)
    }

    private companion object {
        /** Rows per request, each way. */
        const val PAGE = 500
    }
}
