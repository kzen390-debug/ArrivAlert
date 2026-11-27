package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SavedDestinationEntity
import com.example.data.model.ActiveTripState
import com.example.data.model.AlarmPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.DestinationTarget
import com.example.data.model.MapProvider
import com.example.data.model.PlacePredictionItem
import com.example.ui.components.ActiveTripHudCard
import com.example.ui.components.ApiKeyWarningCard
import com.example.ui.components.DestinationSetupCard
import com.example.ui.components.OsmRadarMap
import com.example.ui.components.PermissionRationaleCard
import com.example.ui.components.QuickSavedStopsStrip
import com.example.ui.components.SearchPlacesOverlay
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

@Composable
fun MapRadarScreen(
    isExpandedScreen: Boolean,
    isApiKeyConfigured: Boolean,
    hasLocationPermission: Boolean,
    hasNotificationPermission: Boolean,
    canUseFullScreenIntent: Boolean,
    userLocation: LatLng?,
    selectedTarget: DestinationTarget?,
    tripState: ActiveTripState,
    searchQuery: String,
    predictions: List<PlacePredictionItem>,
    isSearching: Boolean,
    isResolvingPin: Boolean,
    savedStops: List<SavedDestinationEntity>,
    preferences: AlarmPreferences,
    cameraFocusEvent: SharedFlow<LatLng>,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectPrediction: (PlacePredictionItem) -> Unit,
    onSelectSavedStop: (SavedDestinationEntity) -> Unit,
    onMapPinSelected: (LatLng) -> Unit,
    onRadiusChange: (Int) -> Unit,
    onClearTarget: () -> Unit,
    onSaveStop: (String) -> Unit,
    onArmAlarm: () -> Unit,
    onDisarmAlarm: () -> Unit,
    onSnoozeAlarm: () -> Unit,
    onDismissRinging: () -> Unit,
    onRecenterLocation: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkMap = when (preferences.themeMode) {
        AppThemeMode.NIGHT_COMMUTE -> true
        AppThemeMode.DAYLIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val mapStyle = remember(isDarkMap) {
        runCatching {
            val resId = if (isDarkMap) R.raw.map_style_night else R.raw.map_style_day
            MapStyleOptions.loadRawResourceStyle(context, resId)
        }.getOrNull()
    }

    val activeTarget: DestinationTarget? = when (tripState) {
        is ActiveTripState.Armed -> tripState.target
        is ActiveTripState.Snoozed -> tripState.target
        is ActiveTripState.Ringing -> tripState.target
        ActiveTripState.Idle -> selectedTarget
    }

    val initialCenter = activeTarget?.let { LatLng(it.latitude, it.longitude) }
        ?: userLocation
        ?: LatLng(0.0, 0.0)
    val initialZoom = if (activeTarget != null || userLocation != null) 14.5f else 2f

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(initialCenter, initialZoom)
    }

    var hasCenteredOnce by remember { mutableStateOf(false) }
    val cameraRequestGate = remember(preferences.mapProvider) {
        MapCameraRequestGate<MapCameraFocusRequest>()
    }
    val cameraScope = rememberCoroutineScope()

    fun applyCameraRequest(request: MapCameraFocusRequest) {
        cameraScope.launch {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(request.target, request.zoom)
            )
        }
    }

    fun requestCameraFocus(target: LatLng, zoom: Float) {
        cameraRequestGate.request(MapCameraFocusRequest(target, zoom))
            ?.let(::applyCameraRequest)
    }

    LaunchedEffect(userLocation, activeTarget, preferences.mapProvider) {
        if (
            preferences.mapProvider == MapProvider.GOOGLE_MAPS &&
            userLocation != null &&
            !hasCenteredOnce &&
            activeTarget == null
        ) {
            hasCenteredOnce = true
            requestCameraFocus(userLocation, 14.5f)
        }
    }

    LaunchedEffect(cameraFocusEvent, preferences.mapProvider) {
        if (preferences.mapProvider == MapProvider.GOOGLE_MAPS) {
            cameraFocusEvent.collect { targetLatLng ->
                requestCameraFocus(targetLatLng, 15f)
            }
        }
    }
    val mapContent: @Composable (Modifier) -> Unit = { mapMod ->
        Box(modifier = mapMod) {
            if (preferences.mapProvider == MapProvider.OPEN_STREET_MAP) {
                OsmRadarMap(
                    isDarkMap = isDarkMap,
                    userLocation = userLocation,
                    activeTarget = activeTarget,
                    tripState = tripState,
                    cameraFocusEvent = cameraFocusEvent,
                    onMapPinSelected = onMapPinSelected,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(
                    isMyLocationEnabled = hasLocationPermission,
                    mapStyleOptions = mapStyle
                ),
                uiSettings = MapUiSettings(
                    myLocationButtonEnabled = false,
                    zoomControlsEnabled = false,
                    compassEnabled = true,
                    mapToolbarEnabled = false
                ),
                contentPadding = PaddingValues(bottom = if (isExpandedScreen) 16.dp else 180.dp),
                onMapClick = { latLng ->
                    if (tripState is ActiveTripState.Idle) {
                        onMapPinSelected(latLng)
                    }
                },
                onMapLoaded = {
                    cameraRequestGate.onMapLoaded()?.let(::applyCameraRequest)
                },                onMapLongClick = { latLng ->
                    if (tripState is ActiveTripState.Idle) {
                        onMapPinSelected(latLng)
                    }
                }
            ) {
                if (activeTarget != null) {
                    val targetLatLng = LatLng(activeTarget.latitude, activeTarget.longitude)
                    val markerState = remember { MarkerState(position = targetLatLng) }
                    LaunchedEffect(targetLatLng) {
                        markerState.position = targetLatLng
                    }

                    val circleColor = when (tripState) {
                        is ActiveTripState.Armed -> MaterialTheme.colorScheme.secondary
                        is ActiveTripState.Ringing -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    }

                    Marker(
                        state = markerState,
                        title = activeTarget.name,
                        snippet = activeTarget.address,
                        icon = BitmapDescriptorFactory.defaultMarker(
                            when (tripState) {
                                is ActiveTripState.Armed -> BitmapDescriptorFactory.HUE_CYAN
                                is ActiveTripState.Ringing -> BitmapDescriptorFactory.HUE_RED
                                else -> BitmapDescriptorFactory.HUE_ORANGE
                            }
                        )
                    )

                    Circle(
                        center = targetLatLng,
                        radius = activeTarget.radiusMeters.toDouble(),
                        fillColor = circleColor.copy(alpha = 0.18f),
                        strokeColor = circleColor,
                        strokeWidth = 5f
                    )

                    val livePosition: LatLng? = when (tripState) {
                        is ActiveTripState.Armed -> {
                            val lat = tripState.currentLatitude
                            val lng = tripState.currentLongitude
                            if (lat != null && lng != null) LatLng(lat, lng) else userLocation
                        }
                        is ActiveTripState.Snoozed -> {
                            val lat = tripState.currentLatitude
                            val lng = tripState.currentLongitude
                            if (lat != null && lng != null) LatLng(lat, lng) else userLocation
                        }
                        else -> null
                    }

                    if (livePosition != null) {
                        Polyline(
                            points = listOf(livePosition, targetLatLng),
                            color = MaterialTheme.colorScheme.secondary,
                            width = 10f,
                            pattern = listOf(Dash(28f), Gap(14f))
                        )
                    }
                }
            }
            }

            FloatingActionButton(
                onClick = {
                    if (hasLocationPermission) {
                        onRecenterLocation()
                    } else {
                        onRequestLocationPermission()
                    }
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = if (isExpandedScreen) 24.dp else 16.dp)
                    .size(52.dp)
                    .testTag("recenter_location_fab")
            ) {
                Icon(
                    imageVector = Icons.Filled.MyLocation,
                    contentDescription = stringResource(R.string.recenter_location)
                )
            }
        }
    }

    val controlsContent: @Composable (Modifier) -> Unit = { panelMod ->
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = panelMod
        ) {
            if (!isApiKeyConfigured && preferences.mapProvider == MapProvider.GOOGLE_MAPS) {
                ApiKeyWarningCard()
            }

            SearchPlacesOverlay(
                query = searchQuery,
                predictions = predictions,
                isSearching = isSearching,
                enabled = tripState is ActiveTripState.Idle,
                onQueryChange = onSearchQueryChange,
                onClearSearch = onClearSearch,
                onPredictionClick = onSelectPrediction
            )

            if (tripState is ActiveTripState.Idle && predictions.isEmpty()) {
                QuickSavedStopsStrip(
                    savedStops = savedStops,
                    onSelectStop = onSelectSavedStop
                )
            }

            if (!hasLocationPermission) {
                PermissionRationaleCard(
                    title = stringResource(R.string.permission_location_title),
                    body = stringResource(R.string.permission_location_body),
                    buttonText = stringResource(R.string.grant_permission),
                    onActionClick = onRequestLocationPermission
                )
            } else if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionRationaleCard(
                    title = stringResource(R.string.permission_notifications_title),
                    body = stringResource(R.string.permission_notifications_body),
                    buttonText = stringResource(R.string.grant_permission),
                    onActionClick = onRequestNotificationPermission
                )
            } else if (!canUseFullScreenIntent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                PermissionRationaleCard(
                    title = stringResource(R.string.permission_fullscreen_title),
                    body = stringResource(R.string.permission_fullscreen_body),
                    buttonText = stringResource(R.string.open_settings),
                    onActionClick = { openFullScreenIntentSettings(context) }
                )
            }

            if (isExpandedScreen) {
                Spacer(modifier = Modifier.weight(1f))
            }

            AnimatedContent(
                targetState = Pair(tripState, selectedTarget),
                label = "bottom_panel_transition"
            ) { (state, target) ->
                when {
                    state !is ActiveTripState.Idle -> {
                        ActiveTripHudCard(
                            tripState = state,
                            onCancel = onDisarmAlarm,
                            onSnooze = onSnoozeAlarm,
                            onDismissRinging = onDismissRinging
                        )
                    }
                    target != null -> {
                        DestinationSetupCard(
                            target = target,
                            isResolvingPin = isResolvingPin,
                            onRadiusChange = onRadiusChange,
                            onClearTarget = onClearTarget,
                            onSaveStop = onSaveStop,
                            onArmAlarm = onArmAlarm
                        )
                    }
                    else -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            tonalElevation = 4.dp,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.TouchApp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.pin_on_map_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isExpandedScreen) {
        Row(modifier = modifier.fillMaxSize()) {
            mapContent(
                Modifier
                    .weight(1.35f)
                    .fillMaxHeight()
            )
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                controlsContent(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(16.dp)
                )
            }
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            mapContent(Modifier.fillMaxSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!isApiKeyConfigured && preferences.mapProvider == MapProvider.GOOGLE_MAPS) {
                        ApiKeyWarningCard()
                    }
                    SearchPlacesOverlay(
                        query = searchQuery,
                        predictions = predictions,
                        isSearching = isSearching,
                        enabled = tripState is ActiveTripState.Idle,
                        onQueryChange = onSearchQueryChange,
                        onClearSearch = onClearSearch,
                        onPredictionClick = onSelectPrediction
                    )
                    if (tripState is ActiveTripState.Idle && predictions.isEmpty()) {
                        QuickSavedStopsStrip(
                            savedStops = savedStops,
                            onSelectStop = onSelectSavedStop
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(end = 60.dp.takeIf {
                        tripState is ActiveTripState.Idle && selectedTarget == null
                    } ?: 0.dp)
                ) {
                    if (!hasLocationPermission) {
                        PermissionRationaleCard(
                            title = stringResource(R.string.permission_location_title),
                            body = stringResource(R.string.permission_location_body),
                            buttonText = stringResource(R.string.grant_permission),
                            onActionClick = onRequestLocationPermission
                        )
                    } else if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionRationaleCard(
                            title = stringResource(R.string.permission_notifications_title),
                            body = stringResource(R.string.permission_notifications_body),
                            buttonText = stringResource(R.string.grant_permission),
                            onActionClick = onRequestNotificationPermission
                        )
                    } else if (!canUseFullScreenIntent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        PermissionRationaleCard(
                            title = stringResource(R.string.permission_fullscreen_title),
                            body = stringResource(R.string.permission_fullscreen_body),
                            buttonText = stringResource(R.string.open_settings),
                            onActionClick = { openFullScreenIntentSettings(context) }
                        )
                    }

                    AnimatedContent(
                        targetState = Pair(tripState, selectedTarget),
                        label = "compact_bottom_card"
                    ) { (state, target) ->
                        when {
                            state !is ActiveTripState.Idle -> {
                                ActiveTripHudCard(
                                    tripState = state,
                                    onCancel = onDisarmAlarm,
                                    onSnooze = onSnoozeAlarm,
                                    onDismissRinging = onDismissRinging
                                )
                            }
                            target != null -> {
                                DestinationSetupCard(
                                    target = target,
                                    isResolvingPin = isResolvingPin,
                                    onRadiusChange = onRadiusChange,
                                    onClearTarget = onClearTarget,
                                    onSaveStop = onSaveStop,
                                    onArmAlarm = onArmAlarm
                                )
                            }
                            else -> {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                    tonalElevation = 4.dp,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.TouchApp,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = stringResource(R.string.pin_on_map_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class MapCameraFocusRequest(
    val target: LatLng,
    val zoom: Float
)
fun openFullScreenIntentSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }
    }
}
