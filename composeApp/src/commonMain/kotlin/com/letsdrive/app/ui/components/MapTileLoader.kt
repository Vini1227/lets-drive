package com.letsdrive.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.letsdrive.app.data.location.RouteSearchService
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

enum class MapBaseStyle(val label: String) {
    DARK_MATTER("Mapa Escuro"),
    VOYAGER("Mapa de Ruas"),
    GRID_ONLY("Grade Offline")
}

data class TileCoord(
    val style: MapBaseStyle,
    val z: Int,
    val x: Int,
    val y: Int
)

data class ResolvedTileBitmap(
    val bitmap: ImageBitmap,
    val srcFractionX: Float,
    val srcFractionY: Float,
    val srcFractionSize: Float
)

/**
 * Carregador assíncrono de raster tiles Web Mercator (CARTO Dark Matter / Voyager com fallback OSM)
 * com cache em memória LRU simples e fallback de tile-pai durante carregamento progressivo.
 */
object MapTileLoader {

    private const val MAX_CACHED_TILES = 180
    private const val FAILED_RETRY_COOLDOWN_MS = 30_000L

    private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val fetchSemaphore = Semaphore(6)
    private val cache = LinkedHashMap<TileCoord, ImageBitmap>()
    private val inFlight = mutableMapOf<TileCoord, Job>()
    private val failedMarks = mutableMapOf<TileCoord, TimeMark>()

    var revision by mutableIntStateOf(0)
        private set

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
                try {
                    val bmp = fetchSemaphore.withPermit {
                        downloadAndDecodeTile(coord)
                    }
                    if (bmp != null) {
                        putInCache(coord, bmp)
                        failedMarks.remove(coord)
                        revision++
                    } else {
                        failedMarks[coord] = TimeSource.Monotonic.markNow()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    failedMarks[coord] = TimeSource.Monotonic.markNow()
                } finally {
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

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun downloadAndDecodeTile(coord: TileCoord): ImageBitmap? {
        val urls = buildCandidateUrls(coord)
        val client = RouteSearchService.httpClientInstance
        for (url in urls) {
            val decoded = runCatching {
                val response = client.get(url)
                if (!response.status.isSuccess()) return@runCatching null
                val bytes = response.readRawBytes()
                if (bytes.isEmpty()) return@runCatching null
                withContext(Dispatchers.Default) {
                    bytes.decodeToImageBitmap()
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return null
    }

    private fun buildCandidateUrls(coord: TileCoord): List<String> {
        val sub = when ((coord.x + coord.y) and 3) {
            0 -> "a"
            1 -> "b"
            2 -> "c"
            else -> "d"
        }
        return when (coord.style) {
            MapBaseStyle.DARK_MATTER -> listOf(
                "https://$sub.basemaps.cartocdn.com/dark_all/${coord.z}/${coord.x}/${coord.y}.png",
                "https://tile.openstreetmap.org/${coord.z}/${coord.x}/${coord.y}.png"
            )
            MapBaseStyle.VOYAGER -> listOf(
                "https://$sub.basemaps.cartocdn.com/rastertiles/voyager/${coord.z}/${coord.x}/${coord.y}.png",
                "https://tile.openstreetmap.org/${coord.z}/${coord.x}/${coord.y}.png"
            )
            MapBaseStyle.GRID_ONLY -> emptyList()
        }
    }
}

