package com.reevan.reevzactz.ui.settings

import com.reevan.reevzactz.data.Act
import java.time.LocalDate

/** One past day in Settings > Past 7 days: everything planned, done ones marked (decision D2). */
data class HistoryDay(val day: LocalDate, val acts: List<Act>) {
    val doneCount: Int get() = acts.count { it.done }
}

/** Groups [acts] by day, keeping their order (the DAO gives newest day first, then position). */
fun groupHistory(acts: List<Act>): List<HistoryDay> =
    acts.groupBy { it.day }.map { (day, dayActs) -> HistoryDay(day, dayActs) }
