package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.usage.InstalledAppInfo
import com.example.ui.components.DrawableAppIcon
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MainUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppControlsScreen(
    state: MainUiState,
    onUnlockParent: () -> Unit,
    onDailyLimitChange: (Int) -> Unit,
    onBedtimeChange: (Boolean, Int, Int, Int, Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleAppBlocked: (InstalledAppInfo, Boolean) -> Unit,
    onRequestUsageAccess: () -> Unit,
    onPreviewLockScreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.preferences.isChildModeLocked) {
        ParentLockedGate(
            title = "App Lock & Limits Protected",
            subtitle = "Enter your 4-digit Parent PIN to block apps or modify daily screen time limits.",
            onUnlockClick = onUnlockParent,
            modifier = modifier
        )
        return
    }

    val prefs = state.preferences
    val blockedSet = remember(state.blockedApps) {
        state.blockedApps.map { it.packageName }.toSet()
    }
    val filteredApps = remember(state.installedApps, state.appSearchQuery) {
        val q = state.appSearchQuery.trim().lowercase()
        if (q.isEmpty()) state.installedApps
        else state.installedApps.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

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
                text = "App Lock & Usage Limits",
                style = MaterialTheme.typography.headlineMedium
            )

            // Usage Access warning if not granted
            if (!state.permissions.usageAccessGranted) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Enable Usage Access for App Blocking",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.usage_disclosure_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRequestUsageAccess,
                            modifier = Modifier.testTag("controls_grant_usage_button")
                        ) {
                            Text("Grant Usage Access")
                        }
                    }
                }
            }

            // Daily Screen Time Limit Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.HourglassBottom,
                                contentDescription = stringResource(R.string.daily_limit_title),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.daily_limit_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Text(
                            text = formatMinutes(prefs.dailyScreenLimitMinutes),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val ratio = (state.todayTotalScreenMinutes.toFloat() / prefs.dailyScreenLimitMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Used today: ${formatMinutes(state.todayTotalScreenMinutes)} of ${formatMinutes(prefs.dailyScreenLimitMinutes)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = prefs.dailyScreenLimitMinutes.toFloat(),
                        onValueChange = { onDailyLimitChange((it / 15f).roundToInt() * 15) },
                        valueRange = 30f..360f,
                        steps = 21,
                        modifier = Modifier.testTag("daily_limit_slider")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(60, 90, 120, 180, 240).forEach { mins ->
                            FilterChip(
                                selected = prefs.dailyScreenLimitMinutes == mins,
                                onClick = { onDailyLimitChange(mins) },
                                label = { Text(formatMinutes(mins)) }
                            )
                        }
                    }
                }
            }

            // Bedtime Quiet Hours Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Bedtime,
                                contentDescription = stringResource(R.string.bedtime_title),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.bedtime_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "%02d:%02d to %02d:%02d".format(
                                        prefs.bedtimeStartHour,
                                        prefs.bedtimeStartMinute,
                                        prefs.bedtimeEndHour,
                                        prefs.bedtimeEndMinute
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = prefs.bedtimeEnabled,
                            onCheckedChange = { enabled ->
                                onBedtimeChange(
                                    enabled,
                                    prefs.bedtimeStartHour,
                                    prefs.bedtimeStartMinute,
                                    prefs.bedtimeEndHour,
                                    prefs.bedtimeEndMinute
                                )
                            },
                            modifier = Modifier.testTag("bedtime_switch")
                        )
                    }
                    if (prefs.bedtimeEnabled) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = prefs.bedtimeStartHour == 20,
                                onClick = { onBedtimeChange(true, 20, 0, 7, 0) },
                                label = { Text("8 PM – 7 AM") }
                            )
                            FilterChip(
                                selected = prefs.bedtimeStartHour == 21,
                                onClick = { onBedtimeChange(true, 21, 0, 7, 0) },
                                label = { Text("9 PM – 7 AM") }
                            )
                            FilterChip(
                                selected = prefs.bedtimeStartHour == 22,
                                onClick = { onBedtimeChange(true, 22, 0, 6, 30) },
                                label = { Text("10 PM – 6:30 AM") }
                            )
                        }
                    }
                }
            }

            // App Blocker Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = stringResource(R.string.app_blocker_title),
                                tint = CoralDanger
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.app_blocker_title),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = "${blockedSet.size} apps restricted",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onPreviewLockScreen,
                            modifier = Modifier.testTag("preview_block_screen_button")
                        ) {
                            Text("Test Lock")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.appSearchQuery,
                        onValueChange = onSearchQueryChange,
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = "Search apps")
                        },
                        placeholder = { Text(stringResource(R.string.search_apps_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_blocker_search")
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (state.isLoadingApps) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else if (filteredApps.isEmpty()) {
                        Text(
                            text = "No matching apps found on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filteredApps.forEach { app ->
                                val isBlocked = app.packageName in blockedSet
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    DrawableAppIcon(
                                        drawable = app.icon,
                                        contentDescription = app.appName,
                                        modifier = Modifier.size(42.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = if (isBlocked) "Blocked for child" else "Allowed",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isBlocked) CoralDanger else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = isBlocked,
                                        onCheckedChange = { checked ->
                                            onToggleAppBlocked(app, checked)
                                        },
                                        modifier = Modifier.testTag("block_switch_${app.packageName}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
