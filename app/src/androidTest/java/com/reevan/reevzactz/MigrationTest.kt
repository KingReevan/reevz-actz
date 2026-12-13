package com.reevan.reevzactz

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.reevan.reevzactz.data.ActzDatabase
import com.reevan.reevzactz.data.MIGRATION_1_2
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * The phone's database is v1 with real plans in it: opening it with v2 must keep every activity.
 * Builds a v1 file exactly as `app/schemas/.../1.json` describes, then lets Room open it — which
 * runs [MIGRATION_1_2] and checks the result against v2's schema (it throws if they differ).
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"
    private val day = LocalDate.of(2026, 12, 12)

    @Before
    @After
    fun clean() {
        context.deleteDatabase(name)
    }

    @Test
    fun v1ToV2_keepsEveryActivity_andGivesEachItsOwnUuid() = runBlocking {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v1 ->
            v1.execSQL("CREATE TABLE IF NOT EXISTS `acts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` INTEGER NOT NULL, `position` INTEGER NOT NULL, `text` TEXT NOT NULL, `done` INTEGER NOT NULL)")
            v1.execSQL("CREATE INDEX IF NOT EXISTS `index_acts_day` ON `acts` (`day`)")
            v1.execSQL("CREATE TABLE IF NOT EXISTS `app_settings` (`id` INTEGER NOT NULL, `dayStartHour` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            v1.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            v1.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '47037a6fa3dea724acb50c652409ea05')")
            val d = day.toEpochDay()
            v1.execSQL("INSERT INTO `app_settings` VALUES (1, 2)")
            v1.execSQL(
                "INSERT INTO `acts` (`id`, `day`, `position`, `text`, `done`) VALUES " +
                    "(5, $d, 0, 'Run', 1), (6, $d, 1, 'Read', 0), (9, ${d + 1}, 0, 'Swim', 0)",
            )
            v1.version = 1
        }

        val db = Room.databaseBuilder(context, ActzDatabase::class.java, name).addMigrations(MIGRATION_1_2).build()
        try {
            val dao = db.actDao()
            val today = dao.getDay(day)
            assertEquals(
                listOf(Triple(5L, "Run", true), Triple(6L, "Read", false)),
                today.map { Triple(it.id, it.text, it.done) },
            )
            val all = today + dao.getDay(day.plusDays(1))
            assertEquals(listOf("Run", "Read", "Swim"), all.map { it.text })
            // Each its own uuid, in the form the cloud's uuid column takes; none removed or unsynced.
            val uuid = Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")
            all.forEach { assertTrue(it.uuid, uuid.matches(it.uuid)) }
            assertEquals(3, all.map { it.uuid }.toSet().size)
            assertEquals(listOf(false, false, false), all.map { it.deleted })
            assertEquals(listOf(0, 0, 0), all.map { it.dirty })
            assertEquals(2, db.appSettingsDao().observe().first()?.dayStartHour)

            // New activities still get ids after the old ones.
            dao.addAct(day, "Cook")
            assertTrue(dao.getDay(day).last().id > 9)
        } finally {
            db.close()
        }
    }
}
