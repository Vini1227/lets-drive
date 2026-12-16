package com.letsdrive.app.data.share

import com.letsdrive.app.data.remote.AppLogger
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeQRCode
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSURL
import platform.QuartzCore.CATransaction
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIAction
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeSystem
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIFont
import platform.UIKit.UILabel
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIPasteboard
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue

actual object PlatformShareAndQr {

    actual fun shareTripInvite(inviteCode: String, destinationName: String, inviteLink: String) {
        val normalizedCode = QrCodeEncoder.normalizeInviteCode(inviteCode)
        val shareText = InviteShareMessages.buildInviteText(normalizedCode, destinationName, inviteLink)

        runCatching {
            val rootVc = topMostViewController() ?: return
            val controller = UIActivityViewController(
                activityItems = listOf(shareText),
                applicationActivities = null
            )
            rootVc.presentViewController(controller, animated = true, completion = null)
        }
    }

    actual fun scanOrReadInviteCode(): String? {
        return runCatching {
            QrCodeEncoder.extractInviteCode(UIPasteboard.generalPasteboard.string)
        }.getOrNull()
    }

    actual fun launchQrScanner(onCodeDetected: (String) -> Unit, onFallbackNeeded: () -> Unit) {
        dispatch_async(dispatch_get_main_queue()) {
            val status = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)
            when (status) {
                AVAuthorizationStatusAuthorized -> {
                    presentIosQrScanner(onCodeDetected, onFallbackNeeded)
                }

                AVAuthorizationStatusNotDetermined -> {
                    AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                        dispatch_async(dispatch_get_main_queue()) {
                            if (granted) {
                                presentIosQrScanner(onCodeDetected, onFallbackNeeded)
                            } else {
                                onFallbackNeeded()
                            }
                        }
                    }
                }

                else -> {
                    onFallbackNeeded()
                }
            }
        }
    }

    actual fun consumeInitialInviteCodeFromLaunch(): String? = DeepLinkBus.consumePendingCode()

    actual fun openExternalNavigation(latitude: Double, longitude: Double, label: String) {
        val app = UIApplication.sharedApplication
        val googleMapsUrl = NSURL.URLWithString(
            "comgooglemaps://?daddr=$latitude,$longitude&directionsmode=driving"
        )
        val wazeUrl = NSURL.URLWithString(
            "waze://?ll=$latitude,$longitude&navigate=yes"
        )
        val appleMapsUrl = NSURL.URLWithString(
            "http://maps.apple.com/?daddr=$latitude,$longitude&dirflg=d"
        )

        val targetUrl = when {
            googleMapsUrl != null && app.canOpenURL(googleMapsUrl) -> googleMapsUrl
            wazeUrl != null && app.canOpenURL(wazeUrl) -> wazeUrl
            else -> appleMapsUrl
        } ?: return

        app.openURL(targetUrl, options = emptyMap<Any?, Any?>(), completionHandler = null)
    }

    private fun topMostViewController(): UIViewController? {
        var current = UIApplication.sharedApplication.keyWindow?.rootViewController
            ?: (UIApplication.sharedApplication.windows.firstOrNull() as? UIWindow)?.rootViewController
        while (current?.presentedViewController != null) {
            current = current.presentedViewController
        }
        return current
    }

    private fun presentIosQrScanner(
        onCodeDetected: (String) -> Unit,
        onFallbackNeeded: () -> Unit
    ) {
        val presenter = topMostViewController()
        if (presenter == null) {
            onFallbackNeeded()
            return
        }
        val scannerVc = IosQrScannerViewController(
            onCodeDetected = onCodeDetected,
            onFallbackNeeded = onFallbackNeeded
        ).apply {
            modalPresentationStyle = UIModalPresentationFullScreen
        }
        presenter.presentViewController(scannerVc, animated = true, completion = null)
    }
}

