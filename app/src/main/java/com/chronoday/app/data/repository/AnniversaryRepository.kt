package com.chronoday.app.data.repository

import com.chronoday.app.data.local.dao.AnniversaryDao
import com.chronoday.app.data.local.entity.toDomain
import com.chronoday.app.data.local.entity.toEntity
import com.chronoday.app.domain.backup.RestoreMode
import com.chronoday.app.domain.model.Anniversary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AnniversaryRepository(
    private val dao: AnniversaryDao
) {
    val anniversariesFlow: Flow<List<Anniversary>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAllOnce(): List<Anniversary> = dao.getAllOnce().map { it.toDomain() }

    suspend fun getById(id: Long): Anniversary? = dao.getById(id)?.toDomain()

    suspend fun upsert(anniversary: Anniversary): Long {
        val now = System.currentTimeMillis()
        val toSave = if (anniversary.id == 0L) {
            anniversary.copy(createdAt = now, updatedAt = now)
        } else {
            anniversary.copy(updatedAt = now)
        }
        return dao.insert(toSave.toEntity())
    }

    suspend fun togglePinned(anniversary: Anniversary) {
        dao.update(
            anniversary.copy(
                isPinned = !anniversary.isPinned,
                updatedAt = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun toggleShowOnHome(anniversary: Anniversary) {
        dao.update(
            anniversary.copy(
                showOnHome = !anniversary.showOnHome,
                updatedAt = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }

    suspend fun restore(items: List<Anniversary>, mode: RestoreMode) {
        if (mode == RestoreMode.OVERWRITE) {
            dao.deleteAll()
            dao.insertAll(items.map { it.copy(id = 0L).toEntity() })
            return
        }
        val existingKeys = dao.getAllOnce().map { "${it.title}|${it.targetDateIso}|${it.mode}" }.toSet()
        val toInsert = items
            .filterNot { "${it.title}|${it.targetDateIso}|${it.mode.name}" in existingKeys }
            .map { it.copy(id = 0L).toEntity() }
        if (toInsert.isNotEmpty()) {
            dao.insertAll(toInsert)
        }
    }
}
