package com.example.data.repository

import android.content.Context
import com.example.BuildConfig
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.tan

class OfflineMapCacheManager(private val context: Context) {

    private val downloadedCells = ConcurrentHashMap<String, Long>()
    private val writeLock = Any()

    fun getPersistentTileCacheDir(): File {
        val baseDir = File(context.filesDir, "osmdroid").apply { mkdirs() }
        return File(baseDir, "tiles").apply { mkdirs() }
    }

    fun getCacheSizeMb(): Float {
        return runCatching {
            val dir = File(context.filesDir, "osmdroid")
            if (!dir.exists()) return@runCatching 0f
            val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            bytes / (1024f * 1024f)
        }.getOrDefault(0f)
    }

    fun clearOfflineTileCache() {
        runCatching {
            val dir = File(context.filesDir, "osmdroid")
            dir.deleteRecursively()
            getPersistentTileCacheDir()
            downloadedCells.clear()
        }
    }

    /**
     * Pure-Kotlin, coroutine-safe background tile pre-downloader.
     * Avoids osmdroid's CacheManager/AsyncTask (which crashes off the main Looper)
     * and writes directly into osmdroid's persistent SqlTileWriter cache.
     */
    suspend fun predownloadAreaTiles(
        center: LatLng,
        radiusKm: Double = 2.5,
        minZoom: Int = 13,
        maxZoom: Int = 15,
        force: Boolean = false
    ): Int = withContext(Dispatchers.IO) {
        val cellKey = "${(center.latitude * 20).toInt()}_${(center.longitude * 20).toInt()}_${maxZoom}"
        val now = System.currentTimeMillis()
        val lastDownloaded = downloadedCells[cellKey] ?: 0L
        if (!force && now - lastDownloaded < CELL_COOLDOWN_MILLIS) {
            return@withContext 0
        }
        downloadedCells[cellKey] = now

        val latDelta = radiusKm / 111.0
        val lngDelta = radiusKm / (111.0 * cos(Math.toRadians(center.latitude)).coerceAtLeast(0.2))
        val north = (center.latitude + latDelta).coerceIn(-85.0, 85.0)
        val south = (center.latitude - latDelta).coerceIn(-85.0, 85.0)
        val east = (center.longitude + lngDelta).coerceIn(-180.0, 180.0)
        val west = (center.longitude - lngDelta).coerceIn(-180.0, 180.0)

        val tileSource = TileSourceFactory.MAPNIK
        val tileIndices = buildTileIndices(north, south, west, east, minZoom, maxZoom, MAX_AUTO_TILES)
        if (tileIndices.isEmpty()) return@withContext 0

        val writer = runCatching { SqlTileWriter() }.getOrNull() ?: return@withContext 0
        val expiryMillis = now + 90L * 24L * 60L * 60L * 1000L
        var savedCount = 0

        try {
            for (tileIndex in tileIndices) {
                val alreadyExists = runCatching {
                    synchronized(writeLock) { writer.exists(tileSource, tileIndex) }
                }.getOrDefault(false)
                if (alreadyExists) continue

                val urlStr = runCatching { tileSource.getTileURLString(tileIndex) }.getOrNull() ?: continue
                val bytes = downloadTileBytes(urlStr) ?: continue

                val stored = runCatching {
                    synchronized(writeLock) {
                        writer.saveFile(tileSource, tileIndex, ByteArrayInputStream(bytes), expiryMillis)
                    }
                }.getOrDefault(false)

                if (stored) {
                    savedCount++
                }
                delay(50L) // Respect OSM tile usage policy
            }
        } finally {
            runCatching { writer.onDetach() }
        }
        savedCount
    }

    private fun downloadTileBytes(urlString: String): ByteArray? {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "ArrivAlarm/${BuildConfig.VERSION_NAME} (${context.packageName})")
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { it.readBytes() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        private const val CELL_COOLDOWN_MILLIS = 30 * 60 * 1000L
        private const val MAX_AUTO_TILES = 60

        fun buildTileIndices(
            north: Double,
            south: Double,
            west: Double,
            east: Double,
            minZoom: Int,
            maxZoom: Int,
            maxTiles: Int
        ): List<Long> {
            val out = mutableListOf<Long>()
            for (z in minZoom..maxZoom) {
                val maxIndex = (1 shl z) - 1
                val xMin = lonToTileX(west, z).coerceIn(0, maxIndex)
                val xMax = lonToTileX(east, z).coerceIn(0, maxIndex)
                val yMin = latToTileY(north, z).coerceIn(0, maxIndex)
                val yMax = latToTileY(south, z).coerceIn(0, maxIndex)
                for (x in xMin..xMax) {
                    for (y in yMin..yMax) {
                        out.add(MapTileIndex.getTileIndex(z, x, y))
                        if (out.size >= maxTiles) return out
                    }
                }
            }
            return out
        }

        private fun lonToTileX(lon: Double, zoom: Int): Int {
            return floor((lon + 180.0) / 360.0 * (1 shl zoom)).toInt()
        }

        private fun latToTileY(lat: Double, zoom: Int): Int {
            val latRad = Math.toRadians(lat)
            return floor((1.0 - asinh(tan(latRad)) / PI) / 2.0 * (1 shl zoom)).toInt()
        }
    }
}
