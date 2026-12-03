package com.example.data.repository

import com.example.data.local.BlockedAppEntity
import com.example.data.local.DailyScreenSummary
import com.example.data.local.EyeAlertEvent
import com.example.data.local.EyeSafetyDao
import com.example.data.preferences.SafetyPreferences
import com.example.data.preferences.SafetyPreferencesRepository
import com.example.data.usage.AppUsageStatItem
import com.example.data.usage.DeviceUsageRepository
import com.example.data.usage.InstalledAppInfo
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class EyeSafetyRepository(
    private val dao: EyeSafetyDao,
    val preferences: SafetyPreferencesRepository,
    val usageRepository: DeviceUsageRepository
) {
    val preferencesFlow: Flow<SafetyPreferences> = preferences.preferencesFlow
    val recentAlertsFlow: Flow<List<EyeAlertEvent>> = dao.observeRecentAlerts()
    val blockedAppsFlow: Flow<List<BlockedAppEntity>> = dao.observeBlockedApps()
    val weeklySummariesFlow: Flow<List<DailyScreenSummary>> = dao.observeWeeklySummaries()

    fun observeTodayCloseAlertCount(): Flow<Int> = dao.observeCloseAlertCountSince(startOfTodayMillis())

    suspend fun logAlertEvent(
        minDistanceCm: Int,
        durationSeconds: Int,
        foregroundAppName: String,
        alertType: String = "TOO_CLOSE"
    ) {
        dao.insertAlert(
            EyeAlertEvent(
                timestampMillis = System.currentTimeMillis(),
                minDistanceCm = minDistanceCm,
                durationSeconds = durationSeconds,
                foregroundAppName = foregroundAppName,
                alertType = alertType
            )
        )
        refreshTodaySummary()
    }

    suspend fun clearAllAlerts() {
        dao.clearAllAlerts()
        refreshTodaySummary()
    }

    suspend fun setAppBlocked(packageName: String, appName: String, blocked: Boolean) {
        if (blocked) {
            dao.upsertBlockedApp(
                BlockedAppEntity(
                    packageName = packageName,
                    appName = appName,
                    isBlocked = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        } else {
            dao.removeBlockedApp(packageName)
        }
    }

    suspend fun getBlockedPackageSet(): Set<String> = dao.getBlockedPackageNamesSnapshot().toSet()

    suspend fun getLaunchableApps(): List<InstalledAppInfo> = usageRepository.getLaunchableApps()

    suspend fun getTodayAppUsageStats(): List<AppUsageStatItem> = usageRepository.getTodayAppUsageStats()

    suspend fun incrementCompletedBreaks() {
        val dateKey = todayDateKey()
        val existing = dao.getDailySummary(dateKey)
        val prefs = preferences.getSnapshot()
        val screenMins = usageRepository.getTodayTotalScreenMinutes()
        val updated = (existing ?: DailyScreenSummary(
            dateKey = dateKey,
            totalScreenMinutes = screenMins,
            alertCount = 0,
            avgDistanceCm = prefs.averageViewingDistanceCm,
            eyeSafetyScore = 95,
            breaksCompleted = 0
        )).copy(
            breaksCompleted = (existing?.breaksCompleted ?: 0) + 1
        )
        dao.upsertDailySummary(updated)
    }

    suspend fun refreshTodaySummary(todayAlertsCountOverride: Int? = null) {
        val dateKey = todayDateKey()
        val existing = dao.getDailySummary(dateKey)
        val prefs = preferences.getSnapshot()
        val screenMins = usageRepository.getTodayTotalScreenMinutes()
        val alertsCount = todayAlertsCountOverride ?: (existing?.alertCount ?: 0)
        val avgDist = prefs.averageViewingDistanceCm
        val score = computeEyeSafetyScore(
            alertCount = alertsCount,
            screenMinutes = screenMins,
            dailyLimitMinutes = prefs.dailyScreenLimitMinutes,
            avgDistanceCm = avgDist,
            minSafeDistanceCm = prefs.minSafeDistanceCm
        )
        dao.upsertDailySummary(
            DailyScreenSummary(
                dateKey = dateKey,
                totalScreenMinutes = screenMins,
                alertCount = alertsCount,
                avgDistanceCm = avgDist,
                eyeSafetyScore = score,
                breaksCompleted = existing?.breaksCompleted ?: 0
            )
        )
    }

    fun computeEyeSafetyScore(
        alertCount: Int,
        screenMinutes: Int,
        dailyLimitMinutes: Int,
        avgDistanceCm: Int,
        minSafeDistanceCm: Int
    ): Int = Companion.computeEyeSafetyScore(
        alertCount = alertCount,
        screenMinutes = screenMinutes,
        dailyLimitMinutes = dailyLimitMinutes,
        avgDistanceCm = avgDistanceCm,
        minSafeDistanceCm = minSafeDistanceCm
    )

    companion object {
        fun computeEyeSafetyScore(
            alertCount: Int,
            screenMinutes: Int,
            dailyLimitMinutes: Int,
            avgDistanceCm: Int,
            minSafeDistanceCm: Int
        ): Int {
            var score = 100
            score -= (alertCount * 4).coerceAtMost(40)
            if (avgDistanceCm < minSafeDistanceCm) {
                score -= ((minSafeDistanceCm - avgDistanceCm) * 2).coerceAtMost(25)
            }
            if (dailyLimitMinutes > 0 && screenMinutes > dailyLimitMinutes) {
                val overMinutes = screenMinutes - dailyLimitMinutes
                score -= (overMinutes / 5).coerceAtMost(25)
            }
            return score.coerceIn(15, 100)
        }

        fun startOfTodayMillis(): Long {
            return Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        fun todayDateKey(): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        }
    }
}
