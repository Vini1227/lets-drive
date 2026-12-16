package com.letsdrive.app.data.location

import com.letsdrive.app.model.LatLng
import kotlinx.coroutines.flow.Flow

enum class GpsSignalStatus {
    PERMISSION_DENIED,
    PROVIDER_DISABLED,
    SEARCHING_SATELLITES,
    ACTIVE_HARDWARE_GPS
}

/**
 * Amostra de telemetria GPS emitida pelo rastreador nativo de cada plataforma.
 * `coordinates` é nulo enquanto não houver posição real de hardware (sem coordenadas inventadas).
 */
data class LocationSample(
    val coordinates: LatLng? = null,
    val speedKmh: Int = 0,
    val accuracyMeters: Float = 0f,
    val isHardwareGps: Boolean = false,
    val status: GpsSignalStatus = GpsSignalStatus.SEARCHING_SATELLITES,
    val bearingDegrees: Float? = null
)

/**
 * Rastreador de localização multiplataforma:
 * - Android (`androidMain`): `LocationManager` nativo (`GPS_PROVIDER` / `NETWORK_PROVIDER`) + `ForegroundService`.
 * - iOS (`iosMain`): `CLLocationManager` nativo do `CoreLocation` com suporte a background.
 * - Web (`wasmJsMain`): `navigator.geolocation.watchPosition` do navegador.
 */
expect class PlatformLocationTracker() {
    fun observeLocationUpdates(intervalMs: Long = 2500L): Flow<LocationSample>
    fun requestPermission()
    fun setBackgroundTrackingEnabled(enabled: Boolean, tripTitle: String = "")
}
