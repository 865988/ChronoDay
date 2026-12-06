package com.chronoday.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chronoday.app.data.local.dao.AnniversaryDao
import com.chronoday.app.data.local.dao.CityDao
import com.chronoday.app.data.local.dao.NoteDao
import com.chronoday.app.data.local.dao.NoteTemplateDao
import com.chronoday.app.data.local.dao.WeatherCacheDao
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
        CustomTemplateEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class ChronoDayDatabase : RoomDatabase() {
    abstract fun anniversaryDao(): AnniversaryDao
    abstract fun cityDao(): CityDao
    abstract fun weatherCacheDao(): WeatherCacheDao
    abstract fun noteDao(): NoteDao
    abstract fun noteTemplateDao(): NoteTemplateDao

    companion object {
        @Volatile
        private var INSTANCE: ChronoDayDatabase? = null

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cities ADD COLUMN locationDetail TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): ChronoDayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChronoDayDatabase::class.java,
                    "chronoday.db"
                )
                    .addMigrations(MIGRATION_5_6)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
