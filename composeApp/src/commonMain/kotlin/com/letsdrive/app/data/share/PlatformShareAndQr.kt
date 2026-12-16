package com.letsdrive.app.data.share

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal object InviteShareMessages {
    fun buildInviteText(inviteCode: String, destinationName: String, inviteLink: String): String {
        val code = QrCodeEncoder.normalizeInviteCode(inviteCode)
        val deepLink = inviteLink.takeIf { it.isNotBlank() } ?: QrCodeEncoder.buildQrPayload(code)
        return "Entre na nossa rota pelo Let's Drive rumo a $destinationName!\n" +
            "Código da sala: $code\n" +
            "Abrir no app: $deepLink"
    }
}

object DeepLinkBus {
    private val _incomingInviteCodes = MutableSharedFlow<String>(
        replay = 1,
        extraBufferCapacity = 4
    )
    val incomingInviteCodes: SharedFlow<String> = _incomingInviteCodes.asSharedFlow()

    private var pendingInitialCode: String? = null

    fun onDeepLinkReceived(rawUrlOrCode: String?) {
        val extracted = QrCodeEncoder.extractInviteCode(rawUrlOrCode) ?: return
        pendingInitialCode = extracted
        _incomingInviteCodes.tryEmit(extracted)
    }

    fun consumePendingCode(): String? {
        val current = pendingInitialCode
        pendingInitialCode = null
        return current
    }
}

expect object PlatformShareAndQr {
    fun shareTripInvite(inviteCode: String, destinationName: String, inviteLink: String)
    fun scanOrReadInviteCode(): String?
    fun launchQrScanner(onCodeDetected: (String) -> Unit, onFallbackNeeded: () -> Unit)
    fun consumeInitialInviteCodeFromLaunch(): String?
    fun openExternalNavigation(latitude: Double, longitude: Double, label: String)
}

