package com.example.ui

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.SavedDestinationEntity
import com.example.ui.components.GlassBottomNavigationBar
import com.example.ui.components.GlassNavItem
import com.example.ui.navigation.MapRoute
import com.example.ui.navigation.SavedRoute
import com.example.ui.navigation.SchedulesRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.MapRadarScreen
import com.example.ui.screens.SavedDestinationsScreen
import com.example.ui.screens.SchedulesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.openAppDetailsSettings
import com.example.ui.screens.openBatteryOptimizationSettings
import com.example.ui.screens.openExactAlarmSettings

private data class NavTabItem<T : Any>(
    val route: T,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun ArrivAlarmApp(
    viewModel: MainViewModel,
    widthSizeClass: WindowWidthSizeClass
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val savedDestinations by viewModel.savedDestinations.collectAsStateWithLifecycle()
    val scheduledTrips by viewModel.scheduledTrips.collectAsStateWithLifecycle()
    val tripLogs by viewModel.tripLogs.collectAsStateWithLifecycle()
    val tripState by viewModel.tripState.collectAsStateWithLifecycle()
    val selectedTarget by viewModel.selectedTarget.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val predictions by viewModel.predictions.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val isResolvingPin by viewModel.isResolvingPin.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val activeRoute by viewModel.activeRoute.collectAsStateWithLifecycle()
    val routeProfile by viewModel.routeProfile.collectAsStateWithLifecycle()
    val isRouting by viewModel.isRouting.collectAsStateWithLifecycle()
    val isOfflineSearchMode by viewModel.isOfflineSearchMode.collectAsStateWithLifecycle()
    val isPreviewPlaying by viewModel.isPreviewPlaying.collectAsStateWithLifecycle()

    var preselectedStopForSchedule by remember { mutableStateOf<SavedDestinationEntity?>(null) }

    var hasLocationPermission by remember {
        mutableStateOf(viewModel.hasLocationPermission(context))
    }
    var hasBackgroundLocationPermission by remember {
        mutableStateOf(viewModel.hasBackgroundLocationPermission(context))
    }
    var hasNotificationPermission by remember {
        mutableStateOf(checkNotificationPermission(context))
    }
    var canUseFullScreenIntent by remember {
        mutableStateOf(checkFullScreenIntentPermission(context))
    }
    var canScheduleExactAlarms by remember {
        mutableStateOf(viewModel.canScheduleExactAlarms())
    }
    var isIgnoringBatteryOptimizations by remember {
        mutableStateOf(viewModel.isIgnoringBatteryOptimizations(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val locGranted = viewModel.hasLocationPermission(context)
        hasLocationPermission = locGranted
        hasBackgroundLocationPermission = viewModel.hasBackgroundLocationPermission(context)
        hasNotificationPermission = checkNotificationPermission(context)
        canUseFullScreenIntent = checkFullScreenIntentPermission(context)
        canScheduleExactAlarms = viewModel.canScheduleExactAlarms()
        isIgnoringBatteryOptimizations = viewModel.isIgnoringBatteryOptimizations(context)
        if (locGranted) {
            viewModel.refreshUserLocation(context)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            viewModel.refreshUserLocation(context, centerCamera = true)
        }
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasBackgroundLocationPermission = granted
        if (!granted) {
            openAppDetailsSettings(context)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri != null) {
                val title = runCatching {
                    RingtoneManager.getRingtone(context, uri)?.getTitle(context)
                }.getOrNull().orEmpty().ifBlank { "Custom Alarm Tone" }
                viewModel.setRingtone(uri.toString(), title)
            } else {
                viewModel.setRingtone(null, context.getString(R.string.settings_ringtone_default))
            }
        }
    }

    val customAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val title = resolveAudioDisplayName(context, uri) ?: "Custom Audio File"
            viewModel.setRingtone(uri.toString(), title)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val requestLocationAction: () -> Unit = {
        runCatching {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }.onFailure {
            viewModel.showMessage("Unable to open location permission prompt.")
        }
    }

    val requestBackgroundLocationAction: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }.onFailure {
                openAppDetailsSettings(context)
            }
        }
    }

    val requestNotificationAction: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }.onFailure {
                viewModel.showMessage("Unable to open notification permission prompt.")
            }
        }
    }

    val launchRingtonePicker: () -> Unit = {
        runCatching {
            val currentUri = preferences.ringtoneUri?.let { Uri.parse(it) }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
            }
            ringtonePickerLauncher.launch(intent)
        }.onFailure {
            viewModel.showMessage("System ringtone picker is unavailable on this device. Try Audio File instead.")
        }
    }

    val tabs = listOf(
        NavTabItem(
            route = MapRoute,
            labelRes = R.string.nav_map,
            selectedIcon = Icons.Filled.Explore,
            unselectedIcon = Icons.Outlined.Explore,
            testTag = "nav_map_tab"
        ),
        NavTabItem(
            route = SchedulesRoute,
            labelRes = R.string.nav_schedules,
            selectedIcon = Icons.Filled.Schedule,
            unselectedIcon = Icons.Outlined.Schedule,
            testTag = "nav_schedules_tab"
        ),
        NavTabItem(
            route = SavedRoute,
            labelRes = R.string.nav_saved,
            selectedIcon = Icons.Filled.Bookmarks,
            unselectedIcon = Icons.Outlined.Bookmarks,
            testTag = "nav_saved_tab"
        ),
        NavTabItem(
            route = SettingsRoute,
            labelRes = R.string.nav_settings,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_settings_tab"
        )
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isExpanded = widthSizeClass == WindowWidthSizeClass.Expanded

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (!isExpanded) {
                GlassBottomNavigationBar(
                    items = tabs.map { tab ->
                        val selected = currentDestination?.hasRoute(tab.route::class) == true
                        GlassNavItem(
                            label = stringResource(tab.labelRes),
                            selectedIcon = tab.selectedIcon,
                            unselectedIcon = tab.unselectedIcon,
                            selected = selected,
                            testTag = tab.testTag,
                            onClick = { navigateToTab(tab.route) }
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            if (isExpanded) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)) {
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
                            label = { Text(text = stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = MapRoute,
                modifier = Modifier.fillMaxSize()
            ) {
                composable<MapRoute> {
                    MapRadarScreen(
                        isExpandedScreen = isExpanded,
                        isApiKeyConfigured = viewModel.isMapsApiKeyConfigured,
                        hasLocationPermission = hasLocationPermission,
                        hasNotificationPermission = hasNotificationPermission,
                        canUseFullScreenIntent = canUseFullScreenIntent,
                        userLocation = userLocation,
                        selectedTarget = selectedTarget,
                        tripState = tripState,
                        activeRoute = activeRoute,
                        routeProfile = routeProfile,
                        isRouting = isRouting,
                        isOfflineSearchMode = isOfflineSearchMode,
                        searchQuery = searchQuery,
                        predictions = predictions,
                        isSearching = isSearching,
                        isResolvingPin = isResolvingPin,
                        savedStops = savedDestinations,
                        preferences = preferences,
                        cameraFocusEvent = viewModel.cameraFocusEvent,
                        onSearchQueryChange = viewModel::onSearchQueryChanged,
                        onClearSearch = viewModel::clearSearch,
                        onSelectPrediction = viewModel::selectPrediction,
                        onSelectSavedStop = viewModel::loadSavedDestination,
                        onMapPinSelected = viewModel::onMapPinSelected,
                        onRadiusChange = viewModel::updateTargetRadius,
                        onClearTarget = viewModel::clearSelectedTarget,
                        onSaveStop = { label -> viewModel.saveCurrentTarget(label) },
                        onSaveAndScheduleStop = { label ->
                            viewModel.saveCurrentTarget(label) { saved ->
                                preselectedStopForSchedule = saved
                                navigateToTab(SchedulesRoute)
                            }
                        },
                        onArmAlarm = {
                            if (!hasLocationPermission) {
                                requestLocationAction()
                            } else {
                                viewModel.armCurrentTarget(context)
                            }
                        },
                        onDisarmAlarm = { viewModel.disarmAlarm(context) },
                        onSnoozeAlarm = { viewModel.snoozeAlarm(context) },
                        onDismissRinging = { viewModel.dismissAlarm(context) },
                        onRecenterLocation = {
                            viewModel.refreshUserLocation(context, centerCamera = true)
                        },
                        onRouteProfileChange = viewModel::setRouteProfile,
                        onCycleMapStyle = viewModel::cycleOsmMapStyle,
                        onDownloadOfflineArea = viewModel::downloadCurrentAreaOffline,
                        onRequestLocationPermission = requestLocationAction,
                        onRequestNotificationPermission = requestNotificationAction
                    )
                }

                composable<SchedulesRoute> {
                    SchedulesScreen(
                        schedules = scheduledTrips,
                        savedStops = savedDestinations,
                        selectedMapTarget = selectedTarget,
                        defaultRadiusMeters = preferences.defaultRadiusMeters,
                        canScheduleExactAlarms = canScheduleExactAlarms,
                        preselectedStopForNewSchedule = preselectedStopForSchedule,
                        onClearPreselectedStop = { preselectedStopForSchedule = null },
                        onSaveSchedule = viewModel::saveScheduledTrip,
                        onToggleSchedule = viewModel::toggleScheduledTrip,
                        onDeleteSchedule = viewModel::deleteScheduledTrip,
                        onArmNow = { schedule ->
                            if (!hasLocationPermission) {
                                requestLocationAction()
                            } else {
                                viewModel.armScheduledTrip(context, schedule)
                                navigateToTab(MapRoute)
                            }
                        },
                        onOpenExactAlarmSettings = { openExactAlarmSettings(context) },
                        onNavigateToMap = { navigateToTab(MapRoute) }
                    )
                }

                composable<SavedRoute> {
                    SavedDestinationsScreen(
                        savedStops = savedDestinations,
                        tripLogs = tripLogs,
                        onLoadOnMap = { stop ->
                            viewModel.loadSavedDestination(stop)
                            navigateToTab(MapRoute)
                        },
                        onArmStop = { stop ->
                            if (!hasLocationPermission) {
                                requestLocationAction()
                            } else {
                                viewModel.armSavedDestination(context, stop)
                                navigateToTab(MapRoute)
                            }
                        },
                        onScheduleStop = { stop ->
                            preselectedStopForSchedule = stop
                            navigateToTab(SchedulesRoute)
                        },
                        onTogglePin = viewModel::togglePinDestination,
                        onRenameStop = viewModel::renameDestination,
                        onDeleteStop = viewModel::deleteDestination,
                        onClearHistory = viewModel::clearTripHistory
                    )
                }

                composable<SettingsRoute> {
                    SettingsScreen(
                        preferences = preferences,
                        isPreviewPlaying = isPreviewPlaying,
                        hasLocationPermission = hasLocationPermission,
                        hasBackgroundLocationPermission = hasBackgroundLocationPermission,
                        hasNotificationPermission = hasNotificationPermission,
                        canUseFullScreenIntent = canUseFullScreenIntent,
                        canScheduleExactAlarms = canScheduleExactAlarms,
                        isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                        onDefaultRadiusChange = viewModel::setDefaultRadiusMeters,
                        onPickSystemRingtone = launchRingtonePicker,
                        onPickCustomAudioFile = {
                            runCatching {
                                customAudioLauncher.launch(arrayOf("audio/*"))
                            }.onFailure {
                                viewModel.showMessage("No audio file picker is available on this device.")
                            }
                        },
                        onResetDefaultRingtone = {
                            viewModel.setRingtone(null, context.getString(R.string.settings_ringtone_default))
                        },
                        onVibrationPatternChange = viewModel::setVibrationPattern,
                        onToggleAlarmPreview = viewModel::toggleAlarmPreview,
                        onStopAlarmPreview = viewModel::stopAlarmPreview,
                        onVolumeRampChange = viewModel::setGradualVolumeRamp,
                        onHeadphoneAwareChange = viewModel::setHeadphoneAware,
                        onAccuracyBufferChange = viewModel::setAccuracyBufferEnabled,
                        onBatteryEfficientModeChange = viewModel::setBatteryEfficientMode,
                        onSnoozeMinutesChange = viewModel::setSnoozeMinutes,
                        onThemeModeChange = viewModel::setThemeMode,
                        onMapProviderChange = viewModel::setMapProvider,
                        onOsmMapStyleChange = viewModel::setOsmMapStyle,
                        onRequestLocationPermission = requestLocationAction,
                        onRequestBackgroundLocationPermission = requestBackgroundLocationAction,
                        onRequestNotificationPermission = requestNotificationAction,
                        onOpenExactAlarmSettings = { openExactAlarmSettings(context) },
                        onOpenBatteryOptimizationSettings = { openBatteryOptimizationSettings(context) }
                    )
                }
            }
        }
    }
}

private fun checkNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun checkFullScreenIntentPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.canUseFullScreenIntent() ?: true
    } else {
        true
    }
}

private fun resolveAudioDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
    }.getOrNull()?.takeIf { it.isNotBlank() }
}
