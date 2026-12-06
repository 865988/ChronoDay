package com.chronoday.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
    version = 5,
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

        fun getInstance(context: Context): ChronoDayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChronoDayDatabase::class.java,
                    "chronoday.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
