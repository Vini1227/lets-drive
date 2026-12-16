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
    onFix: (lat: Double, lon: Double, speedMps: Double, headingDeg: Double, accuracyMeters: Double) -> Unit,
    onError: (code: Int) -> Unit
): Int = js(
    """(() => {
        try {
            if (!navigator || !navigator.geolocation) { onError(2); return -1; }
            window.__ldGeoWatches = window.__ldGeoWatches || {};
            var key = Math.floor(Math.random() * 1000000000) + 1;
            var handlePos = function(pos) {
                var c = pos.coords || {};
                var sp = (typeof c.speed === 'number' && !isNaN(c.speed) && c.speed >= 0) ? c.speed : -1;
                var hd = (typeof c.heading === 'number' && !isNaN(c.heading) && c.heading >= 0 && c.heading <= 360) ? c.heading : -1;
                var acc = (typeof c.accuracy === 'number' && !isNaN(c.accuracy)) ? c.accuracy : 0;
                onFix(c.latitude, c.longitude, sp, hd, acc);
            };
            var primaryId = navigator.geolocation.watchPosition(
                handlePos,
                function(err) {
                    var code = err && typeof err.code === 'number' ? err.code : 2;
                    if (code === 1) { onError(1); return; }
                    try {
                        if (window.__ldGeoWatches[key] != null) {
                            navigator.geolocation.clearWatch(window.__ldGeoWatches[key]);
                        }
                        var fallbackId = navigator.geolocation.watchPosition(
                            handlePos,
                            function(err2) {
                                onError(err2 && typeof err2.code === 'number' ? err2.code : 2);
                            },
                            { enableHighAccuracy: false, maximumAge: 30000, timeout: 20000 }
                        );
                        window.__ldGeoWatches[key] = fallbackId;
                    } catch (e2) {
                        onError(code);
                    }
                },
                { enableHighAccuracy: true, maximumAge: intervalMs, timeout: 15000 }
            );
            window.__ldGeoWatches[key] = primaryId;
            return key;
        } catch (e) {
            onError(2);
            return -1;
        }
    })()"""
)

private fun jsClearGeolocationWatch(watchId: Int): Unit = js(
    "(() => { try { if (watchId >= 0 && typeof navigator !== 'undefined' && navigator.geolocation) { var map = window.__ldGeoWatches || {}; var realId = map[watchId] != null ? map[watchId] : watchId; navigator.geolocation.clearWatch(realId); delete map[watchId]; } } catch (e) {} })()"
)

private fun jsRequestGeolocationOnce(): Unit = js(
    "(() => { try { if (typeof navigator !== 'undefined' && navigator.geolocation) { navigator.geolocation.getCurrentPosition(function(){}, function(){}, { enableHighAccuracy: true, timeout: 10000 }); } } catch (e) {} })()"
)

actual class PlatformLocationTracker actual constructor() {

    actual fun requestPermission() {
        jsRequestGeolocationOnce()
    }

    actual fun setBackgroundTrackingEnabled(enabled: Boolean, tripTitle: String) = Unit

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
            onFix = { lat, lon, speedMps, headingDeg, accuracyMeters ->
                val speedKmh = if (speedMps >= 0.0) {
                    (speedMps * 3.6).roundToInt().coerceAtLeast(0)
                } else {
                    0
                }
                val bearing = if (headingDeg in 0.0..360.0) headingDeg.toFloat() else null
                trySend(
                    LocationSample(
                        coordinates = LatLng(latitude = lat, longitude = lon),
                        speedKmh = speedKmh,
                        accuracyMeters = accuracyMeters.toFloat().coerceAtLeast(0f),
                        isHardwareGps = true,
                        status = GpsSignalStatus.ACTIVE_HARDWARE_GPS,
                        bearingDegrees = bearing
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
