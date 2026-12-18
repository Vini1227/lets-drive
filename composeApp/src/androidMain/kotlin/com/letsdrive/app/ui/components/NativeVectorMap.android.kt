package com.letsdrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.letsdrive.app.BuildKonfig
import com.letsdrive.app.data.location.AndroidLocationHolder
import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.InAppNavigationEngine
import com.letsdrive.app.data.location.LiveNavigationGuidance
import com.letsdrive.app.data.location.NavigationLaneGuidance
import com.letsdrive.app.data.location.NavigationStep
import com.letsdrive.app.data.location.SmoothedParticipantPose
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.TransportAvatarType
import com.letsdrive.app.model.VehicleCatalog
import com.letsdrive.app.ui.theme.LetsDriveThemeTokens
import com.mapbox.api.directions.v5.DirectionsCriteria
import com.mapbox.api.directions.v5.models.BannerComponents
import com.mapbox.api.directions.v5.models.RouteOptions
import com.mapbox.api.directions.v5.models.VoiceInstructions
import com.mapbox.bindgen.Expected
import com.mapbox.common.MapboxOptions
import com.mapbox.common.location.Location as MapboxLocation
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.ImageHolder
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.plugin.LocationPuck2D
import com.mapbox.maps.plugin.PuckBearing
import com.mapbox.maps.plugin.animation.MapAnimationOptions.Companion.mapAnimationOptions
import com.mapbox.maps.plugin.animation.camera
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.OnPointAnnotationClickListener
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolylineAnnotationManager
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar
import com.mapbox.navigation.base.extensions.applyDefaultNavigationOptions
import com.mapbox.navigation.base.formatter.DistanceFormatterOptions
import com.mapbox.navigation.base.formatter.UnitType
import com.mapbox.navigation.base.options.NavigationOptions
import com.mapbox.navigation.base.route.NavigationRoute
import com.mapbox.navigation.base.route.NavigationRouterCallback
import com.mapbox.navigation.base.route.RouterFailure
import com.mapbox.navigation.base.trip.model.RouteProgress
import com.mapbox.navigation.core.MapboxNavigation
import com.mapbox.navigation.core.directions.session.RoutesObserver
import com.mapbox.navigation.core.lifecycle.MapboxNavigationApp
import com.mapbox.navigation.core.lifecycle.MapboxNavigationObserver
import com.mapbox.navigation.core.trip.session.LocationMatcherResult
import com.mapbox.navigation.core.trip.session.LocationObserver
import com.mapbox.navigation.core.trip.session.RouteProgressObserver
import com.mapbox.navigation.core.trip.session.VoiceInstructionsObserver
import com.mapbox.navigation.tripdata.speedlimit.api.MapboxSpeedInfoApi
import com.mapbox.navigation.ui.base.util.MapboxNavigationConsumer
import com.mapbox.navigation.ui.maps.camera.NavigationCamera
import com.mapbox.navigation.ui.maps.camera.data.MapboxNavigationViewportDataSource
import com.mapbox.navigation.ui.maps.camera.lifecycle.NavigationBasicGesturesHandler
import com.mapbox.navigation.ui.maps.camera.state.NavigationCameraState
import com.mapbox.navigation.ui.maps.camera.state.NavigationCameraStateChangedObserver
import com.mapbox.navigation.ui.maps.location.NavigationLocationProvider
import com.mapbox.navigation.ui.maps.route.arrow.api.MapboxRouteArrowApi
import com.mapbox.navigation.ui.maps.route.arrow.api.MapboxRouteArrowView
import com.mapbox.navigation.ui.maps.route.arrow.model.RouteArrowOptions
import com.mapbox.navigation.ui.maps.route.line.api.MapboxRouteLineApi
import com.mapbox.navigation.ui.maps.route.line.api.MapboxRouteLineView
import com.mapbox.navigation.ui.maps.route.line.model.MapboxRouteLineApiOptions
import com.mapbox.navigation.ui.maps.route.line.model.MapboxRouteLineViewOptions
import com.mapbox.navigation.voice.api.MapboxSpeechApi
import com.mapbox.navigation.voice.api.MapboxVoiceInstructionsPlayer
import com.mapbox.navigation.voice.model.SpeechAnnouncement
import com.mapbox.navigation.voice.model.SpeechError
import com.mapbox.navigation.voice.model.SpeechValue
import com.mapbox.navigation.voice.model.SpeechVolume
import kotlin.math.roundToInt

private enum class MapboxVectorLayerStyle(
    val label: String,
    val styleUri: String,
    val isLight: Boolean
) {
    TRAFFIC_NIGHT("Trânsito 3D Noturno", Style.TRAFFIC_NIGHT, isLight = false),
    TRAFFIC_DAY("Trânsito 3D Diurno", Style.TRAFFIC_DAY, isLight = true),
    MINIMAL_DARK("Escuro Minimalista", Style.DARK, isLight = false),
    MINIMAL_LIGHT("Claro Minimalista", Style.LIGHT, isLight = true),
    SATELLITE_STREETS("Satélite + Vias", Style.SATELLITE_STREETS, isLight = false)
}

actual fun isNativeVectorMapAvailable(): Boolean =
    BuildKonfig.MAPBOX_ACCESS_TOKEN.trim().startsWith("pk.")

