package com.example.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.data.model.ActiveTripState
import com.example.data.model.DestinationTarget
import com.example.data.model.NavigationRoute
import com.example.data.model.OsmMapStyle
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.flow.SharedFlow
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay
import java.io.File

private val CARTO_VOYAGER_TILE_SOURCE: OnlineTileSourceBase = XYTileSource(
    "CartoVoyager",
    0,
    20,
    256,
    ".png",
    arrayOf(
        "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
        "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
        "https://c.basemaps.cartocdn.com/rastertiles/voyager/",
        "https://d.basemaps.cartocdn.com/rastertiles/voyager/"
    ),
    "© OpenStreetMap contributors © CARTO"
)

private val CARTO_DARK_MATTER_TILE_SOURCE: OnlineTileSourceBase = XYTileSource(
    "CartoDarkMatter",
    0,
    20,
    256,
    ".png",
    arrayOf(
        "https://a.basemaps.cartocdn.com/dark_all/",
        "https://b.basemaps.cartocdn.com/dark_all/",
        "https://c.basemaps.cartocdn.com/dark_all/",
        "https://d.basemaps.cartocdn.com/dark_all/"
    ),
    "© OpenStreetMap contributors © CARTO"
)

private data class OsmRenderSnapshot(
    val activeTarget: DestinationTarget?,
    val liveLat: Double?,
    val liveLng: Double?,
    val routePointsHash: Int,
    val routeOffline: Boolean,
    val accentArgb: Int,
    val secondaryArgb: Int
)

