package com.reevan.reevzactz.util

import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * The app's single notion of "today" — Home's day, and (plus one) the day Plan is for. Never call
 * `LocalDate.now()` anywhere else: a day here starts at the "New day starts at" hour, not midnight.
 *
 * [today] is null until [tick] first runs, which needs the stored hour: MainActivity starts it
 * once settings are read and holds the first frame until then, so no screen ever shows a day
 * worked out with the wrong hour.
 *
 * Kept current three ways, because none is enough alone:
 * - [tick] sleeps until the next day starts while the app is on screen.
 * - MainActivity restarts it every time the app comes back to the foreground, which re-reads the
 *   clock. Coroutine delays don't count time the phone spends asleep.
 * - MainActivity also restarts it on every clock, time zone or date change ([clockChanges]), and
 *   whenever the hour is changed in Settings.
 */
class TodayClock(
    @get:VisibleForTesting @set:VisibleForTesting
    var now: () -> ZonedDateTime = ZonedDateTime::now,
) {
    private val _today = MutableStateFlow<LocalDate?>(null)
    val today: StateFlow<LocalDate?> = _today.asStateFlow()

    /** The hour the current [today] was worked out with. */
    @Volatile
    var dayStartHour: Int? = null
        private set

    fun refresh() {
        val hour = dayStartHour ?: return
        _today.value = dayAt(now(), hour)
    }

    /**
     * Uses [hour] from now on: refreshes at once and then at the start of every following day,
     * until cancelled. If the delay wakes a moment early the loop refreshes to the same day.
     */
    suspend fun tick(hour: Int): Nothing {
        dayStartHour = hour
        while (true) {
            refresh()
            delay(durationUntilNextDay(now(), hour).toMillis())
        }
    }

    companion object {
        /** The process-wide clock. ViewModels read [today] from this instance. */
        val instance = TodayClock()
    }
}