@Composable
actual fun NativeVectorMapView(
    participants: List<Participant>,
    smoothedPoses: Map<String, SmoothedParticipantPose>,
    focusedParticipantId: String?,
    focusRequestRevision: Int,
    selectedMeetingPointName: String?,
    destinationName: String,
    originCoordinates: LatLng,
    destinationCoordinates: LatLng,
    intermediateStopName: String?,
    intermediateStopCoordinates: LatLng?,
    routeGeometry: List<LatLng>,
    meetingPointCoordinates: LatLng?,
    deviationRoutesByParticipant: Map<String, List<LatLng>>,
    alternativeMeetingPoints: List<MeetingPointSuggestion>,
    isPickingLocationOnMap: Boolean,
    onMapLocationPicked: ((LatLng) -> Unit)?,
    isNavigating: Boolean,
    navigationPolyline: List<LatLng>,
    nextManeuverPoint: LatLng?,
    interactiveGestures: Boolean,
    showMapControls: Boolean,
    isDarkTheme: Boolean,
    isVoiceGuidanceEnabled: Boolean,
    onSdkGuidanceUpdated: ((LiveNavigationGuidance) -> Unit)?,
    onSelectParticipant: (String) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current.density
    val colors = LetsDriveThemeTokens.colors

    val defaultLayerStyle = if (isDarkTheme) {
        MapboxVectorLayerStyle.TRAFFIC_NIGHT
    } else {
        MapboxVectorLayerStyle.TRAFFIC_DAY
    }
    var manualStyleOverride by remember(defaultLayerStyle) {
        mutableStateOf<MapboxVectorLayerStyle?>(null)
    }
    val activeStyle = manualStyleOverride ?: defaultLayerStyle

    var currentZoom by remember { mutableDoubleStateOf(13.0) }
    var hasInitializedCamera by remember { mutableStateOf(false) }
    var hasNativeRouteLine by remember { mutableStateOf(false) }
    var cameraState by remember { mutableStateOf(NavigationCameraState.IDLE) }
    var liveSpeedKmh by remember { mutableIntStateOf(0) }
    var speedLimitKmh by remember { mutableStateOf<Int?>(null) }
    var latestRealGpsCoords by remember { mutableStateOf<LatLng?>(null) }
    var lastLoadedTargetKey by remember { mutableStateOf<String?>(null) }
    var lastRequestedInNavMode by remember { mutableStateOf(false) }

    val currentParticipants by rememberUpdatedState(participants)
    val currentOrigin by rememberUpdatedState(originCoordinates)
    val currentDest by rememberUpdatedState(destinationCoordinates)
    val currentDestName by rememberUpdatedState(destinationName)
    val currentStop by rememberUpdatedState(intermediateStopCoordinates)
    val currentGeometry by rememberUpdatedState(routeGeometry)
    val currentMeetingPoint by rememberUpdatedState(meetingPointCoordinates)
    val currentIsPicking by rememberUpdatedState(isPickingLocationOnMap)
    val currentOnPicked by rememberUpdatedState(onMapLocationPicked)
    val currentIsNavigating by rememberUpdatedState(isNavigating)
    val currentIsVoiceEnabled by rememberUpdatedState(isVoiceGuidanceEnabled)
    val currentOnSdkGuidance by rememberUpdatedState(onSdkGuidanceUpdated)
    val currentOnSelectParticipant by rememberUpdatedState(onSelectParticipant)

    val bitmapCache = remember { mutableMapOf<String, Bitmap>() }
    val participantAnnotationById = remember { mutableMapOf<String, PointAnnotation>() }
    val participantBitmapKeyById = remember { mutableMapOf<String, String>() }
    val annotationIdToParticipantId = remember { mutableMapOf<String, String>() }

    remember {
        val token = BuildKonfig.MAPBOX_ACCESS_TOKEN.trim()
        if (token.isNotEmpty()) {
            MapboxOptions.accessToken = token
        }
        if (!MapboxNavigationApp.isSetup()) {
            MapboxNavigationApp.setup {
                NavigationOptions.Builder(context.applicationContext).build()
            }
        }
        true
    }

    val mapView = remember {
        MapView(context).apply {
            scalebar.enabled = false
            compass.enabled = false
        }
    }

    val navigationLocationProvider = remember { NavigationLocationProvider() }
    val viewportDataSource = remember(mapView) {
        MapboxNavigationViewportDataSource(mapView.mapboxMap)
    }
    val navigationCamera = remember(mapView, viewportDataSource) {
        NavigationCamera(
            mapboxMap = mapView.mapboxMap,
            cameraPlugin = mapView.camera,
            viewportDataSource = viewportDataSource
        )
    }
    val routeLineApi = remember(context) {
        MapboxRouteLineApi(
            MapboxRouteLineApiOptions.Builder()
                .vanishingRouteLineEnabled(true)
                .build()
        )
    }
    val routeLineView = remember(context) {
        MapboxRouteLineView(
            MapboxRouteLineViewOptions.Builder(context)
                .build()
        )
    }
    val routeArrowApi = remember { MapboxRouteArrowApi() }
    val routeArrowView = remember(context) {
        MapboxRouteArrowView(
            RouteArrowOptions.Builder(context).build()
        )
    }
    val speedInfoApi = remember { MapboxSpeedInfoApi() }
    val distanceFormatterOptions = remember(context) {
        DistanceFormatterOptions.Builder(context)
            .unitType(UnitType.METRIC)
            .build()
    }
    val speechApi = remember(context.applicationContext) {
        MapboxSpeechApi(context.applicationContext, "pt-BR")
    }
    val voiceInstructionsPlayer = remember(context.applicationContext) {
        MapboxVoiceInstructionsPlayer(context.applicationContext, "pt-BR")
    }

    LaunchedEffect(isVoiceGuidanceEnabled, isNavigating) {
        voiceInstructionsPlayer.volume(SpeechVolume(if (isVoiceGuidanceEnabled) 1.0f else 0.0f))
        if (!isVoiceGuidanceEnabled || !isNavigating) {
            speechApi.cancel()
            voiceInstructionsPlayer.clear()
        }
    }

    val polylineManager = remember(mapView) {
        mapView.annotations.createPolylineAnnotationManager()
    }
    val markerManager = remember(mapView) {
        mapView.annotations.createPointAnnotationManager()
    }
    val vehicleManager = remember(mapView) {
        mapView.annotations.createPointAnnotationManager()
    }

    var attachedNavigation by remember { mutableStateOf<MapboxNavigation?>(null) }

    fun applyViewportPadding(isControlsVisible: Boolean) {
        viewportDataSource.followingPadding = EdgeInsets(
            168.0 * density,
            24.0 * density,
            210.0 * density,
            24.0 * density
        )
        val topOv = if (isControlsVisible) 98.0 * density else 28.0 * density
        val botOv = if (isControlsVisible) 136.0 * density else 28.0 * density
        val sideOv = if (isControlsVisible) 44.0 * density else 28.0 * density
        viewportDataSource.overviewPadding = EdgeInsets(topOv, sideOv, botOv, sideOv)
        viewportDataSource.evaluate()
    }

    fun fitFullRoute(animated: Boolean = true) {
        if (hasNativeRouteLine) {
            navigationCamera.requestNavigationCameraToOverview()
            return
        }
        val routeSpanKm = GeoSpatialCalculator.distanceKm(currentOrigin, currentDest).coerceAtLeast(5.0)
        val maxPeerRadiusKm = maxOf(routeSpanKm * 2.0, 80.0)
        val points = buildList {
            add(Point.fromLngLat(currentOrigin.longitude, currentOrigin.latitude))
            add(Point.fromLngLat(currentDest.longitude, currentDest.latitude))
            currentStop?.let { add(Point.fromLngLat(it.longitude, it.latitude)) }
            currentGeometry.forEach { add(Point.fromLngLat(it.longitude, it.latitude)) }
            currentParticipants.forEach { p ->
                val nearOrigin = GeoSpatialCalculator.distanceKm(p.location, currentOrigin) <= maxPeerRadiusKm
                val nearDest = GeoSpatialCalculator.distanceKm(p.location, currentDest) <= maxPeerRadiusKm
                if (nearOrigin || nearDest) {
                    add(Point.fromLngLat(p.location.longitude, p.location.latitude))
                }
            }
            currentMeetingPoint?.let { add(Point.fromLngLat(it.longitude, it.latitude)) }
        }
        if (points.isEmpty()) return

        navigationCamera.requestNavigationCameraToIdle()
        val topPad = if (showMapControls) 96.0 * density else 28.0 * density
        val bottomPad = if (showMapControls) 132.0 * density else 28.0 * density
        val sidePad = if (showMapControls) 44.0 * density else 28.0 * density
        val padding = EdgeInsets(topPad, sidePad, bottomPad, sidePad)

        val fittedCamera = mapView.mapboxMap.cameraForCoordinates(
            coordinates = points,
            coordinatesPadding = padding,
            bearing = 0.0,
            pitch = 0.0
        )
        val clampedZoom = (fittedCamera.zoom ?: 13.0).coerceIn(4.0, 15.8)
        currentZoom = clampedZoom
        val targetCam = CameraOptions.Builder()
            .center(fittedCamera.center)
            .zoom(clampedZoom)
            .pitch(0.0)
            .bearing(0.0)
            .padding(padding)
            .build()

        if (animated) {
            mapView.mapboxMap.easeTo(targetCam, mapAnimationOptions { duration(450L) })
        } else {
            mapView.mapboxMap.setCamera(targetCam)
        }
    }

    // Configura setinha nativa C++ em 60/120 FPS (estilo Waze/Google Maps) para motoristas;
    // modo Acompanhante não exibe setinha nem rota pessoal na pista.
    val selfParticipant = participants.firstOrNull { it.isCurrentUser }
    val isSelfSpectator = selfParticipant?.role == com.letsdrive.app.model.ParticipantRole.STATIONARY_HOST
    val isSelfSeparated = selfParticipant?.status == ParticipantStatus.SEPARATED
    LaunchedEffect(isSelfSeparated, isSelfSpectator, activeStyle) {
        if (isSelfSpectator) {
            mapView.location.enabled = false
            return@LaunchedEffect
        }
        val darkUi = !activeStyle.isLight
        val puckKey = "self_arrow_puck_${isSelfSeparated}_$darkUi"
        val selfBmp = bitmapCache.getOrPut(puckKey) {
            createNativeSelfPuckBitmap(
                density = density,
                isSeparated = isSelfSeparated,
                isDarkSurface = darkUi
            )
        }
        mapView.location.apply {
            setLocationProvider(navigationLocationProvider)
            locationPuck = LocationPuck2D(
                bearingImage = ImageHolder.from(selfBmp)
            )
            puckBearing = PuckBearing.COURSE
            puckBearingEnabled = true
            enabled = true
        }
    }

    // Estilo do mapa + margens de atribuição Mapbox + reaplicação de linha/setas ao trocar estilo
    LaunchedEffect(activeStyle.styleUri, showMapControls, density) {
        applyViewportPadding(showMapControls)
        mapView.mapboxMap.loadStyle(activeStyle.styleUri) { loadedStyle ->
            val currentNav = attachedNavigation
            val navRoutes = currentNav?.getNavigationRoutes().orEmpty()
            if (navRoutes.isNotEmpty()) {
                routeLineApi.setNavigationRoutes(navRoutes) { drawData ->
                    routeLineView.renderRouteDrawData(loadedStyle, drawData)
                }
            }
        }
        val bottomMargin = if (showMapControls) 104f * density else 8f * density
        mapView.logo.marginBottom = bottomMargin
        mapView.logo.marginLeft = 10f * density
        mapView.attribution.marginBottom = bottomMargin
        mapView.attribution.marginLeft = 96f * density
    }

    // Ciclo de vida oficial do MapboxNavigationApp + Observers nativos v3.11.0
    DisposableEffect(lifecycleOwner, mapView) {
        MapboxNavigationApp.attach(lifecycleOwner)

        val gesturesHandler = NavigationBasicGesturesHandler(navigationCamera)
        mapView.camera.addCameraAnimationsLifecycleListener(gesturesHandler)

        val camStateObserver = NavigationCameraStateChangedObserver { newState ->
            cameraState = newState
        }
        navigationCamera.registerNavigationCameraStateChangeObserver(camStateObserver)

        val locationObserver = object : LocationObserver {
            override fun onNewRawLocation(rawLocation: MapboxLocation) {}

            override fun onNewLocationMatcherResult(locationMatcherResult: LocationMatcherResult) {
                val enhanced: MapboxLocation = locationMatcherResult.enhancedLocation
                latestRealGpsCoords = LatLng(enhanced.latitude, enhanced.longitude)
                navigationLocationProvider.changePosition(
                    location = enhanced,
                    keyPoints = locationMatcherResult.keyPoints
                )
                viewportDataSource.onLocationChanged(enhanced)
                viewportDataSource.evaluate()

                mapView.mapboxMap.style?.let { style ->
                    val traveledUpdate = routeLineApi.updateTraveledRouteLine(
                        Point.fromLngLat(enhanced.longitude, enhanced.latitude)
                    )
                    routeLineView.renderRouteLineUpdate(style, traveledUpdate)
                }

                val speedVal = speedInfoApi.updatePostedAndCurrentSpeed(
                    locationMatcherResult,
                    distanceFormatterOptions
                )
                val speedKmh = speedVal?.currentSpeed
                    ?: (((enhanced.speed ?: 0.0) * 3.6).roundToInt().coerceAtLeast(0))
                val postedLimit = speedVal?.postedSpeed
                liveSpeedKmh = speedKmh
                speedLimitKmh = postedLimit

                val bearing = enhanced.bearing?.toFloat()
                AndroidLocationHolder.emitEnhancedNavigationSample(
                    coordinates = LatLng(enhanced.latitude, enhanced.longitude),
                    speedKmh = speedKmh,
                    bearingDegrees = bearing
                )
            }
        }

        val routesObserver = RoutesObserver { result ->
            val routes = result.navigationRoutes
            hasNativeRouteLine = routes.isNotEmpty()
            if (routes.isNotEmpty()) {
                routeLineApi.setNavigationRoutes(routes) { drawData ->
                    mapView.mapboxMap.style?.let { style ->
                        routeLineView.renderRouteDrawData(style, drawData)
                    }
                }
                viewportDataSource.onRouteChanged(routes.first())
                viewportDataSource.evaluate()
                if (currentIsNavigating) {
                    navigationCamera.requestNavigationCameraToFollowing()
                }
            } else {
                routeLineApi.clearRouteLine { clearData ->
                    mapView.mapboxMap.style?.let { style ->
                        routeLineView.renderClearRouteLineValue(style, clearData)
                    }
                }
                val arrowClear = routeArrowApi.clearArrows()
                mapView.mapboxMap.style?.let { style ->
                    routeArrowView.render(style, arrowClear)
                }
                viewportDataSource.clearRouteData()
                viewportDataSource.evaluate()
            }
        }

        val routeProgressObserver = RouteProgressObserver { progress ->
            viewportDataSource.onRouteProgressChanged(progress)
            viewportDataSource.evaluate()

            mapView.mapboxMap.style?.let { style ->
                routeLineApi.updateWithRouteProgress(progress) { update ->
                    routeLineView.renderRouteLineUpdate(style, update)
                }
                val arrowUpdate = routeArrowApi.addUpcomingManeuverArrow(progress)
                routeArrowView.renderManeuverUpdate(style, arrowUpdate)
            }

            if (currentIsNavigating) {
                val guidance = buildGuidanceFromMapboxProgress(
                    progress = progress,
                    destinationLabel = currentDestName.ifBlank { "Destino" },
                    speedKmh = liveSpeedKmh,
                    speedLimitKmh = speedLimitKmh
                )
                currentOnSdkGuidance?.invoke(guidance)
            }
        }

        val voiceInstructionsPlayerCallback = MapboxNavigationConsumer<SpeechAnnouncement> { value ->
            speechApi.clean(value)
        }

        val speechCallback = MapboxNavigationConsumer<Expected<SpeechError, SpeechValue>> { expected ->
            expected.fold(
                { error ->
                    if (currentIsNavigating && currentIsVoiceEnabled) {
                        voiceInstructionsPlayer.play(error.fallback, voiceInstructionsPlayerCallback)
                    }
                },
                { value ->
                    if (currentIsNavigating && currentIsVoiceEnabled) {
                        voiceInstructionsPlayer.play(value.announcement, voiceInstructionsPlayerCallback)
                    } else {
                        speechApi.clean(value.announcement)
                    }
                }
            )
        }

        val voiceObserver = VoiceInstructionsObserver { voiceInstructions: VoiceInstructions ->
            if (currentIsNavigating && currentIsVoiceEnabled) {
                speechApi.generate(voiceInstructions, speechCallback)
            }
        }

        val navObserver = object : MapboxNavigationObserver {
            override fun onAttached(mapboxNavigation: MapboxNavigation) {
                attachedNavigation = mapboxNavigation
                mapboxNavigation.registerLocationObserver(locationObserver)
                mapboxNavigation.registerRoutesObserver(routesObserver)
                mapboxNavigation.registerRouteProgressObserver(routeProgressObserver)
                mapboxNavigation.registerVoiceInstructionsObserver(voiceObserver)
                if (AndroidLocationHolder.hasLocationPermission()) {
                    runCatching { mapboxNavigation.startTripSession() }
                }
            }

            override fun onDetached(mapboxNavigation: MapboxNavigation) {
                mapboxNavigation.unregisterLocationObserver(locationObserver)
                mapboxNavigation.unregisterRoutesObserver(routesObserver)
                mapboxNavigation.unregisterRouteProgressObserver(routeProgressObserver)
                mapboxNavigation.unregisterVoiceInstructionsObserver(voiceObserver)
                runCatching { mapboxNavigation.setNavigationRoutes(emptyList()) }
                runCatching { mapboxNavigation.stopTripSession() }
                if (attachedNavigation === mapboxNavigation) {
                    attachedNavigation = null
                }
            }
        }

        MapboxNavigationApp.registerObserver(navObserver)

        onDispose {
            navigationCamera.unregisterNavigationCameraStateChangeObserver(camStateObserver)
            mapView.camera.removeCameraAnimationsLifecycleListener(gesturesHandler)
            MapboxNavigationApp.unregisterObserver(navObserver)
            speechApi.cancel()
            voiceInstructionsPlayer.clear()
            voiceInstructionsPlayer.shutdown()
            routeLineApi.cancel()
            routeLineView.cancel()
        }
    }

    // Garante startTripSession se a permissão de localização for concedida após abrir o mapa
    LaunchedEffect(attachedNavigation) {
        val nav = attachedNavigation ?: return@LaunchedEffect
        AndroidLocationHolder.permissionEpoch.collect {
            if (AndroidLocationHolder.hasLocationPermission()) {
                runCatching { nav.startTripSession() }
            }
        }
    }

    // Solicita rota oficial Mapbox v3 apenas quando o destino muda ou entra em navegação (sem resetar durante o trajeto ou Demo)
    val activeTargetCoords = if (currentIsNavigating && currentMeetingPoint != null) {
        currentMeetingPoint ?: destinationCoordinates
    } else {
        destinationCoordinates
    }
    val routeTargetKey = buildString {
        if (intermediateStopCoordinates != null && activeTargetCoords == destinationCoordinates) {
            append(((intermediateStopCoordinates.latitude * 1000.0).roundToInt()))
            append(',')
            append(((intermediateStopCoordinates.longitude * 1000.0).roundToInt()))
            append("->")
        }
        append(((activeTargetCoords.latitude * 1000.0).roundToInt()))
        append(',')
        append(((activeTargetCoords.longitude * 1000.0).roundToInt()))
    }

    LaunchedEffect(attachedNavigation, routeTargetKey, isNavigating, isSelfSpectator) {
        val nav = attachedNavigation ?: return@LaunchedEffect
        if (lastLoadedTargetKey == routeTargetKey && hasNativeRouteLine && (!isNavigating || lastRequestedInNavMode)) {
            return@LaunchedEffect
        }
        lastLoadedTargetKey = routeTargetKey
        lastRequestedInNavMode = isNavigating

        val routeOrigin = if (isSelfSpectator) originCoordinates else (latestRealGpsCoords ?: originCoordinates)
        val waypoints = buildList {
            add(Point.fromLngLat(routeOrigin.longitude, routeOrigin.latitude))
            if (intermediateStopCoordinates != null && activeTargetCoords == destinationCoordinates) {
                add(Point.fromLngLat(intermediateStopCoordinates.longitude, intermediateStopCoordinates.latitude))
            }
            add(Point.fromLngLat(activeTargetCoords.longitude, activeTargetCoords.latitude))
        }
        if (waypoints.size < 2) return@LaunchedEffect

        val routeOptions = RouteOptions.builder()
            .applyDefaultNavigationOptions()
            .coordinatesList(waypoints)
            .language("pt-BR")
            .voiceUnits(DirectionsCriteria.METRIC)
            .steps(true)
            .bannerInstructions(true)
            .voiceInstructions(true)
            .build()

        nav.requestRoutes(
            routeOptions,
            object : NavigationRouterCallback {
                override fun onRoutesReady(routes: List<NavigationRoute>, routerOrigin: String) {
                    nav.setNavigationRoutes(routes)
                }

                override fun onFailure(reasons: List<RouterFailure>, routeOptions: RouteOptions) {}

                override fun onCanceled(routeOptions: RouteOptions, routerOrigin: String) {}
            }
        )
    }

    // Entra/sai do modo Following na NavigationCamera ao iniciar ou encerrar navegação
    LaunchedEffect(isNavigating) {
        if (isNavigating) {
            navigationCamera.requestNavigationCameraToFollowing()
        } else {
            fitFullRoute(animated = hasInitializedCamera)
        }
    }

    // Gestos e cliques no mapa e nos marcadores dos colegas
    DisposableEffect(mapView, interactiveGestures) {
        mapView.gestures.apply {
            pinchToZoomEnabled = interactiveGestures
            scrollEnabled = interactiveGestures
            rotateEnabled = interactiveGestures
            pitchEnabled = interactiveGestures
            doubleTapToZoomInEnabled = interactiveGestures
            quickZoomEnabled = interactiveGestures
        }

        val clickListener = com.mapbox.maps.plugin.gestures.OnMapClickListener { point ->
            if (interactiveGestures && currentIsPicking) {
                currentOnPicked?.invoke(LatLng(point.latitude(), point.longitude()))
                true
            } else {
                false
            }
        }
        val longClickListener = com.mapbox.maps.plugin.gestures.OnMapLongClickListener { point ->
            if (interactiveGestures) {
                currentOnPicked?.invoke(LatLng(point.latitude(), point.longitude()))
                true
            } else {
                false
            }
        }
        val vehicleClickListener = OnPointAnnotationClickListener { annotation ->
            val pid = annotationIdToParticipantId[annotation.id]
            if (pid != null) {
                currentOnSelectParticipant(pid)
                true
            } else {
                false
            }
        }

        mapView.gestures.addOnMapClickListener(clickListener)
        mapView.gestures.addOnMapLongClickListener(longClickListener)
        vehicleManager.addClickListener(vehicleClickListener)

        onDispose {
            mapView.gestures.removeOnMapClickListener(clickListener)
            mapView.gestures.removeOnMapLongClickListener(longClickListener)
            vehicleManager.removeClickListener(vehicleClickListener)
        }
    }

    // Enquadramento inicial e quando rota muda fora da navegação ativa
    LaunchedEffect(originCoordinates, destinationCoordinates, intermediateStopCoordinates, showMapControls) {
        if (!currentIsNavigating) {
            fitFullRoute(animated = hasInitializedCamera)
        }
        hasInitializedCamera = true
    }

    // Foco em participante solicitado pela lista/sheet
    LaunchedEffect(focusedParticipantId, focusRequestRevision) {
        val target = participants.firstOrNull { it.id == focusedParticipantId } ?: return@LaunchedEffect
        if (focusRequestRevision > 0) {
            if (target.isCurrentUser) {
                navigationCamera.requestNavigationCameraToFollowing()
            } else {
                navigationCamera.requestNavigationCameraToIdle()
                val nextZoom = maxOf(mapView.mapboxMap.cameraState.zoom, 15.8)
                currentZoom = nextZoom
                mapView.mapboxMap.easeTo(
                    CameraOptions.Builder()
                        .center(Point.fromLngLat(target.location.longitude, target.location.latitude))
                        .zoom(nextZoom)
                        .pitch(28.0)
                        .build(),
                    mapAnimationOptions { duration(450L) }
                )
            }
        }
    }

    // Desenho de fallback quando a rota oficial do SDK ainda não carregou + rotas laranja de desvio dos colegas
    LaunchedEffect(
        hasNativeRouteLine,
        routeGeometry,
        originCoordinates,
        destinationCoordinates,
        isNavigating,
        navigationPolyline,
        deviationRoutesByParticipant,
        activeStyle
    ) {
        polylineManager.deleteAll()
        val effectiveRoute = if (routeGeometry.size >= 2) routeGeometry else listOf(originCoordinates, destinationCoordinates)
        val mainLineHex = if (activeStyle.isLight) "#0D9488" else "#10CEAB"
        val outlineHex = if (activeStyle.isLight) "#064E46" else "#071614"

        if (!hasNativeRouteLine) {
            val activePts = if (isNavigating && navigationPolyline.size >= 2) navigationPolyline else effectiveRoute
            val pts = activePts.map { Point.fromLngLat(it.longitude, it.latitude) }
            polylineManager.create(
                PolylineAnnotationOptions()
                    .withPoints(pts)
                    .withLineColor(outlineHex)
                    .withLineWidth(9.0)
            )
            polylineManager.create(
                PolylineAnnotationOptions()
                    .withPoints(pts)
                    .withLineColor(mainLineHex)
                    .withLineWidth(5.5)
            )
        }

        // Rotas alternativas/desvio de participantes separados
        participants
            .filter { it.status == ParticipantStatus.SEPARATED }
            .forEach { sep ->
                val devRoute = deviationRoutesByParticipant[sep.id]
                val devPts = if (devRoute != null && devRoute.size >= 2) {
                    devRoute.map { Point.fromLngLat(it.longitude, it.latitude) }
                } else {
                    val target = meetingPointCoordinates ?: destinationCoordinates
                    listOf(
                        Point.fromLngLat(sep.location.longitude, sep.location.latitude),
                        Point.fromLngLat(target.longitude, target.latitude)
                    )
                }
                polylineManager.create(
                    PolylineAnnotationOptions()
                        .withPoints(devPts)
                        .withLineColor("#FF8A2B")
                        .withLineWidth(4.5)
                        .withLineOpacity(0.92)
                )
            }
    }

    // Pinos estáticos de Origem, Destino, Parada e Reencontro
    LaunchedEffect(
        originCoordinates,
        destinationCoordinates,
        destinationName,
        intermediateStopCoordinates,
        intermediateStopName,
        meetingPointCoordinates,
        selectedMeetingPointName,
        alternativeMeetingPoints,
        activeStyle
    ) {
        markerManager.deleteAll()
        val darkUi = !activeStyle.isLight

        // Origem
        val originBmp = bitmapCache.getOrPut("origin_$darkUi") {
            createDotBitmap(density, fillColor = AndroidColor.parseColor("#10CEAB"), ringColor = AndroidColor.WHITE, sizeDp = 14f)
        }
        markerManager.create(
            PointAnnotationOptions()
                .withPoint(Point.fromLngLat(originCoordinates.longitude, originCoordinates.latitude))
                .withIconImage(originBmp)
        )

        // Parada intermediária
        if (intermediateStopCoordinates != null) {
            val stopTitle = "Parada: ${(intermediateStopName ?: "Intermediária").substringBefore(",")}"
            val stopBmp = bitmapCache.getOrPut("stop_${stopTitle}_$darkUi") {
                createPinWithLabelBitmap(
                    density = density,
                    label = stopTitle,
                    pinFillColor = AndroidColor.parseColor("#FF8A2B"),
                    isDarkSurface = darkUi
                )
            }
            markerManager.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(intermediateStopCoordinates.longitude, intermediateStopCoordinates.latitude))
                    .withIconImage(stopBmp)
                    .withIconAnchor(com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor.BOTTOM)
            )
        }

        // Alternativas de ponto de reencontro
        alternativeMeetingPoints.drop(1).forEach { alt ->
            val altBmp = bitmapCache.getOrPut("alt_mp") {
                createDotBitmap(density, fillColor = AndroidColor.parseColor("#2DD4BF"), ringColor = AndroidColor.WHITE, sizeDp = 12f)
            }
            markerManager.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(alt.coordinates.longitude, alt.coordinates.latitude))
                    .withIconImage(altBmp)
            )
        }

        // Ponto de Reencontro ativo
        if (meetingPointCoordinates != null) {
            val mpTitle = compactMapMeetingPointLabel(selectedMeetingPointName)
            val mpBmp = bitmapCache.getOrPut("mp_${mpTitle}_$darkUi") {
                createPinWithLabelBitmap(
                    density = density,
                    label = mpTitle,
                    pinFillColor = AndroidColor.parseColor("#0D9488"),
                    isDarkSurface = darkUi
                )
            }
            markerManager.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(meetingPointCoordinates.longitude, meetingPointCoordinates.latitude))
                    .withIconImage(mpBmp)
                    .withIconAnchor(com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor.BOTTOM)
            )
        }

        // Destino final
        val destTitle = destinationName.ifBlank { "Destino" }
        val destBmp = bitmapCache.getOrPut("dest_${destTitle}_$darkUi") {
            createPinWithLabelBitmap(
                density = density,
                label = destTitle,
                pinFillColor = AndroidColor.parseColor("#10CEAB"),
                isDarkSurface = darkUi
            )
        }
        markerManager.create(
            PointAnnotationOptions()
                .withPoint(Point.fromLngLat(destinationCoordinates.longitude, destinationCoordinates.latitude))
                .withIconImage(destBmp)
                .withIconAnchor(com.mapbox.maps.extension.style.layers.properties.generated.IconAnchor.BOTTOM)
        )
    }

    // Marcadores dos colegas (o veículo do usuário atual usa LocationPuck2D nativo C++ a 60/120 FPS)
    LaunchedEffect(participants, focusedParticipantId, activeStyle) {
        val remotePeers = participants.filter {
            !it.isCurrentUser && it.role != com.letsdrive.app.model.ParticipantRole.STATIONARY_HOST
        }
        val activeIds = remotePeers.map { it.id }.toSet()
        val staleIds = participantAnnotationById.keys.filter { it !in activeIds }
        staleIds.forEach { oldId ->
            participantBitmapKeyById.remove(oldId)
            participantAnnotationById.remove(oldId)?.let { ann ->
                annotationIdToParticipantId.remove(ann.id)
                vehicleManager.delete(ann)
            }
        }

        val darkUi = !activeStyle.isLight
        remotePeers.forEach { p ->
            val bearing = p.bearingDegrees ?: 0f
            val isSeparated = p.status == ParticipantStatus.SEPARATED
            val isFocused = focusedParticipantId == p.id
            val avatarType = VehicleCatalog.detectAvatarType(p.vehicleLabel)
            val labelText = compactMapParticipantLabel(p.displayName, isSelf = false, quickBadge = p.quickStatus?.badgeText)

            val key = "veh_${p.id}_${avatarType.name}_${labelText}_${isSeparated}_${isFocused}_$darkUi"
            val bmp = bitmapCache.getOrPut(key) {
                createVehiclePuckBitmap(
                    density = density,
                    label = labelText,
                    avatarType = avatarType,
                    isSelf = false,
                    isSeparated = isSeparated,
                    isFocused = isFocused,
                    isDarkSurface = darkUi
                )
            }

            val pt = Point.fromLngLat(p.location.longitude, p.location.latitude)
            val existing = participantAnnotationById[p.id]
            if (existing != null) {
                existing.point = pt
                if (participantBitmapKeyById[p.id] != key) {
                    existing.iconImageBitmap = bmp
                    participantBitmapKeyById[p.id] = key
                }
                vehicleManager.update(existing)
            } else {
                val created = vehicleManager.create(
                    PointAnnotationOptions()
                        .withPoint(pt)
                        .withIconImage(bmp)
                        .withIconOffset(listOf(0.0, 12.0))
                )
                participantBitmapKeyById[p.id] = key
                participantAnnotationById[p.id] = created
                annotationIdToParticipantId[created.id] = p.id
            }

            // Seta direcional do colega
            val arrowId = "${p.id}_arrow"
            val hasDirection = p.bearingDegrees != null
            if (hasDirection) {
                val arrowKey = "arrow_peer_$isSeparated"
                val arrowBmp = bitmapCache.getOrPut(arrowKey) {
                    createHeadingArrowBitmap(
                        density = density,
                        fillColor = if (isSeparated) AndroidColor.parseColor("#FF8A2B") else AndroidColor.parseColor("#38BDF8")
                    )
                }
                val existingArrow = participantAnnotationById[arrowId]
                if (existingArrow != null) {
                    existingArrow.point = pt
                    existingArrow.iconRotate = bearing.toDouble()
                    if (participantBitmapKeyById[arrowId] != arrowKey) {
                        existingArrow.iconImageBitmap = arrowBmp
                        participantBitmapKeyById[arrowId] = arrowKey
                    }
                    vehicleManager.update(existingArrow)
                } else {
                    val createdArrow = vehicleManager.create(
                        PointAnnotationOptions()
                            .withPoint(pt)
                            .withIconImage(arrowBmp)
                            .withIconRotate(bearing.toDouble())
                    )
                    participantBitmapKeyById[arrowId] = arrowKey
                    participantAnnotationById[arrowId] = createdArrow
                    annotationIdToParticipantId[createdArrow.id] = p.id
                }
            } else {
                participantBitmapKeyById.remove(arrowId)
                participantAnnotationById.remove(arrowId)?.let { oldArrow ->
                    annotationIdToParticipantId.remove(oldArrow.id)
                    vehicleManager.delete(oldArrow)
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize()
        )

        if (showMapControls) {
            // Canto inferior esquerdo: Botão "Re-centralizar" quando usuário arrasta o mapa OU placa de Velocidade estilo Waze
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, bottom = 122.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(visible = isNavigating && cameraState == NavigationCameraState.IDLE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .shadow(5.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.surface.copy(alpha = 0.97f))
                            .border(1.2.dp, colors.accent, RoundedCornerShape(20.dp))
                            .clickable { navigationCamera.requestNavigationCameraToFollowing() }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Navigation,
                            contentDescription = "Re-centralizar",
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Re-centralizar",
                            color = colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (isNavigating || liveSpeedKmh >= 3) {
                    val displayedSpeed = liveSpeedKmh.coerceAtLeast(selfParticipant?.speedKmh ?: 0)
                    val posted = speedLimitKmh
                    val isSpeeding = posted != null && displayedSpeed > posted + 5
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (posted != null && posted > 0) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .shadow(4.dp, CircleShape)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .border(3.5.dp, Color(0xFFDC2626), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$posted",
                                    color = Color(0xFF111827),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .shadow(4.dp, RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSpeeding) Color(0xFF7F1D1D).copy(alpha = 0.94f)
                                    else colors.surface.copy(alpha = 0.94f)
                                )
                                .border(
                                    1.dp,
                                    if (isSpeeding) Color(0xFFEF4444) else colors.borderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$displayedSpeed",
                                    color = if (isSpeeding) Color.White else colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "km/h",
                                    color = if (isSpeeding) Color(0xFFFCA5A5) else colors.textSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Cápsula discreta à direita (GPS 3D nativo, Enquadrar rota, Camadas)
            val isCamFollowing = cameraState == NavigationCameraState.FOLLOWING ||
                cameraState == NavigationCameraState.TRANSITION_TO_FOLLOWING
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp, bottom = 36.dp)
                    .shadow(4.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface.copy(alpha = 0.95f))
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MapboxControlButton(
                    icon = if (isCamFollowing) Icons.Default.GpsFixed else Icons.Default.MyLocation,
                    contentDescription = if (isCamFollowing) "Câmera seguindo" else "Seguir minha localização",
                    tint = if (isCamFollowing) colors.accent else colors.textPrimary,
                    onClick = {
                        if (isCamFollowing) {
                            navigationCamera.requestNavigationCameraToOverview()
                        } else {
                            navigationCamera.requestNavigationCameraToFollowing()
                        }
                    }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapboxControlButton(
                    icon = Icons.Default.CenterFocusStrong,
                    contentDescription = "Enquadrar rota",
                    tint = colors.textPrimary,
                    onClick = { fitFullRoute(animated = true) }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapboxControlButton(
                    icon = Icons.Default.Layers,
                    contentDescription = "Alternar camada (${activeStyle.label})",
                    tint = colors.accent,
                    onClick = {
                        val all = MapboxVectorLayerStyle.entries
                        manualStyleOverride = all[(activeStyle.ordinal + 1) % all.size]
                    }
                )
            }
        }
    }
}

private fun buildGuidanceFromMapboxProgress(
    progress: RouteProgress,
    destinationLabel: String,
    speedKmh: Int,
    speedLimitKmh: Int?
): LiveNavigationGuidance {
    val banner = progress.bannerInstructions
    val primary = banner?.primary()
    val secondary = banner?.secondary()
    val sub = banner?.sub()

    val primaryInstruction = primary?.text()?.takeIf { it.isNotBlank() }
        ?: "Siga pela rota"
    val primaryDir = InAppNavigationEngine.mapMapboxManeuverToDirection(
        type = primary?.type(),
        modifier = primary?.modifier(),
        isFinalArrive = primary?.type()?.equals("arrive", ignoreCase = true) == true
    )

    val stepDistMeters = (progress.currentLegProgress?.currentStepProgress?.distanceRemaining ?: 0f)
        .roundToInt()
        .coerceAtLeast(0)
    val totalRemainMeters = progress.distanceRemaining.coerceAtLeast(0f).toDouble()
    val remainKm = ((totalRemainMeters / 100.0).roundToInt() / 10.0).coerceAtLeast(0.0)
    val remainMinutes = (progress.durationRemaining / 60.0).roundToInt().coerceAtLeast(if (totalRemainMeters > 60.0) 1 else 0)
    val hasArrived = primaryDir == com.letsdrive.app.data.location.ManeuverDirection.ARRIVE && stepDistMeters <= 45

    val laneList: List<NavigationLaneGuidance> = sub?.components()
        ?.filter { it.type() == BannerComponents.LANE }
        ?.map { comp ->
            InAppNavigationEngine.parseMapboxLaneComponent(
                indications = comp.directions()?.toList().orEmpty(),
                isActive = comp.active() ?: false,
                activeDirection = comp.activeDirection()
            )
        }
        .orEmpty()

    val currentStep = NavigationStep(
        instruction = primaryInstruction,
        streetName = primaryInstruction,
        maneuverLocation = LatLng(0.0, 0.0),
        distanceMeters = stepDistMeters,
        durationSeconds = (progress.currentLegProgress?.currentStepProgress?.durationRemaining ?: 0.0).roundToInt().coerceAtLeast(0),
        direction = primaryDir
    )

    val nextStep = secondary?.text()?.takeIf { it.isNotBlank() }?.let { secText ->
        NavigationStep(
            instruction = secText,
            streetName = secText,
            maneuverLocation = LatLng(0.0, 0.0),
            distanceMeters = 0,
            durationSeconds = 0,
            direction = InAppNavigationEngine.mapMapboxManeuverToDirection(
                type = secondary.type(),
                modifier = secondary.modifier(),
                isFinalArrive = secondary.type()?.equals("arrive", ignoreCase = true) == true
            )
        )
    }

    return LiveNavigationGuidance(
        currentStep = currentStep,
        nextStep = nextStep,
        distanceToManeuverMeters = stepDistMeters,
        formattedDistanceToManeuver = if (hasArrived) "Chegou" else InAppNavigationEngine.formatDistancePtBr(stepDistMeters.toDouble()),
        remainingDistanceKm = remainKm,
        remainingEtaMinutes = remainMinutes,
        activePolyline = emptyList(),
        hasArrived = hasArrived,
        isOffRouteForReroute = false,
        lanes = laneList,
        speedLimitKmh = speedLimitKmh,
        currentSpeedKmh = speedKmh,
        isMapboxSdkDriven = true
    )
}

@Composable
private fun MapboxControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
    }
}

private fun createDotBitmap(
    density: Float,
    fillColor: Int,
    ringColor: Int,
    sizeDp: Float
): Bitmap {
    val px = (sizeDp * density).toInt().coerceAtLeast(12)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val c = px / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = ringColor
    canvas.drawCircle(c, c, c - density, paint)
    paint.color = fillColor
    canvas.drawCircle(c, c, (c - density * 2.5f).coerceAtLeast(2f), paint)
    return bmp
}

private fun createNativeSelfPuckBitmap(
    density: Float,
    isSeparated: Boolean,
    isDarkSurface: Boolean
): Bitmap {
    // Setinha de navegação apontando para o Norte (0° para rotação via PuckBearing.COURSE)
    val px = (52f * density).toInt().coerceAtLeast(52)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = px / 2f
    val cy = px / 2f

    val accentColor = if (isSeparated) AndroidColor.parseColor("#FF8A2B") else AndroidColor.parseColor("#10CEAB")

    // Halo externo suave
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        alpha = 50
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 21f * density, haloPaint)

    // Base circular nítida da setinha
    val puckBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkSurface) AndroidColor.parseColor("#14181F") else AndroidColor.WHITE
    }
    canvas.drawCircle(cx, cy, 16.5f * density, puckBg)
    val puckBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * density
        color = accentColor
    }
    canvas.drawCircle(cx, cy, 16.5f * density, puckBorder)

    // Chevron / setinha de navegação estilo Google Maps / Waze
    val chevronPath = AndroidPath().apply {
        moveTo(cx, cy - 10f * density)
        lineTo(cx + 8f * density, cy + 7.5f * density)
        lineTo(cx, cy + 3.5f * density)
        lineTo(cx - 8f * density, cy + 7.5f * density)
        close()
    }
    val chevronHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        alpha = if (isDarkSurface) 220 else 0
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        strokeJoin = Paint.Join.ROUND
    }
    if (isDarkSurface) {
        canvas.drawPath(chevronPath, chevronHighlight)
    }
    val chevronFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        style = Paint.Style.FILL
    }
    canvas.drawPath(chevronPath, chevronFill)
    return bmp
}

