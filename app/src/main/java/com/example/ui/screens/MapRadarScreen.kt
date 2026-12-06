package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SavedDestinationEntity
import com.example.data.model.ActiveTripState
import com.example.data.model.AlarmPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.DestinationTarget
import com.example.data.model.MapProvider
import com.example.data.model.NavigationRoute
import com.example.data.model.PlacePredictionItem
import com.example.data.model.RouteProfile
import com.example.data.model.formatDistance
import com.example.data.model.formatEta
import com.example.data.repository.RoutingMath
import com.example.ui.components.ActiveTripHudCard
import com.example.ui.components.ApiKeyWarningCard
import com.example.ui.components.DestinationSetupCard
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassStatusBadge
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
import kotlin.math.abs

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
    activeRoute: NavigationRoute?,
    routeProfile: RouteProfile,
    isRouting: Boolean,
    isOfflineSearchMode: Boolean,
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
    onRouteProfileChange: (RouteProfile) -> Unit,
    onCycleMapStyle: () -> Unit,
    onDownloadOfflineArea: () -> Unit,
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
        else -> userLocation
    }

    val initialCenter = activeTarget?.let { LatLng(it.latitude, it.longitude) }
        ?: userLocation
        ?: LatLng(0.0, 0.0)
    val initialZoom = if (activeTarget != null || userLocation != null) 14.5f else 2f

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(initialCenter, initialZoom)
    }
    val coroutineScope = rememberCoroutineScope()
    var hasCenteredOnce by remember { mutableStateOf(false) }
    val googleCameraGate = remember(preferences.mapProvider) { MapCameraRequestGate<MapCameraFocusRequest>() }
    var isGoogleMapLoaded by remember(preferences.mapProvider) { mutableStateOf(false) }

    var osmMapOrientation by remember { mutableFloatStateOf(0f) }
    var resetNorthTrigger by remember { mutableIntStateOf(0) }

    fun applyCameraRequest(request: MapCameraFocusRequest) {
        coroutineScope.launch {
            runCatching {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngZoom(request.latLng, request.zoom),
                    450
                )
            }
        }
    }

    fun requestCameraFocus(latLng: LatLng, zoom: Float) {
        if (preferences.mapProvider != MapProvider.GOOGLE_MAPS) return
        val ready = googleCameraGate.request(MapCameraFocusRequest(latLng, zoom))
        if (ready != null) {
            applyCameraRequest(ready)
        }
    }



    LaunchedEffect(userLocation, preferences.mapProvider) {
        if (preferences.mapProvider == MapProvider.GOOGLE_MAPS &&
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
                    osmMapStyle = preferences.osmMapStyle,
                    userLocation = userLocation,
                    activeTarget = activeTarget,
                    tripState = tripState,
                    activeRoute = activeRoute,
                    cameraFocusEvent = cameraFocusEvent,
                    resetNorthTrigger = resetNorthTrigger,
                    onOrientationChanged = { angle -> osmMapOrientation = angle },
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
                        zoomControlsEnabled = false,
                        myLocationButtonEnabled = false,
                        compassEnabled = true,
                        rotationGesturesEnabled = true,
                        tiltGesturesEnabled = true,
                        mapToolbarEnabled = false
                    ),
                    onMapLoaded = {
                        if (!isGoogleMapLoaded) {
                            isGoogleMapLoaded = true
                            val pending = googleCameraGate.onMapLoaded()
                            if (pending != null) {
                                applyCameraRequest(pending)
                            }
                        }
                    },
                    onMapClick = { latLng ->
                        if (tripState is ActiveTripState.Idle) {
                            onMapPinSelected(latLng)
                        }
                    },
                    onMapLongClick = { latLng ->
                        if (tripState is ActiveTripState.Idle) {
                            onMapPinSelected(latLng)
                        }
                    }
                ) {
                    if (activeTarget != null) {
                        val targetLatLng = LatLng(activeTarget.latitude, activeTarget.longitude)
                        val accent = when (tripState) {
                            is ActiveTripState.Armed -> MaterialTheme.colorScheme.secondary
                            is ActiveTripState.Ringing -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }

                        if (activeRoute != null && activeRoute.points.size >= 2) {
                            val routeColor = if (tripState is ActiveTripState.Armed) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                Color(0xFF2563EB)
                            }
                            Polyline(
                                points = activeRoute.points,
                                color = routeColor.copy(alpha = 0.28f),
                                width = 22f
                            )
                            Polyline(
                                points = activeRoute.points,
                                color = routeColor,
                                width = 10f,
                                pattern = if (activeRoute.isOfflineFallback) listOf(Dash(26f), Gap(16f)) else null
                            )
                        }

                        Circle(
                            center = targetLatLng,
                            radius = activeTarget.radiusMeters.toDouble(),
                            fillColor = accent.copy(alpha = 0.18f),
                            strokeColor = accent,
                            strokeWidth = 5f
                        )

                        Marker(
                            state = MarkerState(position = targetLatLng),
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
                    }
                }
            }

            // Right-side Glass Map Controls: Compass (when rotated) + Map Style Switcher + Recenter
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = if (isExpandedScreen) 24.dp else 18.dp)
            ) {
                if (preferences.mapProvider == MapProvider.OPEN_STREET_MAP && abs(osmMapOrientation) > 2f) {
                    SmallFloatingActionButton(
                        onClick = { resetNorthTrigger++ },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                        contentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.testTag("compass_reset_north_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Explore,
                            contentDescription = "Reset map to North",
                            modifier = Modifier.rotate(osmMapOrientation)
                        )
                    }
                }

                if (preferences.mapProvider == MapProvider.OPEN_STREET_MAP) {
                    SmallFloatingActionButton(
                        onClick = onDownloadOfflineArea,
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                        contentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.testTag("download_offline_area_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DownloadForOffline,
                            contentDescription = "Download area for offline use"
                        )
                    }

                    SmallFloatingActionButton(
                        onClick = onCycleMapStyle,
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("cycle_map_style_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = "Switch map style"
                        )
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
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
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
    }

    val topOverlaysContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

            AnimatedVisibility(visible = isOfflineSearchMode && searchQuery.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Offline mode • Searching saved stops, cached places & GPS coordinates",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Road-Following Route Guidance & Auto-Rerouting Banner
            if (activeTarget != null && (activeRoute != null || isRouting)) {
                RouteGuidanceBanner(
                    route = activeRoute,
                    routeProfile = routeProfile,
                    isRouting = isRouting,
                    livePosition = livePosition,
                    isArmed = tripState is ActiveTripState.Armed,
                    onProfileChange = onRouteProfileChange
                )
            }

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
        }
    }

    val bottomPanelContent: @Composable () -> Unit = {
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
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                        tonalElevation = 4.dp,
                        border = BorderStroke(
                            1.dp,
                            Color.White.copy(alpha = 0.20f)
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
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(16.dp)
                ) {
                    topOverlaysContent()
                    Spacer(modifier = Modifier.weight(1f))
                    bottomPanelContent()
                }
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
                topOverlaysContent()
                bottomPanelContent()
            }
        }
    }
}

