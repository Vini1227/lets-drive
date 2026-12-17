package com.letsdrive.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.model.HistoricalTripItem
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.state.AppScreen
import com.letsdrive.app.ui.components.FigmaTopProfileBar
import com.letsdrive.app.ui.components.FintechDistanceSlider
import com.letsdrive.app.ui.components.MapTileLoader
import com.letsdrive.app.ui.components.VehicleSelectorField
import com.letsdrive.app.ui.components.fintechTextFieldColors
import com.letsdrive.app.ui.theme.*
import kotlin.math.roundToInt

/**
 * Tela 8: Frame 30:82 do Figma ("Viagens Recentes" com cards de Viagem Concluída e Viagem Cancelada)
 * Sem álbum de fotos, focado 100% em histórico de rotas e compartilhamento.
 */
@Composable
fun HistoryScreen(
    userHandle: String,
    userVehicle: String,
    recentTrips: List<HistoricalTripItem>,
    activeTripCode: String = "",
    isSupabaseConnected: Boolean = false,
    onOpenActiveMapClick: () -> Unit = {},
    onRepeatTripClick: (HistoricalTripItem) -> Unit,
    onRejoinTripClick: (HistoricalTripItem) -> Unit = {},
    onDeleteTripClick: (String) -> Unit = {},
    onRefreshHistory: () -> Unit = {},
    onNavigateMenu: (AppScreen) -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    var selectedHistoryItem by remember { mutableStateOf<HistoricalTripItem?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            FigmaTopProfileBar(
                userName = userHandle,
                vehicleOrRoleLabel = userVehicle,
                showBackButton = true,
                onBackClick = { onNavigateMenu(AppScreen.HOME) },
                onProfileClick = { onNavigateMenu(AppScreen.PROFILE) }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 110.dp)
            ) {
                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Viagens Recentes",
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onRefreshHistory() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Atualizar histórico",
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Atualizar",
                            color = colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (recentTrips.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Nenhuma viagem ainda",
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Quando você criar ou participar de uma viagem em comboio, o histórico de rotas aparecerá aqui.",
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = { onNavigateMenu(AppScreen.CONFIRM_ROUTE) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddRoad,
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Criar Nova Viagem",
                                    color = colors.onAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        recentTrips.forEach { item ->
                            val isCurrentActiveTrip = item.inviteCode.isNotBlank() &&
                                item.inviteCode.equals(activeTripCode, ignoreCase = true)
                            val isRejoinableRemote = !isCurrentActiveTrip &&
                                item.status == "ACTIVE" &&
                                isSupabaseConnected &&
                                item.inviteCode.isNotBlank()
                            val isActiveTrip = isCurrentActiveTrip || isRejoinableRemote
                            val isCancelledTrip = item.status == "CANCELLED"

                            val headerMeta = buildList {
                                add(item.dateLabel)
                                if (item.inviteCode.isNotBlank()) add(item.inviteCode)
                            }.joinToString(" • ")

                            val statusLabel = when {
                                isCurrentActiveTrip -> "Ativa"
                                isRejoinableRemote -> "Sala ativa"
                                isCancelledTrip -> "Cancelada"
                                else -> "Concluída"
                            }
                            val statusBgColor = when {
                                isActiveTrip -> colors.accentSoft
                                isCancelledTrip -> colors.danger.copy(alpha = 0.14f)
                                else -> colors.surfaceElevated
                            }
                            val statusTextColor = when {
                                isActiveTrip -> colors.highlightText
                                isCancelledTrip -> colors.danger
                                else -> colors.textSecondary
                            }

                            Surface(
                                onClick = { selectedHistoryItem = item },
                                shape = RoundedCornerShape(18.dp),
                                color = colors.surface,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isActiveTrip) colors.accent.copy(alpha = 0.55f) else colors.borderSubtle
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Linha superior: data/código à esquerda + pill de status e excluir discreto à direita
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = headerMeta,
                                            color = colors.textTertiary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(statusBgColor)
                                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = statusLabel,
                                                    color = statusTextColor,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }

                                            if (!isCurrentActiveTrip && item.id.isNotBlank()) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(CircleShape)
                                                        .clickable { onDeleteTripClick(item.id) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteOutline,
                                                        contentDescription = "Excluir do histórico",
                                                        tint = colors.textTertiary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Bloco de trajeto estilo Uber/iFood Trips
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.textSecondary)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .height(18.dp)
                                                    .background(colors.borderStrong)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.accent)
                                            )
                                        }

                                        Spacer(Modifier.width(12.dp))

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = RouteSearchService.sanitizeUserFacingAddress(
                                                    item.originAddress,
                                                    fallback = "Minha localização"
                                                ),
                                                color = colors.textSecondary,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = RouteSearchService.sanitizeUserFacingAddress(
                                                    item.destinationAddress,
                                                    fallback = "Destino"
                                                ),
                                                color = colors.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        selectedHistoryItem?.let { item ->
            val isCurrentActive = item.inviteCode.isNotBlank() &&
                item.inviteCode.equals(activeTripCode, ignoreCase = true)
            val isRejoinableRemote = !isCurrentActive &&
                item.status == "ACTIVE" &&
                isSupabaseConnected &&
                item.inviteCode.isNotBlank()
            val cleanModalDestination = RouteSearchService.sanitizeUserFacingAddress(
                item.destinationAddress,
                fallback = "Destino"
            )
            val modalTitle = item.tripName.takeIf {
                it.isNotBlank() && it != "Rota até ${item.destinationAddress}" && it != "Rota até $cleanModalDestination"
            } ?: cleanModalDestination
            val modalStatus = when {
                isCurrentActive -> "Em andamento neste aparelho"
                isRejoinableRemote -> "Sala ativa no servidor"
                item.status == "CANCELLED" -> "Viagem cancelada"
                else -> "Viagem concluída"
            }

            AlertDialog(
                onDismissRequest = { selectedHistoryItem = null },
                containerColor = FigmaSheetBg,
                title = {
                    Column {
                        Text(
                            text = modalTitle,
                            color = FigmaTextWhite,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = buildList {
                                add(modalStatus)
                                add(item.dateLabel)
                                if (item.inviteCode.isNotBlank()) add(item.inviteCode)
                            }.joinToString(" • "),
                            color = if (isCurrentActive || isRejoinableRemote) FigmaTealPrimary else FigmaTextMuted,
                            fontSize = 11.sp
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val modalOnAccent = LetsDriveThemeTokens.colors.onAccent
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = FigmaTextWhite, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Origem: ${item.originAddress}",
                                color = FigmaTextLightGray,
                                fontSize = 12.sp
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WhereToVote, contentDescription = null, tint = FigmaTealPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Destino: ${item.destinationAddress}",
                                color = FigmaTextWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = if (isCurrentActive) {
                                "Esta sala está ativa agora. Você pode voltar ao mapa ao vivo."
                            } else {
                                "Repetir esta Rota abre a tela de configuração da rota para você revisar antes de criar uma nova sala."
                            },
                            color = FigmaTextMuted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )

                        Spacer(Modifier.height(4.dp))

                        if (isCurrentActive) {
                            Button(
                                onClick = {
                                    selectedHistoryItem = null
                                    onOpenActiveMapClick()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Abrir Mapa Ao Vivo", color = modalOnAccent, fontWeight = FontWeight.Bold)
                            }
                        } else if (isRejoinableRemote) {
                            Button(
                                onClick = {
                                    selectedHistoryItem = null
                                    onRejoinTripClick(item)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Reentrar na Sala ${item.inviteCode}", color = modalOnAccent, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    selectedHistoryItem = null
                                    onRepeatTripClick(item)
                                },
                                border = androidx.compose.foundation.BorderStroke(1.dp, FigmaTealPrimary.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Repetir como Nova Rota", color = FigmaTealPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(
                                onClick = {
                                    selectedHistoryItem = null
                                    onRepeatTripClick(item)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Repetir esta Rota", color = modalOnAccent, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = {
                                    selectedHistoryItem = null
                                    onDeleteTripClick(item.id)
                                }
                            ) {
                                Text("Excluir do Histórico", color = FigmaDangerRed, fontSize = 12.sp)
                            }
                            TextButton(onClick = { selectedHistoryItem = null }) {
                                Text("Fechar", color = FigmaTextMuted, fontSize = 12.sp)
                            }
                        }
                    }
                },
                confirmButton = {}
            )
        }
    }
}

/**
 * Tela 9: Aba "Configurações" do Menu Inferior (Raio Geoespacial de Alerta, Compartilhamento GPS e Sair)
 */
@Composable
fun SettingsScreen(
    userHandle: String,
    userVehicle: String,
    maxSeparationDistanceKm: Double,
    isSharingLocation: Boolean,
    areNotificationsEnabled: Boolean = true,
    isVoiceGuidanceEnabled: Boolean = true,
    isSupabaseConnected: Boolean = false,
    supabaseProjectUrl: String = "",
    isCurrentUserHost: Boolean = true,
    hasActiveRemoteTrip: Boolean = false,
    isDemoModeEnabled: Boolean = false,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    onUpdateMaxDistance: (Double) -> Unit,
    onToggleSharingLocation: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit = {},
    onToggleVoiceGuidance: (Boolean) -> Unit = {},
    onToggleDemoMode: (Boolean) -> Unit = {},
    onUpdateThemeMode: (AppThemeMode) -> Unit = {},
    onTestNotification: () -> Unit = {},
    onUpdateSupabaseCredentials: (url: String, key: String) -> Unit = { _, _ -> },
    onLogoutClick: () -> Unit,
    onNavigateMenu: (AppScreen) -> Unit
) {
    var sliderVal by remember(maxSeparationDistanceKm) { mutableStateOf(maxSeparationDistanceKm.toFloat()) }
    var showDeveloperOptions by remember { mutableStateOf(false) }
    var showDbDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf(supabaseProjectUrl) }
    var keyInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 110.dp)
        ) {
            FigmaTopProfileBar(
                userName = userHandle,
                vehicleOrRoleLabel = userVehicle,
                showBackButton = true,
                onBackClick = { onNavigateMenu(AppScreen.HOME) },
                onProfileClick = { onNavigateMenu(AppScreen.PROFILE) }
            )

            val colors = LetsDriveThemeTokens.colors
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Ajustes",
                    color = colors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Aparência, alertas do grupo e privacidade.",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )

                Spacer(Modifier.height(20.dp))

                // Card 0: Aparência (Escuro / Claro / Sistema)
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Aparência",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Escolha o tema visual do aplicativo e do mapa.",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.inputBg)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AppThemeMode.entries.forEach { option ->
                                val selected = themeMode == option
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (selected) colors.accent else Color.Transparent)
                                        .clickable { onUpdateThemeMode(option) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = option.label,
                                        color = if (selected) colors.onAccent else colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Card 1: Raio máximo de afastamento
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Distância máxima de alerta",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${(sliderVal * 10).roundToInt() / 10.0} km",
                                color = colors.highlightText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Avise automaticamente quando algum veículo se distanciar além deste limite na rota.",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        val canAdjustThreshold = !hasActiveRemoteTrip || isCurrentUserHost
                        FintechDistanceSlider(
                            value = sliderVal,
                            enabled = canAdjustThreshold,
                            onValueChange = {
                                sliderVal = it
                                onUpdateMaxDistance((it * 10).roundToInt() / 10.0)
                            },
                            valueRange = 0.5f..15.0f,
                            steps = 28,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!canAdjustThreshold) {
                            Text(
                                text = "Durante uma viagem ativa, apenas o anfitrião da sala pode alterar este limite.",
                                color = colors.textTertiary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Card 2: Compartilhamento de Localização em Tempo Real
                Card(
                    colors = CardDefaults.cardColors(containerColor = FigmaSheetBg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Compartilhar Minha Posição",
                                color = FigmaTextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Permite que seus amigos em viagem ou aguardando você em casa acompanhem seu deslocamento.",
                                color = FigmaTextMuted,
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = isSharingLocation,
                            onCheckedChange = onToggleSharingLocation,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = FigmaTealPrimary
                            )
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Card: Notificações Nativas de Alerta
                Card(
                    colors = CardDefaults.cardColors(containerColor = FigmaSheetBg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notificações Nativas de Alerta",
                                    color = FigmaTextWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Receba alertas do sistema quando algum participante ultrapassar a distância máxima ou confirmar ponto de reencontro.",
                                    color = FigmaTextMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = areNotificationsEnabled,
                                onCheckedChange = onToggleNotifications,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = FigmaTealPrimary
                                )
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = FigmaTextSubtle.copy(alpha = 0.25f))
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Voz na Navegação e Avisos",
                                    color = FigmaTextWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Falar curvas, chegada e avisos do grupo em português sem precisar olhar para a tela.",
                                    color = FigmaTextMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = isVoiceGuidanceEnabled,
                                onCheckedChange = onToggleVoiceGuidance,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = FigmaTealPrimary
                                )
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onTestNotification,
                            border = androidx.compose.foundation.BorderStroke(1.dp, FigmaOrangeLogo),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = FigmaOrangeLogo,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Disparar Notificação de Teste",
                                color = FigmaOrangeLogo,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Card 3: Status da Sincronização + Menu Avançado recolhido
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sincronização em Grupo",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isSupabaseConnected) colors.accent else colors.warmAccent)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isSupabaseConnected) "Conectado" else "Modo Local",
                                    color = if (isSupabaseConnected) colors.accent else colors.warmAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isSupabaseConnected)
                                "Serviço em nuvem ativo para acompanhar participantes e avisos em tempo real."
                            else
                                "Modo local ativo. Para sincronizar vários aparelhos em tempo real, conecte suas credenciais em Opções avançadas.",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showDeveloperOptions = !showDeveloperOptions }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Code,
                                    contentDescription = null,
                                    tint = FigmaTextSubtle,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Opções de Desenvolvedor",
                                    color = FigmaTextLightGray,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = if (showDeveloperOptions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = FigmaTextSubtle,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (showDeveloperOptions) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Modo Demo (Botão Simular)",
                                        color = FigmaTextWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Exibe o atalho Simular no mapa para testar desvios",
                                        color = FigmaTextSubtle,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = isDemoModeEnabled,
                                    onCheckedChange = onToggleDemoMode,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = FigmaOrangeLogo
                                    )
                                )
                            }

                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Cache Offline do Mapa",
                                        color = FigmaTextWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${MapTileLoader.diskCachedTileCount} blocos salvos em disco",
                                        color = FigmaTextSubtle,
                                        fontSize = 11.sp
                                    )
                                }
                                OutlinedButton(
                                    onClick = { MapTileLoader.clearCache() },
                                    border = androidx.compose.foundation.BorderStroke(1.dp, FigmaTextSubtle),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "Limpar",
                                        color = FigmaTextLightGray,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { showDbDialog = true },
                                border = androidx.compose.foundation.BorderStroke(1.dp, FigmaTealPrimary),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (isSupabaseConnected) "Sobrescrever Credenciais" else "Conectar Manualmente",
                                    color = FigmaTealPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                if (showDbDialog) {
                    AlertDialog(
                        onDismissRequest = { showDbDialog = false },
                        containerColor = FigmaSheetBg,
                        title = {
                            Text("Configurar Sincronização em Nuvem", color = FigmaTextWhite, fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Column {
                                Text(
                                    "1. Crie um projeto gratuito em supabase.com\n" +
                                        "2. No SQL Editor do painel, execute o arquivo supabase/schema.sql\n" +
                                        "3. Em Project Settings → API, copie a Project URL e a Anon Public Key abaixo:",
                                    color = FigmaTextMuted,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    label = { Text("Project URL (https://xyz.supabase.co)", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = fintechTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = keyInput,
                                    onValueChange = { keyInput = it },
                                    label = { Text("Anon Public Key (eyJ...)", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = fintechTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        },
                        confirmButton = {
                            val onAccent = LetsDriveThemeTokens.colors.onAccent
                            Button(
                                onClick = {
                                    onUpdateSupabaseCredentials(urlInput, keyInput)
                                    showDbDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary)
                            ) {
                                Text("Salvar e Conectar", color = onAccent, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDbDialog = false }) {
                                Text("Cancelar", color = FigmaTextMuted)
                            }
                        }
                    )
                }

                Spacer(Modifier.height(24.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(FigmaSecondaryButtonBg)
                        .clickable { onLogoutClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sair da Conta",
                        color = FigmaTextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Tela 10: Aba "Você" do Menu Inferior (Editar Nome, Veículo ou Modo Parado/Aguardando em Casa)
 */
@Composable
fun ProfileScreen(
    userName: String,
    userVehicle: String,
    userRole: ParticipantRole,
    onSaveProfile: (name: String, vehicle: String, role: ParticipantRole) -> Unit,
    onNavigateMenu: (AppScreen) -> Unit
) {
    var nameInput by remember(userName) { mutableStateOf(userName) }
    var vehicleInput by remember(userVehicle) { mutableStateOf(userVehicle) }
    var savedBanner by remember { mutableStateOf(false) }
    val colors = LetsDriveThemeTokens.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 110.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FigmaTopProfileBar(
                userName = userName,
                vehicleOrRoleLabel = userVehicle,
                showBackButton = true,
                onBackClick = { onNavigateMenu(AppScreen.HOME) },
                onProfileClick = {}
            )

            Spacer(Modifier.height(14.dp))

            // Avatar Grande
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft)
                    .border(1.dp, colors.accent.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PersonOutline,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(Modifier.height(22.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Text(
                    text = "Nome exibido no mapa",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        savedBanner = false
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fintechTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Veículo ou modo no mapa",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                VehicleSelectorField(
                    vehicleLabel = vehicleInput,
                    onVehicleChange = {
                        vehicleInput = it
                        savedBanner = false
                    }
                )

                Spacer(Modifier.height(24.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.accent)
                        .clickable {
                            onSaveProfile(nameInput, vehicleInput, ParticipantRole.MOVING_VEHICLE)
                            savedBanner = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Salvar Alterações",
                        color = colors.onAccent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (savedBanner) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Perfil atualizado com sucesso!",
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