private fun createHeadingArrowBitmap(
    density: Float,
    fillColor: Int
): Bitmap {
    val px = (52f * density).toInt().coerceAtLeast(52)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = px / 2f
    val cy = px / 2f

    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        alpha = 55
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }
    canvas.drawCircle(cx, cy, 17.5f * density, haloPaint)

    val arrowPath = AndroidPath().apply {
        moveTo(cx, cy - 25f * density)
        lineTo(cx + 6.5f * density, cy - 16f * density)
        lineTo(cx - 6.5f * density, cy - 16f * density)
        close()
    }
    val arrowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    canvas.drawPath(arrowPath, arrowStroke)

    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawPath(arrowPath, arrowPaint)
    return bmp
}

private fun createVehiclePuckBitmap(
    density: Float,
    label: String,
    avatarType: TransportAvatarType,
    isSelf: Boolean,
    isSeparated: Boolean,
    isFocused: Boolean,
    isDarkSurface: Boolean
): Bitmap {
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkSurface) AndroidColor.parseColor("#F5F7FA") else AndroidColor.parseColor("#111827")
        textSize = 11f * density
        typeface = Typeface.DEFAULT_BOLD
    }
    val shortLabel = if (label.length > 22) label.take(21) + "…" else label
    val textWidth = textPaint.measureText(shortLabel)
    val padX = 9f * density
    val pillW = (textWidth + padX * 2).coerceAtLeast(56f * density)
    val pillH = 22f * density
    val topOffset = 44f * density
    val totalW = maxOf(pillW, 44f * density).toInt().coerceAtLeast(50)
    val totalH = (72f * density).toInt().coerceAtLeast(72)

    val bmp = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val pillLeft = (totalW - pillW) / 2f
    val rect = RectF(pillLeft, topOffset, pillLeft + pillW, topOffset + pillH)

    val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkSurface) AndroidColor.parseColor("#EE14181F") else AndroidColor.parseColor("#F5FFFFFF")
    }
    canvas.drawRoundRect(rect, 8f * density, 8f * density, pillBg)

    val accentColor = when {
        isSeparated -> AndroidColor.parseColor("#FF8A2B")
        isSelf -> AndroidColor.parseColor("#10CEAB")
        else -> AndroidColor.parseColor("#38BDF8")
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = if (isFocused) 2f * density else 1.1f * density
        color = if (isFocused || isSeparated) accentColor else {
            if (isDarkSurface) AndroidColor.argb(60, 255, 255, 255) else AndroidColor.argb(55, 15, 23, 42)
        }
    }
    canvas.drawRoundRect(rect, 8f * density, 8f * density, borderPaint)

    val textY = topOffset + pillH / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(shortLabel, pillLeft + padX, textY, textPaint)

    val cx = totalW / 2f
    val cy = 24f * density
    val puckBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkSurface) AndroidColor.parseColor("#14181F") else AndroidColor.WHITE
    }
    canvas.drawCircle(cx, cy, 15f * density, puckBg)
    val puckBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        color = accentColor
    }
    canvas.drawCircle(cx, cy, 15f * density, puckBorder)

    val glyphColor = if (isSelf) accentColor else {
        if (isDarkSurface) AndroidColor.parseColor("#F5F7FA") else AndroidColor.parseColor("#111827")
    }
    drawTransportAvatarGlyph(canvas, cx, cy, density, avatarType, glyphColor)
    return bmp
}

