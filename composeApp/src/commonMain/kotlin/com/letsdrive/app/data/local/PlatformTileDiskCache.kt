package com.letsdrive.app.data.local

/**
 * Cache persistente em disco para raster tiles do mapa (offline / redução de banda).
 */
expect object PlatformTileDiskCache {
    suspend fun readTile(key: String): ByteArray?
    suspend fun writeTile(key: String, bytes: ByteArray)
    suspend fun clearAll()
    suspend fun countTiles(): Int
}
