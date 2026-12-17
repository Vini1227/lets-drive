package com.letsdrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Typeface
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import com.letsdrive.app.BuildKonfig
import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.SmoothedParticipantPose
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.TransportAvatarType
import com.letsdrive.app.model.VehicleCatalog
import com.letsdrive.app.ui.theme.LetsDriveThemeTokens
import com.mapbox.android.gestures.MoveGestureDetector
import com.mapbox.common.MapboxOptions
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapView
import com.mapbox.maps.Style
import com.mapbox.maps.plugin.animation.MapAnimationOptions.Companion.mapAnimationOptions
import com.mapbox.maps.plugin.animation.easeTo
import com.mapbox.maps.plugin.annotation.annotations
import com.mapbox.maps.plugin.annotation.generated.OnPointAnnotationClickListener
import com.mapbox.maps.plugin.annotation.generated.PointAnnotation
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PointAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.PolylineAnnotationOptions
import com.mapbox.maps.plugin.annotation.generated.createPointAnnotationManager
import com.mapbox.maps.plugin.annotation.generated.createPolylineAnnotationManager
import com.mapbox.maps.plugin.attribution.attribution
import com.mapbox.maps.plugin.compass.compass
import com.mapbox.maps.plugin.gestures.OnMoveListener
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.plugin.logo.logo
import com.mapbox.maps.plugin.scalebar.scalebar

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
    onSelectParticipant: (String) -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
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

    var isFollowingSelf by remember { mutableStateOf(false) }
    var is3DEnabled by remember { mutableStateOf(true) }
    var hasInitializedCamera by remember { mutableStateOf(false) }
    var currentZoom by remember { mutableDoubleStateOf(13.0) }
    var lastCameraPushMs by remember { mutableStateOf(0L) }

    val currentParticipants by rememberUpdatedState(participants)
    val currentOrigin by rememberUpdatedState(originCoordinates)
    val currentDest by rememberUpdatedState(destinationCoordinates)
    val currentStop by rememberUpdatedState(intermediateStopCoordinates)
    val currentGeometry by rememberUpdatedState(routeGeometry)
    val currentMeetingPoint by rememberUpdatedState(meetingPointCoordinates)
    val currentIsPicking by rememberUpdatedState(isPickingLocationOnMap)
    val currentOnPicked by rememberUpdatedState(onMapLocationPicked)
    val currentOnSelectParticipant by rememberUpdatedState(onSelectParticipant)

    val bitmapCache = remember { mutableMapOf<String, Bitmap>() }
    val participantAnnotationById = remember { mutableMapOf<String, PointAnnotation>() }
    val annotationIdToParticipantId = remember { mutableMapOf<String, String>() }

    remember {
        val token = BuildKonfig.MAPBOX_ACCESS_TOKEN.trim()
        if (token.isNotEmpty()) {
            MapboxOptions.accessToken = token
        }
        true
    }

    val mapView = remember {
        MapView(context).apply {
            scalebar.enabled = false
            compass.enabled = false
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

    fun fitFullRoute(animated: Boolean = true) {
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

        val topPad = if (showMapControls) 120.0 * density else 28.0 * density
        val bottomPad = if (showMapControls) 190.0 * density else 28.0 * density
        val sidePad = if (showMapControls) 56.0 * density else 28.0 * density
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

    // Estilo do mapa + margens de atribuição Mapbox
    LaunchedEffect(activeStyle.styleUri, showMapControls, density) {
        mapView.mapboxMap.loadStyle(activeStyle.styleUri)
        val bottomMargin = if (showMapControls) 156f * density else 8f * density
        mapView.logo.marginBottom = bottomMargin
        mapView.logo.marginLeft = 10f * density
        mapView.attribution.marginBottom = bottomMargin
        mapView.attribution.marginLeft = 96f * density
    }

    // Gestos e listeners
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
        val moveListener = object : OnMoveListener {
            override fun onMoveBegin(detector: MoveGestureDetector) {
                if (interactiveGestures && isFollowingSelf) {
                    isFollowingSelf = false
                }
            }

            override fun onMove(detector: MoveGestureDetector): Boolean = false
            override fun onMoveEnd(detector: MoveGestureDetector) {}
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
        mapView.gestures.addOnMoveListener(moveListener)
        vehicleManager.addClickListener(vehicleClickListener)

        onDispose {
            mapView.gestures.removeOnMapClickListener(clickListener)
            mapView.gestures.removeOnMapLongClickListener(longClickListener)
            mapView.gestures.removeOnMoveListener(moveListener)
            vehicleManager.removeClickListener(vehicleClickListener)
        }
    }

    // Enquadramento inicial e quando rota muda
    LaunchedEffect(originCoordinates, destinationCoordinates, intermediateStopCoordinates, showMapControls) {
        fitFullRoute(animated = hasInitializedCamera)
        hasInitializedCamera = true
    }

    // Foco em participante solicitado pela lista/sheet
    LaunchedEffect(focusedParticipantId, focusRequestRevision) {
        val target = participants.firstOrNull { it.id == focusedParticipantId } ?: return@LaunchedEffect
        val pose = smoothedPoses[target.id]
        val lat = pose?.location?.latitude ?: target.location.latitude
        val lon = pose?.location?.longitude ?: target.location.longitude
        if (focusRequestRevision > 0) {
            isFollowingSelf = target.isCurrentUser
            val nextZoom = maxOf(mapView.mapboxMap.cameraState.zoom, 15.8)
            currentZoom = nextZoom
            mapView.mapboxMap.easeTo(
                CameraOptions.Builder()
                    .center(Point.fromLngLat(lon, lat))
                    .zoom(nextZoom)
                    .pitch(if (is3DEnabled) 35.0 else 0.0)
                    .build(),
                mapAnimationOptions { duration(450L) }
            )
        }
    }

    // Ativa câmera estilo Waze quando entra no modo Navegação
    LaunchedEffect(isNavigating) {
        if (isNavigating) {
            isFollowingSelf = true
            is3DEnabled = true
            currentZoom = 17.2
        }
    }

    // Câmera 3D contínua seguindo o veículo atual a ~60 FPS
    val selfParticipant = participants.firstOrNull { it.isCurrentUser }
    val selfPose = selfParticipant?.let { smoothedPoses[it.id] }
    LaunchedEffect(
        isFollowingSelf,
        isNavigating,
        is3DEnabled,
        selfPose?.location,
        selfPose?.bearingDegrees
    ) {
        if (!isFollowingSelf || selfParticipant == null) return@LaunchedEffect
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastCameraPushMs < 90L && !isNavigating) return@LaunchedEffect
        lastCameraPushMs = nowMs

        val loc = selfPose?.location ?: selfParticipant.location
        val bearing = selfPose?.bearingDegrees ?: selfParticipant.bearingDegrees
        val targetZoom = if (isNavigating) maxOf(currentZoom, 17.0) else maxOf(currentZoom, 15.6)
        val targetPitch = when {
            !is3DEnabled -> 0.0
            isNavigating -> 52.0
            else -> 28.0
        }
        val targetBearing = if (isNavigating && bearing != null) bearing.toDouble() else 0.0
        val camPadding = if (isNavigating) {
            EdgeInsets(180.0 * density, 24.0 * density, 230.0 * density, 24.0 * density)
        } else {
            EdgeInsets(90.0 * density, 24.0 * density, 160.0 * density, 24.0 * density)
        }

        mapView.mapboxMap.setCamera(
            CameraOptions.Builder()
                .center(Point.fromLngLat(loc.longitude, loc.latitude))
                .zoom(targetZoom)
                .pitch(targetPitch)
                .bearing(targetBearing)
                .padding(camPadding)
                .build()
        )
    }

    // Desenho da Rota Principal, Navegação Ativa e Desvios
    LaunchedEffect(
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

        if (isNavigating && navigationPolyline.size >= 2) {
            // Trecho já percorrido em contexto discreto
            polylineManager.create(
                PolylineAnnotationOptions()
                    .withPoints(effectiveRoute.map { Point.fromLngLat(it.longitude, it.latitude) })
                    .withLineColor("#10CEAB")
                    .withLineOpacity(0.30)
                    .withLineWidth(5.5)
            )
            val navPts = navigationPolyline.map { Point.fromLngLat(it.longitude, it.latitude) }
            polylineManager.create(
                PolylineAnnotationOptions()
                    .withPoints(navPts)
                    .withLineColor(outlineHex)
                    .withLineWidth(9.5)
            )
            polylineManager.create(
                PolylineAnnotationOptions()
                    .withPoints(navPts)
                    .withLineColor(mainLineHex)
                    .withLineWidth(6.0)
            )
        } else {
            val pts = effectiveRoute.map { Point.fromLngLat(it.longitude, it.latitude) }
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

    // Pinos estáticos de Origem, Destino, Parada, Reencontro e Próxima Manobra
    LaunchedEffect(
        originCoordinates,
        destinationCoordinates,
        destinationName,
        intermediateStopCoordinates,
        intermediateStopName,
        meetingPointCoordinates,
        selectedMeetingPointName,
        alternativeMeetingPoints,
        nextManeuverPoint,
        isNavigating,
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
            val mpTitle = selectedMeetingPointName ?: "Reencontro"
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

        // Próxima manobra na navegação
        if (isNavigating && nextManeuverPoint != null) {
            val manBmp = bitmapCache.getOrPut("next_maneuver") {
                createDotBitmap(density, fillColor = AndroidColor.WHITE, ringColor = AndroidColor.parseColor("#0F172A"), sizeDp = 15f)
            }
            markerManager.create(
                PointAnnotationOptions()
                    .withPoint(Point.fromLngLat(nextManeuverPoint.longitude, nextManeuverPoint.latitude))
                    .withIconImage(manBmp)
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

    // Marcadores de veículos atualizados suavemente a 60 FPS (sem realocar Bitmap por frame)
    LaunchedEffect(participants, smoothedPoses, focusedParticipantId, activeStyle) {
        val activeIds = participants.map { it.id }.toSet()
        val staleIds = participantAnnotationById.keys.filter { it !in activeIds }
        staleIds.forEach { oldId ->
            participantAnnotationById.remove(oldId)?.let { ann ->
                annotationIdToParticipantId.remove(ann.id)
                vehicleManager.delete(ann)
            }
        }

        val darkUi = !activeStyle.isLight
        participants.forEach { p ->
            val pose = smoothedPoses[p.id]
            val latLng = pose?.location ?: p.location
            val bearing = pose?.bearingDegrees ?: p.bearingDegrees ?: 0f
            val isSeparated = p.status == ParticipantStatus.SEPARATED
            val isFocused = focusedParticipantId == p.id
            val avatarType = VehicleCatalog.detectAvatarType(p.vehicleLabel)
            val quickBadge = p.quickStatus?.badgeText.orEmpty()
            val labelText = if (quickBadge.isNotBlank()) "${p.displayName} • $quickBadge" else p.displayName

            val key = "veh_${p.id}_${avatarType.name}_${labelText}_${p.isCurrentUser}_${isSeparated}_${isFocused}_$darkUi"
            val bmp = bitmapCache.getOrPut(key) {
                createVehiclePuckBitmap(
                    density = density,
                    label = labelText,
                    avatarType = avatarType,
                    isSelf = p.isCurrentUser,
                    isSeparated = isSeparated,
                    isFocused = isFocused,
                    isDarkSurface = darkUi
                )
            }

            val pt = Point.fromLngLat(latLng.longitude, latLng.latitude)
            val existing = participantAnnotationById[p.id]
            if (existing != null) {
                existing.point = pt
                existing.iconImageBitmap = bmp
                existing.iconOffset = listOf(0.0, 12.0)
                vehicleManager.update(existing)
            } else {
                val created = vehicleManager.create(
                    PointAnnotationOptions()
                        .withPoint(pt)
                        .withIconImage(bmp)
                        .withIconOffset(listOf(0.0, 12.0))
                )
                participantAnnotationById[p.id] = created
                annotationIdToParticipantId[created.id] = p.id
            }

            // Seta direcional separada quando em movimento para girar suavemente no ângulo real (bearing)
            val arrowId = "${p.id}_arrow"
            val hasDirection = p.bearingDegrees != null || pose?.bearingDegrees != null
            if (hasDirection) {
                val arrowKey = "arrow_${p.isCurrentUser}_$isSeparated"
                val arrowBmp = bitmapCache.getOrPut(arrowKey) {
                    createHeadingArrowBitmap(
                        density = density,
                        fillColor = when {
                            isSeparated -> AndroidColor.parseColor("#FF8A2B")
                            p.isCurrentUser -> AndroidColor.parseColor("#10CEAB")
                            else -> AndroidColor.parseColor("#38BDF8")
                        }
                    )
                }
                val existingArrow = participantAnnotationById[arrowId]
                if (existingArrow != null) {
                    existingArrow.point = pt
                    existingArrow.iconRotate = bearing.toDouble()
                    vehicleManager.update(existingArrow)
                } else {
                    val createdArrow = vehicleManager.create(
                        PointAnnotationOptions()
                            .withPoint(pt)
                            .withIconImage(arrowBmp)
                            .withIconRotate(bearing.toDouble())
                    )
                    participantAnnotationById[arrowId] = createdArrow
                    annotationIdToParticipantId[createdArrow.id] = p.id
                }
            } else {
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
            // Indicadores discretos (modo seguindo + camada Mapbox ativa)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, bottom = 186.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isFollowingSelf) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .shadow(3.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surface.copy(alpha = 0.94f))
                            .border(1.dp, colors.accent.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                            .clickable { isFollowingSelf = false }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isNavigating) "Navegação 3D ativa" else "Seguindo seu veículo",
                            color = colors.highlightText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface.copy(alpha = 0.84f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${activeStyle.label} • 60 FPS",
                        color = colors.textSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Controles flutuantes à direita
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp, bottom = 72.dp)
                    .shadow(4.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface.copy(alpha = 0.95f))
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MapboxControlButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Aproximar zoom",
                    tint = colors.textPrimary,
                    onClick = {
                        val nextZ = (mapView.mapboxMap.cameraState.zoom + 0.9).coerceIn(3.5, 20.5)
                        currentZoom = nextZ
                        mapView.mapboxMap.easeTo(
                            CameraOptions.Builder().zoom(nextZ).build(),
                            mapAnimationOptions { duration(200L) }
                        )
                    }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapboxControlButton(
                    icon = Icons.Default.Remove,
                    contentDescription = "Afastar zoom",
                    tint = colors.textPrimary,
                    onClick = {
                        val nextZ = (mapView.mapboxMap.cameraState.zoom - 0.9).coerceIn(3.5, 20.5)
                        currentZoom = nextZ
                        mapView.mapboxMap.easeTo(
                            CameraOptions.Builder().zoom(nextZ).build(),
                            mapAnimationOptions { duration(200L) }
                        )
                    }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapboxControlButton(
                    icon = Icons.Default.Explore,
                    contentDescription = if (is3DEnabled) "Mudar para visão 2D Norte" else "Ativar visão 3D",
                    tint = if (is3DEnabled) colors.accent else colors.textPrimary,
                    onClick = {
                        is3DEnabled = !is3DEnabled
                        mapView.mapboxMap.easeTo(
                            CameraOptions.Builder()
                                .pitch(if (is3DEnabled) 45.0 else 0.0)
                                .bearing(if (is3DEnabled) mapView.mapboxMap.cameraState.bearing else 0.0)
                                .build(),
                            mapAnimationOptions { duration(300L) }
                        )
                    }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapboxControlButton(
                    icon = Icons.Default.CenterFocusStrong,
                    contentDescription = "Enquadrar rota",
                    tint = colors.textPrimary,
                    onClick = {
                        isFollowingSelf = false
                        fitFullRoute(animated = true)
                    }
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
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapboxControlButton(
                    icon = if (isFollowingSelf) Icons.Default.GpsFixed else Icons.Default.MyLocation,
                    contentDescription = if (isFollowingSelf) "Desativar modo seguir" else "Seguir minha localização",
                    tint = if (isFollowingSelf) colors.accent else colors.textPrimary,
                    onClick = {
                        if (isFollowingSelf) {
                            isFollowingSelf = false
                        } else if (selfParticipant != null) {
                            isFollowingSelf = true
                            val pose = smoothedPoses[selfParticipant.id]
                            val loc = pose?.location ?: selfParticipant.location
                            val nextZ = maxOf(currentZoom, 16.2)
                            currentZoom = nextZ
                            mapView.mapboxMap.easeTo(
                                CameraOptions.Builder()
                                    .center(Point.fromLngLat(loc.longitude, loc.latitude))
                                    .zoom(nextZ)
                                    .pitch(if (is3DEnabled) (if (isNavigating) 52.0 else 32.0) else 0.0)
                                    .build(),
                                mapAnimationOptions { duration(350L) }
                            )
                        }
                    }
                )
            }
        }
    }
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

private fun createHeadingArrowBitmap(
    density: Float,
    fillColor: Int
): Bitmap {
    // Anel externo transparente com ponteiro triangular para não cobrir o ícone do centro (carro/moto/pessoa)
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

    // Puck circular centralizado em y = 24dp (alinhado ao offset +12dp)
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
            // Boneco de pessoa (cabeça + tronco arredondado)
            canvas.drawCircle(cx, cy - 4.2f * density, 3.1f * density, glyphPaint)
            val bodyRect = RectF(cx - 5.6f * density, cy + 0.3f * density, cx + 5.6f * density, cy + 8.5f * density)
            canvas.drawArc(bodyRect, 180f, 180f, true, glyphPaint)
        }
        TransportAvatarType.MOTORCYCLE -> {
            // Moto: duas rodas + quadro/guidão inclinado
            canvas.drawCircle(cx - 5.4f * density, cy + 3.4f * density, 2.8f * density, glyphStroke)
            canvas.drawCircle(cx + 5.4f * density, cy + 3.4f * density, 2.8f * density, glyphStroke)
            canvas.drawLine(cx - 5.0f * density, cy + 2.8f * density, cx - 1.2f * density, cy - 1.8f * density, glyphStroke)
            canvas.drawLine(cx - 1.2f * density, cy - 1.8f * density, cx + 3.2f * density, cy - 1.5f * density, glyphStroke)
            canvas.drawLine(cx + 2.4f * density, cy - 4.4f * density, cx + 5.4f * density, cy + 3.2f * density, glyphStroke)
            canvas.drawLine(cx + 0.8f * density, cy - 4.5f * density, cx + 4.0f * density, cy - 4.5f * density, glyphStroke)
        }
        TransportAvatarType.CAR -> {
            // Carro: carroceria + cabine limpa
            val cabin = RectF(cx - 4.8f * density, cy - 5.2f * density, cx + 4.8f * density, cy + 0.4f * density)
            canvas.drawRoundRect(cabin, 2.4f * density, 2.4f * density, glyphPaint)
            val body = RectF(cx - 7.0f * density, cy - 1.4f * density, cx + 7.0f * density, cy + 4.0f * density)
            canvas.drawRoundRect(body, 2.2f * density, 2.2f * density, glyphPaint)
            canvas.drawCircle(cx - 4.2f * density, cy + 4.6f * density, 1.8f * density, glyphPaint)
            canvas.drawCircle(cx + 4.2f * density, cy + 4.6f * density, 1.8f * density, glyphPaint)
        }
    }

    return bmp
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
