package com.example.ui.screens

import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneLocked
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.monitor.MonitorStateBus
import com.example.ui.components.DistanceGaugeCanvas
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MainUiState
import kotlin.math.roundToInt

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.text.style.TextAlign

@Composable
fun EyeMonitorScreen(
    state: MainUiState,
    onToggleShield: (Boolean) -> Unit,
    onToggleCameraPreview: (Boolean) -> Unit,
    onMinDistanceChange: (Int) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onToggleChildLock: () -> Unit,
    onStartEyeBreakNow: () -> Unit,
    onSelectTooCloseMode: (autoLock: Boolean, silentOnly: Boolean) -> Unit,
    onToggleRequireParentPin: (Boolean) -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onTestSiren: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = state.preferences
    val monitor = state.monitorState
    val isLocked = prefs.isChildModeLocked

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mode Banner: Child Shield Active vs Parent Mode
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isLocked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = "Mode lock status",
                            tint = if (isLocked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (isLocked) stringResource(R.string.child_mode) else stringResource(R.string.parent_mode),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (isLocked) "Protected for ${prefs.childProfileName}" else "Controls unlocked for parent",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onToggleChildLock,
                        modifier = Modifier.testTag("mode_lock_toggle_button")
                    ) {
                        Text(if (isLocked) "Unlock" else "Lock")
                    }
                }
            }

            // Camera Permission Banner if missing
            if (!state.permissions.cameraGranted) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CameraFront,
                                contentDescription = "Camera permission needed",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.camera_disclosure_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.camera_disclosure_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRequestCameraPermission,
                            modifier = Modifier.testTag("grant_camera_banner_button")
                        ) {
                            Text(stringResource(R.string.grant_permission))
                        }
                    }
                }
            }

            // Main Live Distance Gauge Card
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Eye Shield status",
                                tint = if (monitor.isServiceRunning) EmeraldSafe else MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (monitor.isServiceRunning) {
                                        stringResource(R.string.shield_active_status)
                                    } else {
                                        stringResource(R.string.shield_paused_status)
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (monitor.isServiceRunning) {
                                    Text(
                                        text = stringResource(R.string.active_all_apps_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSafe
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${state.todayAlertsCount} alerts today",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.todayAlertsCount > 0) CoralDanger else EmeraldSafe
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    DistanceGaugeCanvas(
                        distanceCm = monitor.distanceCm,
                        minSafeDistanceCm = prefs.minSafeDistanceCm,
                        zone = monitor.zone,
                        modifier = Modifier.size(230.dp)
                    )

                    if (!monitor.cameraUnavailableReason.isNullOrBlank()) {
                        Text(
                            text = monitor.cameraUnavailableReason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { onToggleShield(!monitor.isServiceRunning) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (monitor.isServiceRunning) CoralDanger else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("toggle_shield_button")
                    ) {
                        Icon(
                            imageVector = if (monitor.isServiceRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (monitor.isServiceRunning) {
                                stringResource(R.string.stop_eye_shield)
                            } else {
                                stringResource(R.string.start_eye_shield)
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            // Optional Camera Alignment Preview Card
            if (state.permissions.cameraGranted && monitor.isServiceRunning) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.show_camera_preview),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Turn on temporarily to verify child's face alignment",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.showCameraPreview,
                                onCheckedChange = onToggleCameraPreview,
                                modifier = Modifier.testTag("camera_preview_switch")
                            )
                        }

                        if (prefs.showCameraPreview) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        PreviewView(ctx).apply {
                                            scaleType = PreviewView.ScaleType.FILL_CENTER
                                            MonitorStateBus.setPreviewSurfaceProvider(surfaceProvider)
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            DisposableEffect(Unit) {
                                onDispose {
                                    MonitorStateBus.setPreviewSurfaceProvider(null)
                                }
                            }
                        }
                    }
                }
            }

            // 20-20-20 Eye Break Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = stringResource(R.string.eye_break_title),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.eye_break_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        val mins = monitor.breakSecondsRemaining / 60
                        val secs = monitor.breakSecondsRemaining % 60
                        Text(
                            text = "%02d:%02d".format(mins, secs),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val totalBreakSec = (prefs.breakIntervalMinutes * 60).coerceAtLeast(1)
                    val progress = 1f - (monitor.breakSecondsRemaining.toFloat() / totalBreakSec.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Every ${prefs.breakIntervalMinutes} min • Look 20 ft away for 20s",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onStartEyeBreakNow,
                            modifier = Modifier.testTag("take_break_button")
                        ) {
                            Text(stringResource(R.string.take_break_now))
                        }
                    }
                }
            }

            // Quick Safe Distance Threshold Slider
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.RemoveRedEye,
                                contentDescription = stringResource(R.string.min_safe_distance),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.min_safe_distance),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "${prefs.minSafeDistanceCm} cm",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = prefs.minSafeDistanceCm.toFloat(),
                        onValueChange = { onMinDistanceChange(it.roundToInt()) },
                        valueRange = 25f..45f,
                        steps = 19,
                        enabled = !isLocked,
                        modifier = Modifier.testTag("min_distance_slider")
                    )
                    Text(
                        text = if (isLocked) "Unlock Parent Mode to adjust threshold" else "Recommended for children: 30–40 cm (active across all apps)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Too-Close Protection Mode Card (Siren Only / Siren->Close / Silent Close)
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhoneLocked,
                            contentDescription = stringResource(R.string.auto_lock_title),
                            tint = if (prefs.silentCloseWithoutSiren || prefs.autoLockOnTooClose) CoralDanger else MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.auto_lock_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.auto_lock_subtitle, prefs.minSafeDistanceCm),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val isSilentMode = prefs.silentCloseWithoutSiren
                    val isSirenThenClose = prefs.autoLockOnTooClose && !prefs.silentCloseWithoutSiren
                    val isSirenOnly = !prefs.autoLockOnTooClose && !prefs.silentCloseWithoutSiren

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ModeOptionChip(
                            label = "Siren Only",
                            selected = isSirenOnly,
                            enabled = !isLocked,
                            onClick = { onSelectTooCloseMode(false, false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_siren_only")
                        )
                        ModeOptionChip(
                            label = "Siren → Off",
                            selected = isSirenThenClose,
                            enabled = !isLocked,
                            onClick = { onSelectTooCloseMode(true, false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_siren_close")
                        )
                        ModeOptionChip(
                            label = "Silent Off",
                            selected = isSilentMode,
                            enabled = !isLocked,
                            onClick = { onSelectTooCloseMode(true, true) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_silent_close")
                        )
                    }

                    if (prefs.autoLockOnTooClose || prefs.silentCloseWithoutSiren) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.require_parent_pin_unlock),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (prefs.requireParentPinAfterClose) {
                                        "Needs Mobile Lock + Parent PIN to reopen"
                                    } else {
                                        "Unlocks via Mobile Lock (or Parent PIN if Screen Lock permission is off)"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.requireParentPinAfterClose,
                                onCheckedChange = onToggleRequireParentPin,
                                enabled = !isLocked,
                                modifier = Modifier.testTag("require_parent_pin_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        val modeHint = when {
                            isSilentMode && state.permissions.deviceAdminGranted ->
                                "Silent Close active: turns off screen without any siren if held under ${prefs.minSafeDistanceCm} cm."
                            isSirenThenClose && state.permissions.deviceAdminGranted ->
                                "Screen Lock active: sounds siren for ${prefs.autoLockDelaySeconds}s, then closes screen."
                            else ->
                                "Enable Screen Lock access to turn off the mobile screen automatically; Parent PIN Lock still enforces protection."
                        }
                        Text(
                            text = modeHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.permissions.deviceAdminGranted) EmeraldSafe else MaterialTheme.colorScheme.primary
                        )
                        if (!state.permissions.deviceAdminGranted && !isLocked) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onRequestDeviceAdmin,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("enable_device_admin_button")
                            ) {
                                Text("Enable Auto-Close Screen Permission")
                            }
                        }
                    }

                    if (!isLocked && !isSilentMode) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onTestSiren,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_test_siren_button")
                        ) {
                            Text("Test Siren & Vibration")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ModeOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        ),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center
            )
        }
    }
}
