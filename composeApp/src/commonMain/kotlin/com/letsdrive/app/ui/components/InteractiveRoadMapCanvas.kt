package com.letsdrive.app.ui.components

import androidx.compose.animation.core.*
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.data.location.GeoSpatialCalculator
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.Participant
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.ui.theme.*
import kotlin.math.*

private const val EARTH_CIRCUMFERENCE_METERS = 40_075_016.686
private const val MIN_MAP_ZOOM = 3.5f
private const val MAX_MAP_ZOOM = 18.0f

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
    density: Float
): Offset {
    val worldScale = 256.0 * density.toDouble() * 2.0.pow(zoom.toDouble())
    val camX = lonToMercatorX(cameraLon) * worldScale
    val camY = latToMercatorY(cameraLat) * worldScale
    val ptX = lonToMercatorX(point.longitude) * worldScale
    val ptY = latToMercatorY(point.latitude) * worldScale
    return Offset(
        x = (viewportWidthPx * 0.5 + (ptX - camX)).toFloat(),
        y = (viewportHeightPx * 0.39 + (ptY - camY)).toFloat()
    )
}

internal fun screenToLatLng(
    screenOffset: Offset,
    cameraLat: Double,
    cameraLon: Double,
    zoom: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    density: Float
): LatLng {
    val worldScale = 256.0 * density.toDouble() * 2.0.pow(zoom.toDouble())
    val camX = lonToMercatorX(cameraLon) * worldScale
    val camY = latToMercatorY(cameraLat) * worldScale
    val ptX = camX + (screenOffset.x - viewportWidthPx * 0.5)
    val ptY = camY + (screenOffset.y - viewportHeightPx * 0.39)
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
    interactiveGestures: Boolean = true,
    showMapControls: Boolean = true,
    onSelectParticipant: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    var cameraLat by remember { mutableStateOf((originCoordinates.latitude + destinationCoordinates.latitude) / 2.0) }
    var cameraLon by remember { mutableStateOf((originCoordinates.longitude + destinationCoordinates.longitude) / 2.0) }
    var mapZoom by remember { mutableStateOf(12.2f) }
    var hasInitializedCamera by remember { mutableStateOf(false) }
    var isFollowingSelf by remember { mutableStateOf(false) }
    var mapStyle by remember { mutableStateOf(MapBaseStyle.OSM_STREETS) }

    val tileRevision = MapTileLoader.revision
    val tileZ = mapZoom.roundToInt().coerceIn(3, 18)
    val tileBounds = remember(cameraLat, cameraLon, mapZoom, viewportSize, density, tileZ) {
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
            val minTy = floor(((camY - h * 0.39) / worldScale) * tilesPerAxis).toInt().coerceIn(0, tilesPerAxis - 1)
            val maxTy = floor(((camY + h * 0.61) / worldScale) * tilesPerAxis).toInt().coerceIn(0, tilesPerAxis - 1)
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
                        add(TileCoord(mapStyle, z, tx, ty))
                    }
                }
            }
            MapTileLoader.requestVisibleTiles(visibleCoords)
        }
    }

    val currentParticipants by rememberUpdatedState(participants)
    val currentOrigin by rememberUpdatedState(originCoordinates)
    val currentDest by rememberUpdatedState(destinationCoordinates)
    val currentStop by rememberUpdatedState(intermediateStopCoordinates)
    val currentGeometry by rememberUpdatedState(routeGeometry)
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
    LaunchedEffect(isFollowingSelf, selfParticipant?.location) {
        if (isFollowingSelf && selfParticipant != null) {
            cameraLat = selfParticipant.location.latitude
            cameraLon = selfParticipant.location.longitude
        }
    }

    val infiniteTransition = rememberInfiniteTransition()
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 10f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        )
    )

    val effectiveRoute = remember(routeGeometry, originCoordinates, destinationCoordinates) {
        if (routeGeometry.size >= 2) routeGeometry else listOf(originCoordinates, destinationCoordinates)
    }

    val leaderLocation = remember(participants, originCoordinates) {
        participants.firstOrNull { it.isCurrentUser && it.role != ParticipantRole.STATIONARY_HOST }?.location
            ?: participants.firstOrNull { it.role != ParticipantRole.STATIONARY_HOST }?.location
            ?: originCoordinates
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

    val isLightBaseMap = mapStyle == MapBaseStyle.OSM_STREETS || mapStyle == MapBaseStyle.HIGHWAY_STREETS
    val canvasBackground = if (isLightBaseMap) Color(0xFFE9E5DF) else Color(0xFF040D1A)
    var hasAnyRealTile by remember { mutableStateOf(false) }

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
                                            density = density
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
                                            density = density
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
                density = density
            )

            val worldScale = 256.0 * density.toDouble() * 2.0.pow(mapZoom.toDouble())
            val centerWorldX = lonToMercatorX(cameraLon) * worldScale
            val centerWorldY = latToMercatorY(cameraLat) * worldScale

            // 1. Tiles cartográficos reais (OpenStreetMap / Esri World Street / Esri Dark Gray)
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
                    for (tx in minTx..maxTx) {
                        for (ty in minTy..maxTy) {
                            val resolved = MapTileLoader.getCachedOrParent(TileCoord(mapStyle, z, tx, ty))
                                ?: continue
                            drawnAnyTile = true
                            val leftPx = (w * 0.5 + ((tx.toDouble() / tilesPerAxis) * worldScale - centerWorldX))
                            val rightPx = (w * 0.5 + (((tx + 1).toDouble() / tilesPerAxis) * worldScale - centerWorldX))
                            val topPx = (h * 0.39 + ((ty.toDouble() / tilesPerAxis) * worldScale - centerWorldY))
                            val bottomPx = (h * 0.39 + (((ty + 1).toDouble() / tilesPerAxis) * worldScale - centerWorldY))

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
            }
            if (hasAnyRealTile != drawnAnyTile) {
                hasAnyRealTile = drawnAnyTile
            }

            // 2. Fallback em grade/linha costeira APENAS quando sem tiles carregados ou no modo Grade Offline
            if (!drawnAnyTile || mapStyle == MapBaseStyle.GRID_ONLY) {
                if (isLightBaseMap && mapStyle != MapBaseStyle.GRID_ONLY) {
                    drawRect(color = Color(0xFF040D1A))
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
                        color = Color(0xFF1E3A5F).copy(alpha = 0.22f),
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
                        color = Color(0xFF1E3A5F).copy(alpha = 0.22f),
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
                    drawPath(path = oceanPath, color = Color(0xFF031930))

                    val shoreGlowPath = Path().apply {
                        val first = toScreen(coastlineCoords.first())
                        moveTo(first.x, first.y)
                        coastlineCoords.drop(1).forEach { pt ->
                            val off = toScreen(pt)
                            lineTo(off.x, off.y)
                        }
                    }
                    drawPath(
                        path = shoreGlowPath,
                        color = Color(0xFFF59E0B).copy(alpha = 0.22f),
                        style = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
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
                        color = Color(0xFF38BDF8).copy(alpha = 0.22f),
                        style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // 4. Raio geodésico máximo de separação (ST_DWithin) projetado em escala métrica real
            val leaderScreen = toScreen(leaderLocation)
            val mpp = metersPerPixelAtLat(leaderLocation.latitude, mapZoom, density)
            val radiusPx = ((maxSeparationDistanceKm * 1000.0) / mpp).toFloat().coerceIn(24f, w * 4f)
            val radiusCircleColor = if (isLightBaseMap && drawnAnyTile) Color(0xFF0A8F76) else FigmaTealPrimary
            drawCircle(
                color = radiusCircleColor.copy(alpha = if (isLightBaseMap && drawnAnyTile) 0.08f else 0.04f),
                radius = radiusPx,
                center = leaderScreen
            )
            drawCircle(
                color = radiusCircleColor.copy(alpha = if (isLightBaseMap && drawnAnyTile) 0.50f else 0.26f),
                radius = radiusPx,
                center = leaderScreen,
                style = Stroke(
                    width = 2.0f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f), 0f)
                )
            )

            // 5. Polilinha da Rota Viária Real (OSRM / GeoJSON) com contorno escuro para contraste no mapa claro e escuro
            val routePath = Path().apply {
                val firstPt = toScreen(effectiveRoute.first())
                moveTo(firstPt.x, firstPt.y)
                effectiveRoute.drop(1).forEach { pt ->
                    val off = toScreen(pt)
                    lineTo(off.x, off.y)
                }
            }
            drawPath(
                path = routePath,
                color = FigmaNeonCyan.copy(alpha = 0.16f),
                style = Stroke(width = glowPulse, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = routePath,
                color = Color(0xFF06152D).copy(alpha = 0.85f),
                style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = routePath,
                color = FigmaNeonCyan,
                style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Ponto discreto de Origem na rota
            val originScreen = toScreen(originCoordinates)
            drawCircle(
                color = FigmaTealPrimary,
                radius = 7f,
                center = originScreen
            )
            drawCircle(
                color = Color.White,
                radius = 3.5f,
                center = originScreen
            )

            // Marcador da Parada Intermediária na rota quando configurada
            if (intermediateStopCoordinates != null) {
                val stopScreen = toScreen(intermediateStopCoordinates)
                drawCircle(
                    color = FigmaOrangeLogo.copy(alpha = 0.30f),
                    radius = 16f,
                    center = stopScreen
                )
                drawCircle(
                    color = FigmaOrangeLogo,
                    radius = 7.5f,
                    center = stopScreen
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.5f,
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
                    color = FigmaOrangeLogo.copy(alpha = 0.92f),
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
                        color = FigmaTealPrimary.copy(alpha = 0.20f),
                        radius = 12f,
                        center = altScreen
                    )
                    drawCircle(
                        color = FigmaTealPrimary.copy(alpha = 0.75f),
                        radius = 5.5f,
                        center = altScreen
                    )
                }

            if (meetingPointCoordinates != null) {
                val mpScreen = toScreen(meetingPointCoordinates)
                drawCircle(
                    color = FigmaTealPrimary.copy(alpha = 0.25f),
                    radius = 22f,
                    center = mpScreen
                )
                drawCircle(
                    color = FigmaTealPrimary,
                    radius = 9f,
                    center = mpScreen
                )
                drawCircle(
                    color = Color.White,
                    radius = 4f,
                    center = mpScreen
                )
            }

            // 7. Ponteiro / cone de direção (bearing) para veículos em movimento
            participants.forEach { p ->
                val bearing = p.bearingDegrees
                if (p.role != ParticipantRole.STATIONARY_HOST && bearing != null) {
                    val pScreen = toScreen(p.location)
                    val azimuthRad = bearing.toDouble() * (PI / 180.0)
                    val dirX = sin(azimuthRad).toFloat()
                    val dirY = -cos(azimuthRad).toFloat()
                    val perpX = -dirY
                    val perpY = dirX
                    val tipX = pScreen.x + dirX * 30f * density
                    val tipY = pScreen.y + dirY * 30f * density
                    val baseLeftX = pScreen.x + dirX * 14f * density + perpX * 8f * density
                    val baseLeftY = pScreen.y + dirY * 14f * density + perpY * 8f * density
                    val baseRightX = pScreen.x + dirX * 14f * density - perpX * 8f * density
                    val baseRightY = pScreen.y + dirY * 14f * density - perpY * 8f * density
                    val coneColor = if (p.status == ParticipantStatus.SEPARATED) FigmaOrangeLogo else FigmaNeonCyan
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

        // Rótulo da Parada Intermediária no mapa quando configurada
        if (intermediateStopCoordinates != null && viewportSize.width > 0) {
            val stopOffset = projectToScreen(
                point = intermediateStopCoordinates,
                cameraLat = cameraLat,
                cameraLon = cameraLon,
                zoom = mapZoom,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density
            )
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (stopOffset.x - 14 * density).roundToInt(),
                            y = (stopOffset.y - 32 * density).roundToInt()
                        )
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1F1209).copy(alpha = 0.92f))
                    .border(1.dp, FigmaOrangeLogo, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "Parada: ${(intermediateStopName ?: "Intermediária").substringBefore(",")}",
                    color = FigmaOrangeLogo,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Pino geográfico do Ponto de Reencontro quando sugerido/confirmado
        if (meetingPointCoordinates != null && viewportSize.width > 0) {
            val mpOffset = projectToScreen(
                point = meetingPointCoordinates,
                cameraLat = cameraLat,
                cameraLon = cameraLon,
                zoom = mapZoom,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.offset {
                    IntOffset(
                        x = (mpOffset.x - 14 * density).roundToInt(),
                        y = (mpOffset.y - 34 * density).roundToInt()
                    )
                }
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF062620).copy(alpha = 0.94f))
                        .border(1.dp, FigmaTealPrimary, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = selectedMeetingPointName ?: "Ponto de Reencontro",
                        color = FigmaTealPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Pino geográfico do Destino Final
        if (viewportSize.width > 0 && viewportSize.height > 0) {
            val destScreen = projectToScreen(
                point = destinationCoordinates,
                cameraLat = cameraLat,
                cameraLon = cameraLon,
                zoom = mapZoom,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                density = density
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.offset {
                    IntOffset(
                        x = (destScreen.x - 17 * density).roundToInt(),
                        y = (destScreen.y - 17 * density).roundToInt()
                    )
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(FigmaNeonCyan.copy(alpha = 0.25f))
                        .border(2.dp, FigmaNeonCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Destino",
                        tint = FigmaNeonCyan,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF06152D).copy(alpha = 0.92f))
                        .border(1.dp, FigmaNeonCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = destinationName.ifBlank { "Destino" },
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Marcadores dos participantes ancorados nas coordenadas LatLng reais
            val baseOffsets = participants.map { participant ->
                projectToScreen(
                    point = participant.location,
                    cameraLat = cameraLat,
                    cameraLon = cameraLon,
                    zoom = mapZoom,
                    viewportWidthPx = viewportSize.width.toFloat(),
                    viewportHeightPx = viewportSize.height.toFloat(),
                    density = density
                )
            }
            val clusterThresholdPx = 32f * density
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

                val isSeparated = p.status == ParticipantStatus.SEPARATED
                val isFocused = focusedParticipantId == p.id
                val hasActiveQuickAlert = p.quickStatus != null && !p.quickStatus.isArrival
                val ringColor = when {
                    p.hasArrivedAtDestination -> FigmaMintLogo
                    isSeparated -> FigmaOrangeLogo
                    hasActiveQuickAlert -> Color(0xFFFBBF24)
                    p.role == ParticipantRole.STATIONARY_HOST -> Color(0xFF8B5CF6)
                    else -> FigmaNeonCyan
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (pScreen.x - 18 * density + overlapOffsetX).roundToInt(),
                                y = (pScreen.y - 18 * density + overlapOffsetY).roundToInt()
                            )
                        }
                        .clickable { onSelectParticipant(p.id) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF06152D))
                            .border(2.2.dp, ringColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                p.role == ParticipantRole.STATIONARY_HOST -> Icons.Default.Home
                                p.bearingDegrees != null -> Icons.Default.Navigation
                                else -> Icons.Default.DirectionsCar
                            },
                            contentDescription = p.displayName,
                            tint = Color.White,
                            modifier = if (p.role != ParticipantRole.STATIONARY_HOST && p.bearingDegrees != null) {
                                Modifier.size(18.dp).rotate(p.bearingDegrees)
                            } else {
                                Modifier.size(19.dp)
                            }
                        )
                    }

                    Spacer(Modifier.width(4.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF06152D).copy(alpha = 0.92f))
                            .border(
                                if (isFocused) 1.5.dp else 1.dp,
                                ringColor.copy(alpha = if (isFocused) 1f else 0.8f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = p.displayName,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (p.quickStatus != null) {
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = p.quickStatus.badgeText,
                                    color = if (p.quickStatus.isArrival) FigmaMintLogo else Color(0xFFFBBF24),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            if (isSeparated) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Afastado",
                                    tint = FigmaOrangeLogo,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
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
                                .background(FigmaDarkBg.copy(alpha = 0.84f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Carregando mapa...",
                                color = FigmaNeonCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (MapTileLoader.failedTileCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1F1209).copy(alpha = 0.92f))
                                .border(1.dp, FigmaOrangeLogo.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                                .clickable { MapTileLoader.retryFailedTiles() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Mapa offline • Tocar p/ recarregar",
                                color = FigmaOrangeLogo,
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
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF062620).copy(alpha = 0.92f))
                            .border(1.dp, FigmaNeonCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                            .clickable { isFollowingSelf = false }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GpsFixed,
                            contentDescription = null,
                            tint = FigmaNeonCyan,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Seguindo seu veículo",
                            color = FigmaNeonCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(FigmaDarkBg.copy(alpha = 0.72f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (mapStyle == MapBaseStyle.GRID_ONLY) {
                            "Grade Offline"
                        } else {
                            "${mapStyle.label} • © OpenStreetMap"
                        },
                        color = Color.White.copy(alpha = 0.78f),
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
                    .clip(RoundedCornerShape(14.dp))
                    .background(FigmaDarkBg.copy(alpha = 0.88f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MapControlIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Aproximar zoom",
                    onClick = { mapZoom = (mapZoom + 0.8f).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM) }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = Color.White.copy(alpha = 0.12f))
                MapControlIconButton(
                    icon = Icons.Default.Remove,
                    contentDescription = "Afastar zoom",
                    onClick = { mapZoom = (mapZoom - 0.8f).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM) }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = Color.White.copy(alpha = 0.12f))
                MapControlIconButton(
                    icon = Icons.Default.CenterFocusStrong,
                    contentDescription = "Enquadrar rota",
                    onClick = { recenterToFullRoute() }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = Color.White.copy(alpha = 0.12f))
                MapControlIconButton(
                    icon = Icons.Default.Layers,
                    contentDescription = "Alternar camada do mapa (${mapStyle.label})",
                    tint = if (mapStyle != MapBaseStyle.GRID_ONLY) FigmaTealPrimary else Color.White,
                    onClick = {
                        val styles = MapBaseStyle.entries
                        mapStyle = styles[(mapStyle.ordinal + 1) % styles.size]
                        MapTileLoader.retryFailedTiles()
                    }
                )
                HorizontalDivider(modifier = Modifier.width(24.dp), color = Color.White.copy(alpha = 0.12f))
                MapControlIconButton(
                    icon = if (isFollowingSelf) Icons.Default.GpsFixed else Icons.Default.MyLocation,
                    contentDescription = if (isFollowingSelf) "Desativar modo seguir" else "Seguir minha localização",
                    tint = if (isFollowingSelf) FigmaTealPrimary else FigmaNeonCyan,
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
    tint: Color = Color.White,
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
