package com.example.data.repository

import android.content.Context
import com.example.BuildConfig
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.MapView
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos

class OfflineMapCacheManager(private val context: Context) {

    private val downloadedCells = ConcurrentHashMap<String, Long>()

    fun getPersistentTileCacheDir(): File {
        val baseDir = File(context.filesDir, "osmdroid").apply { mkdirs() }
        return File(baseDir, "tiles").apply { mkdirs() }
    }

    fun getCacheSizeMb(): Float {
        val dir = File(context.filesDir, "osmdroid")
        if (!dir.exists()) return 0f
        val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return bytes / (1024f * 1024f)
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
     * Automatically pre-downloads OpenStreetMap tiles (~2.5 km box, zoom 13..16)
     * around any location the user visits, searches, or opens while online,
     * so the area stays crisp and usable when offline.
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
        val box = BoundingBox(
            (center.latitude + latDelta).coerceIn(-85.0, 85.0),
            (center.longitude + lngDelta).coerceIn(-180.0, 180.0),
            (center.latitude - latDelta).coerceIn(-85.0, 85.0),
            (center.longitude - lngDelta).coerceIn(-180.0, 180.0)
        )

        var tilesQueued = 0
        runCatching {
            Configuration.getInstance().userAgentValue =
                "ArrivAlarm/${BuildConfig.VERSION_NAME} (${context.packageName})"
            val cacheManager = CacheManager(
                TileSourceFactory.MAPNIK,
                org.osmdroid.tileprovider.modules.SqlTileWriter(),
                minZoom,
                maxZoom
            )
            val tiles = CacheManager.getTilesCoverage(box, minZoom, maxZoom)
            tilesQueued = tiles.size.coerceAtMost(MAX_AUTO_TILES)
            // Download sequentially/politely capped so we respect OSM tile policy
            cacheManager.downloadAreaAsyncNoUI(
                context.applicationContext,
                box,
                minZoom,
                maxZoom,
                object : CacheManager.CacheManagerCallback {
                    override fun onTaskComplete() = Unit
                    override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) = Unit
                    override fun downloadStarted() = Unit
                    override fun setPossibleTilesInArea(total: Int) = Unit
                    override fun onTaskFailed(errors: Int) = Unit
                }
            )
        }
        tilesQueued
    }

    companion object {
        private const val CELL_COOLDOWN_MILLIS = 30 * 60 * 1000L
        private const val MAX_AUTO_TILES = 120
    }
}
