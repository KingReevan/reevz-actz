package com.reevan.reevzactz.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * The single settings row. Each preference is written with its own targeted UPDATE rather than by
 * rewriting the whole row, so a stale copy can never overwrite a newer one.
 */
@Dao
interface AppSettingsDao {

    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<AppSettings?>

    /** Creates the row with defaults on first use; does nothing once it exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(settings: AppSettings)

    @Query("UPDATE app_settings SET dayStartHour = :hour WHERE id = 1")
    suspend fun updateDayStartHour(hour: Int)

    @Transaction
    suspend fun setDayStartHour(hour: Int) {
        insertIfMissing(AppSettings())
        updateDayStartHour(hour)
    }
}
