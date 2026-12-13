package com.reevan.reevzactz.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.util.UUID

/**
 * One thing planned for a [day] — not a task: it may or may not get done, and that's fine.
 *
 * Written the night before from Plan (or added on the day itself, under Home's list), shown on
 * that [day]'s Home in [position] order, where tapping it sets [done] (crossed out).
 */
@Entity(
    tableName = "acts",
    indices = [Index("day"), Index(value = ["uuid"], unique = true)],
)
data class Act(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: LocalDate,
    val position: Int,
    val text: String,
    val done: Boolean = false,
    /** The activity's id on every device and in the cloud (v2). Plan's box for it has this id. */
    val uuid: String = newActId(),
    /**
     * Removed — carried over, or its box on Plan emptied or taken away. Kept (and never shown)
     * until the cloud has been told, so other devices drop it too; then forgotten.
     */
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    /**
     * How many changes to this row the cloud hasn't had yet; 0 once synced. A count rather than a
     * flag, so a change made while a sync is sending the row isn't marked synced with it.
     */
    @ColumnInfo(defaultValue = "0") val dirty: Int = 0,
)

/** A new activity id: a random UUID, the same on every device and in the cloud. */
fun newActId(): String = UUID.randomUUID().toString()

/** One of Plan's boxes as saved: [uuid] is its activity's id, [text] as typed. */
data class PlanBox(val uuid: String, val text: String)

/**
 * The rows to write when [day]'s plan is saved as [boxes] (in order). [existing] are the rows
 * those boxes, and the boxes just taken away ([removed]), already have — found by uuid.
 *
 * A box with text is an activity, tidied (see [tidyText]), at its place among the boxes with text.
 * A box left blank, or taken away, removes its activity. An activity keeps its row — its done mark
 * and its id everywhere — however its box is edited, so Plan only ever changes what was typed in;
 * if the day begins while Plan is mid-save, nothing crossed out is lost.
 *
 * Only rows that change are returned, each with one more unsynced change.
 */
fun planChanges(
    day: LocalDate,
    boxes: List<PlanBox>,
    removed: Collection<String>,
    existing: List<Act>,
): List<Act> {
    val rows = existing.associateBy { it.uuid }
    val changes = mutableListOf<Act>()
    var position = 0
    for (box in boxes) {
        val row = rows[box.uuid]
        val text = tidyText(box.text)
        val next = when {
            text.isNotEmpty() -> {
                val base = row ?: Act(day = day, position = position, text = text, uuid = box.uuid)
                base.copy(day = day, position = position++, text = text, deleted = false)
            }
            row != null -> row.copy(deleted = true)
            else -> null
        }
        if (next != null && next != row) changes += next.copy(dirty = (row?.dirty ?: 0) + 1)
    }
    removed.mapNotNull(rows::get)
        .filterNot { it.deleted }
        .forEach { changes += it.copy(deleted = true, dirty = it.dirty + 1) }
    return changes
}

/** An activity as stored: trimmed, inner line breaks as spaces — one line each. Blank → "". */
fun tidyText(text: String): String = text.replace(Regex("""\s*\R\s*"""), " ").trim()
