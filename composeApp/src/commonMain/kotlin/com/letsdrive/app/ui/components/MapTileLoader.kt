package com.letsdrive.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.letsdrive.app.data.local.PlatformTileDiskCache
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.data.remote.AppLogger
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.time.TimeMark
import kotlin.time.TimeSource

enum class MapBaseStyle(
    val label: String,
    val isLight: Boolean,
    val hasReferenceOverlay: Boolean = false
) {
    UBER_DARK("Escuro Minimalista", isLight = false, hasReferenceOverlay = true),
    UBER_LIGHT("Claro Minimalista", isLight = true, hasReferenceOverlay = true),
    DETAILED_STREETS("Ruas Detalhadas", isLight = true, hasReferenceOverlay = false),
    GRID_ONLY("Grade Offline", isLight = false, hasReferenceOverlay = false)
}

data class TileCoord(
    val style: MapBaseStyle,
    val z: Int,
    val x: Int,
    val y: Int,
    val isOverlay: Boolean = false
)

data class ResolvedTileBitmap(
    val bitmap: ImageBitmap,
    val srcFractionX: Float,
    val srcFractionY: Float,
    val srcFractionSize: Float
)

/**
 * Carregador assíncrono de raster tiles Web Mercator (OpenStreetMap / Esri World Street e Dark Gray)
 * com cache em memória LRU simples e fallback de tile-pai durante carregamento progressivo.
 */
object MapTileLoader {

    private const val MAX_CACHED_TILES = 260
    private const val FAILED_RETRY_COOLDOWN_MS = 4_000L

    private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val fetchSemaphore = Semaphore(6)
    private val cache = LinkedHashMap<TileCoord, ImageBitmap>()
    private val inFlight = mutableMapOf<TileCoord, Job>()
    private val failedMarks = mutableMapOf<TileCoord, TimeMark>()

    var revision by mutableIntStateOf(0)
        private set

    var activeDownloads by mutableIntStateOf(0)
        private set

    var failedTileCount by mutableIntStateOf(0)
        private set

    var diskCachedTileCount by mutableIntStateOf(0)
        private set

    init {
        refreshDiskCacheStats()
    }

    fun refreshDiskCacheStats() {
        loaderScope.launch {
            diskCachedTileCount = PlatformTileDiskCache.countTiles()
        }
    }

    fun retryFailedTiles() {
        failedMarks.clear()
        failedTileCount = 0
        revision++
    }

    fun clearCache() {
        cache.clear()
        failedMarks.clear()
        failedTileCount = 0
        revision++
        loaderScope.launch {
            PlatformTileDiskCache.clearAll()
            diskCachedTileCount = 0
            revision++
        }
    }

    fun getCachedOrParent(coord: TileCoord): ResolvedTileBitmap? {
        cache[coord]?.let { bmp ->
            return ResolvedTileBitmap(
                bitmap = bmp,
                srcFractionX = 0f,
                srcFractionY = 0f,
                srcFractionSize = 1f
            )
        }
        // Fallback progressivo para tile pai (até 2 níveis acima) enquanto o nível atual baixa
        for (delta in 1..2) {
            val parentZ = coord.z - delta
            if (parentZ < 0) break
            val factor = 1 shl delta
            val parentX = coord.x / factor
            val parentY = coord.y / factor
            val parentCoord = TileCoord(coord.style, parentZ, parentX, parentY)
            cache[parentCoord]?.let { parentBmp ->
                val subSize = 1f / factor.toFloat()
                val subX = (coord.x % factor) * subSize
                val subY = (coord.y % factor) * subSize
                return ResolvedTileBitmap(
                    bitmap = parentBmp,
                    srcFractionX = subX,
                    srcFractionY = subY,
                    srcFractionSize = subSize
                )
            }
        }
        return null
    }

