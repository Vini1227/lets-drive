package com.letsdrive.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.data.location.SmoothVehicleMotion
import com.letsdrive.app.data.location.SmoothedParticipantPose
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.TransportAvatarType
import com.letsdrive.app.model.VehicleCatalog
import com.letsdrive.app.ui.theme.*
import kotlin.math.*

private const val EARTH_CIRCUMFERENCE_METERS = 40_075_016.686
private const val MIN_MAP_ZOOM = 3.5f
private const val MAX_MAP_ZOOM = 18.5f

private fun lonToMercatorX(lon: Double): Double = (lon + 180.0) / 360.0

private fun latToMercatorY(lat: Double): Double {
    val clamped = lat.coerceIn(-85.05112878, 85.05112878)
    val rad = clamped * (PI / 180.0)
    return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
}

private fun mercatorXToLon(xNorm: Double): Double {
    return (xNorm * 360.0 - 180.0).coerceIn(-180.0, 180.0)
}

private fun mercatorYToLat(yNorm: Double): Double {
    val n = PI - 2.0 * PI * yNorm.coerceIn(0.0, 1.0)
    return ((180.0 / PI) * atan(sinh(n))).coerceIn(-85.0, 85.0)
}

private fun projectToScreen(
    point: LatLng,
    cameraLat: Double,
    cameraLon: Double,
    zoom: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    density: Float,
    verticalCenterRatio: Float = 0.42f
): Offset {
    val worldScale = 256.0 * density.toDouble() * 2.0.pow(zoom.toDouble())
    val camX = lonToMercatorX(cameraLon) * worldScale
    val camY = latToMercatorY(cameraLat) * worldScale
    val ptX = lonToMercatorX(point.longitude) * worldScale
    val ptY = latToMercatorY(point.latitude) * worldScale
    return Offset(
        x = (viewportWidthPx * 0.5 + (ptX - camX)).toFloat(),
        y = (viewportHeightPx * verticalCenterRatio.toDouble() + (ptY - camY)).toFloat()
    )
}

internal fun screenToLatLng(
    screenOffset: Offset,
    cameraLat: Double,
    cameraLon: Double,
    zoom: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    density: Float,
    verticalCenterRatio: Float = 0.42f
): LatLng {
    val worldScale = 256.0 * density.toDouble() * 2.0.pow(zoom.toDouble())
    val camX = lonToMercatorX(cameraLon) * worldScale
    val camY = latToMercatorY(cameraLat) * worldScale
    val ptX = camX + (screenOffset.x - viewportWidthPx * 0.5)
    val ptY = camY + (screenOffset.y - viewportHeightPx * verticalCenterRatio.toDouble())
    return LatLng(
        latitude = mercatorYToLat(ptY / worldScale),
        longitude = mercatorXToLon(ptX / worldScale)
    )
}

private fun metersPerPixelAtLat(lat: Double, zoom: Float, density: Float): Double {
    val worldScale = 256.0 * density.toDouble() * 2.0.pow(zoom.toDouble())
    return ((EARTH_CIRCUMFERENCE_METERS * cos(lat * (PI / 180.0))) / worldScale).coerceAtLeast(0.01)
}

private fun computeAutoFitCamera(
    points: List<LatLng>,
    viewportSize: IntSize,
    density: Float
): Triple<Double, Double, Float> {
    if (points.isEmpty()) return Triple(-9.58, -35.69, 12.2f)
    val minLat = points.minOf { it.latitude }
    val maxLat = points.maxOf { it.latitude }
    val minLon = points.minOf { it.longitude }
    val maxLon = points.maxOf { it.longitude }
    val centerLat = (minLat + maxLat) / 2.0
    val centerLon = (minLon + maxLon) / 2.0

    val w = viewportSize.width.takeIf { it > 0 }?.toDouble() ?: 390.0 * density
    val h = viewportSize.height.takeIf { it > 0 }?.toDouble() ?: 800.0 * density
    val spanX = (lonToMercatorX(maxLon) - lonToMercatorX(minLon)).coerceAtLeast(0.00004)
    val spanY = abs(latToMercatorY(minLat) - latToMercatorY(maxLat)).coerceAtLeast(0.00004)

    val zoomX = log2((w * 0.70) / (256.0 * density * spanX))
    val zoomY = log2((h * 0.42) / (256.0 * density * spanY))
    val fittedZoom = minOf(zoomX, zoomY).toFloat().coerceIn(MIN_MAP_ZOOM, 15.8f)
    return Triple(centerLat, centerLon, fittedZoom)
}

