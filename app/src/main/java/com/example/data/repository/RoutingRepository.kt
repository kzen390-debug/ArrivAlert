package com.example.data.repository

import android.content.Context
import com.example.BuildConfig
import com.example.data.local.CachedRouteDao
import com.example.data.local.CachedRouteEntity
import org.json.JSONArray
import com.example.data.model.NavigationRoute
import com.example.data.model.RouteProfile
import com.example.data.model.RouteStep
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object RoutingMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(a: LatLng, b: LatLng): Float {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
        return (2 * EARTH_RADIUS_METERS * asin(sqrt(h.coerceIn(0.0, 1.0)))).toFloat()
    }

    /**
     * Computes minimum distance in meters from [point] to any segment of [polyline].
     * Used to trigger Google-Maps-style auto-rerouting when off-route (> 120 m).
     */
    fun distanceToPolylineMeters(point: LatLng, polyline: List<LatLng>): Float {
        if (polyline.isEmpty()) return Float.MAX_VALUE
        if (polyline.size == 1) return haversineMeters(point, polyline.first())

        var minDist = Float.MAX_VALUE
        for (i in 0 until polyline.size - 1) {
            val dist = distanceToSegmentMeters(point, polyline[i], polyline[i + 1])
            if (dist < minDist) minDist = dist
        }
        return minDist
    }

    private fun distanceToSegmentMeters(p: LatLng, v: LatLng, w: LatLng): Float {
        val cosLat = cos(Math.toRadians(p.latitude)).coerceAtLeast(0.01)
        val px = p.longitude * cosLat
        val py = p.latitude
        val vx = v.longitude * cosLat
        val vy = v.latitude
        val wx = w.longitude * cosLat
        val wy = w.latitude

        val dx = wx - vx
        val dy = wy - vy
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-12) return haversineMeters(p, v)

        val t = (((px - vx) * dx + (py - vy) * dy) / lenSq).coerceIn(0.0, 1.0)
        val proj = LatLng(v.latitude + t * (w.latitude - v.latitude), v.longitude + t * (w.longitude - v.longitude))
        return haversineMeters(p, proj)
    }

    fun formatManeuverInstruction(type: String, modifier: String?, roadName: String): String {
        val roadSuffix = if (roadName.isNotBlank()) " onto $roadName" else ""
        val mod = modifier.orEmpty().lowercase(Locale.US)
        return when (type.lowercase(Locale.US)) {
            "depart" -> if (roadName.isNotBlank()) "Head along $roadName" else "Start route"
            "arrive" -> "Arrive at destination"
            "turn", "end of road", "fork", "off ramp", "on ramp" -> when {
                mod.contains("sharp left") -> "Sharp left$roadSuffix"
                mod.contains("slight left") -> "Keep left$roadSuffix"
                mod.contains("left") -> "Turn left$roadSuffix"
                mod.contains("sharp right") -> "Sharp right$roadSuffix"
                mod.contains("slight right") -> "Keep right$roadSuffix"
                mod.contains("right") -> "Turn right$roadSuffix"
                mod.contains("uturn") -> "Make a U-turn$roadSuffix"
                else -> "Continue$roadSuffix"
            }
            "roundabout", "rotary" -> "Take roundabout$roadSuffix"
            "merge" -> "Merge$roadSuffix"
            "continue", "new name" -> if (roadName.isNotBlank()) "Continue on $roadName" else "Continue straight"
            else -> if (roadName.isNotBlank()) "Follow $roadName" else "Continue along route"
        }
    }

    fun findNextStep(currentLocation: LatLng?, steps: List<RouteStep>): RouteStep? {
        if (steps.isEmpty()) return null
        if (currentLocation == null) return steps.firstOrNull()
        // Pick the closest upcoming non-trivial maneuver
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        for (i in steps.indices) {
            val d = haversineMeters(currentLocation, steps[i].location)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return if (bestDist < 45f && bestIdx + 1 < steps.size) {
            steps[bestIdx + 1]
        } else {
            steps[bestIdx]
        }
    }

    fun parseOsrmResponse(jsonText: String, profile: RouteProfile): NavigationRoute? {
        val root = JSONObject(jsonText)
        if (root.optString("code") != "Ok") return null
        val routes = root.optJSONArray("routes") ?: return null
        if (routes.length() == 0) return null
        val route = routes.getJSONObject(0)

        val distance = route.optDouble("distance", 0.0).toFloat()
        val duration = route.optDouble("duration", 0.0).toLong()

        val geometry = route.optJSONObject("geometry") ?: return null
        val coords = geometry.optJSONArray("coordinates") ?: return null
        val points = ArrayList<LatLng>(coords.length())
        for (i in 0 until coords.length()) {
            val pair = coords.optJSONArray(i) ?: continue
            if (pair.length() >= 2) {
                val lon = pair.optDouble(0)
                val lat = pair.optDouble(1)
                points.add(LatLng(lat, lon))
            }
        }
        if (points.size < 2) return null

        val steps = mutableListOf<RouteStep>()
        val legs = route.optJSONArray("legs")
        if (legs != null && legs.length() > 0) {
            val legSteps = legs.getJSONObject(0).optJSONArray("steps")
            if (legSteps != null) {
                for (i in 0 until legSteps.length()) {
                    val s = legSteps.optJSONObject(i) ?: continue
                    val maneuver = s.optJSONObject("maneuver") ?: continue
                    val loc = maneuver.optJSONArray("location") ?: continue
                    if (loc.length() < 2) continue
                    val type = maneuver.optString("type", "")
                    val modifier = maneuver.optString("modifier", "")
                    val roadName = s.optString("name", "").trim()
                    val stepDist = s.optDouble("distance", 0.0).toFloat()
                    steps.add(
                        RouteStep(
                            instruction = formatManeuverInstruction(type, modifier, roadName),
                            roadName = roadName,
                            distanceMeters = stepDist,
                            location = LatLng(loc.optDouble(1), loc.optDouble(0))
                        )
                    )
                }
            }
        }

        return NavigationRoute(
            points = points,
            distanceMeters = distance,
            durationSeconds = duration,
            steps = steps,
            profile = profile,
            isOfflineFallback = false
        )
    }
}

