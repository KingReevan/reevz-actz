package com.reevan.reevzactz.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.reevan.reevzactz.util.DEFAULT_DAY_START_HOUR

/** App-wide preferences. Single row, id 1. New preferences belong here. */
@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = SINGLETON_ID,
    /**
     * The hour (0–6) a new day begins. Until then Home still shows the day that's ending and Plan
     * is still for the coming day, so planning at 1 AM fills in the day you'll wake up to.
     */
    val dayStartHour: Int = DEFAULT_DAY_START_HOUR,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
