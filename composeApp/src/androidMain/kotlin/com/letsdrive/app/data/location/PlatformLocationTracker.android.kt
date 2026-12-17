package com.letsdrive.app.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.letsdrive.app.model.LatLng
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.TimeMark
import kotlin.time.TimeSource

object AndroidLocationHolder {
    var appContext: Context? = null
        private set

    var currentActivity: android.app.Activity? = null

    var permissionRequestCallback: (() -> Unit)? = null

    private val _permissionEpoch = MutableStateFlow(0)
    val permissionEpoch: StateFlow<Int> = _permissionEpoch.asStateFlow()

    private val _serviceLocations = MutableSharedFlow<LocationSample>(
        replay = 0,
        extraBufferCapacity = 16
    )
    val serviceLocations: SharedFlow<LocationSample> = _serviceLocations.asSharedFlow()

    private val _enhancedLocations = MutableSharedFlow<LocationSample>(
        replay = 0,
        extraBufferCapacity = 16
    )
    val enhancedLocations: SharedFlow<LocationSample> = _enhancedLocations.asSharedFlow()

    @Volatile
    private var lastEnhancedEmitElapsedMs: Long = 0L

    private var desiredBackgroundEnabled: Boolean = false
    private var desiredTripTitle: String = ""

    fun isEnhancedNavigationFresh(): Boolean {
        val last = lastEnhancedEmitElapsedMs
        return last > 0L && (SystemClock.elapsedRealtime() - last) < 1800L
    }

    fun emitEnhancedNavigationSample(
        coordinates: LatLng,
        speedKmh: Int,
        bearingDegrees: Float?
    ) {
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastEnhancedEmitElapsedMs < 650L) return
        lastEnhancedEmitElapsedMs = nowMs
        _enhancedLocations.tryEmit(
            LocationSample(
                coordinates = coordinates,
                speedKmh = speedKmh.coerceAtLeast(0),
                accuracyMeters = 4f,
                isHardwareGps = true,
                status = GpsSignalStatus.ACTIVE_HARDWARE_GPS,
                bearingDegrees = bearingDegrees
            )
        )
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun toLocationSample(location: Location): LocationSample {
        val speedKmh = if (location.hasSpeed()) {
            (location.speed * 3.6f).roundToInt().coerceAtLeast(0)
        } else {
            0
        }
        val accuracy = if (location.hasAccuracy()) location.accuracy else 0f
        val bearing = if (location.hasBearing()) {
            ((location.bearing % 360f) + 360f) % 360f
        } else {
            null
        }
        return LocationSample(
            coordinates = LatLng(location.latitude, location.longitude),
            speedKmh = speedKmh,
            accuracyMeters = accuracy,
            isHardwareGps = true,
            status = GpsSignalStatus.ACTIVE_HARDWARE_GPS,
            bearingDegrees = bearing
        )
    }

    fun emitServiceLocation(location: Location) {
        _serviceLocations.tryEmit(toLocationSample(location))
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
        if (desiredBackgroundEnabled && hasLocationPermission()) {
            syncBackgroundServiceState()
        }
    }

    fun setBackgroundTracking(enabled: Boolean, tripTitle: String) {
        desiredBackgroundEnabled = enabled
        desiredTripTitle = tripTitle
        syncBackgroundServiceState()
    }

    private fun syncBackgroundServiceState() {
        val ctx = appContext ?: return
        if (desiredBackgroundEnabled && hasLocationPermission()) {
            runCatching {
                val intent = Intent(ctx, ActiveTripLocationService::class.java).apply {
                    putExtra(ActiveTripLocationService.EXTRA_TRIP_TITLE, desiredTripTitle)
                }
                ContextCompat.startForegroundService(ctx, intent)
            }
        } else {
            runCatching {
                ctx.stopService(Intent(ctx, ActiveTripLocationService::class.java))
            }
        }
    }

    fun requestLocationPermission() {
        permissionRequestCallback?.invoke()
    }
}

