package com.reevan.reevzactz

import android.app.Application
import android.content.Context
import com.reevan.reevzactz.data.ActDao
import com.reevan.reevzactz.data.ActzDatabase
import com.reevan.reevzactz.data.PlanBox
import com.reevan.reevzactz.sync.CloudStore
import com.reevan.reevzactz.sync.CloudSync
import com.reevan.reevzactz.sync.NeonCloud
import com.reevan.reevzactz.util.TodayClock
import com.reevan.reevzactz.util.oldestKeptDay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.completeWith
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReevzActzApplication : Application() {

    /**
     * For writes that must finish even if the screen that started them goes away — a plan typed
     * just before switching tab or leaving the app.
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: ActzDatabase by lazy { ActzDatabase.getInstance(this) }

    /** Cloud backup and sync (D9); idle until signed in, in Settings. */
    val cloud: CloudSync by lazy {
        CloudSync(
            api = NeonCloud(),
            store = CloudStore(getSharedPreferences("cloud", Context.MODE_PRIVATE)),
            dao = database.actDao(),
            inListOrder = { write -> inListOrder(write) },
            scope = appScope,
            today = { TodayClock.instance.today.filterNotNull().first() },
        )
    }

    /**
     * Writes that change which activities a day has — Plan's saves (one per keystroke, each a tiny
     * transaction), Home's adds and changes pulled from the cloud — run one at a time in the order
     * they were made, so an older one can never land after a newer one, and quick adds keep their
     * order.
     */
    private val listWrites = Channel<suspend (ActDao) -> Unit>(Channel.UNLIMITED)

    /**
     * Saves [day]'s plan as [boxes] (as typed; see `planChanges`), [removed] being boxes just taken
     * away. Returns at once. With [carriedId], that act (carried over from Home) leaves its own day
     * in the same transaction.
     */
    fun savePlan(day: LocalDate, boxes: List<PlanBox>, removed: Collection<String>, carriedId: Long? = null) {
        localWrite { dao ->
            if (carriedId == null) dao.savePlan(day, boxes, removed) else dao.carryOver(carriedId, day, boxes, removed)
        }
    }

    /** Adds [text] to the end of [day]'s list (Home's box, for today). Returns at once. */
    fun addAct(day: LocalDate, text: String) {
        localWrite { dao -> dao.addAct(day, text) }
    }

    /** Runs [write] in line with the others and returns its result. */
    suspend fun <T> inListOrder(write: suspend (ActDao) -> T): T {
        val result = CompletableDeferred<T>()
        listWrites.send { dao -> result.completeWith(runCatching { write(dao) }) }
        return result.await()
    }

    /** A change made on this phone: in line with the others, then up to the cloud. */
    private fun localWrite(write: suspend (ActDao) -> Unit) {
        listWrites.trySend { dao ->
            write(dao)
            cloud.syncSoon()
        }
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            for (write in listWrites) {
                runCatching { write(database.actDao()) }
            }
        }
        // Only the past seven days are kept on the phone: each new day forgets the one that falls
        // out (once the cloud has it, if signed in — the cloud keeps every day).
        appScope.launch {
            TodayClock.instance.today.filterNotNull().collect { today ->
                runCatching { database.actDao().deleteBefore(oldestKeptDay(today), keepUnsynced = cloud.signedIn) }
            }
        }
    }
}
