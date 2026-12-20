package com.chronoday.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.chronoday.app.data.local.entity.AnniversaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnniversaryDao {
    @Query("SELECT * FROM anniversaries ORDER BY isPinned DESC, sortOrder ASC, createdAt DESC")
    fun observeAll(): Flow<List<AnniversaryEntity>>

    @Query("SELECT * FROM anniversaries ORDER BY isPinned DESC, sortOrder ASC, createdAt DESC")
    suspend fun getAllOnce(): List<AnniversaryEntity>

    @Query("SELECT MIN(sortOrder) FROM anniversaries")
    suspend fun getMinSortOrder(): Int?

    @Query("UPDATE anniversaries SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("SELECT * FROM anniversaries WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AnniversaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AnniversaryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AnniversaryEntity>)

    @Update
    suspend fun update(entity: AnniversaryEntity)

    @Delete
    suspend fun delete(entity: AnniversaryEntity)

    @Query("DELETE FROM anniversaries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM anniversaries")
    suspend fun deleteAll()
}
