package com.letsdrive.app.data.local

import com.letsdrive.app.data.remote.AppLogger
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
actual object PlatformTileDiskCache {
    private const val CACHE_DIR_NAME = "map_tiles_v1"
    private const val MAX_DISK_TILES = 500
    private const val EVICT_BATCH_COUNT = 60

    private fun resolveCacheDirPath(): String? {
        val fileManager = NSFileManager.defaultManager
        val cachesUrl = fileManager.URLsForDirectory(
            directory = NSCachesDirectory,
            inDomains = NSUserDomainMask
        ).firstOrNull() as? NSURL ?: return null
        val dirUrl = cachesUrl.URLByAppendingPathComponent(CACHE_DIR_NAME, isDirectory = true)
        val dirPath = dirUrl?.path ?: return null
        if (!fileManager.fileExistsAtPath(dirPath)) {
            fileManager.createDirectoryAtPath(
                path = dirPath,
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
        }
        return dirPath
    }

    private fun sanitizeFileName(key: String): String {
        return key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }

    actual suspend fun readTile(key: String): ByteArray? = withContext(Dispatchers.Default) {
        runCatching {
            val dirPath = resolveCacheDirPath() ?: return@runCatching null
            val filePath = "$dirPath/${sanitizeFileName(key)}"
            val data = NSData.dataWithContentsOfFile(filePath) ?: return@runCatching null
            val length = data.length.toInt()
            if (length <= 0) return@runCatching null
            val src = data.bytes ?: return@runCatching null
            val out = ByteArray(length)
            out.usePinned { pinned ->
                memcpy(pinned.addressOf(0), src, data.length)
            }
            out
        }.onFailure { err ->
            AppLogger.warn("TileDiskCache", "Falha ao ler tile em disco (iOS): $key", err)
        }.getOrNull()
    }

    actual suspend fun writeTile(key: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        withContext(Dispatchers.Default) {
            runCatching {
                val dirPath = resolveCacheDirPath() ?: return@runCatching
                val filePath = "$dirPath/${sanitizeFileName(key)}"
                val data = bytes.usePinned { pinned ->
                    NSData.dataWithBytes(pinned.addressOf(0), bytes.size.toULong())
                }
                data.writeToFile(filePath, atomically = true)
                evictIfNeeded(dirPath)
            }.onFailure { err ->
                AppLogger.warn("TileDiskCache", "Falha ao gravar tile em disco (iOS): $key", err)
            }
        }
    }

    actual suspend fun clearAll() {
        withContext(Dispatchers.Default) {
            runCatching {
                val dirPath = resolveCacheDirPath() ?: return@runCatching
                val fileManager = NSFileManager.defaultManager
                fileManager.removeItemAtPath(dirPath, error = null)
                fileManager.createDirectoryAtPath(
                    path = dirPath,
                    withIntermediateDirectories = true,
                    attributes = null,
                    error = null
                )
            }.onFailure { err ->
                AppLogger.warn("TileDiskCache", "Falha ao limpar cache de tiles (iOS)", err)
            }
        }
    }

    actual suspend fun countTiles(): Int = withContext(Dispatchers.Default) {
        runCatching {
            val dirPath = resolveCacheDirPath() ?: return@runCatching 0
            val contents = NSFileManager.defaultManager.contentsOfDirectoryAtPath(dirPath, error = null)
            contents?.size ?: 0
        }.getOrDefault(0)
    }

    private fun evictIfNeeded(dirPath: String) {
        val fileManager = NSFileManager.defaultManager
        val names = fileManager.contentsOfDirectoryAtPath(dirPath, error = null)
            ?.mapNotNull { it as? String }
            ?: return
        if (names.size <= MAX_DISK_TILES) return
        val toRemoveCount = (names.size - MAX_DISK_TILES + EVICT_BATCH_COUNT).coerceAtMost(names.size)
        names.take(toRemoveCount).forEach { name ->
            fileManager.removeItemAtPath("$dirPath/$name", error = null)
        }
    }
}