class RoutingRepository(
    private val context: Context,
    private val cachedRouteDao: CachedRouteDao? = null
) {

    suspend fun fetchRoute(
        origin: LatLng,
        destination: LatLng,
        profile: RouteProfile = RouteProfile.DRIVING
    ): NavigationRoute = withContext(Dispatchers.IO) {
        val osrmRoute = runCatching {
            val urlStr = String.format(
                Locale.US,
                "https://router.project-osrm.org/route/v1/%s/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=geojson&steps=true",
                profile.osrmProfile,
                origin.longitude,
                origin.latitude,
                destination.longitude,
                destination.latitude
            )
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "ArrivAlarm/${BuildConfig.VERSION_NAME} (${context.packageName})")
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    RoutingMath.parseOsrmResponse(body, profile)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        if (osrmRoute != null) {
            cacheRouteOffline(origin, destination, osrmRoute)
            return@withContext osrmRoute
        }

        // Offline road route lookup: replay previously downloaded road route if nearby!
        val cachedRoad = findCachedOfflineRoute(origin, destination, profile)
        if (cachedRoad != null) {
            return@withContext cachedRoad
        }

        // Clean offline fallback: straight-line bearing estimate
        val directDist = RoutingMath.haversineMeters(origin, destination)
        val estSpeedMps = if (profile == RouteProfile.WALKING) 1.35f else 8.5f
        val estDuration = (directDist / estSpeedMps).toLong().coerceAtLeast(60L)
        NavigationRoute(
            points = listOf(origin, destination),
            distanceMeters = directDist,
            durationSeconds = estDuration,
            steps = listOf(
                RouteStep(
                    instruction = "Offline mode • Direct path to destination",
                    roadName = "",
                    distanceMeters = directDist,
                    location = destination
                )
            ),
            profile = profile,
            isOfflineFallback = true
        )
    }

    private suspend fun cacheRouteOffline(origin: LatLng, destination: LatLng, route: NavigationRoute) {
        val dao = cachedRouteDao ?: return
        runCatching {
            val ptsArr = JSONArray()
            route.points.forEach { p ->
                ptsArr.put(JSONArray().put(p.latitude).put(p.longitude))
            }
            val stepsArr = JSONArray()
            route.steps.forEach { s ->
                stepsArr.put(
                    JSONObject()
                        .put("i", s.instruction)
                        .put("r", s.roadName)
                        .put("d", s.distanceMeters.toDouble())
                        .put("lat", s.location.latitude)
                        .put("lng", s.location.longitude)
                )
            }
            val key = String.format(
                Locale.US,
                "%s_%.3f_%.3f_%.3f_%.3f",
                route.profile.name,
                origin.latitude,
                origin.longitude,
                destination.latitude,
                destination.longitude
            )
            dao.upsert(
                CachedRouteEntity(
                    routeKey = key,
                    originLat = origin.latitude,
                    originLng = origin.longitude,
                    destLat = destination.latitude,
                    destLng = destination.longitude,
                    profileName = route.profile.name,
                    distanceMeters = route.distanceMeters,
                    durationSeconds = route.durationSeconds,
                    pointsJson = ptsArr.toString(),
                    stepsJson = stepsArr.toString()
                )
            )
            dao.trimOldEntries()
        }
    }

    private suspend fun findCachedOfflineRoute(
        origin: LatLng,
        destination: LatLng,
        profile: RouteProfile
    ): NavigationRoute? {
        val dao = cachedRouteDao ?: return null
        return runCatching {
            val candidates = dao.getByProfile(profile.name)
            val match = candidates.firstOrNull { c ->
                RoutingMath.haversineMeters(origin, LatLng(c.originLat, c.originLng)) < 800f &&
                    RoutingMath.haversineMeters(destination, LatLng(c.destLat, c.destLng)) < 400f
            } ?: return@runCatching null

            val ptsArr = JSONArray(match.pointsJson)
            val points = ArrayList<LatLng>(ptsArr.length())
            for (i in 0 until ptsArr.length()) {
                val p = ptsArr.getJSONArray(i)
                points.add(LatLng(p.getDouble(0), p.getDouble(1)))
            }
            val stepsArr = JSONArray(match.stepsJson)
            val steps = ArrayList<RouteStep>(stepsArr.length())
            for (i in 0 until stepsArr.length()) {
                val s = stepsArr.getJSONObject(i)
                steps.add(
                    RouteStep(
                        instruction = s.optString("i", "Follow saved route"),
                        roadName = s.optString("r", ""),
                        distanceMeters = s.optDouble("d", 0.0).toFloat(),
                        location = LatLng(s.getDouble("lat"), s.getDouble("lng"))
                    )
                )
            }
            if (points.size < 2) return@runCatching null
            NavigationRoute(
                points = points,
                distanceMeters = match.distanceMeters,
                durationSeconds = match.durationSeconds,
                steps = steps,
                profile = profile,
                isOfflineFallback = false
            )
        }.getOrNull()
    }
}