private fun drawTransportAvatarGlyph(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    density: Float,
    avatarType: TransportAvatarType,
    glyphColor: Int
) {
    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = glyphColor
        style = Paint.Style.FILL
    }
    val glyphStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = glyphColor
        style = Paint.Style.STROKE
        strokeWidth = 1.7f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    when (avatarType) {
        TransportAvatarType.PERSON -> {
            canvas.drawCircle(cx, cy - 4.2f * density, 3.1f * density, glyphPaint)
            val bodyRect = RectF(cx - 5.6f * density, cy + 0.3f * density, cx + 5.6f * density, cy + 8.5f * density)
            canvas.drawArc(bodyRect, 180f, 180f, true, glyphPaint)
        }
        TransportAvatarType.MOTORCYCLE -> {
            canvas.drawCircle(cx - 5.4f * density, cy + 3.4f * density, 2.8f * density, glyphStroke)
            canvas.drawCircle(cx + 5.4f * density, cy + 3.4f * density, 2.8f * density, glyphStroke)
            canvas.drawLine(cx - 5.0f * density, cy + 2.8f * density, cx - 1.2f * density, cy - 1.8f * density, glyphStroke)
            canvas.drawLine(cx - 1.2f * density, cy - 1.8f * density, cx + 3.2f * density, cy - 1.5f * density, glyphStroke)
            canvas.drawLine(cx + 2.4f * density, cy - 4.4f * density, cx + 5.4f * density, cy + 3.2f * density, glyphStroke)
            canvas.drawLine(cx + 0.8f * density, cy - 4.5f * density, cx + 4.0f * density, cy - 4.5f * density, glyphStroke)
        }
        TransportAvatarType.CAR -> {
            val cabin = RectF(cx - 4.8f * density, cy - 5.2f * density, cx + 4.8f * density, cy + 0.4f * density)
            canvas.drawRoundRect(cabin, 2.4f * density, 2.4f * density, glyphPaint)
            val body = RectF(cx - 7.0f * density, cy - 1.4f * density, cx + 7.0f * density, cy + 4.0f * density)
            canvas.drawRoundRect(body, 2.2f * density, 2.2f * density, glyphPaint)
            canvas.drawCircle(cx - 4.2f * density, cy + 4.6f * density, 1.8f * density, glyphPaint)
            canvas.drawCircle(cx + 4.2f * density, cy + 4.6f * density, 1.8f * density, glyphPaint)
        }
    }
}