private class QrMetadataDelegate(
    private val onQrString: (String) -> Unit
) : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {

    override fun captureOutput(
        output: AVCaptureOutput,
        didOutputMetadataObjects: List<*>,
        fromConnection: AVCaptureConnection
    ) {
        for (obj in didOutputMetadataObjects) {
            val codeObj = obj as? AVMetadataMachineReadableCodeObject ?: continue
            val raw = codeObj.stringValue ?: continue
            onQrString(raw)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private class IosQrScannerViewController(
    private val onCodeDetected: (String) -> Unit,
    private val onFallbackNeeded: () -> Unit
) : UIViewController(nibName = null, bundle = null) {

    private var captureSession: AVCaptureSession? = null
    private var previewLayer: AVCaptureVideoPreviewLayer? = null
    private var metadataDelegate: QrMetadataDelegate? = null
    private var hasCompleted = false
    private var cameraUnavailable = false

    private val titleLabel = UILabel()
    private val subtitleLabel = UILabel()
    private val targetFrameView = UIView()
    private val closeButton = UIButton.buttonWithType(UIButtonTypeSystem)
    private val manualButton = UIButton.buttonWithType(UIButtonTypeSystem)

    override fun viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.blackColor

        val setupOk = setupCaptureSession()
        setupOverlayUi()

        if (!setupOk) {
            cameraUnavailable = true
        }
    }

    override fun viewDidAppear(animated: Boolean) {
        super.viewDidAppear(animated)
        if (cameraUnavailable && !hasCompleted) {
            hasCompleted = true
            dismissViewControllerAnimated(true) {
                onFallbackNeeded()
            }
            return
        }
        val session = captureSession ?: return
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
            if (!session.running) {
                session.startRunning()
            }
        }
    }

    override fun viewWillDisappear(animated: Boolean) {
        super.viewWillDisappear(animated)
        val session = captureSession
        if (session != null && session.running) {
            dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
                if (session.running) {
                    session.stopRunning()
                }
            }
        }
    }

    override fun viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        val bounds = view.bounds
        val (width, height) = bounds.useContents { size.width to size.height }
        val (topInset, bottomInset) = view.safeAreaInsets.useContents { top to bottom }

        CATransaction.begin()
        CATransaction.setDisableActions(true)
        previewLayer?.setFrame(bounds)
        CATransaction.commit()

        closeButton.setFrame(CGRectMake(width - 96.0, topInset + 12.0, 80.0, 38.0))
        titleLabel.setFrame(CGRectMake(24.0, topInset + 56.0, width - 48.0, 28.0))
        subtitleLabel.setFrame(CGRectMake(28.0, topInset + 88.0, width - 56.0, 42.0))

        val boxSize = (width * 0.66).coerceIn(200.0, 280.0)
        targetFrameView.setFrame(
            CGRectMake(
                (width - boxSize) / 2.0,
                (height - boxSize) / 2.0 - 10.0,
                boxSize,
                boxSize
            )
        )
        manualButton.setFrame(
            CGRectMake(
                32.0,
                height - bottomInset - 72.0,
                width - 64.0,
                48.0
            )
        )
    }

    private fun setupCaptureSession(): Boolean {
        return runCatching {
            val videoDevice = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)
                ?: return false
            val input = AVCaptureDeviceInput.deviceInputWithDevice(videoDevice, error = null)
                ?: return false

            val session = AVCaptureSession()
            if (!session.canAddInput(input)) return false
            session.addInput(input)

            val output = AVCaptureMetadataOutput()
            if (!session.canAddOutput(output)) return false
            session.addOutput(output)

            val delegate = QrMetadataDelegate { rawPayload ->
                if (hasCompleted) return@QrMetadataDelegate
                val extracted = QrCodeEncoder.extractInviteCode(rawPayload) ?: return@QrMetadataDelegate
                hasCompleted = true
                dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
                    if (session.running) session.stopRunning()
                }
                dismissViewControllerAnimated(true) {
                    onCodeDetected(extracted)
                }
            }
            metadataDelegate = delegate
            output.setMetadataObjectsDelegate(delegate, dispatch_get_main_queue())
            output.metadataObjectTypes = listOfNotNull(AVMetadataObjectTypeQRCode)

            val preview = AVCaptureVideoPreviewLayer(session = session).apply {
                videoGravity = AVLayerVideoGravityResizeAspectFill
            }
            view.layer.addSublayer(preview)
            captureSession = session
            previewLayer = preview
            true
        }.onFailure { err ->
            AppLogger.warn("QrScanner", "Falha ao inicializar câmera iOS AVFoundation", err)
        }.getOrDefault(false)
    }

    private fun setupOverlayUi() {
        titleLabel.apply {
            text = "Ler QR Code do Comboio"
            textColor = UIColor.whiteColor
            font = UIFont.boldSystemFontOfSize(20.0)
            textAlignment = NSTextAlignmentCenter
        }
        view.addSubview(titleLabel)

        subtitleLabel.apply {
            text = "Aponte a câmera do iPhone para o QR Code gerado na sala do líder."
            textColor = UIColor.colorWithWhite(0.92, alpha = 1.0)
            font = UIFont.systemFontOfSize(14.0)
            numberOfLines = 2
            textAlignment = NSTextAlignmentCenter
        }
        view.addSubview(subtitleLabel)

        targetFrameView.apply {
            backgroundColor = UIColor.clearColor
            layer.cornerRadius = 18.0
            layer.borderWidth = 3.0
            layer.borderColor = UIColor.colorWithRed(0.22, green = 0.74, blue = 0.97, alpha = 0.95).CGColor
        }
        view.addSubview(targetFrameView)

        closeButton.apply {
            setTitle("Fechar", forState = 0u)
            setTitleColor(UIColor.whiteColor, forState = 0u)
            backgroundColor = UIColor.colorWithWhite(0.1, alpha = 0.7)
            layer.cornerRadius = 19.0
            addAction(
                UIAction.actionWithHandler { _ ->
                    if (hasCompleted) return@actionWithHandler
                    hasCompleted = true
                    dismissViewControllerAnimated(true, completion = null)
                },
                forControlEvents = UIControlEventTouchUpInside
            )
        }
        view.addSubview(closeButton)

        manualButton.apply {
            setTitle("Digitar ou colar código", forState = 0u)
            setTitleColor(UIColor.whiteColor, forState = 0u)
            backgroundColor = UIColor.colorWithRed(0.06, green = 0.09, blue = 0.16, alpha = 0.85)
            layer.cornerRadius = 14.0
            layer.borderWidth = 1.0
            layer.borderColor = UIColor.colorWithWhite(1.0, alpha = 0.25).CGColor
            addAction(
                UIAction.actionWithHandler { _ ->
                    if (hasCompleted) return@actionWithHandler
                    hasCompleted = true
                    dismissViewControllerAnimated(true) {
                        onFallbackNeeded()
                    }
                },
                forControlEvents = UIControlEventTouchUpInside
            )
        }
        view.addSubview(manualButton)
    }
}

fun emitIosDeepLink(url: String) {
    DeepLinkBus.onDeepLinkReceived(url)
}