    fun requestVisibleTiles(tiles: List<TileCoord>) {
        tiles.forEach { coord ->
            if (coord.style == MapBaseStyle.GRID_ONLY) return@forEach
            if (cache.containsKey(coord)) return@forEach
            if (inFlight[coord]?.isActive == true) return@forEach

            val failedElapsed = failedMarks[coord]?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE
            if (failedElapsed < FAILED_RETRY_COOLDOWN_MS) return@forEach

            val job = loaderScope.launch {
                activeDownloads++
                try {
                    val bmp = fetchSemaphore.withPermit {
                        downloadAndDecodeTile(coord)
                    }
                    if (bmp != null) {
                        putInCache(coord, bmp)
                        failedMarks.remove(coord)
                        failedTileCount = failedMarks.size
                        revision++
                    } else {
                        failedMarks[coord] = TimeSource.Monotonic.markNow()
                        failedTileCount = failedMarks.size
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    AppLogger.warn("MapTileLoader", "Erro inesperado no tile ${coord.z}/${coord.x}/${coord.y}", t)
                    failedMarks[coord] = TimeSource.Monotonic.markNow()
                    failedTileCount = failedMarks.size
                } finally {
                    activeDownloads = (activeDownloads - 1).coerceAtLeast(0)
                    inFlight.remove(coord)
                }
            }
            inFlight[coord] = job
        }
    }

    private fun putInCache(coord: TileCoord, bitmap: ImageBitmap) {
        if (cache.containsKey(coord)) {
            cache.remove(coord)
        }
        cache[coord] = bitmap
        if (cache.size > MAX_CACHED_TILES) {
            val oldestKey = cache.keys.firstOrNull()
            if (oldestKey != null) {
                cache.remove(oldestKey)
            }
        }
    }

    private fun tileDiskKey(coord: TileCoord): String {
        val suffix = if (coord.isOverlay) "_ref" else ""
        return "${coord.style.name}_${coord.z}_${coord.x}_${coord.y}${suffix}.png"
    }

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun downloadAndDecodeTile(coord: TileCoord): ImageBitmap? {
        val diskKey = tileDiskKey(coord)
        val cachedBytes = PlatformTileDiskCache.readTile(diskKey)
        if (cachedBytes != null && cachedBytes.isNotEmpty()) {
            val cachedBitmap = runCatching {
                withContext(Dispatchers.Default) {
                    cachedBytes.decodeToImageBitmap()
                }
            }.getOrNull()
            if (cachedBitmap != null) return cachedBitmap
        }

        val urls = buildCandidateUrls(coord)
        val client = RouteSearchService.tileHttpClient
        var lastError: Throwable? = null
        for (url in urls) {
            val decodedPair = runCatching {
                val response = client.get(url)
                if (!response.status.isSuccess()) {
                    error("HTTP ${response.status.value}")
                }
                val bytes = response.readRawBytes()
                if (bytes.isEmpty()) {
                    error("Resposta vazia")
                }
                val bitmap = withContext(Dispatchers.Default) {
                    bytes.decodeToImageBitmap()
                }
                bitmap to bytes
            }.onFailure { err ->
                lastError = err
            }.getOrNull()
            if (decodedPair != null) {
                val (bitmap, rawBytes) = decodedPair
                loaderScope.launch {
                    PlatformTileDiskCache.writeTile(diskKey, rawBytes)
                    diskCachedTileCount = PlatformTileDiskCache.countTiles()
                }
                return bitmap
            }
        }
        if (urls.isNotEmpty()) {
            AppLogger.warn(
                "MapTileLoader",
                "Falha ao baixar tile ${coord.style.name} ${coord.z}/${coord.x}/${coord.y}",
                lastError
            )
        }
        return null
    }

    private fun buildCandidateUrls(coord: TileCoord): List<String> {
        return when (coord.style) {
            MapBaseStyle.UBER_DARK -> if (coord.isOverlay) {
                listOf(
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/${coord.z}/${coord.y}/${coord.x}"
                )
            } else {
                listOf(
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/${coord.z}/${coord.y}/${coord.x}",
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/${coord.z}/${coord.y}/${coord.x}"
                )
            }
            MapBaseStyle.UBER_LIGHT -> if (coord.isOverlay) {
                listOf(
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Reference/MapServer/tile/${coord.z}/${coord.y}/${coord.x}"
                )
            } else {
                listOf(
                    "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/${coord.z}/${coord.y}/${coord.x}",
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/${coord.z}/${coord.y}/${coord.x}"
                )
            }
            MapBaseStyle.DETAILED_STREETS -> if (coord.isOverlay) {
                emptyList()
            } else {
                listOf(
                    "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/${coord.z}/${coord.y}/${coord.x}",
                    "https://tile.openstreetmap.org/${coord.z}/${coord.x}/${coord.y}.png"
                )
            }
            MapBaseStyle.GRID_ONLY -> emptyList()
        }
    }
}

