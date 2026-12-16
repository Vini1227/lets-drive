package com.letsdrive.app.data.share

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.letsdrive.app.data.location.AndroidLocationHolder
import com.letsdrive.app.data.remote.AppLogger

actual object PlatformShareAndQr {

    fun prewarmScanner(context: Context) {
        runCatching {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
            val scanner = GmsBarcodeScanning.getClient(context.applicationContext, options)
            val request = ModuleInstallRequest.newBuilder()
                .addApi(scanner)
                .build()
            ModuleInstall.getClient(context.applicationContext)
                .installModules(request)
        }
    }

    actual fun shareTripInvite(inviteCode: String, destinationName: String, inviteLink: String) {
        val ctx = AndroidLocationHolder.appContext ?: return
        val normalizedCode = QrCodeEncoder.normalizeInviteCode(inviteCode)
        val shareText = InviteShareMessages.buildInviteText(normalizedCode, destinationName, inviteLink)

        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Convite Let's Drive ($normalizedCode)")
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            val chooser = Intent.createChooser(sendIntent, "Compartilhar convite da rota").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
        }
    }

    actual fun scanOrReadInviteCode(): String? {
        val ctx = AndroidLocationHolder.appContext ?: return null
        return runCatching {
            val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return@runCatching null
            val clipText = clipboard.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(ctx)
                ?.toString()
            QrCodeEncoder.extractInviteCode(clipText)
        }.getOrNull()
    }

    actual fun launchQrScanner(onCodeDetected: (String) -> Unit, onFallbackNeeded: () -> Unit) {
        val activity = AndroidLocationHolder.currentActivity
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            onFallbackNeeded()
            return
        }

        runCatching {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build()
            val scanner = GmsBarcodeScanning.getClient(activity, options)
            scanner.startScan()
                .addOnSuccessListener { barcode ->
                    val detected = QrCodeEncoder.extractInviteCode(barcode.rawValue)
                    if (detected != null) {
                        onCodeDetected(detected)
                    } else {
                        onFallbackNeeded()
                    }
                }
                .addOnFailureListener { err ->
                    val mlErr = err as? MlKitException
                    val isCancelled = mlErr?.errorCode == MlKitException.CODE_SCANNER_CANCELLED ||
                        err.message?.contains("cancel", ignoreCase = true) == true
                    if (!isCancelled) {
                        AppLogger.warn("QrScanner", "Scanner QR indisponível no Android (${mlErr?.errorCode})", err)
                        if (mlErr?.errorCode == MlKitException.CODE_SCANNER_UNAVAILABLE) {
                            prewarmScanner(activity.applicationContext)
                        }
                        onFallbackNeeded()
                    }
                }
        }.onFailure {
            onFallbackNeeded()
        }
    }

    actual fun consumeInitialInviteCodeFromLaunch(): String? = DeepLinkBus.consumePendingCode()

    actual fun openExternalNavigation(latitude: Double, longitude: Double, label: String) {
        val ctx = AndroidLocationHolder.appContext ?: return
        val encodedLabel = Uri.encode(label.ifBlank { "Destino" })
        val geoUri = Uri.parse("geo:0,0?q=$latitude,$longitude($encodedLabel)")
        val geoResult = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(intent)
        }
        if (geoResult.isFailure) {
            runCatching {
                val webUri = Uri.parse(
                    "https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude&travelmode=driving"
                )
                val fallbackIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                ctx.startActivity(fallbackIntent)
            }
        }
    }
}

