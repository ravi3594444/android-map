package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Multi-provider 100% free, zero-API-key street map tile sources with automatic failover:
 * Esri World Street -> OpenStreetMap -> Esri Light Gray -> Offline procedural grid.
 */
enum class FreeTileProvider(
    val id: String,
    val label: String,
    val attribution: String
) {
    ESRI_STREET(
        id = "esri_street",
        label = "Street Map",
        attribution = "© Esri"
    ),
    OPEN_STREET_MAP(
        id = "osm",
        label = "OpenStreetMap",
        attribution = "© OSM"
    ),
    ESRI_SATELLITE(
        id = "esri_sat",
        label = "Satellite",
        attribution = "© Esri"
    ),
    ESRI_TERRAIN(
        id = "esri_topo",
        label = "Terrain",
        attribution = "© Esri"
    ),
    ESRI_LIGHT(
        id = "esri_light",
        label = "Light Map",
        attribution = "© Esri"
    );

    fun tileUrl(z: Int, x: Int, y: Int): String {
        return when (this) {
            ESRI_STREET -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x"
            OPEN_STREET_MAP -> "https://tile.openstreetmap.org/$z/$x/$y.png"
            ESRI_SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
            ESRI_TERRAIN -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/$z/$y/$x"
            ESRI_LIGHT -> "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/$z/$y/$x"
        }
    }
}

data class SlippyTileCoord(
    val z: Int,
    val x: Int,
    val y: Int,
    val northLat: Double,
    val southLat: Double,
    val westLng: Double,
    val eastLng: Double
)

object SlippyTileMath {
    fun lngToTileX(lng: Double, z: Int): Double {
        val n = 2.0.pow(z.toDouble())
        return ((lng + 180.0) / 360.0) * n
    }

    fun latToTileY(lat: Double, z: Int): Double {
        val clamped = lat.coerceIn(-85.0511, 85.0511)
        val latRad = Math.toRadians(clamped)
        val n = 2.0.pow(z.toDouble())
        return (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
    }

    fun tileXToLng(x: Int, z: Int): Double {
        val n = 2.0.pow(z.toDouble())
        return (x.toDouble() / n) * 360.0 - 180.0
    }

    fun tileYToLat(y: Int, z: Int): Double {
        val n = 2.0.pow(z.toDouble())
        val rad = atan(sinh(PI * (1.0 - 2.0 * y.toDouble() / n)))
        return Math.toDegrees(rad)
    }

    /**
     * Computes visible Web Mercator tiles covering the viewport around [centerLat], [centerLng].
     */
    fun visibleTiles(
        centerLat: Double,
        centerLng: Double,
        zoom: Int,
        radiusX: Int = 2,
        radiusY: Int = 3
    ): List<SlippyTileCoord> {
        val z = zoom.coerceIn(3, 18)
        val maxIndex = (1 shl z)
        val centerX = floor(lngToTileX(centerLng, z)).toInt()
        val centerY = floor(latToTileY(centerLat, z)).toInt()
        val result = ArrayList<SlippyTileCoord>((radiusX * 2 + 1) * (radiusY * 2 + 1))

        for (dy in -radiusY..radiusY) {
            val ty = centerY + dy
            if (ty < 0 || ty >= maxIndex) continue
            val north = tileYToLat(ty, z)
            val south = tileYToLat(ty + 1, z)
            for (dx in -radiusX..radiusX) {
                val tx = ((centerX + dx) % maxIndex + maxIndex) % maxIndex
                val west = tileXToLng(tx, z)
                val east = tileXToLng(tx + 1, z)
                result.add(SlippyTileCoord(z, tx, ty, north, south, west, east))
            }
        }
        return result
    }
}

/**
 * Asynchronous OkHttp slippy-tile loader with RAM LruCache, disk cache, and automatic
 * HTTP 429 / 403 / 5xx rate-limit failover across CARTO Voyager, OpenStreetMap, and CARTO Light.
 */
class SlippyTileRepository(context: Context) {

