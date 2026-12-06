package com.chronoday.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "weather_cache")
data class WeatherCacheEntity(
    @PrimaryKey
    val cityId: Long,
    val payloadJson: String,
    val updatedAtEpochMs: Long
)
