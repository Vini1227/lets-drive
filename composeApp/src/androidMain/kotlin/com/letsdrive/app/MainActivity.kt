package com.letsdrive.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.letsdrive.app.data.location.AndroidLocationHolder
import com.letsdrive.app.data.share.DeepLinkBus
import com.letsdrive.app.data.share.PlatformShareAndQr

class MainActivity : ComponentActivity() {

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        AndroidLocationHolder.notifyPermissionResult()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        AndroidLocationHolder.init(this)
        AndroidLocationHolder.currentActivity = this
        AndroidLocationHolder.permissionRequestCallback = {
            requestMissingPermissions()
        }
        PlatformShareAndQr.prewarmScanner(this)

        handleDeepLinkIntent(intent)
        requestMissingPermissions()

        setContent {
            App()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(targetIntent: Intent?) {
        val dataUri = targetIntent?.dataString ?: return
        DeepLinkBus.onDeepLinkReceived(dataUri)
    }

    override fun onStart() {
        super.onStart()
        AndroidLocationHolder.currentActivity = this
    }

    override fun onResume() {
        super.onResume()
        AndroidLocationHolder.currentActivity = this
        AndroidLocationHolder.notifyPermissionResult()
    }

    override fun onDestroy() {
        if (AndroidLocationHolder.currentActivity === this) {
            AndroidLocationHolder.currentActivity = null
        }
        AndroidLocationHolder.permissionRequestCallback = null
        super.onDestroy()
    }

    private fun requestMissingPermissions() {
        val permissionsToRequest = mutableListOf<String>()
        if (!AndroidLocationHolder.hasLocationPermission()) {
            permissionsToRequest += Manifest.permission.ACCESS_FINE_LOCATION
            permissionsToRequest += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionsToRequest += Manifest.permission.POST_NOTIFICATIONS
        }

        if (permissionsToRequest.isNotEmpty()) {
            locationPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            AndroidLocationHolder.notifyPermissionResult()
        }
    }
}
