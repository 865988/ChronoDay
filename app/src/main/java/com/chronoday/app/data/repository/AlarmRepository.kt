package com.chronoday.app.data.repository

import com.chronoday.app.data.local.dao.AlarmDao
import com.chronoday.app.data.local.entity.AlarmEntity
import com.chronoday.app.domain.model.AlarmItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AlarmRepository(private val dao: AlarmDao) {
    val alarmsFlow: Flow<List<AlarmItem>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAllOnce(): List<AlarmItem> = dao.getAllOnce().map { it.toDomain() }

    suspend fun getById(id: Long): AlarmItem? = dao.getById(id)?.toDomain()

    suspend fun upsert(alarm: AlarmItem): Long {
        val toSave = if (alarm.id == 0L) {
            val nextOrder = (dao.getMaxSortOrder() ?: -1) + 1
            alarm.copy(sortOrder = nextOrder)
        } else {
            alarm
        }
        return dao.upsert(AlarmEntity.fromDomain(toSave))
    }

    suspend fun updateOrder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id ->
            dao.updateSortOrder(id, index)
        }
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    suspend fun setSkipNextDate(id: Long, dateIso: String?) = dao.setSkipNextDate(id, dateIso)

    suspend fun restore(alarms: List<AlarmItem>, mode: com.chronoday.app.domain.backup.RestoreMode) {
        if (mode == com.chronoday.app.domain.backup.RestoreMode.OVERWRITE) {
            dao.getAllOnce().forEach { dao.deleteById(it.id) }
        }
        val existing = dao.getAllOnce().map { it.toDomain() }
        alarms.forEach { incoming ->
            val duplicate = existing.any {
                it.hour == incoming.hour &&
                    it.minute == incoming.minute &&
                    it.second == incoming.second &&
                    it.label == incoming.label &&
                    it.repeatMode == incoming.repeatMode
            }
            if (!duplicate) {
                dao.upsert(AlarmEntity.fromDomain(incoming.copy(id = 0L)))
            }
        }
    }
}
