package com.example.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import com.example.data.model.ActiveTripState
import com.example.data.model.DestinationTarget
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.flow.SharedFlow
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.io.File

private data class OsmRenderSnapshot(
    val activeTarget: DestinationTarget?,
    val liveLat: Double?,
    val liveLng: Double?,
    val showRouteLine: Boolean,
    val accentArgb: Int,
    val secondaryArgb: Int
)

@Composable
fun OsmRadarMap(
    isDarkMap: Boolean,
    userLocation: LatLng?,
    activeTarget: DestinationTarget?,
    tripState: ActiveTripState,
    cameraFocusEvent: SharedFlow<LatLng>,
    onMapPinSelected: (LatLng) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentTripState by rememberUpdatedState(tripState)
    val currentOnPinSelected by rememberUpdatedState(onMapPinSelected)

    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val secondaryArgb = MaterialTheme.colorScheme.secondary.toArgb()
    val errorArgb = MaterialTheme.colorScheme.error.toArgb()
    val surfaceArgb = MaterialTheme.colorScheme.surface.toArgb()

    val darkTransitFilter = remember { createDarkTransitFilter() }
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
    var lastAppliedDarkMode by remember { mutableStateOf<Boolean?>(null) }
    var lastRenderedSnapshot by remember { mutableStateOf<OsmRenderSnapshot?>(null) }

    val mapView = remember {
        ensureOsmdroidConfigured(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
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

    var hasCenteredOnce by remember { mutableStateOf(false) }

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

            if (lastAppliedDarkMode != isDarkMap) {
                lastAppliedDarkMode = isDarkMap
                runCatching {
                    view.overlayManager.tilesOverlay.setColorFilter(
                        if (isDarkMap) darkTransitFilter else null
                    )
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

            val showRouteLine = tripState is ActiveTripState.Armed || tripState is ActiveTripState.Snoozed
            val snapshot = OsmRenderSnapshot(
                activeTarget = activeTarget,
                liveLat = livePosition?.latitude,
                liveLng = livePosition?.longitude,
                showRouteLine = showRouteLine,
                accentArgb = accentArgb,
                secondaryArgb = secondaryArgb
            )

            if (snapshot != lastRenderedSnapshot) {
                lastRenderedSnapshot = snapshot
                runCatching {
                    view.overlays.clear()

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
                        val circlePolygon = Polygon(view).apply {
                            points = Polygon.pointsAsCircle(
                                targetGeo,
                                activeTarget.radiusMeters.toDouble()
                            )
                            fillPaint.color = withAlpha(accentArgb, 46)
                            outlinePaint.color = accentArgb
                            outlinePaint.strokeWidth = 5f
                        }
                        view.overlays.add(circlePolygon)

                        if (livePosition != null && showRouteLine) {
                            val routeLine = Polyline(view).apply {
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
                            view.overlays.add(routeLine)
                        }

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

private fun createDarkTransitFilter(): ColorMatrixColorFilter {
    val matrix = ColorMatrix(
        floatArrayOf(
            0.5748f, -1.4304f, -0.1444f, 0f, 251f,
            -0.4252f, -0.4304f, -0.1444f, 0f, 257f,
            -0.4252f, -1.4304f, 0.8556f, 0f, 268f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    return ColorMatrixColorFilter(matrix)
}

private fun ensureOsmdroidConfigured(context: Context) {
    runCatching {
        val appCtx = context.applicationContext
        val config = Configuration.getInstance()
        if (config.osmdroidTileCache == null || config.userAgentValue.isNullOrBlank()) {
            val prefs = appCtx.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
            val baseDir = File(appCtx.cacheDir, "osmdroid").apply { mkdirs() }
            val tileCacheDir = File(baseDir, "tiles").apply { mkdirs() }
            config.load(appCtx, prefs)
            config.userAgentValue = "ArrivAlarm/1.0 (${appCtx.packageName})"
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
