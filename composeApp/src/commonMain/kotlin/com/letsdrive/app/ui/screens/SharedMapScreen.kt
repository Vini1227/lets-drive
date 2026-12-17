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
 * Mapa em Tempo Real limpo e focado: topo respeitando status bar + Bottom Sheet em 2 estágios.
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
            onSelectParticipant = { id ->
                onFocusParticipant(id)
                isSheetExpanded = true
            },
            modifier = Modifier.fillMaxSize()
        )

        // Barra superior compacta com padding seguro da status bar
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (isNavigating && liveGuidance != null) {
                val selfNavSpeedKmh = trip.participants.firstOrNull { it.isCurrentUser }?.speedKmh ?: 0
                InAppTurnByTurnBanner(
                    guidance = liveGuidance,
                    isRecalculating = isRecalculatingNavigation,
                    speedKmh = selfNavSpeedKmh,
                    isVoiceEnabled = isVoiceGuidanceEnabled,
                    onToggleVoice = { onToggleVoiceGuidance(!isVoiceGuidanceEnabled) },
                    onStopNavigation = onStopNavigation,
                    onOpenMeetingPoints = {
                        onRequestMeetingPoints()
                        showMeetingPointModal = true
                    }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .shadow(4.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.surface.copy(alpha = 0.95f))
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(20.dp))
                            .clickable { onNavigateMenu(AppScreen.ROOM_CREATED) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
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
                            .size(38.dp)
                            .shadow(4.dp, CircleShape)
                            .clip(CircleShape)
                            .background(colors.surface.copy(alpha = 0.95f))
                            .border(1.dp, colors.borderSubtle, CircleShape)
                            .clickable { onShareInvite() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Compartilhar convite",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .shadow(4.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(colors.surface.copy(alpha = 0.95f))
                            .border(
                                1.dp,
                                if (confirmedMeetingPointName != null) colors.accent else colors.borderSubtle,
                                RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                onRequestMeetingPoints()
                                showMeetingPointModal = true
                            }
                            .padding(horizontal = 11.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WhereToVote,
                            contentDescription = "Propor Ponto de Reencontro",
                            tint = colors.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Reencontro",
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    if (isDemoModeEnabled || isSimulatingSeparation) {
                        FilterChip(
                            selected = isSimulatingSeparation,
                            onClick = onToggleSimulateSeparation,
                            label = {
                                Text(
                                    text = if (isSimulatingSeparation) "Em Desvio" else "Simular",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Radar,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = colors.surface.copy(alpha = 0.95f),
                                labelColor = colors.textPrimary,
                                selectedContainerColor = colors.warmAccent.copy(alpha = 0.20f),
                                selectedLabelColor = colors.warmAccent,
                                selectedLeadingIconColor = colors.warmAccent
                            )
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isPickingMeetingPointOnMap) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .shadow(4.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface.copy(alpha = 0.96f))
                        .border(1.dp, colors.accent, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Toque no mapa para definir o Ponto de Reencontro",
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Cancelar",
                        color = colors.warmAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onCancelPickingMeetingPointOnMap() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Só exibe banner de GPS quando realmente negado ou desativado
            AnimatedVisibility(
                visible = gpsStatus == GpsSignalStatus.PERMISSION_DENIED ||
                    gpsStatus == GpsSignalStatus.PROVIDER_DISABLED
            ) {
                val gpsTitle = if (gpsStatus == GpsSignalStatus.PERMISSION_DENIED) {
                    "Permissão de GPS negada — toque para liberar"
                } else {
                    "GPS desativado no aparelho — ative a localização"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .shadow(4.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface.copy(alpha = 0.96f))
                        .border(1.dp, colors.danger.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                        .clickable(enabled = gpsStatus == GpsSignalStatus.PERMISSION_DENIED) {
                            onRequestLocationPermission()
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOff,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = gpsTitle,
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            AnimatedVisibility(visible = confirmedMeetingPointName != null) {
                val activeMp = trip.suggestedMeetingPoints.firstOrNull()
                if (confirmedMeetingPointName != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .shadow(4.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface.copy(alpha = 0.96f))
                            .border(1.dp, colors.accent, RoundedCornerShape(12.dp))
                            .clickable {
                                onRequestMeetingPoints()
                                showMeetingPointModal = true
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WhereToVote,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Reencontro: ${RouteSearchService.sanitizeMeetingPointTitle(confirmedMeetingPointName)}",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (activeMp != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.accentSoft)
                                    .clickable {
                                        onStartNavigation(activeMp.coordinates, activeMp.name)
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = "Guiar no mapa",
                                    tint = colors.highlightText,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Guiar",
                                    color = colors.highlightText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            val allArrivedAtDestination = trip.movingParticipantsCount > 0 &&
                trip.arrivedAtDestinationCount >= trip.movingParticipantsCount

            AnimatedVisibility(visible = allArrivedAtDestination) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .shadow(4.dp, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface.copy(alpha = 0.96f))
                        .border(1.2.dp, colors.accent, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Todo o comboio chegou ao destino!",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onCompleteTrip,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = "Concluir",
                            color = colors.onAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val latestGroupSignal = trip.activeConvoySignals.firstOrNull { !it.isFromCurrentUser }
                ?: trip.activeConvoySignals.firstOrNull()
            AnimatedVisibility(visible = !allArrivedAtDestination && latestGroupSignal != null) {
                if (latestGroupSignal != null) {
                    val isArrivalSignal = latestGroupSignal.status.isArrival
                    val accent = if (isArrivalSignal) colors.accent else Color(0xFFF59E0B)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .shadow(4.dp, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface.copy(alpha = 0.96f))
                            .border(1.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                            .clickable { onFocusParticipant(latestGroupSignal.participantId) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isArrivalSignal) Icons.Default.Flag else Icons.Default.Campaign,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${latestGroupSignal.participantName} • ${latestGroupSignal.status.badgeText}",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Focar",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val alerts = trip.separationAlerts.ifEmpty { listOfNotNull(trip.activeSeparationAlert) }
            AnimatedVisibility(visible = alerts.isNotEmpty()) {
                val alert = alerts.firstOrNull()
                if (alert != null) {
                    val alertTitle = when {
                        alerts.size > 1 -> "${alerts.size} VEÍCULOS SEPARADOS"
                        alert.reasonType == SeparationReason.OFF_PLANNED_ROUTE -> "FORA DA ROTA (${alert.offRouteMeters} m)"
                        else -> "AFASTAMENTO (> ${alert.configuredThresholdKm} km)"
                    }
                    val alertSummary = if (alerts.size > 1) {
                        alerts.joinToString(", ") { it.separatedParticipantName } + " precisam reagrupar."
                    } else if (alert.reasonType == SeparationReason.OFF_PLANNED_ROUTE) {
                        "${alert.separatedParticipantName} pegou um desvio diferente da rota."
                    } else {
                        "${alert.separatedParticipantName} se afastou do grupo."
                    }
                    val rightMetric = if (alerts.size == 1 && alert.reasonType == SeparationReason.OFF_PLANNED_ROUTE) {
                        "${alert.offRouteMeters} m"
                    } else {
                        "${alert.currentDistanceKm} km"
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface.copy(alpha = 0.97f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .shadow(5.dp, RoundedCornerShape(14.dp))
                            .border(1.2.dp, colors.warmAccent, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = colors.warmAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = alertTitle,
                                        color = colors.warmAccent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = rightMetric,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(end = 2.dp)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = alertSummary,
                                color = colors.textPrimary,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    onRequestMeetingPoints()
                                    showMeetingPointModal = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Ver Pontos de Reencontro Seguros",
                                    color = colors.onAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sheet em 2 estágios reais no padrão Uber/Fintech: compacta por padrão para priorizar o mapa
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
                        Modifier.heightIn(min = 260.dp, max = 420.dp)
                    } else {
                        Modifier.wrapContentHeight()
                    }
                )
                .padding(horizontal = 20.dp, vertical = 12.dp),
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
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.borderStrong)
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = trip.destinationName,
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val selfParticipant = trip.participants.firstOrNull { it.isCurrentUser }
                        val isSelfStale = selfParticipant != null &&
                            selfParticipant.role != ParticipantRole.STATIONARY_HOST &&
                            selfParticipant.lastUpdatedSecondsAgo > 60
                        val metaLine = if (isNavigating && liveGuidance != null) {
                            buildList {
                                add("${liveGuidance.remainingDistanceKm} km")
                                add(
                                    if (liveGuidance.hasArrived) "Chegou"
                                    else "${liveGuidance.remainingEtaMinutes} min"
                                )
                                add("${trip.participants.size} na sala")
                                add("Navegando no app")
                            }.joinToString(" • ")
                        } else {
                            buildList {
                                add("${trip.participants.size} na sala")
                                if (selfParticipant != null && selfParticipant.role != ParticipantRole.STATIONARY_HOST) {
                                    if (selfParticipant.distanceToDestinationKm > 0.0) {
                                        add("${selfParticipant.distanceToDestinationKm} km")
                                    }
                                    if (selfParticipant.etaMinutes > 0) {
                                        add("${selfParticipant.etaMinutes} min")
                                    }
                                }
                                if (!trip.intermediateStopAddress.isNullOrBlank()) {
                                    add("Parada: ${trip.intermediateStopAddress.substringBefore(",")}")
                                }
                                add(
                                    when {
                                        isSelfStale -> "GPS sem sinal"
                                        isHardwareGpsActive -> "GPS ativo"
                                        else -> "Sincronizado"
                                    }
                                )
                            }.joinToString(" • ")
                        }
                        Text(
                            text = metaLine,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val headerSelf = trip.participants.firstOrNull { it.isCurrentUser }
                    val ownQuickSignal = headerSelf?.quickStatus?.takeIf { it != ConvoyQuickStatus.ON_THE_WAY }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!isNavigating) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.accent)
                                    .clickable { onStartNavigation(null, null) }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = "Navegar pelo app",
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Navegar",
                                    color = colors.onAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (headerSelf?.role != ParticipantRole.STATIONARY_HOST) {
                            val hasOwnSignal = ownQuickSignal != null
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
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
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { showQuickSignalBar = !showQuickSignalBar }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = "Avisar grupo",
                                    tint = if (hasOwnSignal || showQuickSignalBar) Color(0xFFF59E0B) else colors.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = ownQuickSignal?.shortActionLabel ?: "Avisar",
                                    color = if (hasOwnSignal || showQuickSignalBar) Color(0xFFF59E0B) else colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentSoft)
                                .clickable { isSheetExpanded = !isSheetExpanded }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isSheetExpanded) "Ocultar" else "Grupo",
                                color = colors.highlightText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (isSheetExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                contentDescription = null,
                                tint = colors.highlightText,
                                modifier = Modifier.size(16.dp)
                            )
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
                        val isStale = p.lastUpdatedSecondsAgo > 60 &&
                            p.role != ParticipantRole.STATIONARY_HOST
                        val freshnessLabel = when {
                            p.role == ParticipantRole.STATIONARY_HOST -> "Fixo no destino"
                            isStale -> "⚠ Sem sinal (${(p.lastUpdatedSecondsAgo / 60).coerceAtLeast(1)} min)"
                            p.lastUpdatedSecondsAgo <= 5 -> "Agora"
                            else -> "há ${p.lastUpdatedSecondsAgo}s"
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
                                .clickable { onFocusParticipant(p.id) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val participantAvatar = VehicleCatalog.detectAvatarType(p.vehicleLabel)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(if (p.isCurrentUser) colors.accentSoft else colors.surface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (participantAvatar) {
                                        TransportAvatarType.PERSON -> Icons.Default.Person
                                        TransportAvatarType.MOTORCYCLE -> Icons.Default.TwoWheeler
                                        TransportAvatarType.CAR -> Icons.Default.DirectionsCar
                                    },
                                    contentDescription = participantAvatar.label,
                                    tint = if (p.isCurrentUser) colors.accent else colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "${p.displayName} • ${p.vehicleLabel}",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = p.routeNote ?: "",
                                    color = if (isSep || isStale) colors.warmAccent else colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (p.etaMinutes == 0) "No local" else "${p.etaMinutes} min",
                                        color = if (isSep) colors.warmAccent else colors.highlightText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = freshnessLabel,
                                        color = if (isStale) colors.warmAccent else colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = if (isStale) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.MyLocation,
                                    contentDescription = "Focar em ${p.displayName}",
                                    tint = if (isFocused) colors.accent else colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    val navTargetMp = if (confirmedMeetingPointName != null) {
                        trip.suggestedMeetingPoints.firstOrNull()
                    } else {
                        null
                    }
                    OutlinedButton(
                        onClick = {
                            if (isNavigating) {
                                onStopNavigation()
                            } else if (navTargetMp != null) {
                                onStartNavigation(navTargetMp.coordinates, navTargetMp.name)
                                isSheetExpanded = false
                            } else {
                                onStartNavigation(trip.destinationCoordinates, trip.destinationName)
                                isSheetExpanded = false
                            }
                        },
                        border = BorderStroke(1.dp, if (isNavigating) colors.warmAccent else colors.borderStrong),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Icon(
                            imageVector = if (isNavigating) Icons.Default.Close else Icons.Default.Navigation,
                            contentDescription = null,
                            tint = if (isNavigating) colors.warmAccent else colors.highlightText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                isNavigating -> "Encerrar Navegação Guiada"
                                navTargetMp != null -> "Iniciar Navegação até o Reencontro"
                                else -> "Iniciar Navegação Guiada"
                            },
                            color = if (isNavigating) colors.warmAccent else colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onCompleteTrip,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isCurrentUserHost) "Concluir" else "Concluir Parte",
                                color = colors.onAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onCancelTrip,
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.danger.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = null, tint = colors.danger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isCurrentUserHost) "Cancelar" else "Sair da Sala",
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
                            text = selectedMp?.let { RouteSearchService.sanitizeMeetingPointTitle(it.name) }
                                ?: "Pontos de Reencontro",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        if (selectedMp != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = selectedMp.categoryLabel,
                                color = colors.highlightText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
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
                            Text(
                                text = "Locais seguros à frente na rota (${suggestions.size} opções):",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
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
                            Spacer(Modifier.height(8.dp))
                        }

                        if (selectedMp != null) {
                            if (suggestions.size <= 1) {
                                Text(
                                    text = RouteSearchService.sanitizeUserFacingAddress(selectedMp.address, "Ao longo da rota"),
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            Text(
                                text = selectedMp.aiAdvisoryNote,
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            selectedMp.participantEtas.forEach { eta ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = eta.participantName,
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (eta.etaMinutes == 0) "Já no destino" else "${eta.distanceKm} km • ${eta.etaMinutes} min",
                                        color = colors.highlightText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Buscando pontos seguros ao longo da rota...",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                showMeetingPointModal = false
                                onStartPickingMeetingPointOnMap()
                            },
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderStrong),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddLocationAlt,
                                contentDescription = null,
                                tint = colors.highlightText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Escolher Outro Local no Mapa", color = colors.textPrimary, fontSize = 12.sp)
                        }

                        if (confirmedMeetingPointName != null) {
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    onClearMeetingPoint()
                                    showMeetingPointModal = false
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text("Remover Ponto Confirmado", color = colors.danger, fontSize = 12.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedMp != null) {
                            Button(
                                onClick = {
                                    onConfirmMeetingPointOption(selectedMp)
                                    showMeetingPointModal = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Confirmar p/ Grupo", color = colors.onAccent, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    showMeetingPointModal = false
                                    onStartNavigation(selectedMp.coordinates, selectedMp.name)
                                },
                                border = BorderStroke(1.dp, colors.borderStrong),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = null,
                                    tint = colors.highlightText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Guiar no Mapa", color = colors.highlightText, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            TextButton(
                                onClick = { showMeetingPointModal = false },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Fechar", color = colors.textSecondary)
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun InAppTurnByTurnBanner(
    guidance: LiveNavigationGuidance,
    isRecalculating: Boolean,
    speedKmh: Int,
    isVoiceEnabled: Boolean,
    onToggleVoice: () -> Unit,
    onStopNavigation: () -> Unit,
    onOpenMeetingPoints: () -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    val bannerBg = if (colors.isDark) Color(0xFF0E141B) else Color(0xFF0F172A)
    val bannerSurface = Color(0xFF1A2230)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bannerBg.copy(alpha = 0.97f),
        border = BorderStroke(1.5.dp, colors.accent.copy(alpha = 0.75f)),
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
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = maneuverIconFor(guidance.currentStep.direction),
                        contentDescription = guidance.currentStep.instruction,
                        tint = colors.onAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = guidance.formattedDistanceToManeuver,
                        color = Color.White,
                        fontSize = 20.sp,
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

                Spacer(Modifier.width(8.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onToggleVoice,
                            shape = RoundedCornerShape(10.dp),
                            color = bannerSurface
                        ) {
                            Icon(
                                imageVector = if (isVoiceEnabled) {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                },
                                contentDescription = if (isVoiceEnabled) "Silenciar voz" else "Ativar voz",
                                tint = if (isVoiceEnabled) colors.accent else Color(0xFF94A3B8),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp).size(16.dp)
                            )
                        }
                        Surface(
                            onClick = onStopNavigation,
                            shape = RoundedCornerShape(10.dp),
                            color = bannerSurface
                        ) {
                            Text(
                                text = "Sair",
                                color = Color(0xFFF87171),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Text(
                        text = "${speedKmh.coerceAtLeast(0)} km/h",
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isRecalculating -> "Recalculando rota no app..."
                            nextStep != null -> "Depois: ${nextStep.instruction}"
                            else -> ""
                        },
                        color = if (isRecalculating) colors.accent else Color(0xFFCBD5E1),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = "Reencontro",
                        color = colors.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onOpenMeetingPoints() }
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
