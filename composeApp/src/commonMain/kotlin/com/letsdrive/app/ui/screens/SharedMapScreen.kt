package com.letsdrive.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.data.location.GpsSignalStatus
import com.letsdrive.app.data.location.LiveNavigationGuidance
import com.letsdrive.app.data.location.ManeuverDirection
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.model.ConvoyQuickStatus
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.SeparationReason
import com.letsdrive.app.model.TransportAvatarType
import com.letsdrive.app.model.Trip
import com.letsdrive.app.model.VehicleCatalog
import com.letsdrive.app.state.AppScreen
import com.letsdrive.app.ui.components.InteractiveRoadMapCanvas
import com.letsdrive.app.ui.theme.*

/**
 * Formata o nome exibido na lista de participantes de forma natural (ex: "Você (Anderson)" -> "Anderson (Você)").
 */
internal fun formatCleanParticipantTitle(displayName: String, isSelf: Boolean): String {
    val cleanName = displayName
        .removePrefix("Você (")
        .removeSuffix(")")
        .trim()
    return when {
        cleanName.isBlank() -> if (isSelf) "Você" else "Participante"
        isSelf && cleanName.equals("Você", ignoreCase = true) -> "Você"
        isSelf -> "$cleanName (Você)"
        else -> cleanName
    }
}

/**
 * Mapa em Tempo Real no padrão Uber/Waze/Google Maps:
 * topo mínimo, no máximo 1 pill contextual e bottom sheet enxuta em 2 estágios.
 */
