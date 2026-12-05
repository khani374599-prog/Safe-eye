package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MainUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: MainUiState,
    onUnlockParent: () -> Unit,
    onToggleChildLock: () -> Unit,
    onUpdatePin: (String, String, String) -> Unit,
    onSoundAlarmChange: (Boolean) -> Unit,
    onSirenModeChange: (Boolean) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onTestSiren: () -> Unit,
    onAutoLockChange: (Boolean) -> Unit,
    onSilentCloseChange: (Boolean) -> Unit,
    onRequireParentPinChange: (Boolean) -> Unit,
    onAutoLockDelayChange: (Int) -> Unit,
    onGraceDelayChange: (Int) -> Unit,
    onChildIpdChange: (Float) -> Unit,
    onBreakIntervalChange: (Int) -> Unit,
    onRequestCamera: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onClearAlerts: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.preferences.isChildModeLocked) {
        ParentLockedGate(
            title = "Parental Settings Locked",
            subtitle = "Enter your 4-digit Parent PIN to change alarm sensitivity, PIN, or permissions.",
            onUnlockClick = onUnlockParent,
            modifier = modifier
        )
        return
    }

    val prefs = state.preferences
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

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
            Text(
                text = "Parent Settings & Safety",
                style = MaterialTheme.typography.headlineMedium
            )

            // Security & PIN Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Parental PIN & Child Lock", style = MaterialTheme.typography.titleLarge)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onToggleChildLock,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_lock_child_button")
                        ) {
                            Text(stringResource(R.string.lock_child_mode))
                        }
                        OutlinedButton(
                            onClick = { showChangePinDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("change_pin_button")
                        ) {
                            Text("Change PIN")
                        }
                    }
                }
            }

            // Alarm & Sound Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Alert Sound & Vibration", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Audible Alarm Warning", style = MaterialTheme.typography.titleMedium)
                        Switch(
                            checked = prefs.soundAlarmEnabled,
                            onCheckedChange = onSoundAlarmChange,
                            modifier = Modifier.testTag("sound_alarm_switch")
                        )
                    }
                    if (prefs.soundAlarmEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.siren_mode_label), style = MaterialTheme.typography.titleMedium)
                            Switch(
                                checked = prefs.sirenModeEnabled,
                                onCheckedChange = onSirenModeChange,
                                modifier = Modifier.testTag("siren_mode_switch")
                            )
                        }
                        Text(
                            text = "Alarm Volume: ${prefs.alarmVolumePercent}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = prefs.alarmVolumePercent.toFloat(),
                            onValueChange = { onVolumeChange(it.roundToInt()) },
                            valueRange = 20f..100f
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Haptic Vibration Pulse", style = MaterialTheme.typography.titleMedium)
                        Switch(
                            checked = prefs.vibrationEnabled,
                            onCheckedChange = onVibrationChange,
                            modifier = Modifier.testTag("vibration_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onTestSiren,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_siren_button")
                    ) {
                        Text("Test Siren & Vibration")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.auto_lock_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Lock & close screen if child holds mobile too close",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.autoLockOnTooClose,
                            onCheckedChange = onAutoLockChange,
                            modifier = Modifier.testTag("settings_auto_lock_switch")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.silent_close_mode_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = stringResource(R.string.silent_close_mode_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = prefs.silentCloseWithoutSiren,
                            onCheckedChange = onSilentCloseChange,
                            modifier = Modifier.testTag("settings_silent_close_switch")
                        )
                    }
                    if (prefs.autoLockOnTooClose || prefs.silentCloseWithoutSiren) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.require_parent_pin_unlock), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Also requires 4-digit Parent PIN after Mobile Lock opens",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.requireParentPinAfterClose,
                                onCheckedChange = onRequireParentPinChange,
                                modifier = Modifier.testTag("settings_require_parent_pin_switch")
                            )
                        }
                        if (!prefs.silentCloseWithoutSiren) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Close Phone After Siren: ${prefs.autoLockDelaySeconds}s",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = prefs.autoLockDelaySeconds.toFloat(),
                                onValueChange = { onAutoLockDelayChange(it.roundToInt()) },
                                valueRange = 2f..10f,
                                steps = 7
                            )
                        }
                    }
                }
            }

            // Calibration & Break Settings
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Distance Calibration & Breaks", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Grace Delay Before Alarm: ${prefs.graceDelaySeconds}s",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = prefs.graceDelaySeconds.toFloat(),
                        onValueChange = { onGraceDelayChange(it.roundToInt()) },
                        valueRange = 1f..5f,
                        steps = 3
                    )

                    Text(
                        text = "Child Eye Width Calibration: ${prefs.childIpdMm.roundToInt()} mm",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Kids 4–8 yrs ~52–55 mm • Kids 9–14 yrs ~56–60 mm",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = prefs.childIpdMm,
                        onValueChange = { onChildIpdChange(it) },
                        valueRange = 48f..65f
                    )

                    Text(
                        text = "20-20-20 Break Interval: ${prefs.breakIntervalMinutes} min",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = prefs.breakIntervalMinutes.toFloat(),
                        onValueChange = { onBreakIntervalChange((it / 5f).roundToInt() * 5) },
                        valueRange = 10f..45f,
                        steps = 6
                    )
                }
            }

            // Permissions Hub
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Permissions Status", style = MaterialTheme.typography.titleLarge)
                    }
                    PermissionStatusRow("Front Camera", state.permissions.cameraGranted, onRequestCamera)
                    PermissionStatusRow("Notifications", state.permissions.notificationsGranted, onRequestNotifications)
                    PermissionStatusRow("Usage Access", state.permissions.usageAccessGranted, onRequestUsageAccess)
                    PermissionStatusRow("Screen Lock (Auto-Close)", state.permissions.deviceAdminGranted, onRequestDeviceAdmin)
                }
            }

            // Play Store Privacy Policy & Data Controls
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenPrivacyPolicy)
                            .padding(vertical = 4.dp)
                            .testTag("open_privacy_policy_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.privacy_policy_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "On-device camera & COPPA / Play Store safety commitment",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralDanger),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clear_history_button")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Alert History")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            initialQuestion = prefs.securityQuestion,
            onConfirm = { newPin, question, answer ->
                onUpdatePin(newPin, question, answer)
                showChangePinDialog = false
            },
            onDismiss = { showChangePinDialog = false }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Eye Alert History?") },
            text = { Text("This will remove all saved close-distance alert logs from this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAlerts()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralDanger)
                ) {
                    Text("Clear Logs")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.cancel_label))
                }
            }
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.titleMedium)
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Granted", tint = EmeraldSafe)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Granted", style = MaterialTheme.typography.labelLarge, color = EmeraldSafe)
            }
        } else {
            OutlinedButton(onClick = onGrant) {
                Text("Enable")
            }
        }
    }
}

