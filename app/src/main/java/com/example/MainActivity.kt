package com.example

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.EyeBreakOverlayDialog
import com.example.ui.components.PermissionDisclosureDialog
import com.example.ui.components.PinVerificationDialog
import com.example.ui.components.TooCloseFullScreenWarning
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.AppControlsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EyeMonitorScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PrivacyPolicyScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.KidsEyeSafetyTheme
import com.example.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            KidsEyeSafetyTheme {
                KidsEyeSafetyAppRoot(
                    viewModel = viewModel,
                    onOpenUsageAccessSettings = {
                        runCatching {
                            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }
                    },
                    onLaunchPreviewLockScreen = {
                        val intent = Intent(this, BlockedAppActivity::class.java).apply {
                            putExtra(BlockedAppActivity.EXTRA_REASON, BlockedAppActivity.REASON_BLOCKED_APP)
                            putExtra(BlockedAppActivity.EXTRA_APP_NAME, "Demo Restricted App")
                        }
                        startActivity(intent)
                    },
                    onOpenDeviceAdminSettings = {
                        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                            putExtra(
                                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                                com.example.service.EyeSafetyDeviceAdminReceiver.componentName(this@MainActivity)
                            )
                            putExtra(
                                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                getString(R.string.device_admin_description)
                            )
                        }
                        runCatching { startActivity(intent) }
                    }
                )
            }
        }
    }
}

