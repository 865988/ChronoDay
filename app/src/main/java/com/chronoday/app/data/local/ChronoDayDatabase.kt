package com.chronoday.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.chronoday.app.data.local.dao.AnniversaryDao
import com.chronoday.app.data.local.dao.CityDao
import com.chronoday.app.data.local.dao.WeatherCacheDao
import com.chronoday.app.data.local.entity.AnniversaryEntity
import com.chronoday.app.data.local.entity.CityEntity
import com.chronoday.app.data.local.entity.WeatherCacheEntity

@Database(
    entities = [
        AnniversaryEntity::class,
        CityEntity::class,
        WeatherCacheEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ChronoDayDatabase : RoomDatabase() {
    abstract fun anniversaryDao(): AnniversaryDao
    abstract fun cityDao(): CityDao
    abstract fun weatherCacheDao(): WeatherCacheDao

    companion object {
        @Volatile
        private var INSTANCE: ChronoDayDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE anniversaries ADD COLUMN showOnHome INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getInstance(context: Context): ChronoDayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChronoDayDatabase::class.java,
                    "chronoday.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