@Composable
private fun ChangePinDialog(
    initialQuestion: String,
    onConfirm: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var question by remember { mutableStateOf(initialQuestion) }
    var answer by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Parent PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin = it },
                    label = { Text("New 4-digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Security Question") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it },
                    label = { Text("Security Answer") },
                    singleLine = true
                )
                if (error != null) {
                    Text(error!!, color = CoralDanger, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    pin.length != 4 -> error = "PIN must be 4 digits"
                    answer.isBlank() -> error = "Enter a recovery answer"
                    else -> onConfirm(pin, question, answer)
                }
            }) {
                Text("Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_label))
            }
        }
    )
}

@Composable
fun PrivacyPolicyScreen(
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("privacy_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.privacy_policy_title),
                style = MaterialTheme.typography.headlineMedium
            )
        }

        PolicySectionCard(
            title = "1. On-Device Camera Processing (Zero Recording)",
            body = "The front camera is used exclusively while Eye Shield is active to estimate the distance between the user's eyes and the screen using on-device ML Kit Face Detection. Camera frames are analyzed in memory and discarded immediately. No photos, videos, or facial biometrics are stored or transmitted."
        )
        PolicySectionCard(
            title = "2. Local-Only Screen Time & App Blocking",
            body = "Usage Access statistics and your blocked apps list remain strictly inside local encrypted/private app storage on this device. No usage logs or installed app lists are uploaded to external servers."
        )
        PolicySectionCard(
            title = "3. Children's Privacy & Google Play Families Compliance",
            body = "Kids Eye Safety contains zero third-party ad SDKs, zero behavioral tracking, and zero remote data collection. Parental PIN locks protect all settings and allow parents to manage healthy screen habits safely."
        )
        PolicySectionCard(
            title = "4. Optional Screen Lock & App Support",
            body = "Package: com.aistudio.kidseyesafety.qvnxkp\nAll permissions (Camera, Notifications, Usage Access, and optional Device Admin Screen Lock for auto-closing the screen when held too close) are strictly on-device with clear disclosures and can be revoked anytime in Android Settings."
        )
    }
}

@Composable
private fun PolicySectionCard(title: String, body: String) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
