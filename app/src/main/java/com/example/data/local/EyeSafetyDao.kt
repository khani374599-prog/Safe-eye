package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EyeSafetyDao {

    @Query("SELECT * FROM eye_alert_events ORDER BY timestampMillis DESC LIMIT 100")
    fun observeRecentAlerts(): Flow<List<EyeAlertEvent>>

    @Query("SELECT * FROM eye_alert_events WHERE timestampMillis >= :sinceMillis ORDER BY timestampMillis DESC")
    fun observeAlertsSince(sinceMillis: Long): Flow<List<EyeAlertEvent>>

    @Query("SELECT COUNT(*) FROM eye_alert_events WHERE timestampMillis >= :sinceMillis AND alertType = 'TOO_CLOSE'")
    fun observeCloseAlertCountSince(sinceMillis: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(event: EyeAlertEvent): Long

    @Query("DELETE FROM eye_alert_events")
    suspend fun clearAllAlerts()

    @Query("SELECT * FROM blocked_apps WHERE isBlocked = 1 ORDER BY appName ASC")
    fun observeBlockedApps(): Flow<List<BlockedAppEntity>>

    @Query("SELECT packageName FROM blocked_apps WHERE isBlocked = 1")
    suspend fun getBlockedPackageNamesSnapshot(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedApp(app: BlockedAppEntity)

    @Query("DELETE FROM blocked_apps WHERE packageName = :packageName")
    suspend fun removeBlockedApp(packageName: String)

    @Query("SELECT * FROM daily_screen_summaries ORDER BY dateKey DESC LIMIT 7")
    fun observeWeeklySummaries(): Flow<List<DailyScreenSummary>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailySummary(summary: DailyScreenSummary)

    @Query("SELECT * FROM daily_screen_summaries WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getDailySummary(dateKey: String): DailyScreenSummary?
}
