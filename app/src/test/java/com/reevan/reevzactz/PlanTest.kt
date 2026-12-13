package com.reevan.reevzactz

import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.data.PlanBox
import com.reevan.reevzactz.data.planChanges
import com.reevan.reevzactz.data.tidyText
import com.reevan.reevzactz.ui.plan.PlanDraft
import com.reevan.reevzactz.ui.settings.groupHistory
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PlanTest {

    private val day = LocalDate.of(2026, 11, 29)

    // ---- planChanges: what a save writes --------------------------------------------------------

    private fun boxes(vararg texts: String) = texts.mapIndexed { i, text -> PlanBox("box-$i", text) }

    @Test
    fun save_trimsDropsBlanksAndNumbersInOrder() {
        val rows = planChanges(day, boxes("  Run ", "", "   ", "Read\nbook", "Call mum"), emptyList(), existing = emptyList())
        assertEquals(listOf("Run", "Read book", "Call mum"), rows.map { it.text })
        assertEquals(listOf(0, 1, 2), rows.map { it.position })
        assertEquals(listOf("box-0", "box-3", "box-4"), rows.map { it.uuid })
        assertEquals(setOf(day), rows.map { it.day }.toSet())
        assertEquals(listOf(false, false, false), rows.map { it.done })
        assertEquals(listOf(1, 1, 1), rows.map { it.dirty })
    }

    @Test
    fun anActivity_isStoredAsOneTrimmedLine() {
        assertEquals("Buy milk", tidyText("  Buy \n milk "))
        assertEquals("Call the bank", tidyText("Call the bank"))
        assertEquals("", tidyText(" \n  "))
    }

    @Test
    fun save_editingABox_keepsItsActivity_crossedOutAndAll() {
        val run = Act(id = 1, day = day, position = 0, text = "Run", done = true, uuid = "box-0")
        val read = Act(id = 2, day = day, position = 1, text = "Read", uuid = "box-1")
        val rows = planChanges(day, boxes("Run 5k", "Read"), emptyList(), listOf(run, read))
        // Only the edited box changes: same row, same id everywhere, still done.
        assertEquals(listOf(run.copy(text = "Run 5k", dirty = 1)), rows)
    }

    @Test
    fun save_aBoxLeftBlankOrTakenAway_removesItsActivity() {
        val run = Act(id = 1, day = day, position = 0, text = "Run", uuid = "box-0")
        val read = Act(id = 2, day = day, position = 1, text = "Read", uuid = "box-1", dirty = 2)
        val swim = Act(id = 3, day = day, position = 2, text = "Swim", uuid = "gone")
        val rows = planChanges(day, boxes("", "Read"), removed = listOf("gone"), existing = listOf(run, read, swim))
        assertEquals(
            listOf(
                run.copy(deleted = true, dirty = 1),
                read.copy(position = 0, dirty = 3),
                swim.copy(deleted = true, dirty = 1),
            ),
            rows,
        )
        // Saving the same again changes nothing.
        val after = listOf(run, read, swim).map { old -> rows.find { it.uuid == old.uuid } ?: old }
        assertEquals(emptyList<Act>(), planChanges(day, boxes("", "Read"), listOf("gone"), after))
    }

    @Test
    fun save_typingInAnEmptiedBox_bringsItsActivityBack() {
        val removed = Act(id = 1, day = day, position = 0, text = "Run", uuid = "box-0", deleted = true)
        val rows = planChanges(day, boxes("Swim"), emptyList(), listOf(removed))
        assertEquals(listOf(removed.copy(text = "Swim", deleted = false, dirty = 1)), rows)
    }

    // ---- PlanDraft: the boxes ----------------------------------------------------------------

    /** Saved activities for [day], as Plan reads them. */
    private fun acts(vararg texts: String) = texts.mapIndexed { i, text -> Act(day = day, position = i, text = text) }

    @Test
    fun eachBox_isItsActivity() {
        val saved = acts("Run", "Read")
        val draft = PlanDraft.of(day, saved)
        assertEquals(saved.map { it.uuid }, draft.rows.take(2).map { it.id })
        assertEquals(4, draft.rows.map { it.id }.toSet().size)
    }

    @Test
    fun aNewDay_hasFourEmptyBoxes() {
        val draft = PlanDraft.of(day, acts())
        assertEquals(listOf("", "", "", ""), draft.texts)
    }

    @Test
    fun aSavedPlan_isToppedUpToFourBoxes_butNeverCut() {
        assertEquals(listOf("Run", "", "", ""), PlanDraft.of(day, acts("Run")).texts)
        val six = List(6) { "Thing $it" }
        assertEquals(six, PlanDraft.of(day, acts(*six.toTypedArray())).texts)
    }

    @Test
    fun plus_addsAnEmptyBoxWithAFreshId() {
        val draft = PlanDraft.of(day, acts())
        val (more, id) = draft.added()
        assertEquals(5, more.rows.size)
        assertEquals(id, more.rows.last().id)
        assertEquals("", more.rows.last().text)
        assertEquals(draft.rows.size, draft.rows.map { it.id }.toSet().size)
        assertEquals(more.rows.size, more.rows.map { it.id }.toSet().size)
    }

    @Test
    fun typing_changesOnlyThatBox_andALineBreakBecomesASpace() {
        val draft = PlanDraft.of(day, acts())
        val second = draft.rows[1].id
        val typed = draft.withText(second, "Buy\nmilk")
        assertEquals(listOf("", "Buy milk", "", ""), typed.texts)
    }

    @Test
    fun clear_emptiesTheBox_whileThereAreOnlyFour() {
        val draft = PlanDraft.of(day, acts("A", "B", "C", "D"))
        val cleared = draft.cleared(draft.rows[1].id)
        assertEquals(listOf("A", "", "C", "D"), cleared.texts)
    }

    @Test
    fun clear_removesTheBox_whenThereAreMoreThanFour() {
        val draft = PlanDraft.of(day, acts("A", "B", "C", "D", "E"))
        val cleared = draft.cleared(draft.rows[1].id)
        assertEquals(listOf("A", "C", "D", "E"), cleared.texts)
        // Ids are stable, so the remaining boxes keep theirs (and their focus).
        assertEquals(draft.rows.filterIndexed { i, _ -> i != 1 }.map { it.id }, cleared.rows.map { it.id })
    }

    // ---- Carry over: where an activity from Home lands in tomorrow's boxes --------------------

    @Test
    fun carryOver_intoAnEmptyPlan_takesTheFirstBox() {
        val carried = PlanDraft.of(day, acts()).carriedOver("Run")
        assertEquals(listOf("Run", "", "", ""), carried.texts)
    }

    @Test
    fun carryOver_goesAfterWhatIsPlanned_neverBetween() {
        val draft = PlanDraft.of(day, acts())
            .let { it.withText(it.rows[0].id, "Swim") }
            .let { it.withText(it.rows[2].id, "Cook") }
        assertEquals(listOf("Swim", "", "Cook", "Run"), draft.carriedOver("Run").texts)
        // Several carried in a row keep their order.
        assertEquals(
            listOf("Swim", "", "Cook", "Run", "Read"),
            draft.carriedOver("Run").carriedOver("Read").texts,
        )
    }

    @Test
    fun carryOver_whenEveryBoxIsFull_addsABoxWithAFreshId() {
        val draft = PlanDraft.of(day, acts("A", "B", "C", "D"))
        val carried = draft.carriedOver("Run")
        assertEquals(listOf("A", "B", "C", "D", "Run"), carried.texts)
        assertEquals(carried.rows.size, carried.rows.map { it.id }.toSet().size)
        // The + button still gets a new id after it.
        val (more, id) = carried.added()
        assertEquals(6, more.rows.map { it.id }.toSet().size)
        assertEquals(id, more.rows.last().id)
    }

    @Test
    fun carryOver_ofSomethingAlreadyPlanned_changesNothing() {
        val draft = PlanDraft.of(day, acts("Run", "Read"))
        assertEquals(draft, draft.carriedOver("Run"))
        assertEquals(draft, draft.carriedOver("  read "))
        assertEquals(draft, draft.carriedOver("   "))
    }

    // ---- Changes from another device -----------------------------------------------------------

    @Test
    fun remote_editedActivity_showsInItsBox() {
        val saved = acts("Run", "Read")
        val draft = PlanDraft.of(day, saved)
        val merged = draft.withRemote(listOf(saved[1].copy(text = "Read a book")))
        assertEquals(listOf("Run", "Read a book", "", ""), merged.texts)
        assertEquals(draft.rows.map { it.id }, merged.rows.map { it.id })
    }

    @Test
    fun remote_newActivity_goesAfterWhatIsPlanned() {
        val draft = PlanDraft.of(day, acts("Run"))
        val swim = Act(day = day, position = 1, text = "Swim")
        val merged = draft.withRemote(listOf(swim))
        assertEquals(listOf("Run", "Swim", "", ""), merged.texts)
        assertEquals(swim.uuid, merged.rows[1].id)
        // Another day's activity isn't this plan's.
        assertEquals(draft, draft.withRemote(listOf(Act(day = day.plusDays(1), position = 0, text = "Later"))))
    }

    @Test
    fun remote_removedOrMovedActivity_leavesItsBox_keepingFour() {
        val saved = acts("A", "B", "C", "D", "E")
        val draft = PlanDraft.of(day, saved)
        val merged = draft.withRemote(listOf(saved[1].copy(deleted = true)))
        assertEquals(listOf("A", "C", "D", "E"), merged.texts)
        val moved = merged.withRemote(listOf(saved[2].copy(day = day.plusDays(1))))
        assertEquals(listOf("A", "", "D", "E"), moved.texts)
        // The emptied box is a fresh one: typing in it plans something new.
        assertEquals(4, moved.rows.map { it.id }.toSet().size)
        assertEquals(false, moved.rows.any { it.id == saved[2].uuid })
    }

    // ---- History -----------------------------------------------------------------------------

    @Test
    fun history_groupsByDayInTheOrderGiven() {
        val d1 = LocalDate.of(2026, 11, 27)
        val d2 = LocalDate.of(2026, 11, 25)
        val acts = listOf(
            Act(1, d1, 0, "Run", done = true),
            Act(2, d1, 1, "Read"),
            Act(3, d2, 0, "Swim", done = true),
        )
        val days = groupHistory(acts)
        assertEquals(listOf(d1, d2), days.map { it.day })
        assertEquals(listOf("Run", "Read"), days[0].acts.map { it.text })
        assertEquals(listOf(1, 1), days.map { it.doneCount })
    }
}
