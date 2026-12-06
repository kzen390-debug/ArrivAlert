package com.example.data.model

import com.google.android.gms.maps.model.LatLng
import java.util.Locale
import kotlin.math.max

enum class AppThemeMode(val displayName: String) {
    NIGHT_COMMUTE("Commuter Night"),
    DAYLIGHT("Transit Daylight"),
    SYSTEM("Follow System")
}

enum class MapProvider(val displayName: String) {
    OPEN_STREET_MAP("OpenStreetMap (Free)"),
    GOOGLE_MAPS("Google Maps")
}

enum class OsmMapStyle(val displayName: String) {
    VOYAGER("Voyager (Clean)"),
    DARK_MATTER("Dark Matter"),
    STANDARD_OSM("OpenStreetMap"),
    AUTO_THEME("Auto (Theme)")
}

enum class RouteProfile(val displayName: String, val osrmProfile: String) {
    DRIVING("Drive / Transit", "driving"),
    WALKING("Walk", "foot")
}

data class RouteStep(
    val instruction: String,
    val roadName: String,
    val distanceMeters: Float,
    val location: LatLng
)

data class NavigationRoute(
    val points: List<LatLng>,
    val distanceMeters: Float,
    val durationSeconds: Long,
    val steps: List<RouteStep>,
    val profile: RouteProfile,
    val isOfflineFallback: Boolean = false
)

enum class TripOutcome {
    TRIGGERED,
    CANCELLED,
    SNOOZED
}

enum class VibrationPattern(
    val displayName: String,
    val timings: LongArray,
    val amplitudes: IntArray
) {
    GENTLE_PULSE(
        displayName = "Gentle Pulse",
        timings = longArrayOf(0L, 450L, 450L, 450L, 650L),
        amplitudes = intArrayOf(0, 175, 0, 175, 0)
    ),
    RAPID_TRANSIT(
        displayName = "Rapid Transit",
        timings = longArrayOf(0L, 220L, 140L, 220L, 140L, 220L, 400L),
        amplitudes = intArrayOf(0, 255, 0, 255, 0, 255, 0)
    ),
    HEARTBEAT(
        displayName = "Heartbeat",
        timings = longArrayOf(0L, 140L, 120L, 240L, 620L),
        amplitudes = intArrayOf(0, 210, 0, 255, 0)
    ),
    CONTINUOUS(
        displayName = "Continuous",
        timings = longArrayOf(0L, 800L, 200L),
        amplitudes = intArrayOf(0, 255, 0)
    ),
    OFF(
        displayName = "Off",
        timings = longArrayOf(),
        amplitudes = intArrayOf()
    )
}

enum class GpsTrackingTier(
    val label: String,
    val intervalMillis: Long,
    val minUpdateIntervalMillis: Long,
    val isHighAccuracy: Boolean
) {
    ECO_FAR(
        label = "Eco • 60s",
        intervalMillis = 60_000L,
        minUpdateIntervalMillis = 30_000L,
        isHighAccuracy = false
    ),
    BALANCED_MID(
        label = "Mid • 20s",
        intervalMillis = 20_000L,
        minUpdateIntervalMillis = 10_000L,
        isHighAccuracy = false
    ),
    HIGH_APPROACH(
        label = "Approach • 4s",
        intervalMillis = 4_000L,
        minUpdateIntervalMillis = 2_000L,
        isHighAccuracy = true
    ),
    PRECISION(
        label = "Precision • 4s",
        intervalMillis = 4_000L,
        minUpdateIntervalMillis = 2_000L,
        isHighAccuracy = true
    )
}

data class DestinationTarget(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val savedDestinationId: Long? = null
)

data class PlacePredictionItem(
    val placeId: String,
    val primaryText: String,
    val secondaryText: String,
    val isOfflineResult: Boolean = false
)

data class AlarmPreferences(
    val defaultRadiusMeters: Int = 500,
    val vibrationPattern: VibrationPattern = VibrationPattern.RAPID_TRANSIT,
    val gradualVolumeRamp: Boolean = true,
    val headphoneAware: Boolean = true,
    val accuracyBufferEnabled: Boolean = true,
    val batteryEfficientMode: Boolean = true,
    val snoozeMinutes: Int = 2,
    val ringtoneUri: String? = null,
    val ringtoneTitle: String = "System Default Alarm",
    val themeMode: AppThemeMode = AppThemeMode.NIGHT_COMMUTE,
    val mapProvider: MapProvider = MapProvider.OPEN_STREET_MAP,
    val osmMapStyle: OsmMapStyle = OsmMapStyle.STANDARD_OSM
)

sealed interface ActiveTripState {
    data object Idle : ActiveTripState

    data class Armed(
        val target: DestinationTarget,
        val currentDistanceMeters: Float? = null,
        val accuracyMeters: Float? = null,
        val currentLatitude: Double? = null,
        val currentLongitude: Double? = null,
        val speedMetersPerSecond: Float? = null,
        val etaSeconds: Long? = null,
        val gpsTier: GpsTrackingTier = GpsTrackingTier.HIGH_APPROACH,
        val armedAtMillis: Long = System.currentTimeMillis()
    ) : ActiveTripState

    data class Snoozed(
        val target: DestinationTarget,
        val snoozeUntilMillis: Long,
        val currentDistanceMeters: Float? = null,
        val currentLatitude: Double? = null,
        val currentLongitude: Double? = null
    ) : ActiveTripState

    data class Ringing(
        val target: DestinationTarget,
        val arrivedDistanceMeters: Float,
        val triggeredAtMillis: Long = System.currentTimeMillis()
    ) : ActiveTripState
}

fun computeGpsTrackingTier(
    distanceMeters: Float?,
    radiusMeters: Int,
    batteryEfficientMode: Boolean
): GpsTrackingTier {
    if (!batteryEfficientMode) return GpsTrackingTier.PRECISION
    if (distanceMeters == null) return GpsTrackingTier.HIGH_APPROACH

    val approachCutoff = max(1500f, radiusMeters * 2.5f)
    val farCutoff = max(5000f, radiusMeters * 6f)

    return when {
        distanceMeters > farCutoff -> GpsTrackingTier.ECO_FAR
        distanceMeters > approachCutoff -> GpsTrackingTier.BALANCED_MID
        else -> GpsTrackingTier.HIGH_APPROACH
    }
}

fun formatDistance(meters: Float): String {
    return if (meters < 1000f) {
        "${meters.toInt().coerceAtLeast(0)} m"
    } else {
        String.format(Locale.US, "%.1f km", meters / 1000f)
    }
}

fun formatRadius(radiusMeters: Int): String {
    return if (radiusMeters < 1000) {
        "$radiusMeters m"
    } else {
        String.format(Locale.US, "%.1f km", radiusMeters / 1000f)
    }
}

fun formatEta(etaSeconds: Long?): String {
    if (etaSeconds == null || etaSeconds <= 0L) return "Stationary"
    val totalMinutes = ((etaSeconds + 30L) / 60L).coerceAtLeast(1L)
    return if (totalMinutes < 60L) {
        "~$totalMinutes min"
    } else {
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        if (mins == 0L) "~${hours}h" else "~${hours}h ${mins}m"
    }
}

fun formatSpeed(speedMetersPerSecond: Float?): String {
    if (speedMetersPerSecond == null || speedMetersPerSecond < 0.8f) return "0 km/h"
    val kmh = (speedMetersPerSecond * 3.6f).toInt()
    return "$kmh km/h"
}
