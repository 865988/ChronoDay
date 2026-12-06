package com.chronoday.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.chronoday.app.domain.model.City

@Entity(tableName = "cities")
data class CityEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val adminArea: String = "",
    val country: String = "中国",
    val latitude: Double,
    val longitude: Double,
    val qweatherLocationId: String? = null,
    val isCurrentLocation: Boolean = false,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0,
    val locationDetail: String = ""
)

fun CityEntity.toDomain(): City = City(
    id = id,
    name = name,
    adminArea = adminArea,
    country = country,
    latitude = latitude,
    longitude = longitude,
    qweatherLocationId = qweatherLocationId,
    isCurrentLocation = isCurrentLocation,
    isDefault = isDefault,
    sortOrder = sortOrder,
    locationDetail = locationDetail
)

fun City.toEntity(): CityEntity = CityEntity(
    id = id,
    name = name,
    adminArea = adminArea,
    country = country,
    latitude = latitude,
    longitude = longitude,
    qweatherLocationId = qweatherLocationId,
    isCurrentLocation = isCurrentLocation,
    isDefault = isDefault,
    sortOrder = sortOrder,
    locationDetail = locationDetail
)
