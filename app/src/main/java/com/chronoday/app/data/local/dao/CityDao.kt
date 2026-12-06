package com.chronoday.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.chronoday.app.data.local.entity.CityEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CityDao {
    @Query("SELECT * FROM cities ORDER BY isDefault DESC, isCurrentLocation DESC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CityEntity>>

    @Query("SELECT * FROM cities ORDER BY isDefault DESC, isCurrentLocation DESC, sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<CityEntity>

    @Query("SELECT * FROM cities WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultCity(): CityEntity?

    @Query("SELECT * FROM cities WHERE isCurrentLocation = 1 LIMIT 1")
    suspend fun getCurrentLocationCity(): CityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CityEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<CityEntity>)

    @Update
    suspend fun update(entity: CityEntity)

    @Query("UPDATE cities SET isDefault = 0")
    suspend fun clearDefaultFlag()

    @Query("UPDATE cities SET isDefault = 1 WHERE id = :cityId")
    suspend fun setDefaultCity(cityId: Long)

    @Delete
    suspend fun delete(entity: CityEntity)

    @Query("DELETE FROM cities WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM cities")
    suspend fun deleteAll()
}
