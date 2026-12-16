package com.letsdrive.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.data.location.GpsSignalStatus
import com.letsdrive.app.model.ConvoyQuickStatus
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.MeetingPointSuggestion
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
import com.letsdrive.app.model.SeparationReason
import com.letsdrive.app.model.Trip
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
    onNavigateExternal: (LatLng, String) -> Unit = { _, _ -> },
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

    LaunchedEffect(trip.suggestedMeetingPoints) {
        val currentId = selectedMeetingPointIdInModal
        if (currentId == null || trip.suggestedMeetingPoints.none { it.id == currentId }) {
            selectedMeetingPointIdInModal = trip.suggestedMeetingPoints.firstOrNull()?.id
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        InteractiveRoadMapCanvas(
            participants = trip.participants,
            isSimulatingSeparation = isSimulatingSeparation,
            focusedParticipantId = focusedParticipantId,
            focusRequestRevision = focusRequestRevision,
            selectedMeetingPointName = trip.suggestedMeetingPoints.firstOrNull()?.name,
            destinationName = trip.destinationName.substringBefore(",").trim().ifBlank { "Destino" },
            originCoordinates = trip.originCoordinates,
            destinationCoordinates = trip.destinationCoordinates,
            intermediateStopName = trip.intermediateStopAddress,
            intermediateStopCoordinates = trip.intermediateStopCoordinates,
            routeGeometry = trip.routeGeometry,
            maxSeparationDistanceKm = trip.maxSeparationDistanceKm,
            meetingPointCoordinates = trip.suggestedMeetingPoints.firstOrNull()?.coordinates,
            deviationRoutesByParticipant = trip.deviationRoutesByParticipant,
            alternativeMeetingPoints = trip.suggestedMeetingPoints,
            isPickingLocationOnMap = isPickingMeetingPointOnMap,
            onMapLocationPicked = { pickedCoords ->
                onPickMeetingPointOnMap(pickedCoords)
                selectedMeetingPointIdInModal = "mp-custom"
                showMeetingPointModal = true
            },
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(FigmaDarkBg.copy(alpha = 0.88f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable { onNavigateMenu(AppScreen.HOME) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar ao Início",
                            tint = FigmaTextWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(FigmaDarkBg.copy(alpha = 0.88f))
                            .border(1.dp, FigmaTealPrimary.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                            .clickable { onNavigateMenu(AppScreen.ROOM_CREATED) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isSharingLocation) FigmaTealPrimary else FigmaOrangeLogo)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${trip.inviteCode} • ${trip.maxSeparationDistanceKm}km",
                            color = FigmaTextWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(FigmaDarkBg.copy(alpha = 0.88f))
                            .border(1.dp, FigmaTealPrimary.copy(alpha = 0.5f), CircleShape)
                            .clickable { onShareInvite() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Compartilhar convite",
                            tint = FigmaTealPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(FigmaDarkBg.copy(alpha = 0.88f))
                            .border(
                                1.dp,
                                if (confirmedMeetingPointName != null) FigmaTealPrimary else Color.White.copy(alpha = 0.2f),
                                RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                onRequestMeetingPoints()
                                showMeetingPointModal = true
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WhereToVote,
                            contentDescription = "Propor Ponto de Reencontro",
                            tint = FigmaTealPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Reencontro",
                            color = FigmaTextWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                if (isDemoModeEnabled || isSimulatingSeparation) {
                    FilterChip(
                        selected = isSimulatingSeparation,
                        onClick = onToggleSimulateSeparation,
                        label = {
                            Text(
                                text = if (isSimulatingSeparation) "Em Desvio" else "Simular",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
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
                            containerColor = FigmaDarkBg.copy(alpha = 0.88f),
                            labelColor = FigmaTextWhite,
                            selectedContainerColor = FigmaOrangeLogo.copy(alpha = 0.28f),
                            selectedLabelColor = FigmaOrangeLogo,
                            selectedLeadingIconColor = FigmaOrangeLogo
                        )
                    )
                }
            }

            AnimatedVisibility(visible = isPickingMeetingPointOnMap) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF062620).copy(alpha = 0.95f))
                        .border(1.dp, FigmaTealPrimary, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            tint = FigmaNeonCyan,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Toque no mapa para definir o Ponto de Reencontro",
                            color = FigmaTextWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Cancelar",
                        color = FigmaOrangeLogo,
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(FigmaDarkBg.copy(alpha = 0.92f))
                        .border(1.dp, FigmaDangerRed.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                        .clickable(enabled = gpsStatus == GpsSignalStatus.PERMISSION_DENIED) {
                            onRequestLocationPermission()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOff,
                        contentDescription = null,
                        tint = FigmaDangerRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = gpsTitle,
                        color = FigmaTextWhite,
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(FigmaDarkBg.copy(alpha = 0.92f))
                            .border(1.dp, FigmaTealPrimary, RoundedCornerShape(12.dp))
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
                                tint = FigmaTealPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Reencontro: $confirmedMeetingPointName",
                                color = FigmaTextWhite,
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
                                    .background(FigmaTealPrimary.copy(alpha = 0.2f))
                                    .clickable {
                                        onNavigateExternal(activeMp.coordinates, activeMp.name)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = "Navegar",
                                    tint = FigmaNeonCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Ir",
                                    color = FigmaNeonCyan,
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF062620).copy(alpha = 0.95f))
                        .border(1.2.dp, FigmaMintLogo, RoundedCornerShape(12.dp))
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
                            tint = FigmaMintLogo,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Todo o comboio chegou ao destino!",
                            color = FigmaTextWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onCompleteTrip,
                        colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = "Concluir",
                            color = Color.White,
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
                    val accent = if (isArrivalSignal) FigmaMintLogo else Color(0xFFFBBF24)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(FigmaDarkBg.copy(alpha = 0.92f))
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
                                color = FigmaTextWhite,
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
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1209).copy(alpha = 0.96f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .border(1.2.dp, FigmaOrangeLogo, RoundedCornerShape(14.dp))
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
                                        tint = FigmaOrangeLogo,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = alertTitle,
                                        color = FigmaOrangeLogo,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = rightMetric,
                                    color = FigmaTextWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = alertSummary,
                                color = FigmaTextWhite,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    onRequestMeetingPoints()
                                    showMeetingPointModal = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Ver Pontos de Reencontro Seguros",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Sheet em 2 estágios reais: compacta por padrão para deixar o mapa visível
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(FigmaDarkBg.copy(alpha = 0.96f))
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
                        .width(44.dp)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.55f))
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
                            color = FigmaTextWhite,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val selfParticipant = trip.participants.firstOrNull { it.isCurrentUser }
                        val isSelfStale = selfParticipant != null &&
                            selfParticipant.role != ParticipantRole.STATIONARY_HOST &&
                            selfParticipant.lastUpdatedSecondsAgo > 60
                        val metaLine = buildList {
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
                        Text(
                            text = metaLine,
                            color = FigmaTextMuted,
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
                        if (headerSelf?.role != ParticipantRole.STATIONARY_HOST) {
                            val hasOwnSignal = ownQuickSignal != null
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (showQuickSignalBar || hasOwnSignal) {
                                            Color(0xFFFBBF24).copy(alpha = 0.18f)
                                        } else {
                                            FigmaSheetBg
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (hasOwnSignal) Color(0xFFFBBF24).copy(alpha = 0.7f) else Color.Transparent,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { showQuickSignalBar = !showQuickSignalBar }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = "Avisar grupo",
                                    tint = if (hasOwnSignal || showQuickSignalBar) Color(0xFFFBBF24) else FigmaTextLightGray,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = ownQuickSignal?.shortActionLabel ?: "Avisar",
                                    color = if (hasOwnSignal || showQuickSignalBar) Color(0xFFFBBF24) else FigmaTextWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(FigmaSheetBg)
                                .clickable { isSheetExpanded = !isSheetExpanded }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isSheetExpanded) "Minimizar" else "Grupo",
                                color = FigmaNeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (isSheetExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                contentDescription = null,
                                tint = FigmaNeonCyan,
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
                            option == ConvoyQuickStatus.ON_THE_WAY -> FigmaTealPrimary
                            option.isArrival -> FigmaMintLogo
                            else -> Color(0xFFFBBF24)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) chipColor.copy(alpha = 0.24f) else FigmaSheetBg
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) chipColor else chipColor.copy(alpha = 0.45f),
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
                                color = if (isSelected) chipColor else FigmaTextWhite,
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(FigmaSheetBg)
                                .then(
                                    if (isFocused) {
                                        Modifier.border(1.dp, FigmaNeonCyan, RoundedCornerShape(12.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onFocusParticipant(p.id) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "${p.displayName} • ${p.vehicleLabel}",
                                    color = FigmaTextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = p.routeNote ?: "",
                                    color = if (isSep || isStale) FigmaOrangeLogo else FigmaTextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (p.etaMinutes == 0) "No local" else "${p.etaMinutes} min",
                                        color = if (isSep) FigmaOrangeLogo else FigmaNeonCyan,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = freshnessLabel,
                                        color = if (isStale) FigmaOrangeLogo else FigmaTextMuted,
                                        fontSize = 10.sp,
                                        fontWeight = if (isStale) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.MyLocation,
                                    contentDescription = "Focar em ${p.displayName}",
                                    tint = if (isFocused) FigmaNeonCyan else FigmaTextMuted,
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
                            if (navTargetMp != null) {
                                onNavigateExternal(navTargetMp.coordinates, navTargetMp.name)
                            } else {
                                onNavigateExternal(trip.destinationCoordinates, trip.destinationName)
                            }
                        },
                        border = androidx.compose.foundation.BorderStroke(1.dp, FigmaNeonCyan.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Navigation,
                            contentDescription = null,
                            tint = FigmaNeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (navTargetMp != null) {
                                "Navegar ao Reencontro (Maps / Waze)"
                            } else {
                                "Navegar ao Destino (Maps / Waze)"
                            },
                            color = FigmaNeonCyan,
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
                            colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isCurrentUserHost) "Concluir" else "Concluir Parte",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = onCancelTrip,
                            border = androidx.compose.foundation.BorderStroke(1.dp, FigmaDangerRed.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = null, tint = FigmaDangerRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isCurrentUserHost) "Cancelar" else "Sair da Sala",
                                color = FigmaTextWhite,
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
                containerColor = FigmaSheetBg,
                title = {
                    Column {
                        Text(
                            text = selectedMp?.name ?: "Pontos de Reencontro",
                            color = FigmaTextWhite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        if (selectedMp != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = selectedMp.categoryLabel,
                                color = FigmaNeonCyan,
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
                                color = FigmaTealPrimary,
                                trackColor = FigmaDarkBg,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            )
                        }
                        if (suggestions.size > 1) {
                            Text(
                                text = "Locais seguros à frente na rota (${suggestions.size} opções):",
                                color = FigmaTextLightGray,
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
                                            if (isSelected) FigmaTealPrimary.copy(alpha = 0.22f)
                                            else FigmaDarkBg.copy(alpha = 0.7f)
                                        )
                                        .border(
                                            1.dp,
                                            if (isSelected) FigmaTealPrimary else Color.White.copy(alpha = 0.12f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { selectedMeetingPointIdInModal = option.id }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = option.name,
                                            color = FigmaTextWhite,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${option.categoryLabel} • ${option.address}",
                                            color = FigmaTextMuted,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selecionado",
                                            tint = FigmaTealPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        if (selectedMp != null) {
                            Text(selectedMp.address, color = FigmaTextMuted, fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = selectedMp.aiAdvisoryNote,
                                color = FigmaTextWhite,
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
                                        color = FigmaTextLightGray,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f).padding(end = 6.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (eta.etaMinutes == 0) "Já no destino" else "${eta.distanceKm} km • ${eta.etaMinutes} min",
                                        color = FigmaTealPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Buscando pontos seguros ao longo da rota...",
                                color = FigmaTextMuted,
                                fontSize = 12.sp
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        OutlinedButton(
                            onClick = {
                                showMeetingPointModal = false
                                onStartPickingMeetingPointOnMap()
                            },
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddLocationAlt,
                                contentDescription = null,
                                tint = FigmaNeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Escolher Outro Local no Mapa", color = FigmaTextWhite, fontSize = 12.sp)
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
                                Text("Remover Ponto Confirmado", color = FigmaDangerRed, fontSize = 12.sp)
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
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Confirmar p/ Grupo", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    onNavigateExternal(selectedMp.coordinates, selectedMp.name)
                                },
                                border = androidx.compose.foundation.BorderStroke(1.dp, FigmaNeonCyan),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = null,
                                    tint = FigmaNeonCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Navegar (Maps / Waze)", color = FigmaNeonCyan, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            TextButton(
                                onClick = { showMeetingPointModal = false },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Text("Fechar", color = FigmaTextMuted)
                            }
                        }
                    }
                }
            )
        }
    }
}
