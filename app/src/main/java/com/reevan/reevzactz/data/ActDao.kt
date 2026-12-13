package com.reevan.reevzactz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Removed activities stay as rows (`deleted`) until the cloud has heard (see [Act.deleted]); every
 * read for the screens leaves them out. Every change counts one more unsynced change (`dirty`).
 */
@Dao
interface ActDao {

    /** One day's plan, in the order it was written. */
    @Query("SELECT * FROM acts WHERE day = :day AND deleted = 0 ORDER BY position")
    fun observeDay(day: LocalDate): Flow<List<Act>>

    @Query("SELECT * FROM acts WHERE day = :day AND deleted = 0 ORDER BY position")
    suspend fun getDay(day: LocalDate): List<Act>

    /** Every act from [from] up to but not including [until]: newest day first. */
    @Query("SELECT * FROM acts WHERE day >= :from AND day < :until AND deleted = 0 ORDER BY day DESC, position")
    fun observeBetween(from: LocalDate, until: LocalDate): Flow<List<Act>>

    /** Crosses an act out, or back in. */
    @Query("UPDATE acts SET done = NOT done, dirty = dirty + 1 WHERE id = :id")
    suspend fun toggleDone(id: Long)

    /** Takes an act off its day (carried over); the cloud hears of it at the next sync. */
    @Query("UPDATE acts SET deleted = 1, dirty = dirty + 1 WHERE id = :id AND deleted = 0")
    suspend fun remove(id: Long)

    @Insert
    suspend fun insertAll(acts: List<Act>)

    @Upsert
    suspend fun upsertAll(acts: List<Act>)

    @Update
    suspend fun update(act: Act)

    @Query("DELETE FROM acts WHERE id = :id")
    suspend fun deleteAct(id: Long)

    @Query("SELECT * FROM acts WHERE uuid = :uuid")
    suspend fun getByUuid(uuid: String): Act?

    @Query("SELECT * FROM acts WHERE uuid IN (:uuids)")
    suspend fun getByUuids(uuids: List<String>): List<Act>

    /** The position after the last of [day]'s acts (0 if it has none). */
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM acts WHERE day = :day")
    suspend fun nextPosition(day: LocalDate): Int

    /**
     * Adds [text] (tidied, see [tidyText]) at the end of [day]'s list, not crossed out — Home's
     * box for something to do that same day. Blank text adds nothing.
     */
    @Transaction
    suspend fun addAct(day: LocalDate, text: String) {
        val tidy = tidyText(text)
        if (tidy.isEmpty()) return
        insertAll(listOf(Act(day = day, position = nextPosition(day), text = tidy, dirty = 1)))
    }

    /**
     * The seven-day limit: forgets every day before [cutoff]. With [keepUnsynced] (signed in),
     * changes the cloud hasn't had yet are kept until it has: the cloud keeps every day.
     */
    @Query("DELETE FROM acts WHERE day < :cutoff AND (dirty = 0 OR NOT :keepUnsynced)")
    suspend fun deleteBefore(cutoff: LocalDate, keepUnsynced: Boolean = false)

    /** Saves [day]'s plan as [boxes] (in order), [removed] being boxes just taken away. See [planChanges]. */
    @Transaction
    suspend fun savePlan(day: LocalDate, boxes: List<PlanBox>, removed: Collection<String> = emptyList()) {
        val existing = getByUuids(boxes.map { it.uuid } + removed)
        upsertAll(planChanges(day, boxes, removed, existing))
    }

    /**
     * Carry over: saves [day]'s plan as [boxes] (which now include the act) and takes act
     * [carriedId] off its own day — together, so the activity is never lost or left on both days.
     */
    @Transaction
    suspend fun carryOver(carriedId: Long, day: LocalDate, boxes: List<PlanBox>, removed: Collection<String> = emptyList()) {
        savePlan(day, boxes, removed)
        remove(carriedId)
    }

    // ---- Cloud sync ---------------------------------------------------------------------------

    /** Every row with changes the cloud hasn't had, removed ones included. */
    @Query("SELECT * FROM acts WHERE dirty > 0")
    suspend fun unsynced(): List<Act>

    /** Row [id] is in the cloud as it was when [sent] changes had been made: synced, unless it has changed since. */
    @Query("UPDATE acts SET dirty = 0 WHERE id = :id AND dirty = :sent")
    suspend fun markSynced(id: Long, sent: Int)

    /** Removed rows the cloud has heard about are no longer needed. */
    @Query("DELETE FROM acts WHERE deleted = 1 AND dirty = 0")
    suspend fun forgetSyncedRemovals()

    /** On signing in, everything on this phone goes up to the account. */
    @Query("UPDATE acts SET dirty = dirty + 1")
    suspend fun markAllUnsynced()

    /**
     * Applies activities pulled from the cloud — changes from another device — and returns the
     * ones that changed anything here. A row with changes not yet sent from this phone is left as
     * it is: that change goes up next and, being the latest, wins. Days before [oldestKept] are
     * not kept on the phone, so a row there is dropped, like a removed one.
     */
    @Transaction
    suspend fun applyRemote(rows: List<Act>, oldestKept: LocalDate): List<Act> {
        val changed = mutableListOf<Act>()
        for (remote in rows) {
            val local = getByUuid(remote.uuid)
            if (local != null && local.dirty > 0) continue
            val gone = remote.deleted || remote.day < oldestKept
            when {
                gone && local != null -> {
                    deleteAct(local.id)
                    changed += local.copy(deleted = true)
                }
                gone -> Unit
                local == null -> {
                    val act = remote.copy(id = 0, dirty = 0)
                    insertAll(listOf(act))
                    changed += act
                }
                else -> {
                    val act = local.copy(day = remote.day, position = remote.position, text = remote.text, done = remote.done)
                    if (act != local) {
                        update(act)
                        changed += act
                    }
                }
            }
        }
        return changed
    }
}
