package com.reevan.reevzactz.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Schema history:
 * - v1: `acts`, `app_settings`
 *
 * Once real plans are on the phone, v1 is frozen: every schema change is a version bump plus a
 * migration (`@AutoMigration` where additive) against the schemas exported to `app/schemas/`.
 * Never use fallbackToDestructiveMigration.
 */
@Database(
    entities = [
        Act::class,
        AppSettings::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class ActzDatabase : RoomDatabase() {

    abstract fun actDao(): ActDao

    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        const val NAME = "reevz-actz.db"

        @Volatile
        private var instance: ActzDatabase? = null

        fun getInstance(context: Context): ActzDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ActzDatabase::class.java,
                    NAME,
                ).build().also { instance = it }
            }
    }
}
