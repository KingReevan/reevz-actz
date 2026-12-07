package com.reevan.reevzactz

import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.data.planRows
import com.reevan.reevzactz.data.tidyText
import com.reevan.reevzactz.ui.plan.PlanDraft
import com.reevan.reevzactz.ui.settings.groupHistory
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PlanTest {

    private val day = LocalDate.of(2026, 11, 29)

    // ---- planRows: what a save stores --------------------------------------------------------

    @Test
    fun save_trimsDropsBlanksAndNumbersInOrder() {
        val rows = planRows(day, listOf("  Run ", "", "   ", "Read\nbook", "Call mum"), existing = emptyList())
        assertEquals(listOf("Run", "Read book", "Call mum"), rows.map { it.text })
        assertEquals(listOf(0, 1, 2), rows.map { it.position })
        assertEquals(setOf(day), rows.map { it.day }.toSet())
        assertEquals(listOf(false, false, false), rows.map { it.done })
    }

    @Test
    fun anActivity_isStoredAsOneTrimmedLine() {
        assertEquals("Buy milk", tidyText("  Buy \n milk "))
        assertEquals("Call the bank", tidyText("Call the bank"))
        assertEquals("", tidyText(" \n  "))
    }

    @Test
    fun save_keepsWhatWasAlreadyCrossedOut() {
        val existing = listOf(
            Act(id = 1, day = day, position = 0, text = "Run", done = true),
            Act(id = 2, day = day, position = 1, text = "Read", done = false),
        )
        val rows = planRows(day, listOf("Read", "Run", "Swim"), existing)
        assertEquals(listOf("Read" to false, "Run" to true, "Swim" to false), rows.map { it.text to it.done })
    }

    @Test
    fun save_aDoneMarkIsKeptOncePerDoneRow() {
        val existing = listOf(Act(id = 1, day = day, position = 0, text = "Walk", done = true))
        val rows = planRows(day, listOf("Walk", "Walk"), existing)
        assertEquals(listOf(true, false), rows.map { it.done })
    }

    // ---- PlanDraft: the boxes ----------------------------------------------------------------

    @Test
    fun aNewDay_hasFourEmptyBoxes() {
        val draft = PlanDraft.of(day, emptyList())
        assertEquals(listOf("", "", "", ""), draft.texts)
    }

    @Test
    fun aSavedPlan_isToppedUpToFourBoxes_butNeverCut() {
        assertEquals(listOf("Run", "", "", ""), PlanDraft.of(day, listOf("Run")).texts)
        val six = List(6) { "Thing $it" }
        assertEquals(six, PlanDraft.of(day, six).texts)
    }

    @Test
    fun plus_addsAnEmptyBoxWithAFreshId() {
        val draft = PlanDraft.of(day, emptyList())
        val (more, id) = draft.added()
        assertEquals(5, more.rows.size)
        assertEquals(id, more.rows.last().id)
        assertEquals("", more.rows.last().text)
        assertEquals(draft.rows.size, draft.rows.map { it.id }.toSet().size)
        assertEquals(more.rows.size, more.rows.map { it.id }.toSet().size)
    }

    @Test
    fun typing_changesOnlyThatBox_andALineBreakBecomesASpace() {
        val draft = PlanDraft.of(day, emptyList())
        val second = draft.rows[1].id
        val typed = draft.withText(second, "Buy\nmilk")
        assertEquals(listOf("", "Buy milk", "", ""), typed.texts)
    }

    @Test
    fun clear_emptiesTheBox_whileThereAreOnlyFour() {
        val draft = PlanDraft.of(day, listOf("A", "B", "C", "D"))
        val cleared = draft.cleared(draft.rows[1].id)
        assertEquals(listOf("A", "", "C", "D"), cleared.texts)
    }

    @Test
    fun clear_removesTheBox_whenThereAreMoreThanFour() {
        val draft = PlanDraft.of(day, listOf("A", "B", "C", "D", "E"))
        val cleared = draft.cleared(draft.rows[1].id)
        assertEquals(listOf("A", "C", "D", "E"), cleared.texts)
        // Ids are stable, so the remaining boxes keep theirs (and their focus).
        assertEquals(draft.rows.filterIndexed { i, _ -> i != 1 }.map { it.id }, cleared.rows.map { it.id })
    }

    // ---- Carry over: where an activity from Home lands in tomorrow's boxes --------------------

    @Test
    fun carryOver_intoAnEmptyPlan_takesTheFirstBox() {
        val carried = PlanDraft.of(day, emptyList()).carriedOver("Run")
        assertEquals(listOf("Run", "", "", ""), carried.texts)
    }

    @Test
    fun carryOver_goesAfterWhatIsPlanned_neverBetween() {
        val draft = PlanDraft.of(day, emptyList())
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
        val draft = PlanDraft.of(day, listOf("A", "B", "C", "D"))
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
        val draft = PlanDraft.of(day, listOf("Run", "Read"))
        assertEquals(draft, draft.carriedOver("Run"))
        assertEquals(draft, draft.carriedOver("  read "))
        assertEquals(draft, draft.carriedOver("   "))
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
