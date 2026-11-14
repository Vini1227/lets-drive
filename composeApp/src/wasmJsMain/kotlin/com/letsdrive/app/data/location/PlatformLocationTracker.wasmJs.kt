package com.letsdrive.app.data.location

import com.letsdrive.app.model.LatLng
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.roundToInt

private fun jsHasGeolocation(): Boolean = js(
    "(() => { try { return typeof navigator !== 'undefined' && !!navigator.geolocation; } catch (e) { return false; } })()"
)

private fun jsWatchGeolocation(
    intervalMs: Int,
    onFix: (lat: Double, lon: Double, speedMps: Double, accuracyMeters: Double) -> Unit,
    onError: (code: Int) -> Unit
): Int = js(
    "(() => { try { if (!navigator || !navigator.geolocation) { onError(2); return -1; } return navigator.geolocation.watchPosition(function(pos) { var c = pos.coords || {}; var sp = (typeof c.speed === 'number' && !isNaN(c.speed) && c.speed >= 0) ? c.speed : -1; var acc = (typeof c.accuracy === 'number' && !isNaN(c.accuracy)) ? c.accuracy : 0; onFix(c.latitude, c.longitude, sp, acc); }, function(err) { onError(err && typeof err.code === 'number' ? err.code : 2); }, { enableHighAccuracy: true, maximumAge: intervalMs, timeout: 15000 }); } catch (e) { onError(2); return -1; } })()"
)

private fun jsClearGeolocationWatch(watchId: Int): Unit = js(
    "(() => { try { if (watchId >= 0 && typeof navigator !== 'undefined' && navigator.geolocation) { navigator.geolocation.clearWatch(watchId); } } catch (e) {} })()"
)

private fun jsRequestGeolocationOnce(): Unit = js(
    "(() => { try { if (typeof navigator !== 'undefined' && navigator.geolocation) { navigator.geolocation.getCurrentPosition(function(){}, function(){}, { enableHighAccuracy: true, timeout: 10000 }); } } catch (e) {} })()"
)

actual class PlatformLocationTracker actual constructor() {

    actual fun requestPermission() {
        jsRequestGeolocationOnce()
    }

    actual fun observeLocationUpdates(intervalMs: Long): Flow<LocationSample> = callbackFlow {
        if (!jsHasGeolocation()) {
            trySend(
                LocationSample(
                    coordinates = null,
                    speedKmh = 0,
                    accuracyMeters = 0f,
                    isHardwareGps = false,
                    status = GpsSignalStatus.PROVIDER_DISABLED
                )
            )
            awaitClose { }
            return@callbackFlow
        }

        trySend(
            LocationSample(
                coordinates = null,
                speedKmh = 0,
                accuracyMeters = 0f,
                isHardwareGps = false,
                status = GpsSignalStatus.SEARCHING_SATELLITES
            )
        )

        val watchId = jsWatchGeolocation(
            intervalMs = intervalMs.toInt().coerceAtLeast(1000),
            onFix = { lat, lon, speedMps, accuracyMeters ->
                val speedKmh = if (speedMps >= 0.0) {
                    (speedMps * 3.6).roundToInt().coerceAtLeast(0)
                } else {
                    0
                }
                trySend(
                    LocationSample(
                        coordinates = LatLng(latitude = lat, longitude = lon),
                        speedKmh = speedKmh,
                        accuracyMeters = accuracyMeters.toFloat().coerceAtLeast(0f),
                        isHardwareGps = true,
                        status = GpsSignalStatus.ACTIVE_HARDWARE_GPS
                    )
                )
            },
            onError = { code ->
                val status = if (code == 1) {
                    GpsSignalStatus.PERMISSION_DENIED
                } else {
                    GpsSignalStatus.PROVIDER_DISABLED
                }
                trySend(
                    LocationSample(
                        coordinates = null,
                        speedKmh = 0,
                        accuracyMeters = 0f,
                        isHardwareGps = false,
                        status = status
                    )
                )
            }
        )

        awaitClose {
            jsClearGeolocationWatch(watchId)
        }
    }
}