@Composable
fun InteractiveRoadMapCanvas(
    participants: List<Participant>,
    isSimulatingSeparation: Boolean,
    focusedParticipantId: String?,
    focusRequestRevision: Int = 0,
    selectedMeetingPointName: String?,
    destinationName: String = "Destino",
    originCoordinates: LatLng = LatLng(-9.6498, -35.7089),
    destinationCoordinates: LatLng = LatLng(-9.5120, -35.6810),
    intermediateStopName: String? = null,
    intermediateStopCoordinates: LatLng? = null,
    routeGeometry: List<LatLng> = emptyList(),
    maxSeparationDistanceKm: Double = 2.0,
    meetingPointCoordinates: LatLng? = null,
    deviationRoutesByParticipant: Map<String, List<LatLng>> = emptyMap(),
    alternativeMeetingPoints: List<MeetingPointSuggestion> = emptyList(),
    isPickingLocationOnMap: Boolean = false,
    onMapLocationPicked: ((LatLng) -> Unit)? = null,
    isNavigating: Boolean = false,
    navigationPolyline: List<LatLng> = emptyList(),
    nextManeuverPoint: LatLng? = null,
    interactiveGestures: Boolean = true,
    showMapControls: Boolean = true,
    onSelectParticipant: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LetsDriveThemeTokens.colors
    val density = LocalDensity.current.density
    val currentParticipants by rememberUpdatedState(participants)
    val currentGeometry by rememberUpdatedState(routeGeometry)
    val currentNavPolyline by rememberUpdatedState(navigationPolyline)
    val currentIsNavigating by rememberUpdatedState(isNavigating)

    // Loop contínuo a 60 FPS para suavizar movimento e fazer map-matching na rota
    var smoothedPoses by remember { mutableStateOf<Map<String, SmoothedParticipantPose>>(emptyMap()) }
    LaunchedEffect(participants.isNotEmpty()) {
        if (participants.isEmpty()) {
            smoothedPoses = emptyMap()
            return@LaunchedEffect
        }
        var lastFrameNs = 0L
        while (true) {
            withFrameNanos { frameNs ->
                val dtSec = if (lastFrameNs == 0L) 0.016f else ((frameNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.004f, 0.1f)
                lastFrameNs = frameNs

                val list = currentParticipants
                val snapLine = if (currentIsNavigating && currentNavPolyline.size >= 2) {
                    currentNavPolyline
                } else {
                    currentGeometry
                }
                val prevMap = smoothedPoses
                val nextMap = HashMap<String, SmoothedParticipantPose>(list.size)
                var changed = prevMap.size != list.size

                for (p in list) {
                    val (targetLoc, snappedBearing) = if (p.isCurrentUser && snapLine.size >= 2 && p.speedKmh >= 3) {
                        val (snapped, segBearing) = SmoothVehicleMotion.projectOntoPolyline(p.location, snapLine, maxSnapMeters = 24.0)
                        snapped to (p.bearingDegrees ?: segBearing)
                    } else {
                        p.location to p.bearingDegrees
                    }
                    val targetPose = SmoothedParticipantPose(targetLoc, snappedBearing)
                    val prev = prevMap[p.id]
                    val stepped = SmoothVehicleMotion.stepTowardTarget(
                        current = prev,
                        target = targetPose,
                        dtSeconds = dtSec,
                        smoothingRate = if (p.isCurrentUser) 8.5f else 5.5f
                    )
                    nextMap[p.id] = stepped
                    if (prev == null ||
                        abs(prev.location.latitude - stepped.location.latitude) > 1e-7 ||
                        abs(prev.location.longitude - stepped.location.longitude) > 1e-7 ||
                        prev.bearingDegrees != stepped.bearingDegrees
                    ) {
                        changed = true
                    }
                }
                if (changed) {
                    smoothedPoses = nextMap
                }
            }
        }
    }

    if (isNativeVectorMapAvailable()) {
        NativeVectorMapView(
            participants = participants,
            smoothedPoses = smoothedPoses,
            focusedParticipantId = focusedParticipantId,
            focusRequestRevision = focusRequestRevision,
            selectedMeetingPointName = selectedMeetingPointName,
            destinationName = destinationName,
            originCoordinates = originCoordinates,
            destinationCoordinates = destinationCoordinates,
            intermediateStopName = intermediateStopName,
            intermediateStopCoordinates = intermediateStopCoordinates,
            routeGeometry = routeGeometry,
            meetingPointCoordinates = meetingPointCoordinates,
            deviationRoutesByParticipant = deviationRoutesByParticipant,
            alternativeMeetingPoints = alternativeMeetingPoints,
            isPickingLocationOnMap = isPickingLocationOnMap,
            onMapLocationPicked = onMapLocationPicked,
            isNavigating = isNavigating,
            navigationPolyline = navigationPolyline,
            nextManeuverPoint = nextManeuverPoint,
            interactiveGestures = interactiveGestures,
            showMapControls = showMapControls,
            isDarkTheme = colors.isDark,
            onSelectParticipant = onSelectParticipant,
            modifier = modifier
        )
        return
    }

    val themeDefaultStyle = if (colors.isDark) MapBaseStyle.UBER_DARK else MapBaseStyle.UBER_LIGHT
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val centerRatio = when {
        isNavigating -> 0.56f
        showMapControls -> 0.42f
        else -> 0.50f
    }

    var cameraLat by remember { mutableStateOf((originCoordinates.latitude + destinationCoordinates.latitude) / 2.0) }
    var cameraLon by remember { mutableStateOf((originCoordinates.longitude + destinationCoordinates.longitude) / 2.0) }
    var mapZoom by remember { mutableStateOf(12.2f) }
    var hasInitializedCamera by remember { mutableStateOf(false) }
    var isFollowingSelf by remember { mutableStateOf(false) }
    var manualStyleOverride by remember(themeDefaultStyle) { mutableStateOf<MapBaseStyle?>(null) }
    val mapStyle = manualStyleOverride ?: themeDefaultStyle

    val tileRevision = MapTileLoader.revision
    val tileZ = mapZoom.roundToInt().coerceIn(3, mapStyle.maxNativeTileZoom)
    val tileBounds = remember(cameraLat, cameraLon, mapZoom, viewportSize, density, tileZ, centerRatio) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) {
            null
        } else {
            val w = viewportSize.width.toDouble()
            val h = viewportSize.height.toDouble()
            val worldScale = 256.0 * density.toDouble() * 2.0.pow(mapZoom.toDouble())
            val camX = lonToMercatorX(cameraLon) * worldScale
            val camY = latToMercatorY(cameraLat) * worldScale
            val tilesPerAxis = 1 shl tileZ
            val minTx = floor(((camX - w * 0.5) / worldScale) * tilesPerAxis).toInt().coerceIn(0, tilesPerAxis - 1)
            val maxTx = floor(((camX + w * 0.5) / worldScale) * tilesPerAxis).toInt().coerceIn(0, tilesPerAxis - 1)
            val minTy = floor(((camY - h * centerRatio.toDouble()) / worldScale) * tilesPerAxis).toInt().coerceIn(0, tilesPerAxis - 1)
            val maxTy = floor(((camY + h * (1.0 - centerRatio.toDouble())) / worldScale) * tilesPerAxis).toInt().coerceIn(0, tilesPerAxis - 1)
            intArrayOf(tileZ, minTx, maxTx, minTy, maxTy)
        }
    }

    LaunchedEffect(mapStyle, tileBounds) {
        val bounds = tileBounds ?: return@LaunchedEffect
        if (mapStyle == MapBaseStyle.GRID_ONLY) return@LaunchedEffect
        val z = bounds[0]
        val minTx = bounds[1]
        val maxTx = bounds[2]
        val minTy = bounds[3]
        val maxTy = bounds[4]
        if ((maxTx - minTx + 1) * (maxTy - minTy + 1) <= 48) {
            val visibleCoords = buildList {
                for (tx in minTx..maxTx) {
                    for (ty in minTy..maxTy) {
                        add(TileCoord(mapStyle, z, tx, ty, isOverlay = false))
                        if (mapStyle.hasReferenceOverlay) {
                            add(TileCoord(mapStyle, z, tx, ty, isOverlay = true))
                        }
                    }
                }
            }
            MapTileLoader.requestVisibleTiles(visibleCoords)
        }
    }

    val currentOrigin by rememberUpdatedState(originCoordinates)
    val currentDest by rememberUpdatedState(destinationCoordinates)
    val currentStop by rememberUpdatedState(intermediateStopCoordinates)
    val currentMeetingPoint by rememberUpdatedState(meetingPointCoordinates)
    val currentIsPicking by rememberUpdatedState(isPickingLocationOnMap)
    val currentOnMapLocationPicked by rememberUpdatedState(onMapLocationPicked)

    fun recenterToFullRoute() {
        val routeSpanKm = GeoSpatialCalculator.distanceKm(currentOrigin, currentDest).coerceAtLeast(5.0)
        val maxPeerRadiusKm = maxOf(routeSpanKm * 2.0, 80.0)
        val allPoints = buildList {
            add(currentOrigin)
            add(currentDest)
            currentStop?.let { add(it) }
            addAll(currentGeometry)
            currentParticipants.forEach { p ->
                val nearOrigin = GeoSpatialCalculator.distanceKm(p.location, currentOrigin) <= maxPeerRadiusKm
                val nearDest = GeoSpatialCalculator.distanceKm(p.location, currentDest) <= maxPeerRadiusKm
                if (nearOrigin || nearDest) {
                    add(p.location)
                }
            }
            currentMeetingPoint?.let { add(it) }
        }
        val (lat, lon, z) = computeAutoFitCamera(allPoints, viewportSize, density)
        cameraLat = lat
        cameraLon = lon
        mapZoom = z
    }

    // Ajusta o enquadramento quando o tamanho da tela ou a rota principal mudar
    LaunchedEffect(viewportSize, originCoordinates, destinationCoordinates, intermediateStopCoordinates) {
        if (viewportSize.width > 0 && viewportSize.height > 0 && !hasInitializedCamera) {
            recenterToFullRoute()
            hasInitializedCamera = true
        }
    }

    LaunchedEffect(originCoordinates, destinationCoordinates, intermediateStopCoordinates) {
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            recenterToFullRoute()
        }
    }

    // Centraliza no participante focado ao selecionar no mapa ou na lista
    LaunchedEffect(focusedParticipantId, focusRequestRevision) {
        val target = participants.firstOrNull { it.id == focusedParticipantId }
        if (target != null && (hasInitializedCamera || focusRequestRevision > 0)) {
            cameraLat = target.location.latitude
            cameraLon = target.location.longitude
            if (focusRequestRevision > 0) {
                isFollowingSelf = target.isCurrentUser
                if (mapZoom < 14.5f) {
                    mapZoom = 15.0f
                }
            } else if (mapZoom < 13.0f) {
                mapZoom = 13.5f
            }
        }
    }

    val selfParticipant = participants.firstOrNull { it.isCurrentUser }
    val selfPose = selfParticipant?.let { smoothedPoses[it.id] }
    LaunchedEffect(isNavigating) {
        if (isNavigating) {
            isFollowingSelf = true
            selfParticipant?.let { self ->
                val loc = selfPose?.location ?: self.location
                cameraLat = loc.latitude
                cameraLon = loc.longitude
            }
            mapZoom = 16.4f
        }
    }

    LaunchedEffect(isFollowingSelf, selfPose?.location, selfParticipant?.location) {
        if (isFollowingSelf && selfParticipant != null) {
            val loc = selfPose?.location ?: selfParticipant.location
            cameraLat = loc.latitude
            cameraLon = loc.longitude
        }
    }

    val effectiveRoute = remember(routeGeometry, originCoordinates, destinationCoordinates) {
        if (routeGeometry.size >= 2) routeGeometry else listOf(originCoordinates, destinationCoordinates)
    }

    val coastlineCoords = remember {
        listOf(
            LatLng(-9.860, -35.920),
            LatLng(-9.760, -35.825),
            LatLng(-9.675, -35.720),
            LatLng(-9.620, -35.695),
            LatLng(-9.540, -35.610),
            LatLng(-9.450, -35.530),
            LatLng(-9.300, -35.400),
            LatLng(-9.010, -35.210)
        )
    }

    val regionalArterialCorridors = remember {
        listOf(
            // Corredor Litorâneo AL-101 Norte / Sul
            listOf(
                LatLng(-9.850, -35.910),
                LatLng(-9.770, -35.840),
                LatLng(-9.670, -35.714),
                LatLng(-9.615, -35.696),
                LatLng(-9.512, -35.681),
                LatLng(-9.440, -35.545),
                LatLng(-9.012, -35.222)
            ),
            // Corredor BR-101 / BR-104 (Sertão & Aeroporto)
            listOf(
                LatLng(-9.750, -35.920),
                LatLng(-9.649, -35.760),
                LatLng(-9.565, -35.785),
                LatLng(-9.510, -35.791),
                LatLng(-9.350, -35.770)
            )
        )
    }

    val isLightBaseMap = mapStyle.isLight
    val canvasBackground = when (mapStyle) {
        MapBaseStyle.UBER_DARK -> Color(0xFF1F2227)
        MapBaseStyle.UBER_LIGHT -> Color(0xFFECEEF1)
        MapBaseStyle.DETAILED_STREETS -> Color(0xFFE9E5DF)
        MapBaseStyle.GRID_ONLY -> Color(0xFF0B0D10)
    }
    var hasAnyRealTile by remember { mutableStateOf(false) }
    val mapTeal = colors.accent
    val mapWarm = colors.warmAccent
    val routeOutlineColor = if (isLightBaseMap) Color(0xFF064E46) else Color(0xFF071614)
    val originRingColor = if (isLightBaseMap) Color.White else Color(0xFF11151B)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvasBackground)
            .onSizeChanged { viewportSize = it }
    ) {
        // Camada base interativa do mapa (Canvas geográfico Web Mercator + gestos de Pan & Pinch Zoom)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (interactiveGestures) {
                        Modifier.pointerInput(viewportSize) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                if (hypot(pan.x, pan.y) > 6f && isFollowingSelf) {
                                    isFollowingSelf = false
                                }
                                val nextZoom = (mapZoom + log2(gestureZoom.coerceIn(0.5f, 2.0f))).coerceIn(
                                    MIN_MAP_ZOOM,
                                    MAX_MAP_ZOOM
                                )
                                val worldScale = 256.0 * density.toDouble() * 2.0.pow(nextZoom.toDouble())
                                val camX = lonToMercatorX(cameraLon) * worldScale - pan.x.toDouble()
                                val camY = latToMercatorY(cameraLat) * worldScale - pan.y.toDouble()
                                cameraLon = mercatorXToLon(camX / worldScale)
                                cameraLat = mercatorYToLat(camY / worldScale)
                                mapZoom = nextZoom
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (interactiveGestures && (isPickingLocationOnMap || onMapLocationPicked != null)) {
                        Modifier.pointerInput(viewportSize, isPickingLocationOnMap) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (currentIsPicking && viewportSize.width > 0 && viewportSize.height > 0) {
                                        val tappedLatLng = screenToLatLng(
                                            screenOffset = offset,
                                            cameraLat = cameraLat,
                                            cameraLon = cameraLon,
                                            zoom = mapZoom,
                                            viewportWidthPx = viewportSize.width.toFloat(),
                                            viewportHeightPx = viewportSize.height.toFloat(),
                                            density = density,
                                            verticalCenterRatio = centerRatio
                                        )
                                        currentOnMapLocationPicked?.invoke(tappedLatLng)
                                    }
                                },
                                onLongPress = { offset ->
                                    if (viewportSize.width > 0 && viewportSize.height > 0) {
                                        val pickedLatLng = screenToLatLng(
                                            screenOffset = offset,
                                            cameraLat = cameraLat,
                                            cameraLon = cameraLon,
                                            zoom = mapZoom,
                                            viewportWidthPx = viewportSize.width.toFloat(),
                                            viewportHeightPx = viewportSize.height.toFloat(),
                                            density = density,
                                            verticalCenterRatio = centerRatio
                                        )
                                        currentOnMapLocationPicked?.invoke(pickedLatLng)
                                    }
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            val w = size.width
            val h = size.height
            val canvasTileRevision = MapTileLoader.revision

            fun toScreen(pt: LatLng): Offset = projectToScreen(
                point = pt,
                cameraLat = cameraLat,
                cameraLon = cameraLon,
                zoom = mapZoom,
                viewportWidthPx = w,
                viewportHeightPx = h,
                density = density,
                verticalCenterRatio = centerRatio
            )

            val worldScale = 256.0 * density.toDouble() * 2.0.pow(mapZoom.toDouble())
            val centerWorldX = lonToMercatorX(cameraLon) * worldScale
            val centerWorldY = latToMercatorY(cameraLat) * worldScale

            // 1. Tiles cartográficos reais (Base Uber Dark/Light + Camada de rótulos ou Ruas Detalhadas)
            val bounds = tileBounds
            var drawnAnyTile = false
            if (canvasTileRevision >= 0 && tileRevision >= 0 && mapStyle != MapBaseStyle.GRID_ONLY && bounds != null) {
                val z = bounds[0]
                val minTx = bounds[1]
                val maxTx = bounds[2]
                val minTy = bounds[3]
                val maxTy = bounds[4]
                val tilesPerAxis = 1 shl z

                if ((maxTx - minTx + 1) * (maxTy - minTy + 1) <= 48) {
                    fun drawTileLayer(isOverlayLayer: Boolean) {
                        for (tx in minTx..maxTx) {
                            for (ty in minTy..maxTy) {
                                val resolved = MapTileLoader.getCachedOrParent(
                                    TileCoord(mapStyle, z, tx, ty, isOverlay = isOverlayLayer)
                                ) ?: continue
                                if (!isOverlayLayer) {
                                    drawnAnyTile = true
                                }
                                val leftPx = (w * 0.5 + ((tx.toDouble() / tilesPerAxis) * worldScale - centerWorldX))
                                val rightPx = (w * 0.5 + (((tx + 1).toDouble() / tilesPerAxis) * worldScale - centerWorldX))
                                val topPx = (h * centerRatio.toDouble() + ((ty.toDouble() / tilesPerAxis) * worldScale - centerWorldY))
                                val bottomPx = (h * centerRatio.toDouble() + (((ty + 1).toDouble() / tilesPerAxis) * worldScale - centerWorldY))

                                val bmp = resolved.bitmap
                                val srcX = (resolved.srcFractionX * bmp.width).roundToInt().coerceIn(0, (bmp.width - 1).coerceAtLeast(0))
                                val srcY = (resolved.srcFractionY * bmp.height).roundToInt().coerceIn(0, (bmp.height - 1).coerceAtLeast(0))
                                val srcW = (resolved.srcFractionSize * bmp.width).roundToInt().coerceIn(1, (bmp.width - srcX).coerceAtLeast(1))
                                val srcH = (resolved.srcFractionSize * bmp.height).roundToInt().coerceIn(1, (bmp.height - srcY).coerceAtLeast(1))

                                val dstX = floor(leftPx).toInt()
                                val dstY = floor(topPx).toInt()
                                val dstW = (ceil(rightPx).toInt() - dstX + 1).coerceAtLeast(1)
                                val dstH = (ceil(bottomPx).toInt() - dstY + 1).coerceAtLeast(1)

                                drawImage(
                                    image = bmp,
                                    srcOffset = IntOffset(srcX, srcY),
                                    srcSize = IntSize(srcW, srcH),
                                    dstOffset = IntOffset(dstX, dstY),
                                    dstSize = IntSize(dstW, dstH)
                                )
                            }
                        }
                    }

                    drawTileLayer(isOverlayLayer = false)
                    if (mapStyle.hasReferenceOverlay && drawnAnyTile) {
                        drawTileLayer(isOverlayLayer = true)
                    }
                }
            }
            if (hasAnyRealTile != drawnAnyTile) {
                hasAnyRealTile = drawnAnyTile
            }

            // 2. Fallback em grade APENAS quando sem tiles carregados ou no modo Grade Offline
            if (!drawnAnyTile || mapStyle == MapBaseStyle.GRID_ONLY) {
                val gridLineColor = if (isLightBaseMap && mapStyle != MapBaseStyle.GRID_ONLY) {
                    Color.Black.copy(alpha = 0.08f)
                } else {
                    Color.White.copy(alpha = 0.08f)
                }
                val gridStepDeg = when {
                    mapZoom >= 14.5f -> 0.005
                    mapZoom >= 12.5f -> 0.02
                    mapZoom >= 10.5f -> 0.05
                    else -> 0.10
                }
                val minLon = mercatorXToLon((centerWorldX - w * 0.6) / worldScale)
                val maxLon = mercatorXToLon((centerWorldX + w * 0.6) / worldScale)
                val maxLat = mercatorYToLat((centerWorldY - h * 0.6) / worldScale)
                val minLat = mercatorYToLat((centerWorldY + h * 0.7) / worldScale)

                val startLatTick = floor(minLat / gridStepDeg) * gridStepDeg
                var latTick = startLatTick
                var safetyCount = 0
                while (latTick <= maxLat && safetyCount < 80) {
                    val pStart = toScreen(LatLng(latTick, minLon))
                    val pEnd = toScreen(LatLng(latTick, maxLon))
                    drawLine(
                        color = gridLineColor,
                        start = pStart,
                        end = pEnd,
                        strokeWidth = 1.2f
                    )
                    latTick += gridStepDeg
                    safetyCount++
                }

                val startLonTick = floor(minLon / gridStepDeg) * gridStepDeg
                var lonTick = startLonTick
                safetyCount = 0
                while (lonTick <= maxLon && safetyCount < 80) {
                    val pStart = toScreen(LatLng(maxLat, lonTick))
                    val pEnd = toScreen(LatLng(minLat, lonTick))
                    drawLine(
                        color = gridLineColor,
                        start = pStart,
                        end = pEnd,
                        strokeWidth = 1.2f
                    )
                    lonTick += gridStepDeg
                    safetyCount++
                }

                if (cameraLat in -10.8..-8.0 && cameraLon in -36.8..-34.5) {
                    val oceanPath = Path().apply {
                        val firstOcean = toScreen(coastlineCoords.first())
                        moveTo(firstOcean.x, firstOcean.y)
                        coastlineCoords.drop(1).forEach { pt ->
                            val off = toScreen(pt)
                            lineTo(off.x, off.y)
                        }
                        lineTo(w * 2.5f, -h)
                        lineTo(w * 2.5f, h * 2.5f)
                        lineTo(-w, h * 2.5f)
                        close()
                    }
                    drawPath(path = oceanPath, color = Color(0xFF0E1726))
                }

                regionalArterialCorridors.forEach { road ->
                    val roadPath = Path().apply {
                        val p0 = toScreen(road.first())
                        moveTo(p0.x, p0.y)
                        road.drop(1).forEach { pt ->
                            val off = toScreen(pt)
                            lineTo(off.x, off.y)
                        }
                    }
                    drawPath(
                        path = roadPath,
                        color = mapTeal.copy(alpha = 0.25f),
                        style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 5. Polilinha da Rota Viária Real no padrão Uber/Fintech (alto contraste, sem halo neon)
            val routePath = Path().apply {
                val firstPt = toScreen(effectiveRoute.first())
                moveTo(firstPt.x, firstPt.y)
                effectiveRoute.drop(1).forEach { pt ->
                    val off = toScreen(pt)
                    lineTo(off.x, off.y)
                }
            }
            val hasNavActivePolyline = isNavigating && navigationPolyline.size >= 2
            if (hasNavActivePolyline) {
                // Rota já percorrida / contexto sutil
                drawPath(
                    path = routePath,
                    color = mapTeal.copy(alpha = 0.28f),
                    style = Stroke(width = 6.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                val navPath = Path().apply {
                    val firstPt = toScreen(navigationPolyline.first())
                    moveTo(firstPt.x, firstPt.y)
                    navigationPolyline.drop(1).forEach { pt ->
                        val off = toScreen(pt)
                        lineTo(off.x, off.y)
                    }
                }
                drawPath(
                    path = navPath,
                    color = routeOutlineColor.copy(alpha = 0.90f),
                    style = Stroke(width = 11.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = navPath,
                    color = mapTeal,
                    style = Stroke(width = 6.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                if (nextManeuverPoint != null) {
                    val manScreen = toScreen(nextManeuverPoint)
                    drawCircle(
                        color = routeOutlineColor,
                        radius = 9.0f,
                        center = manScreen
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 5.5f,
                        center = manScreen
                    )
                }
            } else {
                drawPath(
                    path = routePath,
                    color = routeOutlineColor.copy(alpha = 0.88f),
                    style = Stroke(width = 9.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = routePath,
                    color = mapTeal,
                    style = Stroke(width = 5.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Ponto discreto de Origem na rota
            val originScreen = toScreen(originCoordinates)
            drawCircle(
                color = originRingColor,
                radius = 7.5f,
                center = originScreen
            )
            drawCircle(
                color = mapTeal,
                radius = 4.2f,
                center = originScreen
            )

            // Marcador da Parada Intermediária na rota quando configurada
            if (intermediateStopCoordinates != null) {
                val stopScreen = toScreen(intermediateStopCoordinates)
                drawCircle(
                    color = mapWarm.copy(alpha = 0.26f),
                    radius = 13f,
                    center = stopScreen
                )
                drawCircle(
                    color = mapWarm,
                    radius = 7f,
                    center = stopScreen
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.2f,
                    center = stopScreen
                )
            }

            // 6. Rotas viárias reais de desvio para todos os participantes separados e ponto de reencontro
            val separatedParticipants = participants.filter { it.status == ParticipantStatus.SEPARATED }
            val convergenceTarget = meetingPointCoordinates ?: destinationCoordinates
            separatedParticipants.forEach { sep ->
                val realRoute = deviationRoutesByParticipant[sep.id]
                val deviationPath = if (realRoute != null && realRoute.size >= 2) {
                    Path().apply {
                        val p0 = toScreen(realRoute.first())
                        moveTo(p0.x, p0.y)
                        realRoute.drop(1).forEach { pt ->
                            val off = toScreen(pt)
                            lineTo(off.x, off.y)
                        }
                    }
                } else {
                    val sepScreen = toScreen(sep.location)
                    val targetScreen = toScreen(convergenceTarget)
                    Path().apply {
                        moveTo(sepScreen.x, sepScreen.y)
                        val ctrlX = (sepScreen.x + targetScreen.x) * 0.5f
                        val ctrlY = minOf(sepScreen.y, targetScreen.y) - 48f
                        quadraticTo(ctrlX, ctrlY, targetScreen.x, targetScreen.y)
                    }
                }
                if (realRoute != null && realRoute.size >= 2) {
                    drawPath(
                        path = deviationPath,
                        color = Color(0xFF1F1209).copy(alpha = 0.78f),
                        style = Stroke(width = 8.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                drawPath(
                    path = deviationPath,
                    color = mapWarm.copy(alpha = 0.92f),
                    style = Stroke(
                        width = if (realRoute != null && realRoute.size >= 2) 4.5f else 5.5f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 11f), 0f)
                    )
                )
            }

            // Marcadores discretos das opções alternativas de ponto de reencontro
            alternativeMeetingPoints
                .drop(1)
                .forEach { alt ->
                    val altScreen = toScreen(alt.coordinates)
                    drawCircle(
                        color = mapTeal.copy(alpha = 0.20f),
                        radius = 12f,
                        center = altScreen
                    )
                    drawCircle(
                        color = mapTeal.copy(alpha = 0.75f),
                        radius = 5.5f,
                        center = altScreen
                    )
                }

            if (meetingPointCoordinates != null) {
                val mpScreen = toScreen(meetingPointCoordinates)
                drawCircle(
                    color = mapTeal.copy(alpha = 0.25f),
                    radius = 22f,
                    center = mpScreen
                )
                drawCircle(
                    color = mapTeal,
                    radius = 9f,
                    center = mpScreen
                )
                drawCircle(
                    color = Color.White,
                    radius = 4f,
                    center = mpScreen
                )
            }

            // 7. Ponteiro / cone de direção (bearing) para veículos em movimento (60 FPS)
            participants.forEach { p ->
                val pose = smoothedPoses[p.id]
                val bearing = pose?.bearingDegrees ?: p.bearingDegrees
                val pLoc = pose?.location ?: p.location
                if (p.role != ParticipantRole.STATIONARY_HOST && bearing != null) {
                    val pScreen = toScreen(pLoc)
                    val azimuthRad = bearing.toDouble() * (PI / 180.0)
                    val dirX = sin(azimuthRad).toFloat()
                    val dirY = -cos(azimuthRad).toFloat()
                    val perpX = -dirY
                    val perpY = dirX
                    val tipX = pScreen.x + dirX * 28f * density
                    val tipY = pScreen.y + dirY * 28f * density
                    val baseLeftX = pScreen.x + dirX * 14f * density + perpX * 7.5f * density
                    val baseLeftY = pScreen.y + dirY * 14f * density + perpY * 7.5f * density
                    val baseRightX = pScreen.x + dirX * 14f * density - perpX * 7.5f * density
                    val baseRightY = pScreen.y + dirY * 14f * density - perpY * 7.5f * density
                    val coneColor = if (p.status == ParticipantStatus.SEPARATED) mapWarm else mapTeal
                    val conePath = Path().apply {
                        moveTo(tipX, tipY)
                        lineTo(baseLeftX, baseLeftY)
                        lineTo(baseRightX, baseRightY)
                        close()
                    }
                    drawPath(path = conePath, color = coneColor.copy(alpha = 0.65f))
                }
            }
        }

        // Rótulo da Parada Intermediária no mapa quando visível na área segura
        if (intermediateStopCoordinates != null && viewportSize.width > 0 && viewportSize.height > 0) {
            val stopOffset = projectToScreen(
                point = intermediateStopCoordinates,
                cameraLat = cameraLat,
                cameraLon = cameraLon,
                zoom = mapZoom,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density,
                verticalCenterRatio = centerRatio
            )
            val stopVisible = stopOffset.x in (8f * density)..(viewportSize.width - 8f * density) &&
                stopOffset.y in (96f * density)..(viewportSize.height - 120f * density)
            if (stopVisible) {
                val maxStopX = (viewportSize.width - 148f * density).coerceAtLeast(8f * density)
                val clampedStopX = (stopOffset.x - 14 * density).coerceIn(8f * density, maxStopX)
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = clampedStopX.roundToInt(),
                                y = (stopOffset.y - 32 * density).roundToInt()
                            )
                        }
                        .shadow(3.dp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface.copy(alpha = 0.94f))
                        .border(1.dp, colors.warmAccent, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Parada: ${(intermediateStopName ?: "Intermediária").substringBefore(",")}",
                        color = colors.warmAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Pino geográfico do Ponto de Reencontro quando visível na área segura
        if (meetingPointCoordinates != null && viewportSize.width > 0 && viewportSize.height > 0) {
            val mpOffset = projectToScreen(
                point = meetingPointCoordinates,
                cameraLat = cameraLat,
                cameraLon = cameraLon,
                zoom = mapZoom,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density,
                verticalCenterRatio = centerRatio
            )
            val mpVisible = mpOffset.x in (8f * density)..(viewportSize.width - 8f * density) &&
                mpOffset.y in (96f * density)..(viewportSize.height - 120f * density)
            if (mpVisible) {
                val maxMpX = (viewportSize.width - 156f * density).coerceAtLeast(8f * density)
                val clampedMpX = (mpOffset.x - 14 * density).coerceIn(8f * density, maxMpX)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.offset {
                        IntOffset(
                            x = clampedMpX.roundToInt(),
                            y = (mpOffset.y - 34 * density).roundToInt()
                        )
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 152.dp)
                            .shadow(3.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surface.copy(alpha = 0.95f))
                            .border(1.dp, colors.accent, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = selectedMeetingPointName ?: "Ponto de Reencontro",
                            color = colors.highlightText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Pino geográfico limpo do Destino Final (oculto se fora da área segura para não prender atrás da status bar)
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            val destScreen = projectToScreen(
                point = destinationCoordinates,
                cameraLat = cameraLat,
                cameraLon = cameraLon,
                zoom = mapZoom,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density,
                verticalCenterRatio = centerRatio
            )
            val isDestPinVisible = destScreen.x in (-24f * density)..(viewportSize.width + 24f * density) &&
                destScreen.y in (-24f * density)..(viewportSize.height + 24f * density)
            if (isDestPinVisible) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (destScreen.x - 13 * density).roundToInt(),
                                y = (destScreen.y - 13 * density).roundToInt()
                            )
                        }
                        .size(26.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(colors.accent)
                        .border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = "Destino",
                        tint = colors.onAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }

                val isDestLabelVisible = destScreen.x in (12f * density)..(viewportSize.width - 12f * density) &&
                    destScreen.y in (110f * density)..(viewportSize.height - 130f * density)
                if (isDestLabelVisible) {
                    val destLabelText = destinationName.ifBlank { "Destino" }
                    val maxLabelX = (viewportSize.width.toFloat() - 136f * density).coerceAtLeast(8f * density)
                    val clampedLabelX = (destScreen.x - 44f * density).coerceIn(8f * density, maxLabelX)
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = clampedLabelX.roundToInt(),
                                    y = (destScreen.y - 42f * density).roundToInt()
                                )
                            }
                            .widthIn(max = 128.dp)
                            .shadow(4.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surface.copy(alpha = 0.95f))
                            .border(1.dp, colors.borderStrong, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = destLabelText,
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Marcadores limpos dos veículos ancorados nas coordenadas suavizadas 60 FPS
            val baseOffsets = participants.map { participant ->
                val pLoc = smoothedPoses[participant.id]?.location ?: participant.location
                projectToScreen(
                    point = pLoc,
                    cameraLat = cameraLat,
                    cameraLon = cameraLon,
                    zoom = mapZoom,
                    viewportWidthPx = viewportSize.width.toFloat(),
                    viewportHeightPx = viewportSize.height.toFloat(),
                    density = density,
                    verticalCenterRatio = centerRatio
                )
            }
            val clusterThresholdPx = 32f * density
            val rightReservePx = if (showMapControls) 64f * density else 12f * density
            participants.forEachIndexed { index, p ->
                val pScreen = baseOffsets[index]
                var clusterRank = 0
                for (prevIdx in 0 until index) {
                    val prevOffset = baseOffsets[prevIdx]
                    if (hypot(pScreen.x - prevOffset.x, pScreen.y - prevOffset.y) < clusterThresholdPx) {
                        clusterRank++
                    }
                }
                val overlapOffsetX = if (clusterRank > 0) {
                    (if (clusterRank % 2 == 1) 1 else -1) * 16f * density
                } else {
                    0f
                }
                val overlapOffsetY = if (clusterRank > 0) {
                    clusterRank * 24f * density
                } else {
                    0f
                }

                val markerCenterX = pScreen.x + overlapOffsetX
                val markerCenterY = pScreen.y + overlapOffsetY
                val isSeparated = p.status == ParticipantStatus.SEPARATED
                val isFocused = focusedParticipantId == p.id
                val hasActiveQuickAlert = p.quickStatus != null && !p.quickStatus.isArrival
                val ringColor = when {
                    isSeparated -> colors.warmAccent
                    hasActiveQuickAlert -> Color(0xFFF59E0B)
                    else -> colors.accent
                }

                // Círculo do veículo cravado exatamente na coordenada geográfica
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (markerCenterX - 17 * density).roundToInt(),
                                y = (markerCenterY - 17 * density).roundToInt()
                            )
                        }
                        .size(34.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(colors.surface)
                        .border(2.2.dp, ringColor, CircleShape)
                        .clickable { onSelectParticipant(p.id) },
                    contentAlignment = Alignment.Center
                ) {
                    val avatarType = VehicleCatalog.detectAvatarType(p.vehicleLabel)
                    Icon(
                        imageVector = when (avatarType) {
                            TransportAvatarType.PERSON -> Icons.Default.Person
                            TransportAvatarType.MOTORCYCLE -> Icons.Default.TwoWheeler
                            TransportAvatarType.CAR -> Icons.Default.DirectionsCar
                        },
                        contentDescription = p.displayName,
                        tint = if (p.isCurrentUser) colors.accent else colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Badge do participante posicionado abaixo do ícone e protegido contra corte lateral/botões da direita
                val maxBadgeX = (viewportSize.width.toFloat() - rightReservePx - 122f * density).coerceAtLeast(8f * density)
                val badgeX = (markerCenterX - 52f * density).coerceIn(8f * density, maxBadgeX)
                val badgeY = (markerCenterY + 21f * density).coerceIn(80f * density, viewportSize.height - 96f * density)
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = badgeX.roundToInt(),
                                y = badgeY.roundToInt()
                            )
                        }
                        .widthIn(max = 128.dp)
                        .shadow(3.dp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface.copy(alpha = 0.94f))
                        .border(
                            if (isFocused) 1.5.dp else 1.dp,
                            if (isFocused) ringColor else colors.borderStrong,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectParticipant(p.id) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = p.displayName,
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (p.quickStatus != null) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = p.quickStatus.badgeText,
                                color = if (p.quickStatus.isArrival) colors.accent else Color(0xFFF59E0B),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                        if (isSeparated) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Afastado",
                                tint = colors.warmAccent,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showMapControls) {
            // Atribuição discreta de dados cartográficos, camada ativa e aviso/recarga quando offline
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, bottom = 166.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (mapStyle != MapBaseStyle.GRID_ONLY && !hasAnyRealTile) {
                    if (MapTileLoader.activeDownloads > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface.copy(alpha = 0.90f))
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Carregando mapa...",
                                color = colors.highlightText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (MapTileLoader.failedTileCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface.copy(alpha = 0.94f))
                                .border(1.dp, colors.warmAccent.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                                .clickable { MapTileLoader.retryFailedTiles() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Mapa offline • Tocar p/ recarregar",
                                color = colors.warmAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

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
                            text = "Seguindo seu veículo",
                            color = colors.highlightText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surface.copy(alpha = 0.80f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = when (mapStyle) {
                            MapBaseStyle.GRID_ONLY -> "Grade Offline"
                            MapBaseStyle.DETAILED_STREETS -> "${mapStyle.label} • © OpenStreetMap"
                            else -> "${mapStyle.label} • © Esri"
                        },
                        color = colors.textSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Controles flutuantes do mapa (Zoom +, Zoom -, Enquadrar Rota, Camadas, Meu GPS)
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
                MapControlIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Aproximar zoom",
                    tint = colors.textPrimary,
                    onClick = { mapZoom = (mapZoom + 0.8f).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM) }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapControlIconButton(
                    icon = Icons.Default.Remove,
                    contentDescription = "Afastar zoom",
                    tint = colors.textPrimary,
                    onClick = { mapZoom = (mapZoom - 0.8f).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM) }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapControlIconButton(
                    icon = Icons.Default.CenterFocusStrong,
                    contentDescription = "Enquadrar rota",
                    tint = colors.textPrimary,
                    onClick = { recenterToFullRoute() }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapControlIconButton(
                    icon = Icons.Default.Layers,
                    contentDescription = "Alternar camada do mapa (${mapStyle.label})",
                    tint = if (mapStyle != MapBaseStyle.GRID_ONLY) colors.accent else colors.textSecondary,
                    onClick = {
                        val styles = MapBaseStyle.entries
                        manualStyleOverride = styles[(mapStyle.ordinal + 1) % styles.size]
                        MapTileLoader.retryFailedTiles()
                    }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = colors.borderSubtle)
                MapControlIconButton(
                    icon = if (isFollowingSelf) Icons.Default.GpsFixed else Icons.Default.MyLocation,
                    contentDescription = if (isFollowingSelf) "Desativar modo seguir" else "Seguir minha localização",
                    tint = if (isFollowingSelf) colors.accent else colors.textPrimary,
                    onClick = {
                        val self = participants.firstOrNull { it.isCurrentUser }
                        if (isFollowingSelf) {
                            isFollowingSelf = false
                        } else if (self != null) {
                            isFollowingSelf = true
                            cameraLat = self.location.latitude
                            cameraLon = self.location.longitude
                            if (mapZoom < 15.0f) {
                                mapZoom = 15.2f
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun MapControlIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = LetsDriveThemeTokens.colors.textPrimary,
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
