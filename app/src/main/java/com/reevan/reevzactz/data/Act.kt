package com.reevan.reevzactz.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * One thing planned for a [day] — not a task: it may or may not get done, and that's fine.
 *
 * Written the night before from Plan (or added on the day itself, under Home's list), shown on
 * that [day]'s Home in [position] order, where tapping it sets [done] (crossed out).
 */
@Entity(tableName = "acts", indices = [Index("day")])
data class Act(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: LocalDate,
    val position: Int,
    val text: String,
    val done: Boolean = false,
)

/**
 * The rows to store for [day] when its plan is saved as [texts] (as typed, in order).
 *
 * Texts are trimmed, inner line breaks become spaces, and blanks are dropped. A text that was
 * already saved for the day keeps its `done` mark: Plan only ever edits a day that hasn't started,
 * but if the day begins while Plan is mid-save, nothing crossed out is lost.
 */
fun planRows(day: LocalDate, texts: List<String>, existing: List<Act>): List<Act> {
    val doneTexts = existing.filter { it.done }.map { it.text }.toMutableList()
    return texts
        .map(::tidyText)
        .filter { it.isNotEmpty() }
        .mapIndexed { index, text ->
            Act(day = day, position = index, text = text, done = doneTexts.remove(text))
        }
}

/** An activity as stored: trimmed, inner line breaks as spaces — one line each. Blank → "". */
fun tidyText(text: String): String = text.replace(Regex("""\s*\R\s*"""), " ").trim()
