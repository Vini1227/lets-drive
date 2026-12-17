package com.letsdrive.app.data.location

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.letsdrive.app.MainActivity

/**
 * Foreground Service dedicado para manter a captura de GPS ativa enquanto a viagem está em andamento,
 * mesmo com a tela bloqueada ou outro app de navegação (Waze / Google Maps) aberto em primeiro plano.
 */
class ActiveTripLocationService : Service() {

    companion object {
        const val CHANNEL_ID = "lets_drive_active_trip_tracking"
        const val CHANNEL_NAME = "Rastreamento de Viagem Ativa"
        const val NOTIFICATION_ID = 4201
        const val EXTRA_TRIP_TITLE = "extra_trip_title"
        const val ACTION_STOP = "com.letsdrive.app.STOP_TRACKING"
    }

    private var locationManager: LocationManager? = null
    private var fusedClient: FusedLocationProviderClient? = null
    private var isListening = false
    private var isFusedListening = false

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            AndroidLocationHolder.emitServiceLocation(loc)
        }
    }

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            AndroidLocationHolder.emitServiceLocation(location)
        }

        @Deprecated("Deprecated in Android API")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

        override fun onProviderEnabled(provider: String) {}

        override fun onProviderDisabled(provider: String) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AndroidLocationHolder.init(applicationContext)

        if (intent?.action == ACTION_STOP || !AndroidLocationHolder.hasLocationPermission()) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        val tripTitle = intent?.getStringExtra(EXTRA_TRIP_TITLE)?.trim().orEmpty()
            .ifBlank { "Comboio em tempo real" }
        val notification = buildTrackingNotification(tripTitle)

        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
        if (startedForeground.isFailure) {
            stopSelf()
            return START_NOT_STICKY
        }

        registerLocationUpdatesIfNeeded()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun registerLocationUpdatesIfNeeded() {
        if (isListening || !AndroidLocationHolder.hasLocationPermission()) return
        val mgr = (locationManager ?: getSystemService(Context.LOCATION_SERVICE) as? LocationManager)
            ?.also { locationManager = it }
            ?: return

        isListening = true
        runCatching {
            listOf(
                "fused",
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            ).forEach { provider ->
                runCatching {
                    @Suppress("DEPRECATION")
                    if (mgr.getProvider(provider) != null) {
                        mgr.requestLocationUpdates(
                            provider,
                            1000L,
                            0f,
                            listener,
                            Looper.getMainLooper()
                        )
                    }
                }
            }
        }.onFailure {
            isListening = false
        }

        if (!isFusedListening) {
            runCatching {
                val client = (fusedClient ?: LocationServices.getFusedLocationProviderClient(this))
                    .also { fusedClient = it }
                val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                    .setMinUpdateIntervalMillis(500L)
                    .setMinUpdateDistanceMeters(0f)
                    .build()
                client.requestLocationUpdates(req, fusedCallback, Looper.getMainLooper())
                isFusedListening = true
            }
        }
    }

    private fun buildTrackingNotification(tripTitle: String): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager != null &&
            manager.getNotificationChannel(CHANNEL_ID) == null
        ) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantém o GPS ativo em segundo plano durante viagens no Let's Drive."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(this, NOTIFICATION_ID, openAppIntent, pendingFlags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Let's Drive • Viagem ativa")
            .setContentText("Compartilhando localização em tempo real ($tripTitle)")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun stopTrackingAndSelf() {
        unregisterLocationUpdates()
        stopForegroundCompat()
        stopSelf()
    }

    private fun unregisterLocationUpdates() {
        if (isFusedListening) {
            runCatching {
                fusedClient?.removeLocationUpdates(fusedCallback)
            }
            isFusedListening = false
        }
        if (isListening) {
            runCatching {
                locationManager?.removeUpdates(listener)
            }
            isListening = false
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopTrackingAndSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        unregisterLocationUpdates()
        stopForegroundCompat()
        super.onDestroy()
    }
}
