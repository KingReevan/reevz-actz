package com.reevan.reevzactz

import android.app.Application
import com.reevan.reevzactz.data.ActDao
import com.reevan.reevzactz.data.ActzDatabase
import com.reevan.reevzactz.util.TodayClock
import com.reevan.reevzactz.util.oldestKeptDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReevzActzApplication : Application() {

    /**
     * For writes that must finish even if the screen that started them goes away — a plan typed
     * just before switching tab or leaving the app.
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: ActzDatabase by lazy { ActzDatabase.getInstance(this) }

    /**
     * Writes that change which activities a day has — Plan's saves (one per keystroke, each a tiny
     * transaction) and Home's adds — run one at a time in the order they were made, so an older
     * one can never land after a newer one, and quick adds keep their order.
     */
    private val listWrites = Channel<suspend (ActDao) -> Unit>(Channel.UNLIMITED)

    /**
     * Saves [day]'s plan as [texts] (as typed; tidied by `planRows`). Returns at once. With
     * [carriedId], that act (carried over from Home) leaves its own day in the same transaction.
     */
    fun savePlan(day: LocalDate, texts: List<String>, carriedId: Long? = null) {
        listWrites.trySend { dao ->
            if (carriedId == null) dao.replaceDay(day, texts) else dao.carryOver(carriedId, day, texts)
        }
    }

    /** Adds [text] to the end of [day]'s list (Home's box, for today). Returns at once. */
    fun addAct(day: LocalDate, text: String) {
        listWrites.trySend { dao -> dao.addAct(day, text) }
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            for (write in listWrites) {
                runCatching { write(database.actDao()) }
            }
        }
        // Only the past seven days are kept: each new day forgets the one that falls out.
        appScope.launch {
            TodayClock.instance.today.filterNotNull().collect { today ->
                runCatching { database.actDao().deleteBefore(oldestKeptDay(today)) }
            }
        }
    }
}