private fun createPinWithLabelBitmap(
    density: Float,
    label: String,
    pinFillColor: Int,
    isDarkSurface: Boolean
): Bitmap {
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkSurface) AndroidColor.parseColor("#F5F7FA") else AndroidColor.parseColor("#111827")
        textSize = 11f * density
        typeface = Typeface.DEFAULT_BOLD
    }
    val shortLabel = if (label.length > 22) label.take(21) + "…" else label
    val textW = textPaint.measureText(shortLabel)
    val padX = 9f * density
    val pillW = (textW + padX * 2).coerceAtLeast(48f * density)
    val pillH = 22f * density
    val pinRadius = 11f * density

    val totalW = maxOf(pillW, pinRadius * 2.5f).toInt().coerceAtLeast(48)
    val totalH = (pillH + 8f * density + pinRadius * 2f + 4f * density).toInt().coerceAtLeast(48)

    val bmp = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val pillLeft = (totalW - pillW) / 2f
    val rect = RectF(pillLeft, 2f * density, pillLeft + pillW, 2f * density + pillH)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isDarkSurface) AndroidColor.parseColor("#F014181F") else AndroidColor.parseColor("#F8FFFFFF")
    }
    canvas.drawRoundRect(rect, 8f * density, 8f * density, bgPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = pinFillColor
    }
    canvas.drawRoundRect(rect, 8f * density, 8f * density, borderPaint)

    val textY = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(shortLabel, pillLeft + padX, textY, textPaint)

    val cx = totalW / 2f
    val cy = totalH - pinRadius - 2f * density
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
    canvas.drawCircle(cx, cy, pinRadius, ringPaint)
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pinFillColor }
    canvas.drawCircle(cx, cy, pinRadius - 2.2f * density, fillPaint)

    return bmp
}
