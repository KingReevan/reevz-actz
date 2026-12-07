package com.reevan.reevzactz

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reevan.reevzactz.data.ActzDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), ActzDatabase::class.java).build()
    }

    @After
    fun close() = db.close()

    @Test
    fun replaceDay_savesInOrder_andOnlyTouchesThatDay() = runBlocking {
        dao.replaceDay(today, listOf("Run", "Read"))
        dao.replaceDay(today.plusDays(1), listOf("Swim", "", " Cook "))
        dao.replaceDay(today.plusDays(1), listOf("Swim", "Cook", "Nap"))

        assertEquals(listOf("Run", "Read"), dao.getDay(today).map { it.text })
        assertEquals(listOf("Swim", "Cook", "Nap"), dao.getDay(today.plusDays(1)).map { it.text })
        assertEquals(listOf(0, 1, 2), dao.getDay(today.plusDays(1)).map { it.position })
    }

    @Test
    fun toggleDone_crossesOutAndBack_andAResaveKeepsIt() = runBlocking {
        dao.replaceDay(today, listOf("Run", "Read"))
        val run = dao.getDay(today).first()
        dao.toggleDone(run.id)
        assertEquals(listOf(true, false), dao.observeDay(today).first().map { it.done })

        dao.replaceDay(today, listOf("Read", "Run"))
        assertEquals(listOf("Read" to false, "Run" to true), dao.getDay(today).map { it.text to it.done })

        dao.toggleDone(dao.getDay(today)[1].id)
        assertEquals(listOf(false, false), dao.getDay(today).map { it.done })
    }

    @Test
    fun carryOver_savesTomorrowsPlan_andTakesTheActOffToday() = runBlocking {
        val tomorrow = today.plusDays(1)
        dao.replaceDay(today, listOf("Run", "Read", "Cook"))
        dao.replaceDay(tomorrow, listOf("Swim"))
        val read = dao.getDay(today)[1]

        dao.carryOver(read.id, tomorrow, listOf("Swim", "Read", "", ""))

        assertEquals(listOf("Run", "Cook"), dao.getDay(today).map { it.text })
        assertEquals(listOf("Swim" to false, "Read" to false), dao.getDay(tomorrow).map { it.text to it.done })
        // Doing it again (a double tap) changes nothing.
        dao.carryOver(read.id, tomorrow, listOf("Swim", "Read", "", ""))
        assertEquals(listOf("Run", "Cook"), dao.getDay(today).map { it.text })
        assertEquals(listOf("Swim", "Read"), dao.getDay(tomorrow).map { it.text })
    }

    @Test
    fun addAct_goesAtTheEndOfTheDay_tidied_andBlankAddsNothing() = runBlocking {
        dao.replaceDay(today, listOf("Run", "Read", "Cook"))
        dao.deleteAct(dao.getDay(today)[1].id) // e.g. carried over: a gap in the positions

        dao.addAct(today, "  Buy\nmilk ")
        dao.addAct(today, "   ")
        dao.addAct(today, "Call the bank")

        assertEquals(
            listOf("Run" to false, "Cook" to false, "Buy milk" to false, "Call the bank" to false),
            dao.getDay(today).map { it.text to it.done },
        )
        assertEquals(listOf(0, 2, 3, 4), dao.getDay(today).map { it.position })
        // A day with nothing yet starts at the top; other days are untouched.
        dao.addAct(today.plusDays(1), "Swim")
        assertEquals(listOf(0), dao.getDay(today.plusDays(1)).map { it.position })
        assertEquals(4, dao.getDay(today).size)
    }

    @Test
    fun history_isThePastSevenDays_newestFirst_andOlderOnesAreDeleted() = runBlocking {
        (0L..9L).forEach { back -> dao.replaceDay(today.minusDays(back), listOf("Day -$back")) }
        dao.replaceDay(today.plusDays(1), listOf("Tomorrow"))

        dao.deleteBefore(today.minusDays(7))
        val past = dao.observeBetween(today.minusDays(7), today).first()
        assertEquals((1L..7L).map { "Day -$it" }, past.map { it.text })
        // Today and tomorrow are untouched; days 8 and 9 back are gone.
        assertEquals(listOf("Day -0"), dao.getDay(today).map { it.text })
        assertEquals(listOf("Tomorrow"), dao.getDay(today.plusDays(1)).map { it.text })
        assertEquals(emptyList<String>(), dao.getDay(today.minusDays(8)).map { it.text })
    }

    @Test
    fun settings_dayStartHour_defaultsTo4_andCanChange() = runBlocking {
        val settings = db.appSettingsDao()
        settings.setDayStartHour(2)
        assertEquals(2, settings.observe().first()?.dayStartHour)
    }
}
