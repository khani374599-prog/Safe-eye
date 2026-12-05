package com.example.service

import android.Manifest
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.example.BlockedAppActivity
import com.example.EyeSafetyApplication
import com.example.MainActivity
import com.example.R
import com.example.monitor.AlarmAudioManager
import com.example.monitor.DistanceZone
import com.example.monitor.EyeDistanceEstimator
import com.example.monitor.MonitorStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class EyeSafetyMonitorService : Service(), LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var alarmManager: AlarmAudioManager
    private var distanceEstimator: EyeDistanceEstimator? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null

    private var watchdogJob: Job? = null
    private var tooCloseStartMillis: Long? = null
    private var sirenStartedMillis: Long? = null
    private var lastViolationMinCm: Int = 99
    private var isCurrentlyInViolation = false
    private var lastSampleSavedMillis = 0L
    private var lastBlockLaunchMillis = 0L
    private var lastAutoLockTriggeredMillis = 0L
    private var parentUnlockCooldownUntilMillis = 0L
    private var isScreenInteractive = true

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    stopActiveViolationIfNeeded(logIfViolating = true)
                    distanceEstimator?.resetSmoothing()
                    runCatching { cameraProvider?.unbindAll() }
                    MonitorStateBus.update {
                        it.copy(
                            distanceCm = 0,
                            faceDetected = false,
                            isAlarmRinging = false,
                            autoLockCountdownSeconds = null,
                            zone = DistanceZone.INACTIVE
                        )
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenInteractive = true
                    if (MonitorStateBus.state.value.isServiceRunning && !isDeviceLocked()) {
                        rebindCameraWithPreview(MonitorStateBus.previewSurfaceProvider.value)
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    val app = application as EyeSafetyApplication
                    if (app.latestPreferences.isPendingParentalUnlock &&
                        System.currentTimeMillis() >= parentUnlockCooldownUntilMillis
                    ) {
                        val fgApp = MonitorStateBus.state.value.activeForegroundAppName
                        launchLockScreen(
                            reason = BlockedAppActivity.REASON_TOO_CLOSE_PARENTAL_LOCK,
                            blockedAppName = fgApp,
                            silent = app.latestPreferences.silentCloseWithoutSiren
                        )
                    }
                    if (MonitorStateBus.state.value.isServiceRunning) {
                        rebindCameraWithPreview(MonitorStateBus.previewSurfaceProvider.value)
                    }
                }
            }
        }
    }

    private fun isDeviceLocked(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isKeyguardLocked
    }

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        cameraExecutor = Executors.newSingleThreadExecutor()
        alarmManager = AlarmAudioManager(this)
        createNotificationChannels()

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, screenStateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        serviceScope.launch {
            MonitorStateBus.previewSurfaceProvider.collectLatest { provider ->
                if (isScreenInteractive) {
                    rebindCameraWithPreview(provider)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoringAndSelf()
                return START_NOT_STICKY
            }
            ACTION_RESET_BREAK -> {
                serviceScope.launch {
                    val app = application as EyeSafetyApplication
                    val intervalMin = app.repository.preferences.getSnapshot().breakIntervalMinutes
                    MonitorStateBus.update {
                        it.copy(
                            breakSecondsRemaining = intervalMin * 60,
                            isBreakDue = false
                        )
                    }
                }
                return START_STICKY
            }
            ACTION_PARENTAL_UNLOCKED -> {
                parentUnlockCooldownUntilMillis = System.currentTimeMillis() + 6_000L
                tooCloseStartMillis = null
                sirenStartedMillis = null
                isCurrentlyInViolation = false
                lastViolationMinCm = 99
                alarmManager.stopAlarm()
                distanceEstimator?.resetSmoothing()
                MonitorStateBus.update {
                    it.copy(
                        isAlarmRinging = false,
                        autoLockCountdownSeconds = null
                    )
                }
                return START_STICKY
            }
            else -> {
                startForegroundSafe()
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
                startCameraMonitoring()
                startWatchdogLoop()
                return START_STICKY
            }
        }
    }

    private fun startForegroundSafe() {
        val notification = buildOngoingNotification("Eye Shield active across all apps")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, ONGOING_NOTIFICATION_ID, notification, type)
        }.onFailure {
            runCatching { startForeground(ONGOING_NOTIFICATION_ID, notification) }
        }
    }

    private fun startCameraMonitoring() {
        val hasCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasCamera) {
            MonitorStateBus.update {
                it.copy(
                    isServiceRunning = true,
                    zone = DistanceZone.INACTIVE,
                    cameraUnavailableReason = "Camera permission required for live distance detection"
                )
            }
            return
        }

        val app = application as EyeSafetyApplication
        if (distanceEstimator == null) {
            distanceEstimator = EyeDistanceEstimator(
                context = this,
                childIpdMmProvider = { app.latestPreferences.childIpdMm }
            ) { result ->
                handleDistanceMeasurement(result.faceDetected, result.distanceCm)
            }
        }

        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            runCatching {
                cameraProvider = providerFuture.get()
                if (isScreenInteractive) {
                    rebindCameraWithPreview(MonitorStateBus.previewSurfaceProvider.value)
                }
            }.onFailure { err ->
                MonitorStateBus.update {
                    it.copy(
                        isServiceRunning = true,
                        cameraUnavailableReason = err.localizedMessage ?: "Front camera unavailable"
                    )
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun rebindCameraWithPreview(surfaceProvider: Preview.SurfaceProvider?) {
        if (!isScreenInteractive) return
        val provider = cameraProvider ?: return
        val estimator = distanceEstimator ?: return
        val hasCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasCamera) return

        runCatching {
            provider.unbindAll()
            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor, estimator)
                }
            imageAnalysis = analysis

            if (surfaceProvider != null) {
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = surfaceProvider
                }
                provider.bindToLifecycle(this, selector, preview, analysis)
            } else {
                provider.bindToLifecycle(this, selector, analysis)
            }

            MonitorStateBus.update {
                it.copy(
                    isServiceRunning = true,
                    cameraUnavailableReason = null
                )
            }
        }.onFailure { err ->
            MonitorStateBus.update {
                it.copy(
                    isServiceRunning = true,
                    cameraUnavailableReason = err.localizedMessage ?: "Unable to bind front camera"
                )
            }
        }
    }

    private fun handleDistanceMeasurement(faceDetected: Boolean, distanceCm: Int) {
        if (!isScreenInteractive || isDeviceLocked()) return
        val app = application as EyeSafetyApplication
        val prefs = app.latestPreferences

        if (!faceDetected || distanceCm <= 0) {
            stopActiveViolationIfNeeded(logIfViolating = true)
            MonitorStateBus.update {
                it.copy(
                    isServiceRunning = true,
                    faceDetected = false,
                    distanceCm = 0,
                    zone = DistanceZone.NO_FACE,
                    isAlarmRinging = false,
                    autoLockCountdownSeconds = null
                )
            }
            return
        }

        val now = System.currentTimeMillis()
        if (now < parentUnlockCooldownUntilMillis) {
            stopActiveViolationIfNeeded(logIfViolating = false)
            val safeZone = when {
                distanceCm < prefs.minSafeDistanceCm -> DistanceZone.TOO_CLOSE
                distanceCm < prefs.minSafeDistanceCm + 7 -> DistanceZone.CAUTION
                else -> DistanceZone.SAFE
            }
            MonitorStateBus.update {
                it.copy(
                    isServiceRunning = true,
                    faceDetected = true,
                    distanceCm = distanceCm,
                    zone = safeZone,
                    isAlarmRinging = false,
                    autoLockCountdownSeconds = null
                )
            }
            return
        }

        if (now - lastSampleSavedMillis >= 8_000L) {
            lastSampleSavedMillis = now
            serviceScope.launch(Dispatchers.IO) {
                app.repository.preferences.recordDistanceSample(distanceCm)
            }
        }

        val minSafe = prefs.minSafeDistanceCm
        val zone = when {
            distanceCm < minSafe -> DistanceZone.TOO_CLOSE
            distanceCm < minSafe + 7 -> DistanceZone.CAUTION
            else -> DistanceZone.SAFE
        }

        if (zone == DistanceZone.TOO_CLOSE) {
            val start = tooCloseStartMillis ?: now.also { tooCloseStartMillis = it }
            if (distanceCm < lastViolationMinCm) {
                lastViolationMinCm = distanceCm
            }
            val elapsedMs = now - start
            val graceMs = prefs.graceDelaySeconds * 1000L
            if (elapsedMs >= graceMs) {
                if (prefs.silentCloseWithoutSiren) {
                    if (now - lastAutoLockTriggeredMillis > 5_000L) {
                        lastAutoLockTriggeredMillis = now
                        triggerAutoClosePhone(distanceCm, silentMode = true)
                    }
                    return
                }

                if (!isCurrentlyInViolation) {
                    isCurrentlyInViolation = true
                    sirenStartedMillis = now
                    alarmManager.startAlarm(
                        soundEnabled = prefs.soundAlarmEnabled,
                        vibrationEnabled = prefs.vibrationEnabled,
                        volumePercent = prefs.alarmVolumePercent,
                        sirenMode = prefs.sirenModeEnabled
                    )
                    postTooCloseAlertNotification(distanceCm, minSafe, countdownSec = null)
                }

                var countdownSec: Int? = null
                if (prefs.autoLockOnTooClose) {
                    val sirenElapsedMs = now - (sirenStartedMillis ?: now)
                    val lockAfterMs = prefs.autoLockDelaySeconds * 1000L
                    val remainingMs = (lockAfterMs - sirenElapsedMs).coerceAtLeast(0L)
                    countdownSec = ((remainingMs + 999L) / 1000L).toInt()
                    postTooCloseAlertNotification(distanceCm, minSafe, countdownSec = countdownSec)

                    if (sirenElapsedMs >= lockAfterMs && now - lastAutoLockTriggeredMillis > 5_000L) {
                        lastAutoLockTriggeredMillis = now
                        triggerAutoClosePhone(distanceCm, silentMode = false)
                        return
                    }
                }

                MonitorStateBus.update {
                    it.copy(
                        isServiceRunning = true,
                        faceDetected = true,
                        distanceCm = distanceCm,
                        zone = DistanceZone.TOO_CLOSE,
                        isAlarmRinging = true,
                        autoLockCountdownSeconds = countdownSec
                    )
                }
                return
            }
        } else {
            stopActiveViolationIfNeeded(logIfViolating = true)
        }

        MonitorStateBus.update {
            it.copy(
                isServiceRunning = true,
                faceDetected = true,
                distanceCm = distanceCm,
                zone = zone,
                isAlarmRinging = isCurrentlyInViolation,
                autoLockCountdownSeconds = null
            )
        }
    }

    private fun triggerAutoClosePhone(currentDistanceCm: Int, silentMode: Boolean) {
        val start = tooCloseStartMillis
        val durationSec = if (start != null) {
            ((System.currentTimeMillis() - start) / 1000L).toInt().coerceAtLeast(1)
        } else {
            1
        }
        val minDist = lastViolationMinCm.coerceAtMost(currentDistanceCm).coerceIn(10, 60)

        tooCloseStartMillis = null
        sirenStartedMillis = null
        isCurrentlyInViolation = false
        lastViolationMinCm = 99
        alarmManager.stopAlarm()

        val app = application as EyeSafetyApplication
        val prefs = app.latestPreferences
        val fgApp = MonitorStateBus.state.value.activeForegroundAppName
        val lockedByAdmin = EyeSafetyDeviceAdminReceiver.lockScreenIfPermitted(this)
        val shouldRequireParentPin = prefs.requireParentPinAfterClose || !lockedByAdmin

        serviceScope.launch(Dispatchers.IO) {
            app.repository.logAlertEvent(
                minDistanceCm = minDist,
                durationSeconds = durationSec,
                foregroundAppName = fgApp,
                alertType = if (silentMode) "SILENT_AUTO_LOCK" else "AUTO_LOCK_CLOSE"
            )
            if (shouldRequireParentPin) {
                app.repository.preferences.setPendingParentalUnlock(true)
            }
        }

        MonitorStateBus.update {
            it.copy(
                isAlarmRinging = false,
                autoLockCountdownSeconds = null
            )
        }

        if (!lockedByAdmin) {
            launchLockScreen(
                reason = BlockedAppActivity.REASON_TOO_CLOSE_PARENTAL_LOCK,
                blockedAppName = fgApp,
                silent = silentMode
            )
        }
    }

    private fun stopActiveViolationIfNeeded(logIfViolating: Boolean) {
        val start = tooCloseStartMillis
        val wasViolating = isCurrentlyInViolation
        tooCloseStartMillis = null
        sirenStartedMillis = null
        isCurrentlyInViolation = false
        alarmManager.stopAlarm()

        if (logIfViolating && wasViolating && start != null) {
            val durationSec = ((System.currentTimeMillis() - start) / 1000L).toInt().coerceAtLeast(1)
            val minDist = lastViolationMinCm.coerceIn(10, 60)
            lastViolationMinCm = 99
            val app = application as EyeSafetyApplication
            val fgApp = MonitorStateBus.state.value.activeForegroundAppName
            serviceScope.launch(Dispatchers.IO) {
                app.repository.logAlertEvent(
                    minDistanceCm = minDist,
                    durationSeconds = durationSec,
                    foregroundAppName = fgApp,
                    alertType = "TOO_CLOSE"
                )
            }
        } else {
            lastViolationMinCm = 99
        }
    }

    private fun startWatchdogLoop() {
        if (watchdogJob?.isActive == true) return
        watchdogJob = serviceScope.launch {
            val app = application as EyeSafetyApplication
            val initBreakSec = app.repository.preferences.getSnapshot().breakIntervalMinutes * 60
            MonitorStateBus.update {
                it.copy(
                    isServiceRunning = true,
                    breakSecondsRemaining = initBreakSec
                )
            }

            while (isActive) {
                delay(1000L)
                if (!isScreenInteractive || isDeviceLocked()) continue
                val prefs = app.repository.preferences.getSnapshot()

                // 1. Break 20-20-20 countdown
                val currentBreakSec = MonitorStateBus.state.value.breakSecondsRemaining
                val nextBreakSec = (currentBreakSec - 1).coerceAtLeast(0)
                if (nextBreakSec == 0 && !MonitorStateBus.state.value.isBreakDue) {
                    postEyeBreakNotification()
                    MonitorStateBus.update {
                        it.copy(breakSecondsRemaining = 0, isBreakDue = true)
                    }
                } else if (!MonitorStateBus.state.value.isBreakDue) {
                    MonitorStateBus.update {
                        it.copy(breakSecondsRemaining = nextBreakSec)
                    }
                }

                // 2. App blocking & Screen Time / Bedtime enforcement via UsageStatsManager
                val now = System.currentTimeMillis()
                val tempUnlocked = now < prefs.temporaryUnlockUntilMillis
                val usageRepo = app.repository.usageRepository

                if (usageRepo.hasUsageStatsPermission()) {
                    val fgPkg = usageRepo.getCurrentForegroundPackage()
                    if (!fgPkg.isNullOrBlank()) {
                        val fgLabel = usageRepo.resolveAppName(fgPkg)
                        MonitorStateBus.update { it.copy(activeForegroundAppName = fgLabel) }

                        if (prefs.isPendingParentalUnlock &&
                            fgPkg != packageName &&
                            fgPkg != "com.android.systemui" &&
                            now - lastBlockLaunchMillis > 2500L
                        ) {
                            lastBlockLaunchMillis = now
                            launchLockScreen(
                                reason = BlockedAppActivity.REASON_TOO_CLOSE_PARENTAL_LOCK,
                                blockedAppName = fgLabel,
                                silent = prefs.silentCloseWithoutSiren
                            )
                        } else if (!tempUnlocked && fgPkg != packageName && fgPkg != "com.android.systemui") {
                            val blockedSet = app.repository.getBlockedPackageSet()
                            val todayScreenMin = usageRepo.getTodayTotalScreenMinutes()
                            val limitReached = prefs.dailyScreenLimitMinutes > 0 && todayScreenMin >= prefs.dailyScreenLimitMinutes
                            val bedtimeActive = isWithinBedtime(
                                prefs.bedtimeEnabled,
                                prefs.bedtimeStartHour,
                                prefs.bedtimeStartMinute,
                                prefs.bedtimeEndHour,
                                prefs.bedtimeEndMinute
                            )

                            val lockReason = when {
                                fgPkg in blockedSet -> BlockedAppActivity.REASON_BLOCKED_APP
                                bedtimeActive -> BlockedAppActivity.REASON_BEDTIME
                                limitReached -> BlockedAppActivity.REASON_DAILY_LIMIT
                                else -> null
                            }

                            if (lockReason != null && now - lastBlockLaunchMillis > 3500L) {
                                lastBlockLaunchMillis = now
                                launchLockScreen(lockReason, fgLabel)
                            }
                        }
                    }
                } else if (prefs.isPendingParentalUnlock && now - lastBlockLaunchMillis > 3500L) {
                    lastBlockLaunchMillis = now
                    launchLockScreen(
                        reason = BlockedAppActivity.REASON_TOO_CLOSE_PARENTAL_LOCK,
                        blockedAppName = MonitorStateBus.state.value.activeForegroundAppName,
                        silent = prefs.silentCloseWithoutSiren
                    )
                }
            }
        }
    }

    private fun launchLockScreen(reason: String, blockedAppName: String, silent: Boolean = false) {
        val lockIntent = Intent(this, BlockedAppActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(BlockedAppActivity.EXTRA_REASON, reason)
            putExtra(BlockedAppActivity.EXTRA_APP_NAME, blockedAppName)
        }
        runCatching { startActivity(lockIntent) }

        val pendingIntent = PendingIntent.getActivity(
            this,
            102,
            lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isTooCloseReason = reason == BlockedAppActivity.REASON_TOO_CLOSE ||
            reason == BlockedAppActivity.REASON_TOO_CLOSE_PARENTAL_LOCK
        val contentTitle = if (isTooCloseReason) {
            getString(R.string.too_close_locked_title)
        } else {
            getString(R.string.blocked_app_title)
        }
        val contentText = if (reason == BlockedAppActivity.REASON_TOO_CLOSE_PARENTAL_LOCK) {
            getString(R.string.too_close_parental_unlock_only)
        } else if (reason == BlockedAppActivity.REASON_TOO_CLOSE) {
            "Phone was held too close! Move back to safe distance."
        } else {
            "$blockedAppName is restricted by Parental Controls"
        }
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSilent(silent)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(LOCK_NOTIFICATION_ID, notification)
    }

    private fun isWithinBedtime(
        enabled: Boolean,
        startHour: Int,
        startMin: Int,
        endHour: Int,
        endMin: Int
    ): Boolean {
        if (!enabled) return false
        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startTotal = startHour * 60 + startMin
        val endTotal = endHour * 60 + endMin
        return if (startTotal <= endTotal) {
            nowMinutes in startTotal until endTotal
        } else {
            nowMinutes >= startTotal || nowMinutes < endTotal
        }
    }

    private fun postTooCloseAlertNotification(distanceCm: Int, minSafeCm: Int, countdownSec: Int?) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 100, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val message = if (countdownSec != null) {
            "Screen is ~$distanceCm cm away (need $minSafeCm cm). Closing phone in ${countdownSec}s!"
        } else {
            "Screen is ~$distanceCm cm away. Keep at least $minSafeCm cm!"
        }
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.too_close_child_title))
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSilent(true)
            .setOnlyAlertOnce(countdownSec != null)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(ALERT_NOTIFICATION_ID, notification)
    }

    private fun postEyeBreakNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            this, 101, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.eye_break_title))
            .setContentText(getString(R.string.eye_break_subtitle))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(BREAK_NOTIFICATION_ID, notification)
    }

    private fun buildOngoingNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, ONGOING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ongoingChannel = NotificationChannel(
                ONGOING_CHANNEL_ID,
                "Eye Shield Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active status of Kids Eye Safety monitoring across all apps"
            }
            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Eye Distance & Break Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Siren alerts when phone is too close or 20-20-20 break is due"
            }
            nm.createNotificationChannel(ongoingChannel)
            nm.createNotificationChannel(alertChannel)
        }
    }

    private fun stopMonitoringAndSelf() {
        stopActiveViolationIfNeeded(logIfViolating = true)
        watchdogJob?.cancel()
        runCatching { cameraProvider?.unbindAll() }
        distanceEstimator?.close()
        distanceEstimator = null
        MonitorStateBus.update {
            it.copy(
                isServiceRunning = false,
                distanceCm = 0,
                zone = DistanceZone.INACTIVE,
                faceDetected = false,
                isAlarmRinging = false,
                autoLockCountdownSeconds = null
            )
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenStateReceiver) }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        stopActiveViolationIfNeeded(logIfViolating = false)
        watchdogJob?.cancel()
        serviceScope.cancel()
        runCatching { cameraProvider?.unbindAll() }
        distanceEstimator?.close()
        cameraExecutor.shutdown()
        MonitorStateBus.update {
            it.copy(
                isServiceRunning = false,
                zone = DistanceZone.INACTIVE,
                isAlarmRinging = false,
                autoLockCountdownSeconds = null
            )
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.action.START_EYE_SHIELD"
        const val ACTION_STOP = "com.example.action.STOP_EYE_SHIELD"
        const val ACTION_RESET_BREAK = "com.example.action.RESET_BREAK_TIMER"
        const val ACTION_PARENTAL_UNLOCKED = "com.example.action.PARENTAL_UNLOCKED"

        private const val ONGOING_CHANNEL_ID = "eye_safety_monitor_channel"
        private const val ALERT_CHANNEL_ID = "eye_safety_alert_channel"
        private const val ONGOING_NOTIFICATION_ID = 4101
        private const val ALERT_NOTIFICATION_ID = 4102
        private const val BREAK_NOTIFICATION_ID = 4103
        private const val LOCK_NOTIFICATION_ID = 4104

        fun start(context: Context) {
            val intent = Intent(context, EyeSafetyMonitorService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, EyeSafetyMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun resetBreakTimer(context: Context) {
            val intent = Intent(context, EyeSafetyMonitorService::class.java).apply {
                action = ACTION_RESET_BREAK
            }
            context.startService(intent)
        }

        fun notifyParentalUnlocked(context: Context) {
            val intent = Intent(context, EyeSafetyMonitorService::class.java).apply {
                action = ACTION_PARENTAL_UNLOCKED
            }
            runCatching { context.startService(intent) }
        }
    }
}
