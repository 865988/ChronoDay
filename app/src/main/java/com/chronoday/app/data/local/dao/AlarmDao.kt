package com.chronoday.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.chronoday.app.data.local.entity.AlarmEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmDao {
    @Query("SELECT * FROM alarms ORDER BY sortOrder ASC, hour ASC, minute ASC, second ASC, id ASC")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarms ORDER BY sortOrder ASC, hour ASC, minute ASC, second ASC, id ASC")
    suspend fun getAllOnce(): List<AlarmEntity>

    @Query("SELECT MAX(sortOrder) FROM alarms")
    suspend fun getMaxSortOrder(): Int?

    @Query("UPDATE alarms SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("SELECT * FROM alarms WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AlarmEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AlarmEntity): Long

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE alarms SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE alarms SET skipNextDateIso = :dateIso WHERE id = :id")
    suspend fun setSkipNextDate(id: Long, dateIso: String?)
}
