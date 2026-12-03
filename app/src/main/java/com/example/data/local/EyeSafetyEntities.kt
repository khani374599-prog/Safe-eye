package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "eye_alert_events")
data class EyeAlertEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val minDistanceCm: Int,
    val durationSeconds: Int,
    val foregroundAppName: String = "Device Screen",
    val alertType: String = "TOO_CLOSE" // TOO_CLOSE, DAILY_LIMIT, BREAK_REMINDER
)

@Entity(tableName = "blocked_apps")
data class BlockedAppEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val isBlocked: Boolean = true,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_screen_summaries")
data class DailyScreenSummary(
    @PrimaryKey val dateKey: String, // yyyy-MM-dd
    val totalScreenMinutes: Int,
    val alertCount: Int,
    val avgDistanceCm: Int,
    val eyeSafetyScore: Int,
    val breaksCompleted: Int = 0
)
