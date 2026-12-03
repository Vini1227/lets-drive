package com.letsdrive.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.ParticipantStatus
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
    focusedParticipantId: String?,
    focusRequestRevision: Int = 0,
    confirmedMeetingPointName: String? = null,
    isHardwareGpsActive: Boolean = false,
    gpsStatus: GpsSignalStatus = GpsSignalStatus.SEARCHING_SATELLITES,
    isCurrentUserHost: Boolean = true,
    onFocusParticipant: (String) -> Unit,
    onToggleSimulateSeparation: () -> Unit,
    onToggleSharingLocation: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit = {},
    onConfirmMeetingPoint: (String) -> Unit = {},
    onCompleteTrip: () -> Unit = {},
    onCancelTrip: () -> Unit = {},
    onShareInvite: () -> Unit = {},
    onNavigateMenu: (AppScreen) -> Unit
) {
    var isSheetExpanded by remember { mutableStateOf(false) }
    var showMeetingPointModal by remember { mutableStateOf(false) }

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
                }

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
                if (confirmedMeetingPointName != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(FigmaDarkBg.copy(alpha = 0.92f))
                            .border(1.dp, FigmaTealPrimary, RoundedCornerShape(12.dp))
                            .clickable { showMeetingPointModal = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                }
            }

            AnimatedVisibility(visible = trip.activeSeparationAlert != null) {
                val alert = trip.activeSeparationAlert
                if (alert != null) {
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
                                        text = "AFASTAMENTO (> ${alert.configuredThresholdKm} km)",
                                        color = FigmaOrangeLogo,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = "${alert.currentDistanceKm} km",
                                    color = FigmaTextWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${alert.separatedParticipantName} se afastou do grupo.",
                                color = FigmaTextWhite,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { showMeetingPointModal = true },
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Ver Ponto de Reencontro Sugerido",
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
                        val metaLine = buildList {
                            add("${trip.participants.size} na sala")
                            if (!trip.intermediateStopAddress.isNullOrBlank()) {
                                add("Parada: ${trip.intermediateStopAddress.substringBefore(",")}")
                            }
                            add(if (isHardwareGpsActive) "GPS ativo" else "Sincronizado")
                        }.joinToString(" • ")
                        Text(
                            text = metaLine,
                            color = FigmaTextMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(FigmaSheetBg)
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
            val mp = trip.suggestedMeetingPoints.firstOrNull()
            if (mp != null) {
                AlertDialog(
                    onDismissRequest = { showMeetingPointModal = false },
                    containerColor = FigmaSheetBg,
                    title = {
                        Text(
                            text = mp.name,
                            color = FigmaTextWhite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    },
                    text = {
                        Column {
                            Text(mp.address, color = FigmaTextMuted, fontSize = 12.sp)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = mp.aiAdvisoryNote,
                                color = FigmaTextWhite,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            mp.participantEtas.forEach { eta ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(eta.participantName, color = FigmaTextLightGray, fontSize = 12.sp)
                                    Text(
                                        text = if (eta.etaMinutes == 0) "Já no destino" else "${eta.distanceKm} km • ${eta.etaMinutes} min",
                                        color = FigmaTealPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                onConfirmMeetingPoint(mp.name)
                                showMeetingPointModal = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary)
                        ) {
                            Text("Confirmar Ponto no Mapa", color = Color.White)
                        }
                    }
                )
            }
        }
    }
}