actual class PlatformLocationTracker actual constructor() {

    actual fun requestPermission() {
        AndroidLocationHolder.requestLocationPermission()
    }

    actual fun setBackgroundTrackingEnabled(enabled: Boolean, tripTitle: String) {
        AndroidLocationHolder.setBackgroundTracking(enabled, tripTitle)
    }

    @SuppressLint("MissingPermission")
    actual fun observeLocationUpdates(intervalMs: Long): Flow<LocationSample> = callbackFlow {
        val context = AndroidLocationHolder.appContext
        val locationManager = context?.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val fusedClient: FusedLocationProviderClient? = context?.let {
            runCatching { LocationServices.getFusedLocationProviderClient(it) }.getOrNull()
        }

        var listenerRegistered = false
        var fusedRegistered = false
        var receivedRealFix = false
        var lastDirectEmitMark: TimeMark? = null
        var lastDirectCoords: LatLng? = null

        val fusedCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                if (loc.hasAccuracy() && loc.accuracy > 120f && receivedRealFix) return
                receivedRealFix = true
                if (AndroidLocationHolder.isEnhancedNavigationFresh()) return
                val sample = AndroidLocationHolder.toLocationSample(loc)
                lastDirectEmitMark = TimeSource.Monotonic.markNow()
                lastDirectCoords = sample.coordinates
                trySend(sample)
            }
        }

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
                val sample = AndroidLocationHolder.toLocationSample(location)
                lastDirectEmitMark = TimeSource.Monotonic.markNow()
                lastDirectCoords = sample.coordinates
                trySend(sample)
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

            if (fusedClient != null) {
                if (!fusedRegistered) {
                    runCatching {
                        val reqInterval = intervalMs.coerceIn(400L, 600L)
                        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, reqInterval)
                            .setMinUpdateIntervalMillis(250L)
                            .setMinUpdateDistanceMeters(0f)
                            .build()
                        fusedClient.lastLocation.addOnSuccessListener { lastLoc ->
                            if (lastLoc != null && !receivedRealFix) {
                                receivedRealFix = true
                                val sample = AndroidLocationHolder.toLocationSample(lastLoc)
                                lastDirectEmitMark = TimeSource.Monotonic.markNow()
                                lastDirectCoords = sample.coordinates
                                trySend(sample)
                            }
                        }
                        fusedClient.requestLocationUpdates(
                            request,
                            fusedCallback,
                            Looper.getMainLooper()
                        )
                        fusedRegistered = true
                    }
                }
                return
            }

            // Fallback apenas quando Google Play Services FusedLocation não estiver disponível
            if (listenerRegistered) return
            listenerRegistered = true

            runCatching {
                val lastKnown = listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER
                ).mapNotNull { provider ->
                    runCatching { mgr.getLastKnownLocation(provider) }.getOrNull()
                }.maxByOrNull { it.time }

                if (lastKnown != null) {
                    receivedRealFix = true
                    val sample = AndroidLocationHolder.toLocationSample(lastKnown)
                    lastDirectEmitMark = TimeSource.Monotonic.markNow()
                    lastDirectCoords = sample.coordinates
                    trySend(sample)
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

        val enhancedWatcher = launch {
            AndroidLocationHolder.enhancedLocations.collect { sample ->
                receivedRealFix = true
                lastDirectEmitMark = TimeSource.Monotonic.markNow()
                lastDirectCoords = sample.coordinates
                trySend(sample)
            }
        }

        val serviceWatcher = launch {
            AndroidLocationHolder.serviceLocations.collect { sample ->
                receivedRealFix = true
                if (AndroidLocationHolder.isEnhancedNavigationFresh()) return@collect
                val coords = sample.coordinates
                val prevCoords = lastDirectCoords
                val recentDirect = lastDirectEmitMark?.elapsedNow()?.inWholeMilliseconds?.let { it < 800L } == true
                val samePoint = coords != null && prevCoords != null &&
                    abs(coords.latitude - prevCoords.latitude) < 1e-5 &&
                    abs(coords.longitude - prevCoords.longitude) < 1e-5
                if (!recentDirect || !samePoint) {
                    trySend(sample)
                }
            }
        }

        awaitClose {
            permissionWatcher.cancel()
            enhancedWatcher.cancel()
            serviceWatcher.cancel()
            if (fusedRegistered) {
                runCatching { fusedClient?.removeLocationUpdates(fusedCallback) }
            }
            runCatching {
                locationManager?.removeUpdates(listener)
            }
        }
    }
}