@Composable
private fun RouteGuidanceBanner(
    route: NavigationRoute?,
    routeProfile: RouteProfile,
    isRouting: Boolean,
    livePosition: LatLng?,
    isArmed: Boolean,
    onProfileChange: (RouteProfile) -> Unit
) {
    val nextStep = remember(route, livePosition) {
        route?.let { RoutingMath.findNextStep(livePosition, it.steps) }
    }

    GlassCard(
        accentTint = if (isArmed) MaterialTheme.colorScheme.secondary else Color(0xFF2563EB),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("route_guidance_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (isRouting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Navigation,
                        contentDescription = null,
                        tint = if (isArmed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isRouting -> "Calculating road route…"
                            nextStep != null -> nextStep.instruction
                            else -> "Road route ready"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (route != null) {
                        val suffix = if (route.isOfflineFallback) " • Direct path" else " • Auto-reroute on"
                        Text(
                            text = "${formatDistance(route.distanceMeters)} • ${formatEta(route.durationSeconds)}$suffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!isArmed) {
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RouteProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = routeProfile == profile,
                            onClick = { onProfileChange(profile) },
                            label = {
                                Icon(
                                    imageVector = if (profile == RouteProfile.DRIVING) {
                                        Icons.Filled.DirectionsCar
                                    } else {
                                        Icons.Filled.DirectionsWalk
                                    },
                                    contentDescription = profile.displayName,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            } else if (route != null && !route.isOfflineFallback) {
                Spacer(modifier = Modifier.width(6.dp))
                GlassStatusBadge(
                    text = "LIVE ROUTE",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

private data class MapCameraFocusRequest(
    val latLng: LatLng,
    val zoom: Float
)

fun openFullScreenIntentSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
