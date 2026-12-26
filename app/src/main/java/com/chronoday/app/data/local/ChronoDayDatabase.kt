package com.chronoday.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chronoday.app.data.local.dao.AlarmDao
import com.chronoday.app.data.local.dao.AnniversaryDao
import com.chronoday.app.data.local.dao.CityDao
import com.chronoday.app.data.local.dao.NoteDao
import com.chronoday.app.data.local.dao.NoteTemplateDao
import com.chronoday.app.data.local.dao.WeatherCacheDao
import com.chronoday.app.data.local.entity.AlarmEntity
import com.chronoday.app.data.local.entity.AnniversaryEntity
import com.chronoday.app.data.local.entity.CityEntity
import com.chronoday.app.data.local.entity.CustomTemplateEntity
import com.chronoday.app.data.local.entity.NoteEntity
import com.chronoday.app.data.local.entity.WeatherCacheEntity

@Database(
    entities = [
        AnniversaryEntity::class,
        CityEntity::class,
        WeatherCacheEntity::class,
        NoteEntity::class,
        CustomTemplateEntity::class,
        AlarmEntity::class
    ],
    version = 13,
    exportSchema = false
)
abstract class ChronoDayDatabase : RoomDatabase() {
    abstract fun anniversaryDao(): AnniversaryDao
    abstract fun cityDao(): CityDao
    abstract fun weatherCacheDao(): WeatherCacheDao
    abstract fun noteDao(): NoteDao
    abstract fun noteTemplateDao(): NoteTemplateDao
    abstract fun alarmDao(): AlarmDao

    companion object {
        @Volatile
        private var INSTANCE: ChronoDayDatabase? = null

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cities ADD COLUMN locationDetail TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `alarms` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `hour` INTEGER NOT NULL,
                        `minute` INTEGER NOT NULL,
                        `label` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `repeatMode` TEXT NOT NULL,
                        `weekdaysMask` INTEGER NOT NULL,
                        `bigWeekAnchorEpochDay` INTEGER NOT NULL,
                        `ringtoneUri` TEXT NOT NULL,
                        `ringtoneTitle` TEXT NOT NULL,
                        `vibrate` INTEGER NOT NULL,
                        `crescendo` INTEGER NOT NULL,
                        `snoozeMinutes` INTEGER NOT NULL,
                        `skipNextDateIso` TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN second INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE anniversaries ADD COLUMN reminderHour INTEGER")
                db.execSQL("ALTER TABLE anniversaries ADD COLUMN reminderMinute INTEGER")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE anniversaries ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN reminderWeekdaysMask INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN reminderDayOfMonth INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE notes ADD COLUMN reminderMonth INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notes_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `content` TEXT NOT NULL,
                        `checklistJson` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `templateId` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `reminderType` TEXT NOT NULL,
                        `reminderTimesJson` TEXT NOT NULL,
                        `reminderDateEpochDay` INTEGER,
                        `reminderWeekdaysMask` INTEGER NOT NULL,
                        `reminderDayOfMonth` INTEGER NOT NULL,
                        `reminderMonth` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `notes_new` (
                        `id`, `content`, `checklistJson`, `category`, `templateId`, `colorHex`,
                        `isPinned`, `reminderType`, `reminderTimesJson`, `reminderDateEpochDay`,
                        `reminderWeekdaysMask`, `reminderDayOfMonth`, `reminderMonth`,
                        `sortOrder`, `createdAtEpochMs`, `updatedAtEpochMs`
                    )
                    SELECT
                        `id`, `content`, `checklistJson`, `category`, `templateId`, `colorHex`,
                        `isPinned`, `reminderType`, `reminderTimesJson`, `reminderDateEpochDay`,
                        `reminderWeekdaysMask`, `reminderDayOfMonth`, `reminderMonth`,
                        `sortOrder`, `createdAtEpochMs`, `updatedAtEpochMs`
                    FROM `notes`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `notes`")
                db.execSQL("ALTER TABLE `notes_new` RENAME TO `notes`")
            }
        }

        fun getInstance(context: Context): ChronoDayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChronoDayDatabase::class.java,
                    "chronoday.db"
                )
                    .addMigrations(
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
