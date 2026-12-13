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

    suspend fun upsert(alarm: AlarmItem): Long = dao.upsert(AlarmEntity.fromDomain(alarm))

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    suspend fun setSkipNextDate(id: Long, dateIso: String?) = dao.setSkipNextDate(id, dateIso)
}