@Composable
fun OsmRadarMap(
    isDarkMap: Boolean,
    osmMapStyle: OsmMapStyle,
    userLocation: LatLng?,
    activeTarget: DestinationTarget?,
    tripState: ActiveTripState,
    activeRoute: NavigationRoute?,
    cameraFocusEvent: SharedFlow<LatLng>,
    resetNorthTrigger: Int,
    onOrientationChanged: (Float) -> Unit,
    onMapPinSelected: (LatLng) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentTripState by rememberUpdatedState(tripState)
    val currentOnPinSelected by rememberUpdatedState(onMapPinSelected)
    val currentOnOrientationChanged by rememberUpdatedState(onOrientationChanged)

    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val secondaryArgb = MaterialTheme.colorScheme.secondary.toArgb()
    val errorArgb = MaterialTheme.colorScheme.error.toArgb()
    val surfaceArgb = MaterialTheme.colorScheme.surface.toArgb()

    val userDotDrawable = remember(secondaryArgb, surfaceArgb) {
        createDotDrawable(context, secondaryArgb, surfaceArgb, radiusPx = 14)
    }
    val primaryTargetDot = remember(primaryArgb, surfaceArgb) {
        createDotDrawable(context, primaryArgb, surfaceArgb, radiusPx = 18)
    }
    val armedTargetDot = remember(secondaryArgb, surfaceArgb) {
        createDotDrawable(context, secondaryArgb, surfaceArgb, radiusPx = 18)
    }
    val ringingTargetDot = remember(errorArgb, surfaceArgb) {
        createDotDrawable(context, errorArgb, surfaceArgb, radiusPx = 18)
    }

    var isLayoutReady by remember { mutableStateOf(false) }
    var isDisposed by remember { mutableStateOf(false) }
    var pendingFocus by remember { mutableStateOf<Pair<GeoPoint, Double>?>(null) }
    var lastAppliedTileKey by remember { mutableStateOf<String?>(null) }
    var lastRenderedSnapshot by remember { mutableStateOf<OsmRenderSnapshot?>(null) }

    val mapView = remember {
        ensureOsmdroidConfigured(context)
        MapView(context).apply {
            setTileSource(CARTO_VOYAGER_TILE_SOURCE)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 2.5
            maxZoomLevel = 19.5

            val initialGeo = activeTarget?.let { GeoPoint(it.latitude, it.longitude) }
                ?: userLocation?.let { GeoPoint(it.latitude, it.longitude) }
                ?: GeoPoint(20.0, 0.0)
            val initialZoom = if (activeTarget != null || userLocation != null) 14.5 else 3.0
            controller.setZoom(initialZoom)
            controller.setCenter(initialGeo)

            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    currentOnOrientationChanged(mapOrientation)
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    currentOnOrientationChanged(mapOrientation)
                    return false
                }
            })

            addOnFirstLayoutListener { _, _, _, _, _ ->
                isLayoutReady = true
                val pending = pendingFocus
                if (pending != null && !isDisposed) {
                    pendingFocus = null
                    post {
                        if (!isDisposed && isAttachedToWindow) {
                            runCatching {
                                controller.setZoom(pending.second)
                                controller.animateTo(pending.first)
                            }
                        }
                    }
                }
            }
        }
    }

    val rotationOverlay = remember(mapView) {
        RotationGestureOverlay(mapView).apply {
            isEnabled = true
        }
    }

    var hasCenteredOnce by remember { mutableStateOf(false) }

    LaunchedEffect(resetNorthTrigger) {
        if (resetNorthTrigger > 0 && !isDisposed) {
            runCatching {
                mapView.setMapOrientation(0f, true)
                mapView.invalidate()
                currentOnOrientationChanged(0f)
            }
        }
    }

    LaunchedEffect(userLocation, isLayoutReady) {
        if (userLocation != null && !hasCenteredOnce && activeTarget == null) {
            hasCenteredOnce = true
            val geo = GeoPoint(userLocation.latitude, userLocation.longitude)
            if (isLayoutReady && mapView.isAttachedToWindow && !isDisposed) {
                runCatching {
                    mapView.controller.animateTo(geo, 14.5, 450L)
                }
            } else {
                pendingFocus = geo to 14.5
            }
        }
    }

    LaunchedEffect(cameraFocusEvent) {
        cameraFocusEvent.collect { targetLatLng ->
            val geo = GeoPoint(targetLatLng.latitude, targetLatLng.longitude)
            if (isLayoutReady && mapView.isAttachedToWindow && !isDisposed) {
                runCatching {
                    mapView.controller.animateTo(geo, 15.0, 450L)
                }
            } else {
                pendingFocus = geo to 15.0
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        isDisposed = false
        val observer = LifecycleEventObserver { _, event ->
            if (isDisposed) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { mapView.onResume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { mapView.onPause() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            isDisposed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mapView.controller.stopAnimation(false) }
            runCatching { mapView.overlays.clear() }
            runCatching { mapView.onDetach() }
        }
    }

    AndroidView(
        factory = { mapView },
        update = { view ->
            if (isDisposed) return@AndroidView

            // Apply genuine dark/light map tile sources — NEVER invert colors!
            val tileKey = "${osmMapStyle.name}_$isDarkMap"
            if (lastAppliedTileKey != tileKey) {
                lastAppliedTileKey = tileKey
                val chosenSource = when (osmMapStyle) {
                    OsmMapStyle.VOYAGER -> CARTO_VOYAGER_TILE_SOURCE
                    OsmMapStyle.DARK_MATTER -> CARTO_DARK_MATTER_TILE_SOURCE
                    OsmMapStyle.STANDARD_OSM -> TileSourceFactory.MAPNIK
                    OsmMapStyle.AUTO_THEME -> if (isDarkMap) CARTO_DARK_MATTER_TILE_SOURCE else CARTO_VOYAGER_TILE_SOURCE
                }
                runCatching {
                    view.overlayManager.tilesOverlay.setColorFilter(null)
                    view.setTileSource(chosenSource)
                    view.invalidate()
                }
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

            val accentArgb = when (tripState) {
                is ActiveTripState.Armed -> secondaryArgb
                is ActiveTripState.Ringing -> errorArgb
                else -> primaryArgb
            }

            val routePoints = activeRoute?.points.orEmpty()
            val routeHash = routePoints.size * 31 +
                (routePoints.firstOrNull()?.hashCode() ?: 0) +
                (routePoints.lastOrNull()?.hashCode() ?: 0)

            val snapshot = OsmRenderSnapshot(
                activeTarget = activeTarget,
                liveLat = livePosition?.latitude,
                liveLng = livePosition?.longitude,
                routePointsHash = routeHash,
                routeOffline = activeRoute?.isOfflineFallback ?: false,
                accentArgb = accentArgb,
                secondaryArgb = secondaryArgb
            )

            if (snapshot != lastRenderedSnapshot) {
                lastRenderedSnapshot = snapshot
                runCatching {
                    view.overlays.clear()

                    // Always keep two-finger rotation enabled
                    view.overlays.add(rotationOverlay)

                    val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                            if (currentTripState is ActiveTripState.Idle) {
                                currentOnPinSelected(LatLng(p.latitude, p.longitude))
                            }
                            return true
                        }

                        override fun longPressHelper(p: GeoPoint): Boolean {
                            if (currentTripState is ActiveTripState.Idle) {
                                currentOnPinSelected(LatLng(p.latitude, p.longitude))
                            }
                            return true
                        }
                    })
                    view.overlays.add(eventsOverlay)

                    if (activeTarget != null) {
                        val targetGeo = GeoPoint(activeTarget.latitude, activeTarget.longitude)

                        // Draw road-following route (both on preview AND while armed!)
                        if (routePoints.size >= 2) {
                            val geoPoints = routePoints.map { GeoPoint(it.latitude, it.longitude) }
                            val routeColor = if (tripState is ActiveTripState.Armed) {
                                secondaryArgb
                            } else {
                                0xFF2563EB.toInt() // Crisp navigation blue for route preview
                            }

                            // Outer translucent glow
                            val glowLine = Polyline(view).apply {
                                setPoints(geoPoints)
                                outlinePaint.color = withAlpha(routeColor, 85)
                                outlinePaint.strokeWidth = 22f
                                outlinePaint.strokeCap = Paint.Cap.ROUND
                                outlinePaint.strokeJoin = Paint.Join.ROUND
                            }
                            view.overlays.add(glowLine)

                            // Crisp inner navigation road path
                            val mainLine = Polyline(view).apply {
                                setPoints(geoPoints)
                                outlinePaint.color = routeColor
                                outlinePaint.strokeWidth = 10f
                                outlinePaint.strokeCap = Paint.Cap.ROUND
                                outlinePaint.strokeJoin = Paint.Join.ROUND
                                if (activeRoute?.isOfflineFallback == true) {
                                    outlinePaint.pathEffect = DashPathEffect(floatArrayOf(26f, 16f), 0f)
                                }
                            }
                            view.overlays.add(mainLine)
                        } else if (livePosition != null && (tripState is ActiveTripState.Armed || tripState is ActiveTripState.Snoozed)) {
                            val fallbackLine = Polyline(view).apply {
                                setPoints(
                                    listOf(
                                        GeoPoint(livePosition.latitude, livePosition.longitude),
                                        targetGeo
                                    )
                                )
                                outlinePaint.color = secondaryArgb
                                outlinePaint.strokeWidth = 9f
                                outlinePaint.pathEffect = DashPathEffect(floatArrayOf(28f, 14f), 0f)
                            }
                            view.overlays.add(fallbackLine)
                        }

                        val circlePolygon = Polygon(view).apply {
                            points = Polygon.pointsAsCircle(
                                targetGeo,
                                activeTarget.radiusMeters.toDouble()
                            )
                            fillPaint.color = withAlpha(accentArgb, 42)
                            outlinePaint.color = accentArgb
                            outlinePaint.strokeWidth = 5f
                        }
                        view.overlays.add(circlePolygon)

                        val targetMarker = Marker(view).apply {
                            position = targetGeo
                            title = activeTarget.name
                            snippet = activeTarget.address
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = when (tripState) {
                                is ActiveTripState.Armed -> armedTargetDot
                                is ActiveTripState.Ringing -> ringingTargetDot
                                else -> primaryTargetDot
                            }
                        }
                        view.overlays.add(targetMarker)
                    }

                    if (livePosition != null) {
                        val userMarker = Marker(view).apply {
                            position = GeoPoint(livePosition.latitude, livePosition.longitude)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = userDotDrawable
                            setInfoWindow(null)
                        }
                        view.overlays.add(userMarker)
                    }

                    view.invalidate()
                }
            }
        },
        modifier = modifier
    )
}

