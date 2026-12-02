package com.reevan.reevzactz

import android.app.Application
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

    private class PlanSave(val day: LocalDate, val texts: List<String>, val carriedId: Long?)

    /**
     * Plan saves, written one at a time in the order they were typed — one per keystroke, each a
     * tiny transaction — so an older save can never land after a newer one.
     */
    private val planSaves = Channel<PlanSave>(Channel.UNLIMITED)

    /**
     * Saves [day]'s plan as [texts] (as typed; tidied by `planRows`). Returns at once. With
     * [carriedId], that act (carried over from Home) leaves its own day in the same transaction.
     */
    fun savePlan(day: LocalDate, texts: List<String>, carriedId: Long? = null) {
        planSaves.trySend(PlanSave(day, texts, carriedId))
    }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            for (save in planSaves) {
                runCatching {
                    val dao = database.actDao()
                    if (save.carriedId == null) dao.replaceDay(save.day, save.texts)
                    else dao.carryOver(save.carriedId, save.day, save.texts)
                }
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
