package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

private val Context.safetyDataStore: DataStore<Preferences> by preferencesDataStore(name = "kids_eye_safety_prefs")

data class SafetyPreferences(
    val onboardingCompleted: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val securityQuestion: String = "What is your child's favorite animal?",
    val isChildModeLocked: Boolean = false,
    val isMonitoringEnabled: Boolean = false,
    val minSafeDistanceCm: Int = 30,
    val graceDelaySeconds: Int = 2,
    val soundAlarmEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val alarmVolumePercent: Int = 85,
    val showCameraPreview: Boolean = false,
    val childIpdMm: Float = 56f,
    val sirenModeEnabled: Boolean = true,
    val autoLockOnTooClose: Boolean = false,
    val silentCloseWithoutSiren: Boolean = false,
    val requireParentPinAfterClose: Boolean = true,
    val isPendingParentalUnlock: Boolean = false,
    val autoLockDelaySeconds: Int = 4,
    val dailyScreenLimitMinutes: Int = 120,
    val breakIntervalMinutes: Int = 20,
    val bedtimeEnabled: Boolean = false,
    val bedtimeStartHour: Int = 21,
    val bedtimeStartMinute: Int = 0,
    val bedtimeEndHour: Int = 7,
    val bedtimeEndMinute: Int = 0,
    val temporaryUnlockUntilMillis: Long = 0L,
    val childProfileName: String = "Child",
    val avgDistanceSampleSumCm: Long = 0L,
    val avgDistanceSampleCount: Long = 0L
) {
    val averageViewingDistanceCm: Int
        get() = if (avgDistanceSampleCount > 0) (avgDistanceSampleSumCm / avgDistanceSampleCount).toInt() else 36
}

class SafetyPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val SECURITY_QUESTION = stringPreferencesKey("security_question")
        val SECURITY_ANSWER_HASH = stringPreferencesKey("security_answer_hash")
        val CHILD_MODE_LOCKED = booleanPreferencesKey("child_mode_locked")
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val MIN_SAFE_DISTANCE_CM = intPreferencesKey("min_safe_distance_cm")
        val GRACE_DELAY_SECONDS = intPreferencesKey("grace_delay_seconds")
        val SOUND_ALARM_ENABLED = booleanPreferencesKey("sound_alarm_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val ALARM_VOLUME_PERCENT = intPreferencesKey("alarm_volume_percent")
        val SHOW_CAMERA_PREVIEW = booleanPreferencesKey("show_camera_preview")
        val CHILD_IPD_MM = floatPreferencesKey("child_ipd_mm")
        val SIREN_MODE_ENABLED = booleanPreferencesKey("siren_mode_enabled")
        val AUTO_LOCK_ON_TOO_CLOSE = booleanPreferencesKey("auto_lock_on_too_close")
        val SILENT_CLOSE_WITHOUT_SIREN = booleanPreferencesKey("silent_close_without_siren")
        val REQUIRE_PARENT_PIN_AFTER_CLOSE = booleanPreferencesKey("require_parent_pin_after_close")
        val PENDING_PARENTAL_UNLOCK = booleanPreferencesKey("pending_parental_unlock")
        val AUTO_LOCK_DELAY_SECONDS = intPreferencesKey("auto_lock_delay_seconds")
        val DAILY_SCREEN_LIMIT_MIN = intPreferencesKey("daily_screen_limit_min")
        val BREAK_INTERVAL_MIN = intPreferencesKey("break_interval_min")
        val BEDTIME_ENABLED = booleanPreferencesKey("bedtime_enabled")
        val BEDTIME_START_HOUR = intPreferencesKey("bedtime_start_hour")
        val BEDTIME_START_MINUTE = intPreferencesKey("bedtime_start_minute")
        val BEDTIME_END_HOUR = intPreferencesKey("bedtime_end_hour")
        val BEDTIME_END_MINUTE = intPreferencesKey("bedtime_end_minute")
        val TEMP_UNLOCK_UNTIL = longPreferencesKey("temp_unlock_until")
        val CHILD_PROFILE_NAME = stringPreferencesKey("child_profile_name")
        val AVG_DIST_SUM = longPreferencesKey("avg_dist_sum")
        val AVG_DIST_COUNT = longPreferencesKey("avg_dist_count")
    }

    val preferencesFlow: Flow<SafetyPreferences> = context.safetyDataStore.data.map { prefs ->
        SafetyPreferences(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            hasPinConfigured = !prefs[Keys.PIN_HASH].isNullOrEmpty(),
            securityQuestion = prefs[Keys.SECURITY_QUESTION] ?: "What is your child's favorite animal?",
            isChildModeLocked = prefs[Keys.CHILD_MODE_LOCKED] ?: false,
            isMonitoringEnabled = prefs[Keys.MONITORING_ENABLED] ?: false,
            minSafeDistanceCm = prefs[Keys.MIN_SAFE_DISTANCE_CM] ?: 30,
            graceDelaySeconds = prefs[Keys.GRACE_DELAY_SECONDS] ?: 2,
            soundAlarmEnabled = prefs[Keys.SOUND_ALARM_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            alarmVolumePercent = prefs[Keys.ALARM_VOLUME_PERCENT] ?: 85,
            showCameraPreview = prefs[Keys.SHOW_CAMERA_PREVIEW] ?: false,
            childIpdMm = prefs[Keys.CHILD_IPD_MM] ?: 56f,
            sirenModeEnabled = prefs[Keys.SIREN_MODE_ENABLED] ?: true,
            autoLockOnTooClose = prefs[Keys.AUTO_LOCK_ON_TOO_CLOSE] ?: false,
            silentCloseWithoutSiren = prefs[Keys.SILENT_CLOSE_WITHOUT_SIREN] ?: false,
            requireParentPinAfterClose = prefs[Keys.REQUIRE_PARENT_PIN_AFTER_CLOSE] ?: true,
            isPendingParentalUnlock = prefs[Keys.PENDING_PARENTAL_UNLOCK] ?: false,
            autoLockDelaySeconds = prefs[Keys.AUTO_LOCK_DELAY_SECONDS] ?: 4,
            dailyScreenLimitMinutes = prefs[Keys.DAILY_SCREEN_LIMIT_MIN] ?: 120,
            breakIntervalMinutes = prefs[Keys.BREAK_INTERVAL_MIN] ?: 20,
            bedtimeEnabled = prefs[Keys.BEDTIME_ENABLED] ?: false,
            bedtimeStartHour = prefs[Keys.BEDTIME_START_HOUR] ?: 21,
            bedtimeStartMinute = prefs[Keys.BEDTIME_START_MINUTE] ?: 0,
            bedtimeEndHour = prefs[Keys.BEDTIME_END_HOUR] ?: 7,
            bedtimeEndMinute = prefs[Keys.BEDTIME_END_MINUTE] ?: 0,
            temporaryUnlockUntilMillis = prefs[Keys.TEMP_UNLOCK_UNTIL] ?: 0L,
            childProfileName = prefs[Keys.CHILD_PROFILE_NAME] ?: "Child",
            avgDistanceSampleSumCm = prefs[Keys.AVG_DIST_SUM] ?: 0L,
            avgDistanceSampleCount = prefs[Keys.AVG_DIST_COUNT] ?: 0L
        )
    }

    suspend fun getSnapshot(): SafetyPreferences = preferencesFlow.first()

    suspend fun setPinAndRecovery(pin: String, question: String, answer: String) {
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val salt = Base64.getEncoder().encodeToString(saltBytes)
        val pinHash = hashWithSalt(pin, salt)
        val answerHash = hashWithSalt(answer.trim().lowercase(), salt)

        context.safetyDataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = salt
            prefs[Keys.PIN_HASH] = pinHash
            prefs[Keys.SECURITY_QUESTION] = question.ifBlank { "What is your child's favorite animal?" }
            prefs[Keys.SECURITY_ANSWER_HASH] = answerHash
        }
    }

    suspend fun verifyPin(candidatePin: String): Boolean {
        val prefs = context.safetyDataStore.data.first()
        val storedHash = prefs[Keys.PIN_HASH] ?: return true
        val salt = prefs[Keys.PIN_SALT] ?: return false
        return hashWithSalt(candidatePin, salt) == storedHash
    }

    suspend fun verifySecurityAnswer(candidateAnswer: String): Boolean {
        val prefs = context.safetyDataStore.data.first()
        val storedHash = prefs[Keys.SECURITY_ANSWER_HASH] ?: return false
        val salt = prefs[Keys.PIN_SALT] ?: return false
        return hashWithSalt(candidateAnswer.trim().lowercase(), salt) == storedHash
    }

    suspend fun updatePinOnly(newPin: String) {
        val prefs = context.safetyDataStore.data.first()
        val existingSalt = prefs[Keys.PIN_SALT]
        val salt = if (!existingSalt.isNullOrEmpty()) {
            existingSalt
        } else {
            ByteArray(16).also { SecureRandom().nextBytes(it) }.let {
                Base64.getEncoder().encodeToString(it)
            }
        }
        val pinHash = hashWithSalt(newPin, salt)
        context.safetyDataStore.edit {
            it[Keys.PIN_SALT] = salt
            it[Keys.PIN_HASH] = pinHash
        }
    }

    suspend fun completeOnboarding(childName: String) {
        context.safetyDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = true
            if (childName.isNotBlank()) {
                prefs[Keys.CHILD_PROFILE_NAME] = childName.trim()
            }
        }
    }

    suspend fun setChildModeLocked(locked: Boolean) {
        context.safetyDataStore.edit { it[Keys.CHILD_MODE_LOCKED] = locked }
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        context.safetyDataStore.edit { it[Keys.MONITORING_ENABLED] = enabled }
    }

    suspend fun setMinSafeDistanceCm(cm: Int) {
        context.safetyDataStore.edit { it[Keys.MIN_SAFE_DISTANCE_CM] = cm.coerceIn(22, 50) }
    }

    suspend fun setGraceDelaySeconds(seconds: Int) {
        context.safetyDataStore.edit { it[Keys.GRACE_DELAY_SECONDS] = seconds.coerceIn(1, 5) }
    }

    suspend fun setSoundAlarmEnabled(enabled: Boolean) {
        context.safetyDataStore.edit { it[Keys.SOUND_ALARM_ENABLED] = enabled }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.safetyDataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }
    }

    suspend fun setAlarmVolumePercent(percent: Int) {
        context.safetyDataStore.edit { it[Keys.ALARM_VOLUME_PERCENT] = percent.coerceIn(20, 100) }
    }

    suspend fun setShowCameraPreview(show: Boolean) {
        context.safetyDataStore.edit { it[Keys.SHOW_CAMERA_PREVIEW] = show }
    }

    suspend fun setChildIpdMm(ipdMm: Float) {
        context.safetyDataStore.edit { it[Keys.CHILD_IPD_MM] = ipdMm.coerceIn(48f, 66f) }
    }

    suspend fun setSirenModeEnabled(enabled: Boolean) {
        context.safetyDataStore.edit { it[Keys.SIREN_MODE_ENABLED] = enabled }
    }

    suspend fun setAutoLockOnTooClose(enabled: Boolean) {
        context.safetyDataStore.edit { it[Keys.AUTO_LOCK_ON_TOO_CLOSE] = enabled }
    }

    suspend fun setSilentCloseWithoutSiren(enabled: Boolean) {
        context.safetyDataStore.edit {
            it[Keys.SILENT_CLOSE_WITHOUT_SIREN] = enabled
            if (enabled) {
                it[Keys.AUTO_LOCK_ON_TOO_CLOSE] = true
            }
        }
    }

    suspend fun setRequireParentPinAfterClose(required: Boolean) {
        context.safetyDataStore.edit { it[Keys.REQUIRE_PARENT_PIN_AFTER_CLOSE] = required }
    }

    suspend fun setPendingParentalUnlock(pending: Boolean) {
        context.safetyDataStore.edit { it[Keys.PENDING_PARENTAL_UNLOCK] = pending }
    }

    suspend fun setAutoLockDelaySeconds(seconds: Int) {
        context.safetyDataStore.edit { it[Keys.AUTO_LOCK_DELAY_SECONDS] = seconds.coerceIn(2, 10) }
    }

    suspend fun setDailyScreenLimitMinutes(minutes: Int) {
        context.safetyDataStore.edit { it[Keys.DAILY_SCREEN_LIMIT_MIN] = minutes.coerceIn(15, 720) }
    }

    suspend fun setBreakIntervalMinutes(minutes: Int) {
        context.safetyDataStore.edit { it[Keys.BREAK_INTERVAL_MIN] = minutes.coerceIn(10, 60) }
    }

    suspend fun setBedtimeSchedule(enabled: Boolean, startHour: Int, startMinute: Int, endHour: Int, endMinute: Int) {
        context.safetyDataStore.edit {
            it[Keys.BEDTIME_ENABLED] = enabled
            it[Keys.BEDTIME_START_HOUR] = startHour.coerceIn(0, 23)
            it[Keys.BEDTIME_START_MINUTE] = startMinute.coerceIn(0, 59)
            it[Keys.BEDTIME_END_HOUR] = endHour.coerceIn(0, 23)
            it[Keys.BEDTIME_END_MINUTE] = endMinute.coerceIn(0, 59)
        }
    }

    suspend fun grantTemporaryUnlock(durationMinutes: Int = 15) {
        val until = System.currentTimeMillis() + durationMinutes * 60_000L
        context.safetyDataStore.edit { it[Keys.TEMP_UNLOCK_UNTIL] = until }
    }

    suspend fun recordDistanceSample(distanceCm: Int) {
        context.safetyDataStore.edit { prefs ->
            val sum = prefs[Keys.AVG_DIST_SUM] ?: 0L
            val count = prefs[Keys.AVG_DIST_COUNT] ?: 0L
            prefs[Keys.AVG_DIST_SUM] = sum + distanceCm.toLong()
            prefs[Keys.AVG_DIST_COUNT] = count + 1L
        }
    }

    private fun hashWithSalt(input: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$input".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
