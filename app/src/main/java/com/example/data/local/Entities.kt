package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stations")
data class StationEntity(
    @PrimaryKey val telecode: String,
    val name: String,
    val pinyin: String,
    val initials: String,
    val city: String,
    val saleOpenTime: String,
    val isHot: Boolean,
)

@Entity(tableName = "passengers")
data class PassengerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val idTypeCode: String,
    val idTypeName: String,
    val idNo: String,
    val mobileNo: String,
    val passengerType: String,
    val passengerTypeName: String,
    val allEncStr: String,
    val isDefaultSelected: Boolean,
    val isFrom12306: Boolean,
)

@Entity(tableName = "monitor_tasks")
data class MonitorTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromStationName: String,
    val fromStationCode: String,
    val toStationName: String,
    val toStationCode: String,
    val trainDate: String,
    val targetTrainCodesCsv: String,
    val targetSeatCodesCsv: String,
    val passengerIdsCsv: String,
    val passengerNamesCsv: String,
    val intervalSeconds: Int,
    val autoSubmit: Boolean,
    val releaseTimeMillis: Long,
    val isActive: Boolean,
    val status: String,
    val attemptCount: Int,
    val lastCheckTime: Long,
    val lastLatencyMs: Long,
    val lastMatchedInfo: String,
    val createdAt: Long,
)

@Entity(tableName = "monitor_logs")
data class MonitorLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val timestamp: Long,
    val level: String,
    val message: String,
    val latencyMs: Long,
)

@Entity(tableName = "booking_step_logs")
data class BookingStepLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trainCode: String,
    val routeSummary: String,
    val timestamp: Long,
    val stepName: String,
    val succeeded: Boolean,
    val detail: String,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val routeKey: String,
    val fromName: String,
    val fromCode: String,
    val toName: String,
    val toCode: String,
    val timestamp: Long,
)