    private val appContext = context.applicationContext
    private val diskCacheDir = File(appContext.cacheDir, "quickmap_map_tiles_v2").apply {
        mkdirs()
        // Clear legacy v1 tile cache so any previously cached CARTO watermark tiles are removed
        runCatching {
            val legacyDir = File(appContext.cacheDir, "quickmap_map_tiles")
            if (legacyDir.exists()) legacyDir.deleteRecursively()
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val memoryCache = object : LruCache<String, ImageBitmap>(84) {}
    private val inFlight = ConcurrentHashMap<String, Boolean>()
    private val cooldownUntilMs = ConcurrentHashMap<FreeTileProvider, Long>()

    private val _preferredProvider = MutableStateFlow(FreeTileProvider.ESRI_STREET)
    private val _activeProvider = MutableStateFlow(FreeTileProvider.ESRI_STREET)
    val activeProvider: StateFlow<FreeTileProvider> = _activeProvider.asStateFlow()

    private val _tileRevision = MutableStateFlow(0)
    val tileRevision: StateFlow<Int> = _tileRevision.asStateFlow()

    private val _loadedTileCount = MutableStateFlow(0)
    val loadedTileCount: StateFlow<Int> = _loadedTileCount.asStateFlow()

    private val _lastTileError = MutableStateFlow<String?>(null)
    val lastTileError: StateFlow<String?> = _lastTileError.asStateFlow()

    fun cycleProvider() {
        val values = FreeTileProvider.entries
        val next = values[(values.indexOf(_preferredProvider.value) + 1) % values.size]
        setPreferredProvider(next)
    }

    fun setPreferredProvider(provider: FreeTileProvider) {
        if (_preferredProvider.value == provider && _activeProvider.value == provider) return
        _preferredProvider.value = provider
        _activeProvider.value = provider
        cooldownUntilMs.remove(provider)
        _tileRevision.value += 1
    }

    /**
     * Returns an already-cached tile if available in memory, or kicks off an async
     * disk/network fetch with automatic failover across CARTO and OpenStreetMap.
     */
    fun getOrRequestTile(coord: SlippyTileCoord): ImageBitmap? {
        val preferred = _preferredProvider.value
        val ordered = orderedProviders(preferred)
        for (provider in ordered) {
            val key = cacheKey(provider, coord)
            memoryCache.get(key)?.let { return it }
        }

        val requestKey = "${preferred.id}_${coord.z}_${coord.x}_${coord.y}"
        if (inFlight.putIfAbsent(requestKey, true) == null) {
            scope.launch {
                try {
                    fetchWithFailover(coord, ordered)
                } finally {
                    inFlight.remove(requestKey)
                }
            }
        }
        return null
    }

    private fun orderedProviders(preferred: FreeTileProvider): List<FreeTileProvider> {
        val now = System.currentTimeMillis()
        val all = FreeTileProvider.entries
        val startIndex = all.indexOf(preferred).coerceAtLeast(0)
        val rotated = (0 until all.size).map { offset -> all[(startIndex + offset) % all.size] }
        val healthy = rotated.filter { (cooldownUntilMs[it] ?: 0L) <= now }
        return if (healthy.isNotEmpty()) healthy else rotated
    }

    private fun fetchWithFailover(coord: SlippyTileCoord, providers: List<FreeTileProvider>) {
        for (provider in providers) {
            val key = cacheKey(provider, coord)
            val diskFile = File(diskCacheDir, "$key.png")

            // 1. Check disk cache first (offline resilient & fast!)
            if (diskFile.exists() && diskFile.length() > 128L) {
                val bmp = BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap()
                if (bmp != null) {
                    memoryCache.put(key, bmp)
                    _activeProvider.value = provider
                    _loadedTileCount.value = memoryCache.size()
                    _lastTileError.value = null
                    _tileRevision.value += 1
                    return
                } else {
                    diskFile.delete()
                }
            }

            // 2. Fetch live tile from provider; automatically fail over on 429/403/5xx/network error
            val request = Request.Builder()
                .url(provider.tileUrl(coord.z, coord.x, coord.y))
                .header("User-Agent", "QuickMapAndroid/1.0 (com.aistudio.wayline.mrvkxq)")
                .header("Accept", "image/png,image/*;q=0.9")
                .build()

            val succeeded = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    val code = response.code
                    if (code == 429 || code == 403 || code in 500..599) {
                        _lastTileError.value = "${provider.label}: HTTP $code"
                        cooldownUntilMs[provider] = System.currentTimeMillis() + RATE_LIMIT_COOLDOWN_MS
                        return@use false
                    }
                    if (!response.isSuccessful) {
                        _lastTileError.value = "${provider.label}: HTTP $code"
                        return@use false
                    }
                    val bytes = response.body?.bytes() ?: return@use false
                    if (bytes.size < 128) {
                        _lastTileError.value = "${provider.label}: empty tile (${bytes.size}B)"
                        return@use false
                    }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        ?: run {
                            _lastTileError.value = "${provider.label}: invalid image bytes"
                            return@use false
                        }

                    memoryCache.put(key, bmp)
                    runCatching {
                        diskFile.writeBytes(bytes)
                        trimDiskCacheIfNeeded()
                    }
                    _activeProvider.value = provider
                    _loadedTileCount.value = memoryCache.size()
                    _lastTileError.value = null
                    _tileRevision.value += 1
                    true
                }
            }.getOrElse { err ->
                _lastTileError.value = "${provider.label}: ${err.javaClass.simpleName} (${err.message?.take(48) ?: "network error"})"
                cooldownUntilMs[provider] = System.currentTimeMillis() + NETWORK_ERROR_COOLDOWN_MS
                false
            }

            if (succeeded) return
        }
    }

    private fun trimDiskCacheIfNeeded() {
        val files = diskCacheDir.listFiles() ?: return
        if (files.size <= MAX_DISK_CACHE_TILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - (MAX_DISK_CACHE_TILES * 3 / 4))
            .forEach { it.delete() }
    }

    private fun cacheKey(provider: FreeTileProvider, coord: SlippyTileCoord): String =
        "${provider.id}_${coord.z}_${coord.x}_${coord.y}"

    companion object {
        private const val RATE_LIMIT_COOLDOWN_MS = 60_000L
        private const val NETWORK_ERROR_COOLDOWN_MS = 15_000L
        private const val MAX_DISK_CACHE_TILES = 180
    }
}
