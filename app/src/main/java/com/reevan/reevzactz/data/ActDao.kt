package com.reevan.reevzactz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface ActDao {

    /** One day's plan, in the order it was written. */
    @Query("SELECT * FROM acts WHERE day = :day ORDER BY position")
    fun observeDay(day: LocalDate): Flow<List<Act>>

    @Query("SELECT * FROM acts WHERE day = :day ORDER BY position")
    suspend fun getDay(day: LocalDate): List<Act>

    /** Every act from [from] up to but not including [until]: newest day first. */
    @Query("SELECT * FROM acts WHERE day >= :from AND day < :until ORDER BY day DESC, position")
    fun observeBetween(from: LocalDate, until: LocalDate): Flow<List<Act>>

    /** Crosses an act out, or back in. */
    @Query("UPDATE acts SET done = NOT done WHERE id = :id")
    suspend fun toggleDone(id: Long)

    @Query("DELETE FROM acts WHERE day = :day")
    suspend fun deleteDay(day: LocalDate)

    @Query("DELETE FROM acts WHERE id = :id")
    suspend fun deleteAct(id: Long)

    @Insert
    suspend fun insertAll(acts: List<Act>)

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
        insertAll(listOf(Act(day = day, position = nextPosition(day), text = tidy)))
    }

    /** The seven-day limit: forgets every day before [cutoff]. */
    @Query("DELETE FROM acts WHERE day < :cutoff")
    suspend fun deleteBefore(cutoff: LocalDate)

    /** Saves [day]'s plan as [texts] (as typed), replacing what was saved before. See [planRows]. */
    @Transaction
    suspend fun replaceDay(day: LocalDate, texts: List<String>) {
        val existing = getDay(day)
        deleteDay(day)
        insertAll(planRows(day, texts, existing))
    }

    /**
     * Carry over: saves [day]'s plan as [texts] (which now include the act) and takes act [carriedId]
     * off its own day — together, so the activity is never lost or left on both days.
     */
    @Transaction
    suspend fun carryOver(carriedId: Long, day: LocalDate, texts: List<String>) {
        replaceDay(day, texts)
        deleteAct(carriedId)
    }
}
