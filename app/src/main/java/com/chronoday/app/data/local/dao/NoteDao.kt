package com.chronoday.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.chronoday.app.data.local.entity.CustomTemplateEntity
import com.chronoday.app.data.local.entity.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY isPinned DESC, sortOrder ASC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY isPinned DESC, sortOrder ASC, createdAtEpochMs DESC")
    suspend fun getAllOnce(): List<NoteEntity>

    @Query("SELECT MIN(sortOrder) FROM notes")
    suspend fun getMinSortOrder(): Int?

    @Query("UPDATE notes SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: NoteEntity): Long

    @Update
    suspend fun update(entity: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}

@Dao
interface NoteTemplateDao {
    @Query("SELECT * FROM note_templates ORDER BY name ASC")
    fun observeAll(): Flow<List<CustomTemplateEntity>>

    @Query("SELECT * FROM note_templates ORDER BY name ASC")
    suspend fun getAllOnce(): List<CustomTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomTemplateEntity)

    @Query("DELETE FROM note_templates WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM note_templates")
    suspend fun deleteAll()
}
