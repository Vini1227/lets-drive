package com.letsdrive.app.data.local

import com.letsdrive.app.data.location.AndroidLocationHolder
import com.letsdrive.app.data.remote.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

actual object PlatformTileDiskCache {
    private const val CACHE_DIR_NAME = "map_tiles_v1"
    private const val MAX_DISK_TILES = 500
    private const val EVICT_BATCH_COUNT = 60

    private fun resolveCacheDir(): File? {
        val base = AndroidLocationHolder.appContext?.cacheDir ?: return null
        val dir = File(base, CACHE_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir.takeIf { it.isDirectory }
    }

    private fun sanitizeFileName(key: String): String {
        return key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }

    actual suspend fun readTile(key: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = resolveCacheDir() ?: return@runCatching null
            val file = File(dir, sanitizeFileName(key))
            if (!file.isFile) return@runCatching null
            val bytes = file.readBytes()
            if (bytes.isEmpty()) return@runCatching null
            file.setLastModified(System.currentTimeMillis())
            bytes
        }.onFailure { err ->
            AppLogger.warn("TileDiskCache", "Falha ao ler tile do disco: $key", err)
        }.getOrNull()
    }

    actual suspend fun writeTile(key: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = resolveCacheDir() ?: return@runCatching
                val file = File(dir, sanitizeFileName(key))
                val temp = File(dir, "${sanitizeFileName(key)}.tmp")
                temp.writeBytes(bytes)
                if (!temp.renameTo(file)) {
                    file.writeBytes(bytes)
                    temp.delete()
                }
                evictIfNeeded(dir)
            }.onFailure { err ->
                AppLogger.warn("TileDiskCache", "Falha ao gravar tile no disco: $key", err)
            }
        }
    }

    actual suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = resolveCacheDir() ?: return@runCatching
                dir.listFiles()?.forEach { it.delete() }
            }.onFailure { err ->
                AppLogger.warn("TileDiskCache", "Falha ao limpar cache de tiles em disco", err)
            }
        }
    }

    actual suspend fun countTiles(): Int = withContext(Dispatchers.IO) {
        runCatching {
            val dir = resolveCacheDir() ?: return@runCatching 0
            dir.listFiles()?.count { it.isFile && !it.name.endsWith(".tmp") } ?: 0
        }.getOrDefault(0)
    }

    private fun evictIfNeeded(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
        if (files.size <= MAX_DISK_TILES) return
        files.sortedBy { it.lastModified() }
            .take((files.size - MAX_DISK_TILES + EVICT_BATCH_COUNT).coerceAtMost(files.size))
            .forEach { it.delete() }
    }
}
