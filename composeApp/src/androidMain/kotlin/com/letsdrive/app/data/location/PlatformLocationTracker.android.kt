package com.letsdrive.app.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.letsdrive.app.model.LatLng
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

object AndroidLocationHolder {
    var appContext: Context? = null
        private set

    var currentActivity: android.app.Activity? = null

    var permissionRequestCallback: (() -> Unit)? = null

    private val _permissionEpoch = MutableStateFlow(0)
    val permissionEpoch: StateFlow<Int> = _permissionEpoch.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun hasLocationPermission(): Boolean {
        val ctx = appContext ?: return false
        val fine = ContextCompat.checkSelfPermission(
            ctx,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            ctx,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun notifyPermissionResult() {
        _permissionEpoch.value += 1
    }

    fun requestLocationPermission() {
        permissionRequestCallback?.invoke()
    }
}

actual class PlatformLocationTracker actual constructor() {

    actual fun requestPermission() {
        AndroidLocationHolder.requestLocationPermission()
    }

    @SuppressLint("MissingPermission")
    actual fun observeLocationUpdates(intervalMs: Long): Flow<LocationSample> = callbackFlow {
        val context = AndroidLocationHolder.appContext
        val locationManager = context?.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        var listenerRegistered = false
        var receivedRealFix = false

        fun isAnyProviderEnabled(): Boolean {
            val mgr = locationManager ?: return false
            val gps = runCatching { mgr.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
            val net = runCatching { mgr.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
            val fused = runCatching { mgr.isProviderEnabled("fused") }.getOrDefault(false)
            return gps || net || fused
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                receivedRealFix = true
                val speedKmh = if (location.hasSpeed()) {
                    (location.speed * 3.6f).roundToInt().coerceAtLeast(0)
                } else {
                    0
                }
                val accuracy = if (location.hasAccuracy()) location.accuracy else 0f
                trySend(
                    LocationSample(
                        coordinates = LatLng(location.latitude, location.longitude),
                        speedKmh = speedKmh,
                        accuracyMeters = accuracy,
                        isHardwareGps = true,
                        status = GpsSignalStatus.ACTIVE_HARDWARE_GPS
                    )
                )
            }

            @Deprecated("Deprecated in Android API")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

            override fun onProviderEnabled(provider: String) {
                if (!receivedRealFix) {
                    trySend(
                        LocationSample(
                            coordinates = null,
                            speedKmh = 0,
                            accuracyMeters = 0f,
                            isHardwareGps = false,
                            status = GpsSignalStatus.SEARCHING_SATELLITES
                        )
                    )
                }
            }

            override fun onProviderDisabled(provider: String) {
                if (!isAnyProviderEnabled()) {
                    trySend(
                        LocationSample(
                            coordinates = null,
                            speedKmh = 0,
                            accuracyMeters = 0f,
                            isHardwareGps = false,
                            status = GpsSignalStatus.PROVIDER_DISABLED
                        )
                    )
                }
            }
        }

        fun attachProvidersIfPermitted() {
            if (!AndroidLocationHolder.hasLocationPermission()) {
                trySend(
                    LocationSample(
                        coordinates = null,
                        speedKmh = 0,
                        accuracyMeters = 0f,
                        isHardwareGps = false,
                        status = GpsSignalStatus.PERMISSION_DENIED
                    )
                )
                return
            }

            val mgr = locationManager
            if (mgr == null) {
                trySend(
                    LocationSample(
                        coordinates = null,
                        speedKmh = 0,
                        accuracyMeters = 0f,
                        isHardwareGps = false,
                        status = GpsSignalStatus.PROVIDER_DISABLED
                    )
                )
                return
            }

            if (!isAnyProviderEnabled()) {
                trySend(
                    LocationSample(
                        coordinates = null,
                        speedKmh = 0,
                        accuracyMeters = 0f,
                        isHardwareGps = false,
                        status = GpsSignalStatus.PROVIDER_DISABLED
                    )
                )
            }

            if (listenerRegistered) return
            listenerRegistered = true

            runCatching {
                val lastKnown = listOf(
                    "fused",
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER
                ).mapNotNull { provider ->
                    runCatching { mgr.getLastKnownLocation(provider) }.getOrNull()
                }.maxByOrNull { it.time }

                if (lastKnown != null) {
                    receivedRealFix = true
                    val speedKmh = if (lastKnown.hasSpeed()) {
                        (lastKnown.speed * 3.6f).roundToInt().coerceAtLeast(0)
                    } else {
                        0
                    }
                    trySend(
                        LocationSample(
                            coordinates = LatLng(lastKnown.latitude, lastKnown.longitude),
                            speedKmh = speedKmh,
                            accuracyMeters = if (lastKnown.hasAccuracy()) lastKnown.accuracy else 0f,
                            isHardwareGps = true,
                            status = GpsSignalStatus.ACTIVE_HARDWARE_GPS
                        )
                    )
                } else if (isAnyProviderEnabled()) {
                    trySend(
                        LocationSample(
                            coordinates = null,
                            speedKmh = 0,
                            accuracyMeters = 0f,
                            isHardwareGps = false,
                            status = GpsSignalStatus.SEARCHING_SATELLITES
                        )
                    )
                }

                listOf(
                    "fused",
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER
                ).forEach { provider ->
                    runCatching {
                        if (mgr.getProvider(provider) != null) {
                            mgr.requestLocationUpdates(
                                provider,
                                intervalMs,
                                0f,
                                listener,
                                Looper.getMainLooper()
                            )
                        }
                    }
                }
            }.onFailure {
                listenerRegistered = false
            }
        }

        val permissionWatcher = launch {
            AndroidLocationHolder.permissionEpoch.collect {
                attachProvidersIfPermitted()
            }
        }

        awaitClose {
            permissionWatcher.cancel()
            runCatching {
                locationManager?.removeUpdates(listener)
            }
        }
    }
}
