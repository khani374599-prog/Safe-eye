package com.example.ui.viewmodel

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.EyeSafetyApplication
import com.example.data.local.BlockedAppEntity
import com.example.data.local.DailyScreenSummary
import com.example.data.local.EyeAlertEvent
import com.example.data.preferences.SafetyPreferences
import com.example.data.repository.EyeSafetyRepository
import com.example.data.usage.AppUsageStatItem
import com.example.data.usage.InstalledAppInfo
import com.example.monitor.LiveMonitorState
import com.example.monitor.MonitorStateBus
import com.example.service.EyeSafetyMonitorService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PermissionSnapshot(
    val cameraGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val usageAccessGranted: Boolean = false,
    val deviceAdminGranted: Boolean = false
)

data class MainUiState(
    val preferences: SafetyPreferences = SafetyPreferences(),
    val monitorState: LiveMonitorState = LiveMonitorState(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val todayAlertsCount: Int = 0,
    val recentAlerts: List<EyeAlertEvent> = emptyList(),
    val blockedApps: List<BlockedAppEntity> = emptyList(),
    val weeklySummaries: List<DailyScreenSummary> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val todayAppUsage: List<AppUsageStatItem> = emptyList(),
    val todayTotalScreenMinutes: Int = 0,
    val todayEyeSafetyScore: Int = 96,
    val isLoadingApps: Boolean = false,
    val appSearchQuery: String = "",
    val statusMessage: String? = null
)

class MainViewModel(
    application: Application,
    private val repository: EyeSafetyRepository
) : AndroidViewModel(application) {

    private val _permissions = MutableStateFlow(readPermissions())
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _todayAppUsage = MutableStateFlow<List<AppUsageStatItem>>(emptyList())
    private val _todayTotalMinutes = MutableStateFlow(0)
    private val _isLoadingApps = MutableStateFlow(false)
    private val _searchQuery = MutableStateFlow("")
    private val _statusMessage = MutableStateFlow<String?>(null)

    private val dynamicExtrasFlow = combine(
        _permissions,
        _installedApps,
        _todayAppUsage,
        _todayTotalMinutes,
        _isLoadingApps
    ) { perms, apps, usage, totalMins, loading ->
        DynamicExtras(perms, apps, usage, totalMins, loading)
    }

    val uiState: StateFlow<MainUiState> = combine(
        repository.preferencesFlow,
        MonitorStateBus.state,
        repository.observeTodayCloseAlertCount(),
        repository.recentAlertsFlow,
        repository.blockedAppsFlow,
        repository.weeklySummariesFlow,
        dynamicExtrasFlow,
        _searchQuery,
        _statusMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val prefs = values[0] as SafetyPreferences
        val monitor = values[1] as LiveMonitorState
        val todayAlerts = values[2] as Int
        @Suppress("UNCHECKED_CAST")
        val alerts = values[3] as List<EyeAlertEvent>
        @Suppress("UNCHECKED_CAST")
        val blocked = values[4] as List<BlockedAppEntity>
        @Suppress("UNCHECKED_CAST")
        val weekly = values[5] as List<DailyScreenSummary>
        val extras = values[6] as DynamicExtras
        val query = values[7] as String
        val statusMsg = values[8] as String?

        val score = repository.computeEyeSafetyScore(
            alertCount = todayAlerts,
            screenMinutes = extras.todayTotalMinutes,
            dailyLimitMinutes = prefs.dailyScreenLimitMinutes,
            avgDistanceCm = prefs.averageViewingDistanceCm,
            minSafeDistanceCm = prefs.minSafeDistanceCm
        )

        MainUiState(
            preferences = prefs,
            monitorState = monitor,
            permissions = extras.permissions,
            todayAlertsCount = todayAlerts,
            recentAlerts = alerts,
            blockedApps = blocked,
            weeklySummaries = weekly,
            installedApps = extras.installedApps,
            todayAppUsage = extras.todayAppUsage,
            todayTotalScreenMinutes = extras.todayTotalMinutes,
            todayEyeSafetyScore = score,
            isLoadingApps = extras.isLoadingApps,
            appSearchQuery = query,
            statusMessage = statusMsg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = MainUiState()
    )

    init {
        refreshPermissionsAndUsage()
        loadInstalledApps()
    }

    fun refreshPermissionsAndUsage() {
        val perms = readPermissions()
        _permissions.value = perms
        viewModelScope.launch {
            if (perms.usageAccessGranted) {
                _todayAppUsage.value = repository.getTodayAppUsageStats()
                _todayTotalMinutes.value = repository.usageRepository.getTodayTotalScreenMinutes()
            } else {
                _todayAppUsage.value = emptyList()
                _todayTotalMinutes.value = 0
            }
            repository.refreshTodaySummary()
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            _isLoadingApps.value = true
            _installedApps.value = repository.getLaunchableApps()
            _isLoadingApps.value = false
        }
    }

    private fun readPermissions(): PermissionSnapshot {
        val ctx = getApplication<Application>()
        val cameraGranted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val usageAccessGranted = repository.usageRepository.hasUsageStatsPermission()
        val deviceAdminGranted = com.example.service.EyeSafetyDeviceAdminReceiver.isAdminActive(ctx)
        return PermissionSnapshot(
            cameraGranted = cameraGranted,
            notificationsGranted = notificationsGranted,
            usageAccessGranted = usageAccessGranted,
            deviceAdminGranted = deviceAdminGranted
        )
    }

    fun toggleEyeShield(start: Boolean) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repository.preferences.setMonitoringEnabled(start)
            if (start) {
                EyeSafetyMonitorService.start(ctx)
            } else {
                EyeSafetyMonitorService.stop(ctx)
            }
        }
    }

    fun completeOnboarding(childName: String, pin: String, question: String, answer: String) {
        viewModelScope.launch {
            repository.preferences.setPinAndRecovery(pin, question, answer)
            repository.preferences.completeOnboarding(childName)
        }
    }

    suspend fun verifyParentPin(pin: String): Boolean = repository.preferences.verifyPin(pin)

    suspend fun verifySecurityAnswer(answer: String): Boolean =
        repository.preferences.verifySecurityAnswer(answer)

    fun updatePin(newPin: String, question: String, answer: String) {
        viewModelScope.launch {
            repository.preferences.setPinAndRecovery(newPin, question, answer)
            _statusMessage.value = "Parent PIN updated"
        }
    }

    fun resetPinAfterRecovery(newPin: String) {
        viewModelScope.launch {
            repository.preferences.updatePinOnly(newPin)
            _statusMessage.value = "Parent PIN reset successfully"
        }
    }

    fun setChildModeLocked(locked: Boolean) {
        viewModelScope.launch {
            repository.preferences.setChildModeLocked(locked)
        }
    }

    fun setMinSafeDistanceCm(cm: Int) {
        viewModelScope.launch {
            repository.preferences.setMinSafeDistanceCm(cm)
        }
    }

    fun setGraceDelaySeconds(seconds: Int) {
        viewModelScope.launch {
            repository.preferences.setGraceDelaySeconds(seconds)
        }
    }

    fun setSoundAlarmEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setSoundAlarmEnabled(enabled)
        }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setVibrationEnabled(enabled)
        }
    }

    fun setAlarmVolumePercent(percent: Int) {
        viewModelScope.launch {
            repository.preferences.setAlarmVolumePercent(percent)
        }
    }

    fun setShowCameraPreview(show: Boolean) {
        viewModelScope.launch {
            repository.preferences.setShowCameraPreview(show)
        }
    }

    fun setChildIpdMm(ipdMm: Float) {
        viewModelScope.launch {
            repository.preferences.setChildIpdMm(ipdMm)
        }
    }

    fun setSirenModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setSirenModeEnabled(enabled)
        }
    }

    fun setAutoLockOnTooClose(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setAutoLockOnTooClose(enabled)
            if (!enabled) {
                repository.preferences.setSilentCloseWithoutSiren(false)
            }
        }
    }

    fun setSilentCloseWithoutSiren(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setSilentCloseWithoutSiren(enabled)
        }
    }

    fun setRequireParentPinAfterClose(required: Boolean) {
        viewModelScope.launch {
            repository.preferences.setRequireParentPinAfterClose(required)
        }
    }

    fun selectTooCloseMode(autoLock: Boolean, silentOnly: Boolean) {
        viewModelScope.launch {
            repository.preferences.setAutoLockOnTooClose(autoLock || silentOnly)
            repository.preferences.setSilentCloseWithoutSiren(silentOnly)
        }
    }

    fun clearPendingParentalUnlock() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repository.preferences.setPendingParentalUnlock(false)
            EyeSafetyMonitorService.notifyParentalUnlocked(ctx)
        }
    }

    fun setAutoLockDelaySeconds(seconds: Int) {
        viewModelScope.launch {
            repository.preferences.setAutoLockDelaySeconds(seconds)
        }
    }

    fun playTestSiren() {
        val ctx = getApplication<Application>()
        val prefs = uiState.value.preferences
        com.example.monitor.AlarmAudioManager(ctx).playTestSiren(
            volumePercent = prefs.alarmVolumePercent,
            vibrationEnabled = prefs.vibrationEnabled
        )
    }

    fun setDailyScreenLimitMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.preferences.setDailyScreenLimitMinutes(minutes)
            repository.refreshTodaySummary()
        }
    }

    fun setBreakIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.preferences.setBreakIntervalMinutes(minutes)
        }
    }

    fun setBedtimeSchedule(enabled: Boolean, startH: Int, startM: Int, endH: Int, endM: Int) {
        viewModelScope.launch {
            repository.preferences.setBedtimeSchedule(enabled, startH, startM, endH, endM)
        }
    }

    fun toggleAppBlocked(app: InstalledAppInfo, blocked: Boolean) {
        viewModelScope.launch {
            repository.setAppBlocked(app.packageName, app.appName, blocked)
        }
    }

    fun updateAppSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun completeEyeBreak() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repository.incrementCompletedBreaks()
            EyeSafetyMonitorService.resetBreakTimer(ctx)
            _statusMessage.value = "Eye break completed! Timer reset."
        }
    }

    fun clearAlertHistory() {
        viewModelScope.launch {
            repository.clearAllAlerts()
            _statusMessage.value = "Alert history cleared"
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private data class DynamicExtras(
        val permissions: PermissionSnapshot,
        val installedApps: List<InstalledAppInfo>,
        val todayAppUsage: List<AppUsageStatItem>,
        val todayTotalMinutes: Int,
        val isLoadingApps: Boolean
    )

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as EyeSafetyApplication
                MainViewModel(app, app.repository)
            }
        }
    }
}