private data class NavTabItem(
    val route: AppRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KidsEyeSafetyAppRoot(
    viewModel: MainViewModel,
    onOpenUsageAccessSettings: () -> Unit,
    onLaunchPreviewLockScreen: () -> Unit,
    onOpenDeviceAdminSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showCameraDisclosure by remember { mutableStateOf(false) }
    var showUsageDisclosure by remember { mutableStateOf(false) }
    var showDeviceAdminDisclosure by remember { mutableStateOf(false) }
    var showEyeBreakDialog by remember { mutableStateOf(false) }
    var pendingPinAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionsAndUsage()
        if (granted && state.preferences.onboardingCompleted && !state.monitorState.isServiceRunning) {
            viewModel.toggleEyeShield(true)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionsAndUsage()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndUsage()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(state.monitorState.isBreakDue) {
        if (state.monitorState.isBreakDue) {
            showEyeBreakDialog = true
        }
    }

    LaunchedEffect(
        state.preferences.onboardingCompleted,
        state.preferences.isMonitoringEnabled,
        state.permissions.cameraGranted
    ) {
        if (state.preferences.onboardingCompleted &&
            state.preferences.isMonitoringEnabled &&
            state.permissions.cameraGranted &&
            !state.monitorState.isServiceRunning
        ) {
            viewModel.toggleEyeShield(true)
        }
    }

    val requestCameraWithDisclosure: () -> Unit = {
        if (state.permissions.cameraGranted) {
            viewModel.refreshPermissionsAndUsage()
        } else {
            showCameraDisclosure = true
        }
    }

    val requestNotificationsPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.refreshPermissionsAndUsage()
        }
    }

    val requestUsageWithDisclosure: () -> Unit = {
        showUsageDisclosure = true
    }

    val requestDeviceAdminWithDisclosure: () -> Unit = {
        showDeviceAdminDisclosure = true
    }

    val handleToggleAutoLock: (Boolean) -> Unit = { enabled ->
        if (enabled && !state.permissions.deviceAdminGranted) {
            viewModel.setAutoLockOnTooClose(true)
            showDeviceAdminDisclosure = true
        } else {
            viewModel.setAutoLockOnTooClose(enabled)
        }
    }

    val handleSelectTooCloseMode: (Boolean, Boolean) -> Unit = { autoLock, silentOnly ->
        if ((autoLock || silentOnly) && !state.permissions.deviceAdminGranted) {
            viewModel.selectTooCloseMode(autoLock, silentOnly)
            showDeviceAdminDisclosure = true
        } else {
            viewModel.selectTooCloseMode(autoLock, silentOnly)
        }
    }

    val handleSilentCloseChange: (Boolean) -> Unit = { enabled ->
        if (enabled && !state.permissions.deviceAdminGranted) {
            viewModel.setSilentCloseWithoutSiren(true)
            showDeviceAdminDisclosure = true
        } else {
            viewModel.setSilentCloseWithoutSiren(enabled)
        }
    }

    if (!state.preferences.onboardingCompleted) {
        OnboardingScreen(
            permissions = state.permissions,
            onRequestCamera = requestCameraWithDisclosure,
            onRequestNotifications = requestNotificationsPermission,
            onRequestUsageAccess = requestUsageWithDisclosure,
            onRequestDeviceAdmin = requestDeviceAdminWithDisclosure,
            onCompleteSetup = { childName, pin, question, answer ->
                viewModel.completeOnboarding(childName, pin, question, answer)
            }
        )
    } else {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val isPrivacyRoute = currentDestination?.hasRoute(AppRoute.PrivacyPolicy::class) == true

        val tabs = remember {
            listOf(
                NavTabItem(
                    route = AppRoute.EyeShield,
                    labelRes = R.string.nav_shield,
                    selectedIcon = Icons.Filled.Shield,
                    unselectedIcon = Icons.Outlined.Shield,
                    testTag = "nav_tab_shield"
                ),
                NavTabItem(
                    route = AppRoute.Reports,
                    labelRes = R.string.nav_reports,
                    selectedIcon = Icons.Filled.Assessment,
                    unselectedIcon = Icons.Outlined.Assessment,
                    testTag = "nav_tab_reports"
                ),
                NavTabItem(
                    route = AppRoute.AppControls,
                    labelRes = R.string.nav_controls,
                    selectedIcon = Icons.Filled.Block,
                    unselectedIcon = Icons.Outlined.Block,
                    testTag = "nav_tab_controls"
                ),
                NavTabItem(
                    route = AppRoute.Settings,
                    labelRes = R.string.nav_settings,
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    testTag = "nav_tab_settings"
                )
            )
        }

        val navigateToTab: (AppRoute) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        val requestParentUnlock: (() -> Unit) -> Unit = { onUnlocked ->
            if (!state.preferences.hasPinConfigured) {
                viewModel.setChildModeLocked(false)
                onUnlocked()
            } else {
                pendingPinAction = {
                    viewModel.setChildModeLocked(false)
                    onUnlocked()
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 700.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        if (!isPrivacyRoute) {
                            CenterAlignedTopAppBar(
                                title = {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                },
                                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.background
                                )
                            )
                        }
                    },
                    bottomBar = {
                        if (!useNavRail && !isPrivacyRoute) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavRail && !isPrivacyRoute) {
                            NavigationRail {
                                tabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = AppRoute.EyeShield,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable<AppRoute.EyeShield> {
                                EyeMonitorScreen(
                                    state = state,
                                    onToggleShield = { start ->
                                        if (!start && state.preferences.isChildModeLocked) {
                                            requestParentUnlock { viewModel.toggleEyeShield(false) }
                                        } else if (start && !state.permissions.cameraGranted) {
                                            requestCameraWithDisclosure()
                                        } else {
                                            viewModel.toggleEyeShield(start)
                                        }
                                    },
                                    onToggleCameraPreview = { show ->
                                        viewModel.setShowCameraPreview(show)
                                    },
                                    onMinDistanceChange = { cm ->
                                        if (state.preferences.isChildModeLocked) {
                                            requestParentUnlock { viewModel.setMinSafeDistanceCm(cm) }
                                        } else {
                                            viewModel.setMinSafeDistanceCm(cm)
                                        }
                                    },
                                    onRequestCameraPermission = requestCameraWithDisclosure,
                                    onToggleChildLock = {
                                        if (state.preferences.isChildModeLocked) {
                                            requestParentUnlock {}
                                        } else {
                                            viewModel.setChildModeLocked(true)
                                        }
                                    },
                                    onStartEyeBreakNow = { showEyeBreakDialog = true },
                                    onSelectTooCloseMode = { autoLock, silentOnly ->
                                        if (state.preferences.isChildModeLocked) {
                                            requestParentUnlock { handleSelectTooCloseMode(autoLock, silentOnly) }
                                        } else {
                                            handleSelectTooCloseMode(autoLock, silentOnly)
                                        }
                                    },
                                    onToggleRequireParentPin = { required ->
                                        if (state.preferences.isChildModeLocked) {
                                            requestParentUnlock { viewModel.setRequireParentPinAfterClose(required) }
                                        } else {
                                            viewModel.setRequireParentPinAfterClose(required)
                                        }
                                    },
                                    onRequestDeviceAdmin = requestDeviceAdminWithDisclosure,
                                    onTestSiren = { viewModel.playTestSiren() }
                                )
                            }

                            composable<AppRoute.Reports> {
                                DashboardScreen(
                                    state = state,
                                    onUnlockParent = { requestParentUnlock {} },
                                    onRequestUsageAccess = requestUsageWithDisclosure,
                                    onRefreshUsage = { viewModel.refreshPermissionsAndUsage() }
                                )
                            }

                            composable<AppRoute.AppControls> {
                                AppControlsScreen(
                                    state = state,
                                    onUnlockParent = { requestParentUnlock {} },
                                    onDailyLimitChange = { viewModel.setDailyScreenLimitMinutes(it) },
                                    onBedtimeChange = { en, sh, sm, eh, em ->
                                        viewModel.setBedtimeSchedule(en, sh, sm, eh, em)
                                    },
                                    onSearchQueryChange = { viewModel.updateAppSearchQuery(it) },
                                    onToggleAppBlocked = { appInfo, blocked ->
                                        viewModel.toggleAppBlocked(appInfo, blocked)
                                    },
                                    onRequestUsageAccess = requestUsageWithDisclosure,
                                    onPreviewLockScreen = onLaunchPreviewLockScreen
                                )
                            }

                            composable<AppRoute.Settings> {
                                SettingsScreen(
                                    state = state,
                                    onUnlockParent = { requestParentUnlock {} },
                                    onToggleChildLock = { viewModel.setChildModeLocked(true) },
                                    onUpdatePin = { pin, q, a -> viewModel.updatePin(pin, q, a) },
                                    onSoundAlarmChange = { viewModel.setSoundAlarmEnabled(it) },
                                    onSirenModeChange = { viewModel.setSirenModeEnabled(it) },
                                    onVibrationChange = { viewModel.setVibrationEnabled(it) },
                                    onVolumeChange = { viewModel.setAlarmVolumePercent(it) },
                                    onTestSiren = { viewModel.playTestSiren() },
                                    onAutoLockChange = handleToggleAutoLock,
                                    onSilentCloseChange = handleSilentCloseChange,
                                    onRequireParentPinChange = { viewModel.setRequireParentPinAfterClose(it) },
                                    onAutoLockDelayChange = { viewModel.setAutoLockDelaySeconds(it) },
                                    onGraceDelayChange = { viewModel.setGraceDelaySeconds(it) },
                                    onChildIpdChange = { viewModel.setChildIpdMm(it) },
                                    onBreakIntervalChange = { viewModel.setBreakIntervalMinutes(it) },
                                    onRequestCamera = requestCameraWithDisclosure,
                                    onRequestNotifications = requestNotificationsPermission,
                                    onRequestUsageAccess = requestUsageWithDisclosure,
                                    onRequestDeviceAdmin = requestDeviceAdminWithDisclosure,
                                    onClearAlerts = { viewModel.clearAlertHistory() },
                                    onOpenPrivacyPolicy = { navController.navigate(AppRoute.PrivacyPolicy) }
                                )
                            }

                            composable<AppRoute.PrivacyPolicy> {
                                PrivacyPolicyScreen(
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }

            // Friendly child full-screen overlay warning when screen is held too close
            TooCloseFullScreenWarning(
                visible = state.monitorState.isAlarmRinging && !state.preferences.silentCloseWithoutSiren,
                distanceCm = state.monitorState.distanceCm,
                minSafeDistanceCm = state.preferences.minSafeDistanceCm,
                autoLockCountdownSeconds = state.monitorState.autoLockCountdownSeconds
            )

            // Parental Lock gate when mobile closed due to too-close viewing
            if (state.preferences.isPendingParentalUnlock) {
                if (state.preferences.hasPinConfigured) {
                    PinVerificationDialog(
                        securityQuestion = state.preferences.securityQuestion,
                        onVerifyPin = { viewModel.verifyParentPin(it) },
                        onVerifyRecoveryAnswer = { viewModel.verifySecurityAnswer(it) },
                        onResetPinWithRecovery = { newPin ->
                            viewModel.resetPinAfterRecovery(newPin)
                        },
                        onDismiss = { },
                        onSuccess = {
                            viewModel.clearPendingParentalUnlock()
                        }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        viewModel.clearPendingParentalUnlock()
                    }
                }
            }
        }
    }

    if (showCameraDisclosure) {
        PermissionDisclosureDialog(
            title = stringResource(R.string.camera_disclosure_title),
            body = stringResource(R.string.camera_disclosure_body),
            onContinue = {
                showCameraDisclosure = false
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            },
            onDismiss = { showCameraDisclosure = false }
        )
    }

    if (showUsageDisclosure) {
        PermissionDisclosureDialog(
            title = stringResource(R.string.usage_disclosure_title),
            body = stringResource(R.string.usage_disclosure_body),
            onContinue = {
                showUsageDisclosure = false
                onOpenUsageAccessSettings()
            },
            onDismiss = { showUsageDisclosure = false }
        )
    }

    if (showDeviceAdminDisclosure) {
        PermissionDisclosureDialog(
            title = stringResource(R.string.device_admin_disclosure_title),
            body = stringResource(R.string.device_admin_disclosure_body),
            onContinue = {
                showDeviceAdminDisclosure = false
                onOpenDeviceAdminSettings()
            },
            onDismiss = { showDeviceAdminDisclosure = false }
        )
    }

    if (showEyeBreakDialog) {
        EyeBreakOverlayDialog(
            onBreakCompleted = {
                showEyeBreakDialog = false
                viewModel.completeEyeBreak()
            },
            onDismiss = {
                showEyeBreakDialog = false
                viewModel.completeEyeBreak()
            }
        )
    }

    val pinAction = pendingPinAction
    if (pinAction != null) {
        PinVerificationDialog(
            securityQuestion = state.preferences.securityQuestion,
            onVerifyPin = { viewModel.verifyParentPin(it) },
            onVerifyRecoveryAnswer = { viewModel.verifySecurityAnswer(it) },
            onResetPinWithRecovery = { newPin ->
                viewModel.resetPinAfterRecovery(newPin)
            },
            onDismiss = { pendingPinAction = null },
            onSuccess = {
                pendingPinAction = null
                pinAction()
            }
        )
    }
}
