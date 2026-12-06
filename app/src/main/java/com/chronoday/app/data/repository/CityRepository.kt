package com.chronoday.app.data.repository

import com.chronoday.app.data.local.dao.CityDao
import com.chronoday.app.data.local.entity.toDomain
import com.chronoday.app.data.local.entity.toEntity
import com.chronoday.app.domain.backup.RestoreMode
import com.chronoday.app.domain.model.City
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CityRepository(
    private val dao: CityDao
) {
    val citiesFlow: Flow<List<City>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAllOnce(): List<City> = dao.getAllOnce().map { it.toDomain() }

    suspend fun ensureDefaultCity(): City {
        val all = dao.getAllOnce()
        if (all.isNotEmpty()) {
            val default = all.firstOrNull { it.isDefault } ?: all.first()
            return default.toDomain()
        }
        val beijing = POPULAR_CITIES.first().copy(isDefault = true, sortOrder = 0)
        val id = dao.insert(beijing.toEntity())
        return beijing.copy(id = id)
    }

    suspend fun addCity(city: City, setAsDefault: Boolean = false): Long {
        val existing = dao.getAllOnce().firstOrNull {
            it.name == city.name &&
                kotlin.math.abs(it.latitude - city.latitude) < 0.05 &&
                kotlin.math.abs(it.longitude - city.longitude) < 0.05
        }
        if (existing != null) {
            if (setAsDefault) setDefaultCity(existing.id)
            return existing.id
        }
        if (setAsDefault) {
            dao.clearDefaultFlag()
        }
        val id = dao.insert(city.copy(id = 0L, isDefault = setAsDefault).toEntity())
        return id
    }

    suspend fun upsertCurrentLocationCity(city: City): City {
        val existing = dao.getCurrentLocationCity()
        dao.clearDefaultFlag()
        return if (existing != null) {
            val updated = city.copy(
                id = existing.id,
                isCurrentLocation = true,
                isDefault = true,
                sortOrder = -1
            )
            dao.update(updated.toEntity())
            updated
        } else {
            val toInsert = city.copy(
                id = 0L,
                isCurrentLocation = true,
                isDefault = true,
                sortOrder = -1
            )
            val id = dao.insert(toInsert.toEntity())
            toInsert.copy(id = id)
        }
    }

    suspend fun setDefaultCity(cityId: Long) {
        dao.clearDefaultFlag()
        dao.setDefaultCity(cityId)
    }

    suspend fun deleteCity(cityId: Long) {
        dao.deleteById(cityId)
        val remaining = dao.getAllOnce()
        if (remaining.isNotEmpty() && remaining.none { it.isDefault }) {
            dao.setDefaultCity(remaining.first().id)
        }
    }

    suspend fun moveCity(cityId: Long, moveUp: Boolean) {
        val list = dao.getAllOnce().toMutableList()
        val idx = list.indexOfFirst { it.id == cityId }
        if (idx < 0) return
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in list.indices) return
        val item = list.removeAt(idx)
        list.add(targetIdx, item)
        list.forEachIndexed { order, entity ->
            dao.update(entity.copy(sortOrder = order))
        }
    }

    suspend fun restore(cities: List<City>, mode: RestoreMode) {
        if (cities.isEmpty()) return
        if (mode == RestoreMode.OVERWRITE) {
            dao.deleteAll()
            dao.insertAll(cities.map { it.copy(id = 0L).toEntity() })
            return
        }
        val existingNames = dao.getAllOnce().map { it.name }.toSet()
        val toInsert = cities
            .filterNot { it.name in existingNames }
            .map { it.copy(id = 0L, isDefault = false).toEntity() }
        if (toInsert.isNotEmpty()) {
            dao.insertAll(toInsert)
        }
    }

    companion object {
        val POPULAR_CITIES: List<City> = listOf(
            City(name = "北京", adminArea = "北京市", country = "中国", latitude = 39.9042, longitude = 116.4074, qweatherLocationId = "101010100"),
            City(name = "上海", adminArea = "上海市", country = "中国", latitude = 31.2304, longitude = 121.4737, qweatherLocationId = "101020100"),
            City(name = "广州", adminArea = "广东省", country = "中国", latitude = 23.1291, longitude = 113.2644, qweatherLocationId = "101280101"),
            City(name = "深圳", adminArea = "广东省", country = "中国", latitude = 22.5431, longitude = 114.0579, qweatherLocationId = "101280601"),
            City(name = "杭州", adminArea = "浙江省", country = "中国", latitude = 30.2741, longitude = 120.1551, qweatherLocationId = "101210101"),
            City(name = "成都", adminArea = "四川省", country = "中国", latitude = 30.5728, longitude = 104.0668, qweatherLocationId = "101270101"),
            City(name = "武汉", adminArea = "湖北省", country = "中国", latitude = 30.5928, longitude = 114.3055, qweatherLocationId = "101200101"),
            City(name = "南京", adminArea = "江苏省", country = "中国", latitude = 32.0603, longitude = 118.7969, qweatherLocationId = "101190101"),
            City(name = "西安", adminArea = "陕西省", country = "中国", latitude = 34.3416, longitude = 108.9398, qweatherLocationId = "101110101"),
            City(name = "重庆", adminArea = "重庆市", country = "中国", latitude = 29.5630, longitude = 106.5516, qweatherLocationId = "101040100")
        )
    }
}
