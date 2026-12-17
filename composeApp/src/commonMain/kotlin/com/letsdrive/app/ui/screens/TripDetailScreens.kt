package com.letsdrive.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.model.HistoricalTripItem
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.state.AppScreen
import com.letsdrive.app.ui.components.FigmaCuateIllustration
import com.letsdrive.app.ui.components.FigmaTopProfileBar
import com.letsdrive.app.ui.components.FintechDistanceSlider
import com.letsdrive.app.ui.components.LetsDrivePrimaryButton
import com.letsdrive.app.ui.components.LetsDriveSecondaryButton
import com.letsdrive.app.ui.components.LetsDriveSurfaceCard
import com.letsdrive.app.ui.components.MapTileLoader
import com.letsdrive.app.ui.components.VehicleSelectorField
import com.letsdrive.app.ui.components.fintechTextFieldColors
import com.letsdrive.app.ui.components.transportAvatarIcon
import com.letsdrive.app.ui.theme.*
import kotlin.math.roundToInt

/**
 * Tela 8: Histórico de Viagens Recentes com estado vazio ilustrado e cards limpos em 8pt grid.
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
                    .padding(bottom = 112.dp)
            ) {
                Spacer(Modifier.height(12.dp))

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
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onRefreshHistory() }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Atualizar histórico",
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Atualizar",
                            color = colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                if (recentTrips.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FigmaCuateIllustration(
                                width = 172.dp,
                                showGlow = true
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                text = "Nenhuma viagem ainda",
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Quando você criar ou participar de um comboio, suas rotas ficam salvas aqui para repetir com um toque.",
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(20.dp))
                            LetsDrivePrimaryButton(
                                text = "Criar Nova Viagem",
                                leadingIcon = Icons.Default.AddRoad,
                                onClick = { onNavigateMenu(AppScreen.CONFIRM_ROUTE) }
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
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
                                shape = RoundedCornerShape(20.dp),
                                color = colors.surface,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isActiveTrip) colors.accent.copy(alpha = 0.55f) else colors.borderSubtle
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Linha superior: data + código em monospace à esquerda, status + excluir à direita
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        ) {
                                            Text(
                                                text = item.dateLabel,
                                                color = colors.textSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (item.inviteCode.isNotBlank()) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(colors.surfaceElevated)
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = item.inviteCode,
                                                        color = colors.textPrimary,
                                                        fontSize = 11.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .clickable { onDeleteTripClick(item.id) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteOutline,
                                                        contentDescription = "Excluir do histórico",
                                                        tint = colors.textTertiary,
                                                        modifier = Modifier.size(18.dp)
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
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.textSecondary)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(1.5.dp)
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
            val cleanModalOrigin = RouteSearchService.sanitizeUserFacingAddress(
                item.originAddress,
                fallback = "Minha localização"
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
                containerColor = colors.surface,
                shape = RoundedCornerShape(24.dp),
                title = {
                    Column {
                        Text(
                            text = modalTitle,
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = buildList {
                                add(modalStatus)
                                add(item.dateLabel)
                                if (item.inviteCode.isNotBlank()) add(item.inviteCode)
                            }.joinToString(" • "),
                            color = if (isCurrentActive || isRejoinableRemote) colors.highlightText else colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Origem: $cleanModalOrigin",
                                color = colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.WhereToVote,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Destino: $cleanModalDestination",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = if (isCurrentActive) {
                                "Esta sala está ativa agora. Você pode voltar ao mapa ao vivo."
                            } else {
                                "Repetir esta rota abre a tela de configuração para você revisar antes de criar uma nova sala."
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )

                        Spacer(Modifier.height(4.dp))

                        if (isCurrentActive) {
                            LetsDrivePrimaryButton(
                                text = "Abrir Mapa Ao Vivo",
                                onClick = {
                                    selectedHistoryItem = null
                                    onOpenActiveMapClick()
                                }
                            )
                        } else if (isRejoinableRemote) {
                            LetsDrivePrimaryButton(
                                text = "Reentrar na Sala ${item.inviteCode}",
                                onClick = {
                                    selectedHistoryItem = null
                                    onRejoinTripClick(item)
                                }
                            )
                            LetsDriveSecondaryButton(
                                text = "Repetir como Nova Rota",
                                accentTinted = true,
                                onClick = {
                                    selectedHistoryItem = null
                                    onRepeatTripClick(item)
                                }
                            )
                        } else {
                            LetsDrivePrimaryButton(
                                text = "Repetir esta Rota",
                                onClick = {
                                    selectedHistoryItem = null
                                    onRepeatTripClick(item)
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = {
                                    selectedHistoryItem = null
                                    onDeleteTripClick(item.id)
                                },
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text("Excluir do Histórico", color = colors.danger, fontSize = 12.sp)
                            }
                            TextButton(
                                onClick = { selectedHistoryItem = null },
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text("Fechar", color = colors.textSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                },
                confirmButton = {}
            )
        }
    }
}

@Composable
private fun SettingsSectionIconBadge(
    icon: ImageVector,
    tintColor: Color? = null,
    bgColor: Color? = null
) {
    val colors = LetsDriveThemeTokens.colors
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bgColor ?: colors.accentSoft),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tintColor ?: colors.accent,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Tela 9: Aba "Ajustes" padronizada no sistema 8pt, cards 20dp e ícones contextuais.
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
    val colors = LetsDriveThemeTokens.colors
    var sliderVal by remember(maxSeparationDistanceKm) { mutableStateOf(maxSeparationDistanceKm.toFloat()) }
    var showDeveloperOptions by remember { mutableStateOf(false) }
    var showDbDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf(supabaseProjectUrl) }
    var keyInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 112.dp)
        ) {
            FigmaTopProfileBar(
                userName = userHandle,
                vehicleOrRoleLabel = userVehicle,
                showBackButton = true,
                onBackClick = { onNavigateMenu(AppScreen.HOME) },
                onProfileClick = { onNavigateMenu(AppScreen.PROFILE) }
            )

            Column(
                modifier = Modifier.padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ajustes",
                        color = colors.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Aparência, alertas do grupo e privacidade.",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }

                // Card 0: Aparência (Escuro / Claro / Sistema)
                LetsDriveSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsSectionIconBadge(icon = Icons.Default.Palette)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Aparência",
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tema visual do app e do mapa.",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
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
                                    .height(40.dp)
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

                // Card 1: Distância máxima de alerta
                LetsDriveSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            SettingsSectionIconBadge(icon = Icons.Default.Radar)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Distância máxima de alerta",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "${(sliderVal * 10).roundToInt() / 10.0} km",
                            color = colors.highlightText,
                            fontSize = 20.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Avise automaticamente quando algum veículo se distanciar além deste limite na rota.",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(12.dp))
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
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Durante uma viagem ativa, apenas o anfitrião da sala pode alterar este limite.",
                            color = colors.textTertiary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                // Card 2: Compartilhamento de Localização em Tempo Real
                LetsDriveSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        ) {
                            SettingsSectionIconBadge(icon = Icons.Default.MyLocation)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Compartilhar Minha Posição",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Permite que seu grupo acompanhe seu deslocamento no mapa.",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                        Switch(
                            checked = isSharingLocation,
                            onCheckedChange = onToggleSharingLocation,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.accent
                            )
                        )
                    }
                }

                // Card 3: Notificações Nativas & Voz
                LetsDriveSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        ) {
                            SettingsSectionIconBadge(icon = Icons.Default.NotificationsActive)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Notificações Nativas de Alerta",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Receba alertas quando alguém se afastar ou definir ponto de reencontro.",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                        Switch(
                            checked = areNotificationsEnabled,
                            onCheckedChange = onToggleNotifications,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.accent
                            )
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = colors.borderSubtle)
                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        ) {
                            SettingsSectionIconBadge(icon = Icons.Default.RecordVoiceOver)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Voz na Navegação e Avisos",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Falar curvas, chegada e avisos em português.",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                        Switch(
                            checked = isVoiceGuidanceEnabled,
                            onCheckedChange = onToggleVoiceGuidance,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.accent
                            )
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    OutlinedButton(
                        onClick = onTestNotification,
                        border = BorderStroke(1.dp, colors.warmAccent.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = colors.warmAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Disparar Notificação de Teste",
                            color = colors.warmAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Card 4: Status da Sincronização + Menu Avançado recolhido
                LetsDriveSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsSectionIconBadge(
                                icon = if (isSupabaseConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                tintColor = if (isSupabaseConnected) colors.accent else colors.warmAccent,
                                bgColor = if (isSupabaseConnected) colors.accentSoft else colors.warmAccent.copy(alpha = 0.14f)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Sincronização em Grupo",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (isSupabaseConnected) colors.accentSoft else colors.warmAccent.copy(alpha = 0.14f)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isSupabaseConnected) colors.accent else colors.warmAccent)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isSupabaseConnected) "Conectado" else "Modo Local",
                                color = if (isSupabaseConnected) colors.highlightText else colors.warmAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (isSupabaseConnected) {
                            "Serviço em nuvem ativo para acompanhar participantes e avisos em tempo real."
                        } else {
                            "Modo local ativo. Para sincronizar vários aparelhos em tempo real, conecte suas credenciais em Opções de Desenvolvedor."
                        },
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showDeveloperOptions = !showDeveloperOptions }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Opções de Desenvolvedor",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Icon(
                            imageVector = if (showDeveloperOptions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (showDeveloperOptions) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Modo Demo (Botão Simular)",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Exibe o atalho Simular no mapa para testar desvios",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = isDemoModeEnabled,
                                onCheckedChange = onToggleDemoMode,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = colors.warmAccent
                                )
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Cache Offline do Mapa",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${MapTileLoader.diskCachedTileCount} blocos salvos em disco",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            OutlinedButton(
                                onClick = { MapTileLoader.clearCache() },
                                border = BorderStroke(1.dp, colors.borderStrong),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 40.dp)
                            ) {
                                Text(
                                    text = "Limpar",
                                    color = colors.textPrimary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showDbDialog = true },
                            border = BorderStroke(1.dp, colors.accent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Text(
                                text = if (isSupabaseConnected) "Sobrescrever Credenciais" else "Conectar Manualmente",
                                color = colors.highlightText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (showDbDialog) {
                    AlertDialog(
                        onDismissRequest = { showDbDialog = false },
                        containerColor = colors.surface,
                        shape = RoundedCornerShape(24.dp),
                        title = {
                            Text(
                                text = "Configurar Sincronização em Nuvem",
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Column {
                                Text(
                                    "1. Crie um projeto gratuito em supabase.com\n" +
                                        "2. No SQL Editor do painel, execute o arquivo supabase/schema.sql\n" +
                                        "3. Em Project Settings → API, copie a Project URL e a Anon Public Key abaixo:",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    label = { Text("Project URL (https://xyz.supabase.co)", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fintechTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = keyInput,
                                    onValueChange = { keyInput = it },
                                    label = { Text("Anon Public Key (eyJ...)", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fintechTextFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    onUpdateSupabaseCredentials(urlInput, keyInput)
                                    showDbDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text("Salvar e Conectar", color = colors.onAccent, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { showDbDialog = false },
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text("Cancelar", color = colors.textSecondary)
                            }
                        }
                    )
                }

                Spacer(Modifier.height(4.dp))

                // Botão Sair da Conta claro e acessível (48dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.danger.copy(alpha = 0.10f))
                        .border(1.dp, colors.danger.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable { onLogoutClick() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Sair da Conta",
                        color = colors.danger,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Tela 10: Aba "Você" com identidade ao vivo do veículo/transporte, card limpo e feedback ao salvar.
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
            .background(colors.canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FigmaTopProfileBar(
                userName = userName,
                vehicleOrRoleLabel = userVehicle,
                showBackButton = true,
                onBackClick = { onNavigateMenu(AppScreen.HOME) },
                onProfileClick = {}
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(Modifier.height(4.dp))

                // Hero Card de Identidade com ícone dinâmico (Carro / Moto / Pessoa)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            colors.accent.copy(alpha = if (colors.isDark) 0.24f else 0.16f),
                                            Color.Transparent
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentSoft)
                                    .border(1.5.dp, colors.accent.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = transportAvatarIcon(vehicleInput),
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = nameInput.ifBlank { "Motorista" },
                            color = colors.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = vehicleInput.ifBlank { "Selecione seu veículo" },
                            color = colors.highlightText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Card de Formulário em 8pt grid
                LetsDriveSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                    Text(
                        text = "Nome exibido no mapa",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = {
                            nameInput = it
                            savedBanner = false
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fintechTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = "Veículo ou modo no mapa",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    VehicleSelectorField(
                        vehicleLabel = vehicleInput,
                        onVehicleChange = {
                            vehicleInput = it
                            savedBanner = false
                        }
                    )
                }

                LetsDrivePrimaryButton(
                    text = "Salvar Alterações",
                    leadingIcon = Icons.Default.Check,
                    onClick = {
                        onSaveProfile(nameInput, vehicleInput, ParticipantRole.MOVING_VEHICLE)
                        savedBanner = true
                    }
                )

                AnimatedVisibility(visible = savedBanner) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Perfil atualizado com sucesso!",
                            color = colors.highlightText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
