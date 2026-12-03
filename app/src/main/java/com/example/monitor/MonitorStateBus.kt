package com.example.monitor

import androidx.camera.core.Preview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class DistanceZone {
    INACTIVE,
    NO_FACE,
    SAFE,
    CAUTION,
    TOO_CLOSE
}

data class LiveMonitorState(
    val isServiceRunning: Boolean = false,
    val distanceCm: Int = 0,
    val zone: DistanceZone = DistanceZone.INACTIVE,
    val faceDetected: Boolean = false,
    val isAlarmRinging: Boolean = false,
    val autoLockCountdownSeconds: Int? = null,
    val breakSecondsRemaining: Int = 20 * 60,
    val isBreakDue: Boolean = false,
    val cameraUnavailableReason: String? = null,
    val activeForegroundAppName: String = "Device Screen"
)

object MonitorStateBus {
    private val _state = MutableStateFlow(LiveMonitorState())
    val state: StateFlow<LiveMonitorState> = _state.asStateFlow()

    private val _previewSurfaceProvider = MutableStateFlow<Preview.SurfaceProvider?>(null)
    val previewSurfaceProvider: StateFlow<Preview.SurfaceProvider?> = _previewSurfaceProvider.asStateFlow()

    fun update(transform: (LiveMonitorState) -> LiveMonitorState) {
        _state.update(transform)
    }

    fun setPreviewSurfaceProvider(provider: Preview.SurfaceProvider?) {
        _previewSurfaceProvider.value = provider
    }
}
