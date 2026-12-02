package com.reevan.reevzactz.ui.plan

import java.time.LocalDate

/** One box on Plan. [id] is stable for the box's life, so focus stays put when others go. */
data class PlanRow(val id: Long, val text: String)

/**
 * What Plan shows for [day]: one box per activity, never fewer than [MIN_ROWS] (the brief: "at
 * least 4 text boxes"). Pure, so the rules are pinned by PlanTest; saving is the ViewModel's
 * job, and `planRows` tidies what is saved (trims, drops blanks).
 */
data class PlanDraft(
    val day: LocalDate,
    val rows: List<PlanRow>,
    private val nextId: Long,
) {
    /** The boxes' text as typed, in order. */
    val texts: List<String> get() = rows.map { it.text }

    /** Box [id] now reads [text]. A pasted line break becomes a space: one activity per box. */
    fun withText(id: Long, text: String): PlanDraft =
        copy(rows = rows.map { if (it.id == id) it.copy(text = text.replace('\n', ' ')) else it })

    /** One more empty box at the end (the + button); also returns its id, to focus it. */
    fun added(): Pair<PlanDraft, Long> =
        copy(rows = rows + PlanRow(nextId, ""), nextId = nextId + 1) to nextId

    /**
     * Box [id]'s clear button: the box goes if there are more than [MIN_ROWS], otherwise it is
     * emptied — there are always at least four.
     */
    fun cleared(id: Long): PlanDraft =
        if (rows.size > MIN_ROWS) copy(rows = rows.filterNot { it.id == id }) else withText(id, "")

    /**
     * Carry over (from Home): [text] goes in the first empty box after the last one written in, or
     * a new box at the end if there is none — after what's already planned, never between. If the
     * plan already has it (ignoring case and spaces), nothing changes: no doubles.
     */
    fun carriedOver(text: String): PlanDraft {
        val activity = text.trim()
        if (activity.isEmpty() || rows.any { it.text.trim().equals(activity, ignoreCase = true) }) return this
        val lastWritten = rows.indexOfLast { it.text.isNotBlank() }
        val free = rows.drop(lastWritten + 1).firstOrNull()
        return if (free != null) withText(free.id, activity) else added().first.withText(nextId, activity)
    }

    companion object {
        const val MIN_ROWS = 4

        /** The draft for [day] as saved: one box per saved activity, topped up with empty ones. */
        fun of(day: LocalDate, saved: List<String>): PlanDraft {
            val texts = saved + List((MIN_ROWS - saved.size).coerceAtLeast(0)) { "" }
            return PlanDraft(
                day = day,
                rows = texts.mapIndexed { index, text -> PlanRow(index.toLong(), text) },
                nextId = texts.size.toLong(),
            )
        }
    }
}
