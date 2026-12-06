package com.example.data.repository

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.BuildConfig
import com.example.data.local.CachedPlaceDao
import com.example.data.local.CachedPlaceEntity
import com.example.data.local.SavedDestinationDao
import com.example.data.local.TripAlarmLogDao
import com.example.data.model.DestinationTarget
import com.example.data.model.MapProvider
import com.example.data.model.PlacePredictionItem
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.Task
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min

object CoordinateQueryParser {
    private val COORD_REGEX = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*[,\s]+\s*(-?\d+(?:\.\d+)?)\s*$""")

    fun parse(query: String): LatLng? {
        val match = COORD_REGEX.matchEntire(query) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lng = match.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        return LatLng(lat, lng)
    }
}

object FuzzyPlaceMatcher {
    private val SPLIT_REGEX = Regex("""[^a-z0-9]+""")

    /**
     * Scores how well [query] matches [name] + [address] with typo tolerance
     * (e.g. "sti college lalibo" matches "STI College Kalibo").
     * Returns 0 if no match, higher is better.
     */
    fun score(query: String, name: String, address: String): Int {
        val qNorm = query.trim().lowercase(Locale.US)
        if (qNorm.length < 2) return 0
        val nameNorm = name.lowercase(Locale.US)
        val fullNorm = "$nameNorm ${address.lowercase(Locale.US)}"

        if (nameNorm == qNorm) return 1000
        if (nameNorm.startsWith(qNorm)) return 850
        if (nameNorm.contains(qNorm)) return 750
        if (fullNorm.contains(qNorm)) return 600

        val qTokens = qNorm.split(SPLIT_REGEX).filter { it.length >= 2 }
        if (qTokens.isEmpty()) return 0
        val candidateTokens = fullNorm.split(SPLIT_REGEX).filter { it.length >= 2 }
        if (candidateTokens.isEmpty()) return 0

        var matchedCount = 0
        var tokenScore = 0
        for (qt in qTokens) {
            var bestForToken = 0
            for (ct in candidateTokens) {
                when {
                    ct == qt -> bestForToken = maxOf(bestForToken, 120)
                    ct.startsWith(qt) || qt.startsWith(ct) -> bestForToken = maxOf(bestForToken, 95)
                    ct.contains(qt) -> bestForToken = maxOf(bestForToken, 80)
                    qt.length >= 4 && ct.length >= 4 -> {
                        val maxDist = if (qt.length >= 6) 2 else 1
                        val d = levenshtein(qt, ct)
                        if (d <= maxDist) {
                            bestForToken = maxOf(bestForToken, if (d == 1) 75 else 55)
                        }
                    }
                }
            }
            if (bestForToken > 0) {
                matchedCount++
                tokenScore += bestForToken
            }
        }

        val requiredMatches = qTokens.size
        return if (matchedCount >= requiredMatches && matchedCount > 0) {
            tokenScore + (matchedCount * 40)
        } else {
            0
        }
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    fun parsePhotonResponse(jsonText: String): List<Pair<DestinationTarget, String>> {
        val root = JSONObject(jsonText)
        val features = root.optJSONArray("features") ?: return emptyList()
        val out = mutableListOf<Pair<DestinationTarget, String>>()
        for (i in 0 until features.length()) {
            val feat = features.optJSONObject(i) ?: continue
            val geom = feat.optJSONObject("geometry") ?: continue
            val coords = geom.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lon = coords.optDouble(0)
            val lat = coords.optDouble(1)
            val props = feat.optJSONObject("properties") ?: continue

            val name = props.optString("name", "").trim()
            val street = props.optString("street", "").trim()
            val city = props.optString("city", "").trim()
                .ifBlank { props.optString("town", "").trim() }
                .ifBlank { props.optString("municipality", "").trim() }
                .ifBlank { props.optString("county", "").trim() }
            val state = props.optString("state", "").trim()
            val country = props.optString("country", "").trim()
            val osmId = props.optLong("osm_id", i.toLong())

            val addressParts = listOf(street, city, state, country).filter { it.isNotBlank() }.distinct()
            val primary = name.ifBlank { addressParts.firstOrNull().orEmpty() }
            if (primary.isBlank()) continue
            val address = addressParts.joinToString(", ").ifBlank {
                String.format(Locale.US, "%.5f, %.5f", lat, lon)
            }

            out += DestinationTarget(
                name = primary,
                address = address,
                latitude = lat,
                longitude = lon,
                radiusMeters = 500
            ) to "photon_${osmId}_$i"
        }
        return out
    }

    fun parseArcGisResponse(jsonText: String): List<Pair<DestinationTarget, String>> {
        val root = JSONObject(jsonText)
        val candidates = root.optJSONArray("candidates") ?: return emptyList()
        val out = mutableListOf<Pair<DestinationTarget, String>>()
        for (i in 0 until candidates.length()) {
            val c = candidates.optJSONObject(i) ?: continue
            val loc = c.optJSONObject("location") ?: continue
            val lat = loc.optDouble("y", Double.NaN)
            val lon = loc.optDouble("x", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue

            val attrs = c.optJSONObject("attributes")
            val placeName = attrs?.optString("PlaceName", "")?.trim().orEmpty()
            val placeAddr = attrs?.optString("Place_addr", "")?.trim().orEmpty()
            val fallbackAddr = c.optString("address", "").trim()

            val primary = placeName.ifBlank {
                fallbackAddr.substringBefore(",").trim().ifBlank { fallbackAddr }
            }
            if (primary.isBlank()) continue
            val secondary = placeAddr.ifBlank { fallbackAddr }.ifBlank {
                String.format(Locale.US, "%.5f, %.5f", lat, lon)
            }
            val key = "arcgis_${primary.lowercase(Locale.US).hashCode()}_${String.format(Locale.US, "%.4f_%.4f", lat, lon)}"
            out += DestinationTarget(
                name = primary,
                address = secondary,
                latitude = lat,
                longitude = lon,
                radiusMeters = 500
            ) to key
        }
        return out
    }
}

class PlacesAndGeocodingRepository(
    private val context: Context,
    private val savedDestinationDao: SavedDestinationDao? = null,
    private val tripAlarmLogDao: TripAlarmLogDao? = null,
    private val cachedPlaceDao: CachedPlaceDao? = null
) {

    private var placesClient: PlacesClient? = null
    private var sessionToken: AutocompleteSessionToken? = null
    private val cachedTargets = mutableMapOf<String, DestinationTarget>()

    private val trimmedApiKey: String
        get() = BuildConfig.MAPS_API_KEY.trim()

    val isApiKeyConfigured: Boolean
        get() {
            val key = trimmedApiKey
            return key.isNotBlank() &&
                key != "YOUR_GOOGLE_MAPS_API_KEY" &&
                key != "MY_GEMINI_API_KEY"
        }

    fun isNetworkAvailable(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun ensureClient(): PlacesClient? {
        if (!isApiKeyConfigured) return null
        if (placesClient == null) {
            runCatching {
                if (!Places.isInitialized()) {
                    Places.initializeWithNewPlacesApiEnabled(
                        context.applicationContext,
                        trimmedApiKey
                    )
                }
                placesClient = Places.createClient(context.applicationContext)
            }
        }
        return placesClient
    }

    suspend fun searchPlaces(
        query: String,
        biasLocation: LatLng?,
        mapProvider: MapProvider = MapProvider.OPEN_STREET_MAP
    ): Result<List<PlacePredictionItem>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())

        val combined = mutableListOf<PlacePredictionItem>()
        val seenKeys = mutableSetOf<String>()

        // 1. Direct coordinate search (works 100% offline)
        CoordinateQueryParser.parse(trimmed)?.let { coords ->
            val key = "${OFFLINE_COORD_PREFIX}${coords.latitude}_${coords.longitude}"
            val label = formatCoords(coords.latitude, coords.longitude)
            cachedTargets[key] = DestinationTarget(
                name = "Coordinates ($label)",
                address = label,
                latitude = coords.latitude,
                longitude = coords.longitude,
                radiusMeters = 500
            )
            combined += PlacePredictionItem(
                placeId = key,
                primaryText = "Go to $label",
                secondaryText = "Direct GPS Coordinates • Offline",
                isOfflineResult = true
            )
            seenKeys += label.lowercase(Locale.US)
        }

        val online = isNetworkAvailable()

        // 2. Saved stops always appear immediately if they match all query tokens
        val savedMatches = searchSavedStopsFuzzy(trimmed)
        savedMatches.forEach { item ->
            val dedup = item.primaryText.lowercase(Locale.US)
            if (seenKeys.add(dedup)) {
                combined += item
            }
        }

        // 3. If offline, search cached places & trip logs with fuzzy matching
        if (!online) {
            val offlineCached = searchOfflineCacheAndLogsFuzzy(trimmed)
            offlineCached.forEach { item ->
                val dedup = item.primaryText.lowercase(Locale.US)
                if (seenKeys.add(dedup)) {
                    combined += item
                }
            }
            return@withContext Result.success(combined)
        }

        // 4. Online search: Google Places (if selected & configured) -> Photon (POI + typo-tolerant) -> Nominatim -> Geocoder
        val onlineResults = mutableListOf<PlacePredictionItem>()

        if (mapProvider == MapProvider.GOOGLE_MAPS) {
            val client = ensureClient()
            if (client != null) {
                onlineResults += runCatching {
                    val token = sessionToken ?: AutocompleteSessionToken.newInstance().also {
                        sessionToken = it
                    }
                    val requestBuilder = FindAutocompletePredictionsRequest.builder()
                        .setSessionToken(token)
                        .setQuery(trimmed)

                    if (biasLocation != null) {
                        requestBuilder.setLocationBias(
                            CircularBounds.newInstance(biasLocation, 50_000.0)
                        )
                    }

                    val response = client.findAutocompletePredictions(requestBuilder.build()).awaitTask()
                    response.autocompletePredictions.map { prediction ->
                        PlacePredictionItem(
                            placeId = prediction.placeId,
                            primaryText = prediction.getPrimaryText(null).toString(),
                            secondaryText = prediction.getSecondaryText(null).toString(),
                            isOfflineResult = false
                        )
                    }
                }.getOrDefault(emptyList())
            }
        }

        if (onlineResults.isEmpty()) {
            // 1. ArcGIS World Geocoder (free, rich Philippines & global buildings/schools/malls/POIs, proximity-biased)
            onlineResults += arcGisSearch(trimmed, biasLocation)

            // 2. Photon (OpenStreetMap POI & building autocomplete with GPS bias)
            onlineResults += photonSearch(trimmed, biasLocation)

            // 3. Nominatim (exact street/building fallback)
            if (onlineResults.size < 5) {
                onlineResults += nominatimSearch(trimmed, biasLocation)
            }
        }

        if (onlineResults.isEmpty()) {
            onlineResults += forwardGeocodeSearch(trimmed)
        }

        onlineResults.forEach { item ->
            val dedup = "${item.primaryText.lowercase(Locale.US)}|${item.secondaryText.lowercase(Locale.US).take(24)}"
            if (seenKeys.add(dedup)) {
                combined += item
            }
        }

        Result.success(combined.take(12))
    }

    private suspend fun searchSavedStopsFuzzy(query: String): List<PlacePredictionItem> {
        val scored = mutableListOf<Pair<Int, PlacePredictionItem>>()
        savedDestinationDao?.getAll()?.forEach { stop ->
            val s = FuzzyPlaceMatcher.score(query, stop.name, stop.address)
            if (s > 0) {
                val key = "${OFFLINE_SAVED_PREFIX}${stop.id}"
                cachedTargets[key] = DestinationTarget(
                    name = stop.name,
                    address = stop.address,
                    latitude = stop.latitude,
                    longitude = stop.longitude,
                    radiusMeters = stop.defaultRadiusMeters,
                    savedDestinationId = stop.id
                )
                scored += s to PlacePredictionItem(
                    placeId = key,
                    primaryText = stop.name,
                    secondaryText = "Saved Stop • ${stop.address.ifBlank { formatCoords(stop.latitude, stop.longitude) }}",
                    isOfflineResult = true
                )
            }
        }
        return scored.sortedByDescending { it.first }.map { it.second }.take(4)
    }

    private suspend fun searchOfflineCacheAndLogsFuzzy(query: String): List<PlacePredictionItem> {
        val scored = mutableListOf<Pair<Int, PlacePredictionItem>>()
        cachedPlaceDao?.getAllCached()?.forEach { cached ->
            val s = FuzzyPlaceMatcher.score(query, cached.name, cached.address)
            if (s > 0) {
                val key = "${OFFLINE_CACHE_PREFIX}${cached.placeKey}"
                cachedTargets[key] = DestinationTarget(
                    name = cached.name,
                    address = cached.address,
                    latitude = cached.latitude,
                    longitude = cached.longitude,
                    radiusMeters = 500
                )
                scored += s to PlacePredictionItem(
                    placeId = key,
                    primaryText = cached.name,
                    secondaryText = "Offline Cache • ${cached.address}",
                    isOfflineResult = true
                )
            }
        }
        tripAlarmLogDao?.getRecentLogs()?.forEach { log ->
            val s = FuzzyPlaceMatcher.score(query, log.destinationName, log.address)
            if (s > 0) {
                val key = "${OFFLINE_LOG_PREFIX}${log.id}"
                cachedTargets[key] = DestinationTarget(
                    name = log.destinationName,
                    address = log.address,
                    latitude = log.latitude,
                    longitude = log.longitude,
                    radiusMeters = log.radiusMeters
                )
                scored += (s - 20) to PlacePredictionItem(
                    placeId = key,
                    primaryText = log.destinationName,
                    secondaryText = "Recent Trip • ${log.address.ifBlank { formatCoords(log.latitude, log.longitude) }}",
                    isOfflineResult = true
                )
            }
        }
        return scored.sortedByDescending { it.first }.map { it.second }.take(8)
    }

    private suspend fun arcGisSearch(
        query: String,
        biasLocation: LatLng?
    ): List<PlacePredictionItem> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val locParam = if (biasLocation != null) {
                String.format(Locale.US, "&location=%.5f,%.5f", biasLocation.longitude, biasLocation.latitude)
            } else {
                ""
            }
            val urlStr = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/findAddressCandidates" +
                "?SingleLine=$encoded$locParam&outFields=PlaceName,Place_addr,Type,City&maxLocations=10&f=json"
            val body = httpGet(urlStr) ?: return@runCatching emptyList()
            val parsed = FuzzyPlaceMatcher.parseArcGisResponse(body)
            val results = mutableListOf<PlacePredictionItem>()
            val toCache = mutableListOf<CachedPlaceEntity>()

            for ((target, rawKey) in parsed) {
                val key = "${ARCGIS_PREFIX}$rawKey"
                cachedTargets[key] = target
                toCache += CachedPlaceEntity(
                    placeKey = rawKey,
                    name = target.name,
                    address = target.address,
                    latitude = target.latitude,
                    longitude = target.longitude
                )
                results += PlacePredictionItem(
                    placeId = key,
                    primaryText = target.name,
                    secondaryText = target.address,
                    isOfflineResult = false
                )
            }
            if (toCache.isNotEmpty()) {
                runCatching {
                    cachedPlaceDao?.upsertAll(toCache)
                    cachedPlaceDao?.trimOldEntries()
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    suspend fun fetchPlaceTarget(
        placeId: String,
        defaultRadiusMeters: Int
    ): Result<DestinationTarget> = withContext(Dispatchers.IO) {
        if (placeId.startsWith(GEOCODER_PREFIX) ||
            placeId.startsWith(NOMINATIM_PREFIX) ||
            placeId.startsWith(PHOTON_PREFIX) ||
            placeId.startsWith(ARCGIS_PREFIX) ||
            placeId.startsWith(OFFLINE_SAVED_PREFIX) ||
            placeId.startsWith(OFFLINE_CACHE_PREFIX) ||
            placeId.startsWith(OFFLINE_LOG_PREFIX) ||
            placeId.startsWith(OFFLINE_COORD_PREFIX)
        ) {
            val cached = cachedTargets[placeId]
            return@withContext if (cached != null) {
                val resolved = if (placeId.startsWith(OFFLINE_SAVED_PREFIX)) {
                    cached
                } else {
                    cached.copy(radiusMeters = defaultRadiusMeters)
                }
                persistToOfflineCache(resolved)
                Result.success(resolved)
            } else {
                Result.failure(IllegalStateException("Selected location is no longer cached."))
            }
        }

        val client = ensureClient()
            ?: return@withContext Result.failure(
                IllegalStateException("Google Maps API key is not configured.")
            )

        runCatching {
            val fields = listOf(
                Place.Field.ID,
                Place.Field.DISPLAY_NAME,
                Place.Field.FORMATTED_ADDRESS,
                Place.Field.LOCATION
            )
            val requestBuilder = FetchPlaceRequest.builder(placeId, fields)
            sessionToken?.let { requestBuilder.setSessionToken(it) }
            val response = client.fetchPlace(requestBuilder.build()).awaitTask()
            sessionToken = null

            val place = response.place
            val location = place.location
                ?: throw IllegalStateException("Selected place has no coordinates.")

            DestinationTarget(
                name = place.displayName ?: "Selected Destination",
                address = place.formattedAddress ?: formatCoords(location.latitude, location.longitude),
                latitude = location.latitude,
                longitude = location.longitude,
                radiusMeters = defaultRadiusMeters
            ).also { persistToOfflineCache(it) }
        }
    }

    suspend fun reverseGeocode(
        latLng: LatLng,
        defaultRadiusMeters: Int
    ): DestinationTarget = withContext(Dispatchers.IO) {
        val fallbackCoords = formatCoords(latLng.latitude, latLng.longitude)

        if (isNetworkAvailable() && Geocoder.isPresent()) {
            val addressObj: Address? = runCatching {
                val geocoder = Geocoder(context.applicationContext, Locale.getDefault())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(latLng.latitude, latLng.longitude, 1) { addresses ->
                            if (cont.isActive) cont.resume(addresses.firstOrNull())
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latLng.latitude, latLng.longitude, 1)?.firstOrNull()
                }
            }.getOrNull()

            if (addressObj != null) {
                val title = addressObj.featureName?.takeIf {
                    it.isNotBlank() && it != addressObj.subThoroughfare
                } ?: addressObj.thoroughfare
                    ?: addressObj.subLocality
                    ?: addressObj.locality
                    ?: "Dropped Pin"

                val formattedAddress = (0..addressObj.maxAddressLineIndex)
                    .mapNotNull { idx -> addressObj.getAddressLine(idx)?.takeIf(String::isNotBlank) }
                    .joinToString(", ")
                    .ifBlank { fallbackCoords }

                return@withContext DestinationTarget(
                    name = title,
                    address = formattedAddress,
                    latitude = latLng.latitude,
                    longitude = latLng.longitude,
                    radiusMeters = defaultRadiusMeters
                ).also { persistToOfflineCache(it) }
            }
        }

        if (isNetworkAvailable()) {
            val nominatimPin = nominatimReverse(latLng, defaultRadiusMeters)
            if (nominatimPin != null) {
                persistToOfflineCache(nominatimPin)
                return@withContext nominatimPin
            }
        }

        DestinationTarget(
            name = "Dropped Pin",
            address = fallbackCoords,
            latitude = latLng.latitude,
            longitude = latLng.longitude,
            radiusMeters = defaultRadiusMeters
        )
    }

    private suspend fun persistToOfflineCache(target: DestinationTarget) {
        val dao = cachedPlaceDao ?: return
        runCatching {
            val key = "${target.name.lowercase(Locale.US)}_${String.format(Locale.US, "%.4f_%.4f", target.latitude, target.longitude)}"
            dao.upsertAll(
                listOf(
                    CachedPlaceEntity(
                        placeKey = key,
                        name = target.name,
                        address = target.address,
                        latitude = target.latitude,
                        longitude = target.longitude
                    )
                )
            )
            dao.trimOldEntries()
        }
    }

    private suspend fun photonSearch(
        query: String,
        biasLocation: LatLng?
    ): List<PlacePredictionItem> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val biasParams = if (biasLocation != null) {
                String.format(Locale.US, "&lat=%.5f&lon=%.5f", biasLocation.latitude, biasLocation.longitude)
            } else {
                ""
            }
            val urlStr = "https://photon.komoot.io/api/?q=$encoded&limit=10$biasParams"
            val body = httpGet(urlStr) ?: return@runCatching emptyList()
            val parsed = FuzzyPlaceMatcher.parsePhotonResponse(body)
            val results = mutableListOf<PlacePredictionItem>()
            val toCache = mutableListOf<CachedPlaceEntity>()

            for ((target, rawKey) in parsed) {
                val key = "${PHOTON_PREFIX}$rawKey"
                cachedTargets[key] = target
                toCache += CachedPlaceEntity(
                    placeKey = rawKey,
                    name = target.name,
                    address = target.address,
                    latitude = target.latitude,
                    longitude = target.longitude
                )
                results += PlacePredictionItem(
                    placeId = key,
                    primaryText = target.name,
                    secondaryText = target.address,
                    isOfflineResult = false
                )
            }

            if (toCache.isNotEmpty()) {
                runCatching {
                    cachedPlaceDao?.upsertAll(toCache)
                    cachedPlaceDao?.trimOldEntries()
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    private suspend fun nominatimSearch(
        query: String,
        biasLocation: LatLng?
    ): List<PlacePredictionItem> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val viewBoxParam = if (biasLocation != null) {
                val delta = 0.6
                val left = biasLocation.longitude - delta
                val top = biasLocation.latitude + delta
                val right = biasLocation.longitude + delta
                val bottom = biasLocation.latitude - delta
                "&viewbox=$left,$top,$right,$bottom&bounded=0"
            } else {
                ""
            }
            val urlStr = "https://nominatim.openstreetmap.org/search" +
                "?q=$encoded&format=jsonv2&addressdetails=1&limit=8$viewBoxParam"
            val body = httpGet(urlStr) ?: return@runCatching emptyList()
            val array = JSONArray(body)
            val results = mutableListOf<PlacePredictionItem>()
            val toCache = mutableListOf<CachedPlaceEntity>()

            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                val displayName = obj.optString("display_name").trim()
                val explicitName = obj.optString("name").trim()
                val primary = explicitName.ifBlank {
                    displayName.substringBefore(",").trim().ifBlank { formatCoords(lat, lon) }
                }
                val secondary = displayName.ifBlank { formatCoords(lat, lon) }
                val osmId = obj.optLong("place_id", i.toLong())
                val key = "${NOMINATIM_PREFIX}${osmId}_$i"

                cachedTargets[key] = DestinationTarget(
                    name = primary,
                    address = secondary,
                    latitude = lat,
                    longitude = lon,
                    radiusMeters = 500
                )
                toCache += CachedPlaceEntity(
                    placeKey = "osm_$osmId",
                    name = primary,
                    address = secondary,
                    latitude = lat,
                    longitude = lon
                )
                results += PlacePredictionItem(
                    placeId = key,
                    primaryText = primary,
                    secondaryText = secondary,
                    isOfflineResult = false
                )
            }
            if (toCache.isNotEmpty()) {
                runCatching {
                    cachedPlaceDao?.upsertAll(toCache)
                    cachedPlaceDao?.trimOldEntries()
                }
            }
            results
        }.getOrDefault(emptyList())
    }

    private fun nominatimReverse(
        latLng: LatLng,
        defaultRadiusMeters: Int
    ): DestinationTarget? {
        return runCatching {
            val urlStr = String.format(
                Locale.US,
                "https://nominatim.openstreetmap.org/reverse?lat=%.6f&lon=%.6f&format=jsonv2",
                latLng.latitude,
                latLng.longitude
            )
            val body = httpGet(urlStr) ?: return@runCatching null
            val obj = JSONObject(body)
            val displayName = obj.optString("display_name").trim()
            val name = obj.optString("name").trim().ifBlank {
                displayName.substringBefore(",").trim().ifBlank { "Dropped Pin" }
            }
            val address = displayName.ifBlank { formatCoords(latLng.latitude, latLng.longitude) }
            DestinationTarget(
                name = name,
                address = address,
                latitude = latLng.latitude,
                longitude = latLng.longitude,
                radiusMeters = defaultRadiusMeters
            )
        }.getOrNull()
    }

    private fun httpGet(urlString: String): String? {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7_000
            readTimeout = 7_000
            setRequestProperty("User-Agent", "ArrivAlarm/${BuildConfig.VERSION_NAME} (${context.packageName})")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (connection.responseCode in 200..299) {
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun forwardGeocodeSearch(query: String): List<PlacePredictionItem> {
        if (!Geocoder.isPresent()) return emptyList()
        val addresses: List<Address> = runCatching {
            val geocoder = Geocoder(context.applicationContext, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocationName(query, 5) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(query, 5).orEmpty()
            }
        }.getOrDefault(emptyList())

        val toCache = mutableListOf<CachedPlaceEntity>()
        val items = addresses.mapIndexedNotNull { index, addr ->
            if (!addr.hasLatitude() || !addr.hasLongitude()) return@mapIndexedNotNull null
            val fullAddress = (0..addr.maxAddressLineIndex)
                .mapNotNull { idx -> addr.getAddressLine(idx)?.takeIf(String::isNotBlank) }
                .joinToString(", ")
                .ifBlank { formatCoords(addr.latitude, addr.longitude) }
            val primary = addr.featureName?.takeIf { it.isNotBlank() }
                ?: addr.locality
                ?: fullAddress
            val key = "$GEOCODER_PREFIX${index}_${addr.latitude}_${addr.longitude}"
            cachedTargets[key] = DestinationTarget(
                name = primary,
                address = fullAddress,
                latitude = addr.latitude,
                longitude = addr.longitude,
                radiusMeters = 500
            )
            toCache += CachedPlaceEntity(
                placeKey = "geo_${primary.lowercase(Locale.US)}_${String.format(Locale.US, "%.4f_%.4f", addr.latitude, addr.longitude)}",
                name = primary,
                address = fullAddress,
                latitude = addr.latitude,
                longitude = addr.longitude
            )
            PlacePredictionItem(
                placeId = key,
                primaryText = primary,
                secondaryText = fullAddress,
                isOfflineResult = false
            )
        }
        if (toCache.isNotEmpty()) {
            runCatching {
                cachedPlaceDao?.upsertAll(toCache)
                cachedPlaceDao?.trimOldEntries()
            }
        }
        return items
    }

    private fun formatCoords(lat: Double, lng: Double): String {
        return String.format(Locale.US, "%.5f, %.5f", lat, lng)
    }

    companion object {
        private const val GEOCODER_PREFIX = "geocoder_"
        private const val NOMINATIM_PREFIX = "nominatim_"
        private const val PHOTON_PREFIX = "photon_"
        private const val ARCGIS_PREFIX = "arcgis_"
        private const val OFFLINE_SAVED_PREFIX = "offline_saved_"
        private const val OFFLINE_CACHE_PREFIX = "offline_cache_"
        private const val OFFLINE_LOG_PREFIX = "offline_log_"
        private const val OFFLINE_COORD_PREFIX = "offline_coord_"
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exception ->
        if (cont.isActive) cont.resumeWithException(exception)
    }
}
