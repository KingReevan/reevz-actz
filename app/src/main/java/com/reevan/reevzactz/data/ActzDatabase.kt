package com.reevan.reevzactz.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema history:
 * - v1: `acts`, `app_settings`
 * - v2: `acts` gains `uuid` (its id in the cloud), `deleted` and `dirty`, for cloud sync
 *   ([MIGRATION_1_2]; every existing activity is kept and given a uuid)
 *
 * Real plans are on the phone: every schema change is a version bump plus a migration
 * (`@AutoMigration` where additive) against the schemas exported to `app/schemas/`.
 * Never use fallbackToDestructiveMigration.
 */
@Database(
    entities = [
        Act::class,
        AppSettings::class,
    ],
    version = 2,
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
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}

/**
 * v1 → v2: rebuilds `acts` with the sync columns (SQLite can't add a NOT NULL column without a
 * default, and `uuid` must not have one), copying every row and giving each a random uuid.
 * Pinned by MigrationTest against a real v1 file.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `acts_v2` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`day` INTEGER NOT NULL, `position` INTEGER NOT NULL, `text` TEXT NOT NULL, " +
                "`done` INTEGER NOT NULL, `uuid` TEXT NOT NULL, `deleted` INTEGER NOT NULL DEFAULT 0, " +
                "`dirty` INTEGER NOT NULL DEFAULT 0)",
        )
        // A version-4 UUID from SQLite's randomness, made afresh for each row.
        val uuid = "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || " +
            "substr(hex(randomblob(2)), 2) || '-' || substr('89ab', 1 + (abs(random()) % 4), 1) || " +
            "substr(hex(randomblob(2)), 2) || '-' || hex(randomblob(6)))"
        db.execSQL(
            "INSERT INTO `acts_v2` (`id`, `day`, `position`, `text`, `done`, `uuid`, `deleted`, `dirty`) " +
                "SELECT `id`, `day`, `position`, `text`, `done`, $uuid, 0, 0 FROM `acts`",
        )
        db.execSQL("DROP TABLE `acts`")
        db.execSQL("ALTER TABLE `acts_v2` RENAME TO `acts`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_acts_day` ON `acts` (`day`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_acts_uuid` ON `acts` (`uuid`)")
    }
}