@Composable
fun SharedMapScreen(
    trip: Trip,
    isSharingLocation: Boolean,
    isSimulatingSeparation: Boolean,
    isDemoModeEnabled: Boolean = false,
    focusedParticipantId: String?,
    focusRequestRevision: Int = 0,
    confirmedMeetingPointName: String? = null,
    isHardwareGpsActive: Boolean = false,
    gpsStatus: GpsSignalStatus = GpsSignalStatus.SEARCHING_SATELLITES,
    isCurrentUserHost: Boolean = true,
    isLoadingMeetingPoints: Boolean = false,
    isPickingMeetingPointOnMap: Boolean = false,
    onFocusParticipant: (String) -> Unit,
    onToggleSimulateSeparation: () -> Unit,
    onToggleSharingLocation: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit = {},
    onRequestMeetingPoints: () -> Unit = {},
    onStartPickingMeetingPointOnMap: () -> Unit = {},
    onCancelPickingMeetingPointOnMap: () -> Unit = {},
    onPickMeetingPointOnMap: (LatLng) -> Unit = {},
    onConfirmMeetingPointOption: (MeetingPointSuggestion) -> Unit = {},
    onConfirmMeetingPoint: (String) -> Unit = {},
    onClearMeetingPoint: () -> Unit = {},
    isNavigating: Boolean = false,
    isRecalculatingNavigation: Boolean = false,
    liveGuidance: LiveNavigationGuidance? = null,
    isVoiceGuidanceEnabled: Boolean = true,
    onToggleVoiceGuidance: (Boolean) -> Unit = {},
    onSdkGuidanceUpdated: ((LiveNavigationGuidance) -> Unit)? = null,
    onStartNavigation: (LatLng?, String?) -> Unit = { _, _ -> },
    onStopNavigation: () -> Unit = {},
    onSendQuickStatus: (ConvoyQuickStatus) -> Unit = {},
    onCompleteTrip: () -> Unit = {},
    onCancelTrip: () -> Unit = {},
    onShareInvite: () -> Unit = {},
    onNavigateMenu: (AppScreen) -> Unit
) {
    var isSheetExpanded by remember { mutableStateOf(false) }
    var showQuickSignalBar by remember { mutableStateOf(false) }
    var showMeetingPointModal by remember { mutableStateOf(false) }
    var selectedMeetingPointIdInModal by remember { mutableStateOf<String?>(null) }
    val colors = LetsDriveThemeTokens.colors

    LaunchedEffect(trip.suggestedMeetingPoints) {
        val currentId = selectedMeetingPointIdInModal
        if (currentId == null || trip.suggestedMeetingPoints.none { it.id == currentId }) {
            selectedMeetingPointIdInModal = trip.suggestedMeetingPoints.firstOrNull()?.id
        }
    }

    val confirmedMpOnMap = if (confirmedMeetingPointName != null) {
        trip.suggestedMeetingPoints.firstOrNull { it.isConfirmedByUser }
            ?: trip.suggestedMeetingPoints.firstOrNull()
    } else {
        null
    }
    val modalPreviewMp = if (showMeetingPointModal) {
        trip.suggestedMeetingPoints.firstOrNull { it.id == selectedMeetingPointIdInModal }
            ?: trip.suggestedMeetingPoints.firstOrNull()
    } else {
        null
    }
    val mapActiveMp = confirmedMpOnMap ?: modalPreviewMp

    Box(modifier = Modifier.fillMaxSize()) {
        InteractiveRoadMapCanvas(
            participants = trip.participants,
            isSimulatingSeparation = isSimulatingSeparation,
            focusedParticipantId = focusedParticipantId,
            focusRequestRevision = focusRequestRevision,
            selectedMeetingPointName = (confirmedMeetingPointName ?: modalPreviewMp?.name)
                ?.let { RouteSearchService.sanitizeMeetingPointTitle(it) },
            destinationName = trip.destinationName.substringBefore(",").trim().ifBlank { "Destino" },
            originCoordinates = trip.originCoordinates,
            destinationCoordinates = trip.destinationCoordinates,
            intermediateStopName = trip.intermediateStopAddress,
            intermediateStopCoordinates = trip.intermediateStopCoordinates,
            routeGeometry = trip.routeGeometry,
            maxSeparationDistanceKm = trip.maxSeparationDistanceKm,
            meetingPointCoordinates = mapActiveMp?.coordinates,
            deviationRoutesByParticipant = trip.deviationRoutesByParticipant,
            alternativeMeetingPoints = if (showMeetingPointModal) {
                trip.suggestedMeetingPoints.map {
                    it.copy(
                        name = RouteSearchService.sanitizeMeetingPointTitle(it.name),
                        address = RouteSearchService.sanitizeUserFacingAddress(it.address, "Ao longo da rota")
                    )
                }
            } else {
                emptyList()
            },
            isPickingLocationOnMap = isPickingMeetingPointOnMap,
            onMapLocationPicked = { pickedCoords ->
                onPickMeetingPointOnMap(pickedCoords)
                selectedMeetingPointIdInModal = "mp-custom"
                showMeetingPointModal = true
            },
            isNavigating = isNavigating,
            navigationPolyline = liveGuidance?.activePolyline ?: emptyList(),
            nextManeuverPoint = liveGuidance?.currentStep?.maneuverLocation,
            showMapControls = !isSheetExpanded && !isPickingMeetingPointOnMap,
            isVoiceGuidanceEnabled = isVoiceGuidanceEnabled,
            onSdkGuidanceUpdated = onSdkGuidanceUpdated,
            onSelectParticipant = { id ->
                onFocusParticipant(id)
                isSheetExpanded = true
            },
            modifier = Modifier.fillMaxSize()
        )

        // Barra superior minimalista no padrão Uber / Waze / Google Maps
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (isNavigating && liveGuidance != null) {
                InAppTurnByTurnBanner(
                    guidance = liveGuidance,
                    isRecalculating = isRecalculatingNavigation,
                    isVoiceEnabled = isVoiceGuidanceEnabled,
                    onToggleVoice = { onToggleVoiceGuidance(!isVoiceGuidanceEnabled) }
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .shadow(4.dp, CircleShape)
                                .clip(CircleShape)
                                .background(colors.surface.copy(alpha = 0.95f))
                                .border(1.dp, colors.borderSubtle, CircleShape)
                                .clickable { onNavigateMenu(AppScreen.HOME) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Voltar ao Início",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Pill única de sala + compartilhar integrado
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .height(40.dp)
                                .shadow(4.dp, RoundedCornerShape(20.dp))
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.surface.copy(alpha = 0.95f))
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(20.dp))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .clickable { onNavigateMenu(AppScreen.ROOM_CREATED) }
                                    .padding(start = 12.dp, end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isSharingLocation) colors.accent else colors.warmAccent)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = trip.inviteCode,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(colors.borderSubtle)
                            )
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clickable { onShareInvite() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Compartilhar convite",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .shadow(4.dp, CircleShape)
                                .clip(CircleShape)
                                .background(
                                    if (confirmedMeetingPointName != null) colors.accentSoft else colors.surface.copy(alpha = 0.95f)
                                )
                                .border(
                                    1.dp,
                                    if (confirmedMeetingPointName != null) colors.accent else colors.borderSubtle,
                                    CircleShape
                                )
                                .clickable {
                                    onRequestMeetingPoints()
                                    showMeetingPointModal = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.WhereToVote,
                                contentDescription = "Ponto de Reencontro",
                                tint = if (confirmedMeetingPointName != null) colors.highlightText else colors.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        if (isDemoModeEnabled || isSimulatingSeparation) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .shadow(4.dp, CircleShape)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSimulatingSeparation) colors.warmAccent.copy(alpha = 0.22f)
                                        else colors.surface.copy(alpha = 0.95f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSimulatingSeparation) colors.warmAccent else colors.borderSubtle,
                                        CircleShape
                                    )
                                    .clickable { onToggleSimulateSeparation() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Radar,
                                    contentDescription = if (isSimulatingSeparation) "Desativar simulação de desvio" else "Simular desvio",
                                    tint = if (isSimulatingSeparation) colors.warmAccent else colors.textPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }

            // No máximo UMA pill slim contextual abaixo do topo (prioridade estrita, nunca empilhada)
            val allArrivedAtDestination = trip.movingParticipantsCount > 0 &&
                trip.arrivedAtDestinationCount >= trip.movingParticipantsCount
            val alerts = trip.separationAlerts.ifEmpty { listOfNotNull(trip.activeSeparationAlert) }
            val latestGroupSignal = trip.activeConvoySignals.firstOrNull { !it.isFromCurrentUser }
                ?: trip.activeConvoySignals.firstOrNull()
            val hasGpsIssue = gpsStatus == GpsSignalStatus.PERMISSION_DENIED ||
                gpsStatus == GpsSignalStatus.PROVIDER_DISABLED

            val showContextualPill = isPickingMeetingPointOnMap ||
                hasGpsIssue ||
                allArrivedAtDestination ||
                confirmedMeetingPointName != null ||
                alerts.isNotEmpty() ||
                latestGroupSignal != null

            AnimatedVisibility(visible = showContextualPill) {
                when {
                    isPickingMeetingPointOnMap -> {
                        MapTopStatusPill(
                            icon = Icons.Default.TouchApp,
                            iconTint = colors.accent,
                            borderColor = colors.accent,
                            text = "Toque no mapa para escolher o ponto",
                            actionLabel = "Cancelar",
                            actionBg = colors.warmAccent.copy(alpha = 0.16f),
                            actionTextColor = colors.warmAccent,
                            onPillClick = {},
                            onActionClick = onCancelPickingMeetingPointOnMap
                        )
                    }

                    hasGpsIssue -> {
                        val isDenied = gpsStatus == GpsSignalStatus.PERMISSION_DENIED
                        MapTopStatusPill(
                            icon = Icons.Default.LocationOff,
                            iconTint = colors.danger,
                            borderColor = colors.danger.copy(alpha = 0.8f),
                            text = if (isDenied) "Localização desativada" else "Ative o GPS no aparelho",
                            actionLabel = if (isDenied) "Ativar" else null,
                            actionBg = colors.danger.copy(alpha = 0.16f),
                            actionTextColor = colors.danger,
                            onPillClick = { if (isDenied) onRequestLocationPermission() },
                            onActionClick = { if (isDenied) onRequestLocationPermission() }
                        )
                    }

                    allArrivedAtDestination -> {
                        MapTopStatusPill(
                            icon = Icons.Default.CheckCircle,
                            iconTint = colors.accent,
                            borderColor = colors.accent,
                            text = "Comboio chegou ao destino",
                            actionLabel = "Concluir",
                            actionBg = colors.accent,
                            actionTextColor = colors.onAccent,
                            onPillClick = onCompleteTrip,
                            onActionClick = onCompleteTrip
                        )
                    }

                    confirmedMeetingPointName != null -> {
                        val cleanMpName = RouteSearchService.sanitizeMeetingPointTitle(confirmedMeetingPointName)
                        MapTopStatusPill(
                            icon = Icons.Default.WhereToVote,
                            iconTint = colors.accent,
                            borderColor = colors.accent,
                            text = "Reencontro: $cleanMpName",
                            actionLabel = if (confirmedMpOnMap != null) "Guiar" else null,
                            actionBg = colors.accentSoft,
                            actionTextColor = colors.highlightText,
                            onPillClick = {
                                onRequestMeetingPoints()
                                showMeetingPointModal = true
                            },
                            onActionClick = {
                                if (confirmedMpOnMap != null) {
                                    onStartNavigation(confirmedMpOnMap.coordinates, confirmedMpOnMap.name)
                                }
                            }
                        )
                    }

                    alerts.isNotEmpty() -> {
                        val alert = alerts.first()
                        val shortPeer = formatCleanParticipantTitle(alert.separatedParticipantName, false)
                            .substringBefore(" ")
                        val alertText = when {
                            alerts.size > 1 -> "${alerts.size} participantes afastados"
                            alert.reasonType == SeparationReason.OFF_PLANNED_ROUTE -> "$shortPeer fora da rota"
                            else -> "$shortPeer a ${alert.currentDistanceKm} km"
                        }
                        MapTopStatusPill(
                            icon = Icons.Default.NotificationsActive,
                            iconTint = colors.warmAccent,
                            borderColor = colors.warmAccent.copy(alpha = 0.85f),
                            text = alertText,
                            actionLabel = "Reagrupar",
                            actionBg = colors.accent,
                            actionTextColor = colors.onAccent,
                            onPillClick = {
                                onRequestMeetingPoints()
                                showMeetingPointModal = true
                            },
                            onActionClick = {
                                onRequestMeetingPoints()
                                showMeetingPointModal = true
                            }
                        )
                    }

                    latestGroupSignal != null -> {
                        val isArrival = latestGroupSignal.status.isArrival
                        val signalAccent = if (isArrival) colors.accent else Color(0xFFF59E0B)
                        val sender = formatCleanParticipantTitle(latestGroupSignal.participantName, latestGroupSignal.isFromCurrentUser)
                        MapTopStatusPill(
                            icon = if (isArrival) Icons.Default.Flag else Icons.Default.Campaign,
                            iconTint = signalAccent,
                            borderColor = signalAccent.copy(alpha = 0.8f),
                            text = "$sender • ${latestGroupSignal.status.badgeText}",
                            actionLabel = "Ver",
                            actionBg = signalAccent.copy(alpha = 0.16f),
                            actionTextColor = signalAccent,
                            onPillClick = { onFocusParticipant(latestGroupSignal.participantId) },
                            onActionClick = { onFocusParticipant(latestGroupSignal.participantId) }
                        )
                    }
                }
            }
        }

        // Bottom Sheet em 2 estágios (padrão Uber / Google Maps): enxuta quando recolhida, clara quando expandida
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(colors.surface)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .navigationBarsPadding()
                .then(
                    if (isSheetExpanded) {
                        Modifier.heightIn(min = 240.dp, max = 400.dp)
                    } else {
                        Modifier.wrapContentHeight()
                    }
                )
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isSheetExpanded = !isSheetExpanded },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.borderStrong)
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val selfParticipant = trip.participants.firstOrNull { it.isCurrentUser }
                    val destShort = trip.destinationName.substringBefore(",").trim().ifBlank { "Destino" }
                    val chevron = if (isSheetExpanded) "▾" else "▴"

                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        if (isNavigating && liveGuidance != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (liveGuidance.hasArrived) "Chegou" else "${liveGuidance.remainingEtaMinutes} min",
                                    color = colors.highlightText,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "  •  ${liveGuidance.remainingDistanceKm} km",
                                    color = colors.textSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "$destShort • ${trip.participants.size} no grupo $chevron",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = destShort,
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaParts = buildList {
                                if (selfParticipant != null && selfParticipant.role != ParticipantRole.STATIONARY_HOST) {
                                    if (selfParticipant.etaMinutes > 0) add("${selfParticipant.etaMinutes} min")
                                    if (selfParticipant.distanceToDestinationKm > 0.0) add("${selfParticipant.distanceToDestinationKm} km")
                                }
                                add("${trip.participants.size} no grupo")
                            }
                            Text(
                                text = metaParts.joinToString(" • ") + " $chevron",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val isSpectatorMode = selfParticipant?.role == ParticipantRole.STATIONARY_HOST
                    val ownQuickSignal = selfParticipant?.quickStatus?.takeIf { it != ConvoyQuickStatus.ON_THE_WAY }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isSpectatorMode) {
                            val hasOwnSignal = ownQuickSignal != null
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (showQuickSignalBar || hasOwnSignal) {
                                            Color(0xFFF59E0B).copy(alpha = 0.16f)
                                        } else {
                                            colors.surfaceElevated
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (hasOwnSignal) Color(0xFFF59E0B).copy(alpha = 0.7f) else colors.borderSubtle,
                                        CircleShape
                                    )
                                    .clickable { showQuickSignalBar = !showQuickSignalBar },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = "Avisar grupo",
                                    tint = if (hasOwnSignal || showQuickSignalBar) Color(0xFFF59E0B) else colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (isSpectatorMode) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(19.dp))
                                    .background(colors.accentSoft)
                                    .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(19.dp))
                                    .padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Acompanhando",
                                    color = colors.highlightText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (!isNavigating) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(19.dp))
                                    .background(colors.accent)
                                    .clickable { onStartNavigation(null, null) }
                                    .padding(horizontal = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = "Iniciar navegação",
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Ir",
                                    color = colors.onAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(19.dp))
                                    .background(colors.danger.copy(alpha = 0.14f))
                                    .border(1.dp, colors.danger.copy(alpha = 0.55f), RoundedCornerShape(19.dp))
                                    .clickable { onStopNavigation() }
                                    .padding(horizontal = 13.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Encerrar navegação",
                                    tint = colors.danger,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Sair",
                                    color = colors.danger,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showQuickSignalBar) {
                val quickOptions = listOf(
                    ConvoyQuickStatus.FUEL_STOP,
                    ConvoyQuickStatus.TRAFFIC_SLOW,
                    ConvoyQuickStatus.NEED_STOP,
                    ConvoyQuickStatus.WAITING_AT_POINT,
                    ConvoyQuickStatus.ON_THE_WAY
                )
                val activeOwnStatus = trip.participants.firstOrNull { it.isCurrentUser }?.quickStatus
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickOptions.forEach { option ->
                        val isSelected = activeOwnStatus == option
                        val chipColor = when {
                            option == ConvoyQuickStatus.ON_THE_WAY -> colors.accent
                            option.isArrival -> colors.accent
                            else -> Color(0xFFF59E0B)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) chipColor.copy(alpha = 0.20f) else colors.surfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) chipColor else colors.borderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    onSendQuickStatus(option)
                                    showQuickSignalBar = false
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = option.shortActionLabel,
                                color = if (isSelected) chipColor else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (isSheetExpanded) {
                Spacer(Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    trip.participants.forEach { p ->
                        val isSep = p.status == ParticipantStatus.SEPARATED
                        val isFocused = focusedParticipantId == p.id
                        val isStale = p.lastUpdatedSecondsAgo > 30 &&
                            p.role != ParticipantRole.STATIONARY_HOST
                        val shortVehicle = if (p.role == ParticipantRole.STATIONARY_HOST) {
                            "Acompanhante"
                        } else {
                            p.vehicleLabel.substringBefore("•").trim().ifBlank { "No grupo" }
                        }
                        val subStatus = when {
                            p.role == ParticipantRole.STATIONARY_HOST -> "Acompanhando ao vivo"
                            isStale -> "Sem sinal há ${(p.lastUpdatedSecondsAgo / 60).coerceAtLeast(1)} min"
                            p.quickStatus != null && p.quickStatus != ConvoyQuickStatus.ON_THE_WAY -> p.quickStatus.badgeText
                            isSep -> "A ${p.distanceFromLeaderKm} km do grupo"
                            p.hasArrivedAtDestination -> "Chegou ao destino"
                            p.hasArrivedAtMeetingPoint -> "No ponto de reencontro"
                            else -> "Em rota"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceElevated)
                                .border(
                                    1.dp,
                                    if (isFocused) colors.accent else colors.borderSubtle,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    onFocusParticipant(p.id)
                                    isSheetExpanded = false
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val participantAvatar = VehicleCatalog.detectAvatarType(p.vehicleLabel)
                            val isParticipantSpectator = p.role == ParticipantRole.STATIONARY_HOST
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (p.isCurrentUser) colors.accentSoft else colors.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        isParticipantSpectator -> Icons.Default.Visibility
                                        participantAvatar == TransportAvatarType.PERSON -> Icons.Default.Person
                                        participantAvatar == TransportAvatarType.MOTORCYCLE -> Icons.Default.TwoWheeler
                                        else -> Icons.Default.DirectionsCar
                                    },
                                    contentDescription = if (isParticipantSpectator) "Acompanhante" else participantAvatar.label,
                                    tint = if (p.isCurrentUser) colors.accent else colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = formatCleanParticipantTitle(p.displayName, p.isCurrentUser),
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$shortVehicle • $subStatus",
                                    color = if (isSep || isStale) colors.warmAccent else colors.textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (p.etaMinutes == 0) "No local" else "${p.etaMinutes} min",
                                    color = if (isSep) colors.warmAccent else colors.highlightText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isStale) {
                                    Text(
                                        text = "⚠ Sem sinal",
                                        color = colors.warmAccent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCompleteTrip,
                            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.accentSoft),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.highlightText, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isCurrentUserHost) "Concluir" else "Concluir Parte",
                                color = colors.highlightText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onCancelTrip,
                            border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = null, tint = colors.danger, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isCurrentUserHost) "Cancelar" else "Sair da sala",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (showMeetingPointModal) {
            val suggestions = trip.suggestedMeetingPoints
            val selectedMp = suggestions.firstOrNull { it.id == selectedMeetingPointIdInModal }
                ?: suggestions.firstOrNull()
            AlertDialog(
                onDismissRequest = { showMeetingPointModal = false },
                containerColor = colors.surface,
                title = {
                    Column {
                        Text(
                            text = "Ponto de Reencontro",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (suggestions.size > 1) {
                                "Escolha uma parada à frente para reagrupar"
                            } else {
                                selectedMp?.categoryLabel ?: "Escolha uma parada à frente para reagrupar"
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (isLoadingMeetingPoints) {
                            LinearProgressIndicator(
                                color = colors.accent,
                                trackColor = colors.surfaceElevated,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            )
                        }
                        if (suggestions.size > 1) {
                            suggestions.forEach { option ->
                                val isSelected = option.id == selectedMp?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 6.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) colors.accentSoft
                                            else colors.surfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (isSelected) colors.accent else colors.borderSubtle,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { selectedMeetingPointIdInModal = option.id }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = RouteSearchService.sanitizeMeetingPointTitle(option.name),
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${option.categoryLabel} • ${RouteSearchService.sanitizeUserFacingAddress(option.address, "Ao longo da rota")}",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selecionado",
                                            tint = colors.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }

                        if (selectedMp != null) {
                            if (suggestions.size <= 1) {
                                Text(
                                    text = RouteSearchService.sanitizeMeetingPointTitle(selectedMp.name),
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = RouteSearchService.sanitizeUserFacingAddress(selectedMp.address, "Ao longo da rota"),
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            selectedMp.participantEtas.forEach { eta ->
                                val cleanEtaName = formatCleanParticipantTitle(
                                    eta.participantName.substringBefore(" • "),
                                    eta.participantName.startsWith("Você")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = cleanEtaName,
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (eta.etaMinutes == 0) "No destino" else "${eta.etaMinutes} min (${eta.distanceKm} km)",
                                        color = colors.highlightText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Buscando pontos ao longo da rota...",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    showMeetingPointModal = false
                                    onStartPickingMeetingPointOnMap()
                                }
                                .padding(vertical = 6.dp, horizontal = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddLocationAlt,
                                contentDescription = null,
                                tint = colors.highlightText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Escolher local tocando no mapa",
                                color = colors.highlightText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (confirmedMeetingPointName != null) {
                            TextButton(
                                onClick = {
                                    onClearMeetingPoint()
                                    showMeetingPointModal = false
                                },
                                modifier = Modifier.align(Alignment.Start),
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp)
                            ) {
                                Text("Remover ponto atual", color = colors.danger, fontSize = 12.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    if (selectedMp != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    showMeetingPointModal = false
                                    onStartNavigation(selectedMp.coordinates, selectedMp.name)
                                },
                                border = BorderStroke(1.dp, colors.borderStrong),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Guiar", color = colors.highlightText, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    onConfirmMeetingPointOption(selectedMp)
                                    showMeetingPointModal = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.3f)
                            ) {
                                Text("Confirmar", color = colors.onAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        TextButton(onClick = { showMeetingPointModal = false }) {
                            Text("Fechar", color = colors.textSecondary)
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun MapTopStatusPill(
    icon: ImageVector,
    iconTint: Color,
    borderColor: Color,
    text: String,
    actionLabel: String?,
    actionBg: Color,
    actionTextColor: Color,
    onPillClick: () -> Unit,
    onActionClick: () -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 44.dp)
            .shadow(4.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface.copy(alpha = 0.96f))
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onPillClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!actionLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(actionBg)
                    .clickable { onActionClick() }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionLabel,
                    color = actionTextColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun InAppTurnByTurnBanner(
    guidance: LiveNavigationGuidance,
    isRecalculating: Boolean,
    isVoiceEnabled: Boolean,
    onToggleVoice: () -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    val bannerBg = if (colors.isDark) Color(0xFF0E141B) else Color(0xFF0F172A)
    val bannerSurface = Color(0xFF1A2230)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bannerBg.copy(alpha = 0.97f),
        border = BorderStroke(1.2.dp, colors.accent.copy(alpha = 0.75f)),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(colors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = maneuverIconFor(guidance.currentStep.direction),
                        contentDescription = guidance.currentStep.instruction,
                        tint = colors.onAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = guidance.formattedDistanceToManeuver,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = guidance.currentStep.instruction,
                        color = Color(0xFFE2E8F0),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(10.dp))

                Surface(
                    onClick = onToggleVoice,
                    shape = CircleShape,
                    color = bannerSurface,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isVoiceEnabled) {
                                Icons.AutoMirrored.Filled.VolumeUp
                            } else {
                                Icons.AutoMirrored.Filled.VolumeOff
                            },
                            contentDescription = if (isVoiceEnabled) "Silenciar voz" else "Ativar voz",
                            tint = if (isVoiceEnabled) colors.accent else Color(0xFF94A3B8),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            val lanes = guidance.lanes
            if (lanes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bannerSurface)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    lanes.forEachIndexed { idx, lane ->
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(Color.White.copy(alpha = 0.14f))
                            )
                        }
                        val laneDir = lane.activeDirection
                            ?: lane.directions.firstOrNull()
                            ?: ManeuverDirection.STRAIGHT
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (lane.isRecommended) colors.accent.copy(alpha = 0.22f)
                                    else Color.Transparent
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = maneuverIconFor(laneDir),
                                contentDescription = null,
                                tint = if (lane.isRecommended) colors.accent else Color.White.copy(alpha = 0.28f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            val nextStep = guidance.nextStep
            if (isRecalculating || nextStep != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(bannerSurface)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isRecalculating -> "Recalculando rota..."
                            nextStep != null -> "Depois: ${nextStep.instruction}"
                            else -> ""
                        },
                        color = if (isRecalculating) colors.accent else Color(0xFFCBD5E1),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun maneuverIconFor(direction: ManeuverDirection): ImageVector {
    return when (direction) {
        ManeuverDirection.DEPART -> Icons.Default.Navigation
        ManeuverDirection.STRAIGHT -> Icons.Default.Straight
        ManeuverDirection.SLIGHT_RIGHT -> Icons.Default.TurnSlightRight
        ManeuverDirection.TURN_RIGHT -> Icons.Default.TurnRight
        ManeuverDirection.SHARP_RIGHT -> Icons.Default.TurnSharpRight
        ManeuverDirection.SLIGHT_LEFT -> Icons.Default.TurnSlightLeft
        ManeuverDirection.TURN_LEFT -> Icons.Default.TurnLeft
        ManeuverDirection.SHARP_LEFT -> Icons.Default.TurnSharpLeft
        ManeuverDirection.UTURN -> Icons.Default.UTurnLeft
        ManeuverDirection.ROUNDABOUT -> Icons.Default.RoundaboutLeft
        ManeuverDirection.ARRIVE -> Icons.Default.Flag
    }
}
