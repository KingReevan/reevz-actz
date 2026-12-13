package com.reevan.reevzactz.ui.plan

import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.data.newActId
import java.time.LocalDate

/**
 * One box on Plan. [id] is its activity's id (the uuid, the same in the cloud) and stays the
 * box's for its life, so focus stays put when others go.
 */
data class PlanRow(val id: String, val text: String)

/**
 * What Plan shows for [day]: one box per activity, never fewer than [MIN_ROWS] (the brief: "at
 * least 4 text boxes"). Pure, so the rules are pinned by PlanTest; saving is the ViewModel's
 * job, and `planChanges` decides what each save writes.
 */
data class PlanDraft(
    val day: LocalDate,
    val rows: List<PlanRow>,
) {
    /** The boxes' text as typed, in order. */
    val texts: List<String> get() = rows.map { it.text }

    /** Box [id] now reads [text]. A pasted line break becomes a space: one activity per box. */
    fun withText(id: String, text: String): PlanDraft =
        copy(rows = rows.map { if (it.id == id) it.copy(text = text.replace('\n', ' ')) else it })

    /** One more empty box at the end (the + button); also returns its id, to focus it. */
    fun added(): Pair<PlanDraft, String> {
        val row = emptyRow()
        return copy(rows = rows + row) to row.id
    }

    /**
     * Box [id]'s clear button: the box goes if there are more than [MIN_ROWS], otherwise it is
     * emptied — there are always at least four.
     */
    fun cleared(id: String): PlanDraft =
        if (rows.size > MIN_ROWS) copy(rows = rows.filterNot { it.id == id }) else withText(id, "")

    /**
     * Carry over (from Home): [text] goes in the first empty box after the last one written in, or
     * a new box at the end if there is none — after what's already planned, never between. If the
     * plan already has it (ignoring case and spaces), nothing changes: no doubles.
     */
    fun carriedOver(text: String): PlanDraft {
        val activity = text.trim()
        if (activity.isEmpty() || rows.any { it.text.trim().equals(activity, ignoreCase = true) }) return this
        val free = rows.drop(lastWritten() + 1).firstOrNull()
        if (free != null) return withText(free.id, activity)
        val (more, id) = added()
        return more.withText(id, activity)
    }

    /**
     * Changes to activities pulled from the cloud — made on another device. A box whose activity
     * changed shows the new text; one whose activity was removed, or moved to another day, goes
     * (or is emptied, keeping four); an activity new to this day gets a box after what's planned.
     */
    fun withRemote(changes: List<Act>): PlanDraft = changes.sortedBy { it.position }.fold(this) { draft, act ->
        val box = draft.rows.find { it.id == act.uuid }
        val here = act.day == day && !act.deleted
        when {
            box != null && here -> draft.copy(rows = draft.rows.map { if (it.id == act.uuid) it.copy(text = act.text) else it })
            box != null -> draft.without(box.id)
            here -> draft.withBox(PlanRow(act.uuid, act.text))
            else -> draft
        }
    }

    private fun lastWritten(): Int = rows.indexOfLast { it.text.isNotBlank() }

    /** Box [id] taken away by another device: gone, or replaced by a fresh empty one to keep four. */
    private fun without(id: String): PlanDraft =
        if (rows.size > MIN_ROWS) {
            copy(rows = rows.filterNot { it.id == id })
        } else {
            copy(rows = rows.map { if (it.id == id) emptyRow() else it })
        }

    /** [row] in the first empty box after the last one written in, or at the end. */
    private fun withBox(row: PlanRow): PlanDraft {
        val at = lastWritten() + 1
        val rows = rows.toMutableList()
        if (at < rows.size) rows[at] = row else rows += row
        return copy(rows = rows)
    }

    companion object {
        const val MIN_ROWS = 4

        /** The draft for [day] as saved: one box per saved activity, topped up with empty ones. */
        fun of(day: LocalDate, saved: List<Act>): PlanDraft {
            val rows = saved.map { PlanRow(it.uuid, it.text) }
            return PlanDraft(day, rows + List((MIN_ROWS - rows.size).coerceAtLeast(0)) { emptyRow() })
        }

        private fun emptyRow() = PlanRow(newActId(), "")
    }
}
