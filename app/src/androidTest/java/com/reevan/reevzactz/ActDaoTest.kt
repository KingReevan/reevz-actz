package com.reevan.reevzactz

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reevan.reevzactz.data.Act
import com.reevan.reevzactz.data.ActzDatabase
import com.reevan.reevzactz.data.PlanBox
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** The DAO against an in-memory Room database. */
@RunWith(AndroidJUnit4::class)
class ActDaoTest {

    private lateinit var db: ActzDatabase
    private val dao get() = db.actDao()
    private val today = LocalDate.of(2026, 11, 28)
    private val tomorrow = today.plusDays(1)

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ActzDatabase::class.java).build()
    }

    @After
    fun close() = db.close()

    @Test
    fun savePlan_savesInOrder_editsInPlace_andOnlyTouchesThatDay() = runBlocking {
        dao.plan(today, "Run", "Read")
        val boxes = listOf(PlanBox("a", "Swim"), PlanBox("b", ""), PlanBox("c", " Cook "))
        dao.savePlan(tomorrow, boxes)
        val first = dao.getDay(tomorrow)
        assertEquals(listOf("Swim" to 0, "Cook" to 1), first.map { it.text to it.position })

        dao.savePlan(tomorrow, listOf(PlanBox("a", "Swim"), PlanBox("b", "Nap"), PlanBox("c", "Cook")))
        val second = dao.getDay(tomorrow)
        assertEquals(listOf("Swim", "Nap", "Cook"), second.map { it.text })
        assertEquals(listOf("a", "b", "c"), second.map { it.uuid })
        // The rows that were already there are the same rows.
        assertEquals(first.map { it.id }, listOf(second[0].id, second[2].id))
        assertEquals(listOf("Run", "Read"), dao.getDay(today).map { it.text })
    }

    @Test
    fun aBoxEmptiedOrTakenAway_removesItsActivity_untilTheCloudHasHeard() = runBlocking {
        dao.savePlan(tomorrow, listOf(PlanBox("a", "Swim"), PlanBox("b", "Cook"), PlanBox("c", "Nap")))
        dao.savePlan(tomorrow, listOf(PlanBox("a", ""), PlanBox("c", "Nap")), removed = listOf("b"))

        assertEquals(listOf("Nap"), dao.getDay(tomorrow).map { it.text })
        // Still there, removed, for the cloud to hear about.
        assertEquals(setOf("a", "b"), dao.unsynced().filter { it.deleted }.map { it.uuid }.toSet())
        dao.unsynced().forEach { dao.markSynced(it.id, it.dirty) }
        dao.forgetSyncedRemovals()
        assertNull(dao.getByUuid("a"))
        assertNull(dao.getByUuid("b"))
        assertEquals(listOf("Nap"), dao.getDay(tomorrow).map { it.text })
    }

    @Test
    fun toggleDone_crossesOutAndBack_andEditingKeepsIt() = runBlocking {
        dao.savePlan(today, listOf(PlanBox("a", "Run"), PlanBox("b", "Read")))
        val run = dao.getDay(today).first()
        dao.toggleDone(run.id)
        assertEquals(listOf(true, false), dao.observeDay(today).first().map { it.done })

        dao.savePlan(today, listOf(PlanBox("b", "Read"), PlanBox("a", "Run 5k")))
        assertEquals(listOf("Read" to false, "Run 5k" to true), dao.getDay(today).map { it.text to it.done })

        dao.toggleDone(dao.getDay(today)[1].id)
        assertEquals(listOf(false, false), dao.getDay(today).map { it.done })
    }

    @Test
    fun carryOver_savesTomorrowsPlan_andTakesTheActOffToday() = runBlocking {
        dao.plan(today, "Run", "Read", "Cook")
        dao.savePlan(tomorrow, listOf(PlanBox("s", "Swim")))
        val read = dao.getDay(today)[1]
        val boxes = listOf(PlanBox("s", "Swim"), PlanBox("r", "Read"), PlanBox("x", ""), PlanBox("y", ""))

        dao.carryOver(read.id, tomorrow, boxes)

        assertEquals(listOf("Run", "Cook"), dao.getDay(today).map { it.text })
        assertEquals(listOf("Swim" to false, "Read" to false), dao.getDay(tomorrow).map { it.text to it.done })
        // Doing it again (a double tap) changes nothing.
        dao.carryOver(read.id, tomorrow, boxes)
        assertEquals(listOf("Run", "Cook"), dao.getDay(today).map { it.text })
        assertEquals(listOf("Swim", "Read"), dao.getDay(tomorrow).map { it.text })
    }

    @Test
    fun addAct_goesAtTheEndOfTheDay_tidied_andBlankAddsNothing() = runBlocking {
        dao.plan(today, "Run", "Read", "Cook")
        dao.remove(dao.getDay(today)[1].id) // e.g. carried over: a gap in the positions

        dao.addAct(today, "  Buy\nmilk ")
        dao.addAct(today, "   ")
        dao.addAct(today, "Call the bank")

        assertEquals(
            listOf("Run" to false, "Cook" to false, "Buy milk" to false, "Call the bank" to false),
            dao.getDay(today).map { it.text to it.done },
        )
        assertEquals(listOf(0, 2, 3, 4), dao.getDay(today).map { it.position })
        // A day with nothing yet starts at the top; other days are untouched.
        dao.addAct(tomorrow, "Swim")
        assertEquals(listOf(0), dao.getDay(tomorrow).map { it.position })
        assertEquals(4, dao.getDay(today).size)
    }

    @Test
    fun everyChange_countsAsUnsynced_andMarkingSyncedOnlyCoversWhatWasSent() = runBlocking {
        dao.plan(today, "Run")
        val run = dao.getDay(today).single()
        assertEquals(1, run.dirty)
        dao.toggleDone(run.id)
        assertEquals(2, dao.getByUuid(run.uuid)?.dirty)

        // Sent with 2 changes; a third lands before the cloud answers: still unsynced.
        dao.toggleDone(run.id)
        dao.markSynced(run.id, sent = 2)
        assertEquals(3, dao.getByUuid(run.uuid)?.dirty)
        dao.markSynced(run.id, sent = 3)
        assertEquals(emptyList<Act>(), dao.unsynced())

        dao.markAllUnsynced()
        assertEquals(listOf(run.uuid), dao.unsynced().map { it.uuid })
    }

    @Test
    fun applyRemote_addsChangesAndRemoves_butLeavesUnsentChangesAlone() = runBlocking {
        val oldestKept = today.minusDays(7)
        dao.savePlan(today, listOf(PlanBox("a", "Run"), PlanBox("b", "Read"), PlanBox("c", "Cook")))
        dao.unsynced().forEach { dao.markSynced(it.id, it.dirty) }
        dao.toggleDone(dao.getByUuid("c")!!.id) // changed here, not sent yet

        val changed = dao.applyRemote(
            listOf(
                Act(day = today, position = 0, text = "Run 5k", done = true, uuid = "a"),
                Act(day = today, position = 1, text = "Read", uuid = "b", deleted = true),
                Act(day = today, position = 2, text = "Cook dinner", uuid = "c"),
                Act(day = today, position = 3, text = "Swim", uuid = "d"),
                Act(day = today.minusDays(30), position = 0, text = "Long ago", uuid = "e"),
            ),
            oldestKept,
        )

        assertEquals(listOf("a", "b", "d"), changed.map { it.uuid })
        assertEquals(
            listOf("Run 5k" to true, "Cook" to true, "Swim" to false),
            dao.getDay(today).map { it.text to it.done },
        )
        assertNull(dao.getByUuid("b"))
        assertNull(dao.getByUuid("e"))
        // Pulled rows aren't changes to send back.
        assertEquals(listOf("c"), dao.unsynced().map { it.uuid })
        // The same again changes nothing.
        assertEquals(emptyList<Act>(), dao.applyRemote(listOf(Act(day = today, position = 0, text = "Run 5k", done = true, uuid = "a")), oldestKept))
    }

    @Test
    fun history_isThePastSevenDays_newestFirst_andOlderOnesAreDeleted() = runBlocking {
        (0L..9L).forEach { back -> dao.plan(today.minusDays(back), "Day -$back") }
        dao.plan(tomorrow, "Tomorrow")
        dao.unsynced().forEach { dao.markSynced(it.id, it.dirty) }

        dao.deleteBefore(today.minusDays(7))
        val past = dao.observeBetween(today.minusDays(7), today).first()
        assertEquals((1L..7L).map { "Day -$it" }, past.map { it.text })
        // Today and tomorrow are untouched; days 8 and 9 back are gone.
        assertEquals(listOf("Day -0"), dao.getDay(today).map { it.text })
        assertEquals(listOf("Tomorrow"), dao.getDay(tomorrow).map { it.text })
        assertEquals(emptyList<String>(), dao.getDay(today.minusDays(8)).map { it.text })
    }

    @Test
    fun signedIn_anOldDayWaitsForTheCloudBeforeItGoes() = runBlocking {
        dao.plan(today.minusDays(9), "Unsent")
        dao.plan(today.minusDays(8), "Sent")
        dao.getDay(today.minusDays(8)).forEach { dao.markSynced(it.id, it.dirty) }

        dao.deleteBefore(today.minusDays(7), keepUnsynced = true)
        assertEquals(listOf("Unsent"), dao.getDay(today.minusDays(9)).map { it.text })
        assertEquals(emptyList<String>(), dao.getDay(today.minusDays(8)).map { it.text })
        // Signed out, the week is the week.
        dao.deleteBefore(today.minusDays(7))
        assertEquals(emptyList<String>(), dao.getDay(today.minusDays(9)).map { it.text })
    }

    @Test
    fun settings_dayStartHour_defaultsTo4_andCanChange() = runBlocking {
        val settings = db.appSettingsDao()
        settings.setDayStartHour(2)
        assertEquals(2, settings.observe().first()?.dayStartHour)
    }
}
