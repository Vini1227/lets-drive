package com.letsdrive.app.data.location

import com.letsdrive.app.model.LatLng
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLDistanceFilterNone
import platform.CoreLocation.kCLLocationAccuracyBestForNavigation
import platform.Foundation.NSError
import platform.darwin.NSObject
import kotlin.math.roundToInt

@OptIn(ExperimentalForeignApi::class)
private object IosBackgroundTrackingCoordinator {
    var isEnabled: Boolean = false
        private set
    private val activeManagers = mutableSetOf<CLLocationManager>()

    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        activeManagers.forEach { applyTo(it) }
    }

    fun register(manager: CLLocationManager) {
        activeManagers.add(manager)
        applyTo(manager)
    }

    fun unregister(manager: CLLocationManager) {
        activeManagers.remove(manager)
        runCatching {
            manager.allowsBackgroundLocationUpdates = false
            manager.showsBackgroundLocationIndicator = false
        }
    }

    fun applyTo(manager: CLLocationManager) {
        runCatching {
            manager.pausesLocationUpdatesAutomatically = !isEnabled
            manager.allowsBackgroundLocationUpdates = isEnabled
            manager.showsBackgroundLocationIndicator = isEnabled
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
actual class PlatformLocationTracker actual constructor() {

    private val permissionRequester = CLLocationManager()

    actual fun requestPermission() {
        permissionRequester.requestWhenInUseAuthorization()
    }

    actual fun setBackgroundTrackingEnabled(enabled: Boolean, tripTitle: String) {
        IosBackgroundTrackingCoordinator.setEnabled(enabled)
    }

    actual fun observeLocationUpdates(intervalMs: Long): Flow<LocationSample> = callbackFlow {
        val manager = CLLocationManager()
        manager.desiredAccuracy = kCLLocationAccuracyBestForNavigation
        manager.distanceFilter = kCLDistanceFilterNone

        var hasFixedLocation = false

        fun applyAuthorizationState(mgr: CLLocationManager) {
            if (!CLLocationManager.locationServicesEnabled()) {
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

            when (mgr.authorizationStatus) {
                kCLAuthorizationStatusDenied,
                kCLAuthorizationStatusRestricted -> {
                    trySend(
                        LocationSample(
                            coordinates = null,
                            speedKmh = 0,
                            accuracyMeters = 0f,
                            isHardwareGps = false,
                            status = GpsSignalStatus.PERMISSION_DENIED
                        )
                    )
                }

                kCLAuthorizationStatusNotDetermined -> {
                    trySend(
                        LocationSample(
                            coordinates = null,
                            speedKmh = 0,
                            accuracyMeters = 0f,
                            isHardwareGps = false,
                            status = GpsSignalStatus.SEARCHING_SATELLITES
                        )
                    )
                    mgr.requestWhenInUseAuthorization()
                }

                kCLAuthorizationStatusAuthorizedWhenInUse,
                kCLAuthorizationStatusAuthorizedAlways -> {
                    if (!hasFixedLocation) {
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
                    IosBackgroundTrackingCoordinator.register(mgr)
                    mgr.startUpdatingLocation()
                }

                else -> Unit
            }
        }

        val delegate = object : NSObject(), CLLocationManagerDelegateProtocol {
            override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
                val lastLoc = didUpdateLocations.lastOrNull() as? CLLocation ?: return
                hasFixedLocation = true
                val coords = lastLoc.coordinate.useContents {
                    LatLng(latitude = latitude, longitude = longitude)
                }
                val rawSpeedMps = lastLoc.speed
                val speedKmh = if (rawSpeedMps >= 0.0) {
                    (rawSpeedMps * 3.6).roundToInt().coerceAtLeast(0)
                } else {
                    0
                }
                val accuracy = lastLoc.horizontalAccuracy.toFloat().let {
                    if (it < 0f) 0f else it
                }
                val rawCourse = lastLoc.course
                val bearing = if (rawCourse in 0.0..360.0) rawCourse.toFloat() else null

                trySend(
                    LocationSample(
                        coordinates = coords,
                        speedKmh = speedKmh,
                        accuracyMeters = accuracy,
                        isHardwareGps = true,
                        status = GpsSignalStatus.ACTIVE_HARDWARE_GPS,
                        bearingDegrees = bearing
                    )
                )
            }

            override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
                applyAuthorizationState(manager)
            }

            override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
                applyAuthorizationState(manager)
            }
        }

        manager.delegate = delegate
        applyAuthorizationState(manager)

        awaitClose {
            IosBackgroundTrackingCoordinator.unregister(manager)
            manager.stopUpdatingLocation()
            manager.delegate = null
        }
    }
}