private fun ensureOsmdroidConfigured(context: Context) {
    runCatching {
        val appCtx = context.applicationContext
        val config = Configuration.getInstance()
        if (config.osmdroidTileCache == null || config.userAgentValue.isNullOrBlank()) {
            val prefs = appCtx.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
            val baseDir = File(appCtx.filesDir, "osmdroid").apply { mkdirs() }
            val tileCacheDir = File(baseDir, "tiles").apply { mkdirs() }
            config.load(appCtx, prefs)
            config.userAgentValue = "ArrivAlarm/${BuildConfig.VERSION_NAME} (${appCtx.packageName})"
            config.osmdroidBasePath = baseDir
            config.osmdroidTileCache = tileCacheDir
            config.isDebugMode = false
        }
    }
}

private fun withAlpha(color: Int, alpha: Int): Int {
    return (color and 0x00FFFFFF) or ((alpha and 0xFF) shl 24)
}

private fun createDotDrawable(
    context: Context,
    fillColor: Int,
    ringColor: Int,
    radiusPx: Int
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val scaledRadius = (radiusPx * density).toInt().coerceAtLeast(12)
    val size = scaledRadius * 2 + 8
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val center = size / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(fillColor, 72)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(center, center, scaledRadius.toFloat(), haloPaint)

    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ringColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(center, center, scaledRadius * 0.68f, ringPaint)

    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(center, center, scaledRadius * 0.48f, corePaint)

    return BitmapDrawable(context.resources, bitmap)
}
