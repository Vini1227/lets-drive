package com.letsdrive.app.data.local

actual object PlatformTileDiskCache {
    actual suspend fun readTile(key: String): ByteArray? = null

    actual suspend fun writeTile(key: String, bytes: ByteArray) {
        // No Web/Wasm o próprio navegador gerencia cache HTTP dos tiles; evita lotar cota de localStorage.
    }

    actual suspend fun clearAll() {
        // Sem cache local manual em Web/Wasm.
    }

    actual suspend fun countTiles(): Int = 0
}
