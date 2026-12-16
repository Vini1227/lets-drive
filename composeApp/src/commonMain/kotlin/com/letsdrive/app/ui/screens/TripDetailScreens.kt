package com.letsdrive.app.ui.screens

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.model.HistoricalTripItem
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.state.AppScreen
import com.letsdrive.app.ui.components.FigmaTopProfileBar
import com.letsdrive.app.ui.components.MapTileLoader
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
    var selectedHistoryItem by remember { mutableStateOf<HistoricalTripItem?>(null) }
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

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Viagens Recentes",
                    color = FigmaTextWhite,
                    fontSize = 15.sp,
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
                        tint = FigmaTealPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Atualizar",
                        color = FigmaTealPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            if (recentTrips.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(FigmaSheetBg)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(FigmaTealPrimary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = FigmaTealPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Nenhuma viagem ainda",
                        color = FigmaTextWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Quando você criar ou participar de uma viagem em comboio, o histórico de rotas aparecerá aqui.",
                        color = FigmaTextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = { onNavigateMenu(AppScreen.CONFIRM_ROUTE) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddRoad,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Criar Nova Viagem",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                recentTrips.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 21.dp, vertical = 10.dp)
                    ) {
                        // Data e nome no canto superior direito
                        val headerMeta = buildList {
                            if (item.tripName.isNotBlank() && item.tripName != "Rota até ${item.destinationAddress}") {
                                add(item.tripName)
                            }
                            add(item.dateLabel)
                            if (item.inviteCode.isNotBlank()) add(item.inviteCode)
                        }.joinToString(" • ")
                        Text(
                            text = headerMeta,
                            color = FigmaTextSubtle,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(end = 6.dp, bottom = 4.dp)
                        )

                        val isCurrentActiveTrip = item.inviteCode.isNotBlank() &&
                            item.inviteCode.equals(activeTripCode, ignoreCase = true)
                        val isRejoinableRemote = !isCurrentActiveTrip &&
                            item.status == "ACTIVE" &&
                            isSupabaseConnected &&
                            item.inviteCode.isNotBlank()
                        val isActiveTrip = isCurrentActiveTrip || isRejoinableRemote
                        val isCancelledTrip = item.status == "CANCELLED"
                        val statusLabel = when {
                            isCurrentActiveTrip -> "Em Andamento • Mapa"
                            isRejoinableRemote -> "Sala Ativa • Entrar"
                            isCancelledTrip -> "Viagem Cancelada"
                            else -> "Viagem Concluída"
                        }
                        val statusColor = when {
                            isActiveTrip -> FigmaTealPrimary
                            isCancelledTrip -> FigmaDangerRed
                            else -> FigmaTextWhite
                        }
                        val statusIcon = when {
                            isActiveTrip -> Icons.Default.DirectionsCar
                            isCancelledTrip -> Icons.Default.Cancel
                            else -> Icons.Default.CheckCircle
                        }

                        // Card bg white 16% opacity, rounded 7px
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .then(
                                    if (isActiveTrip) {
                                        Modifier.border(1.dp, FigmaTealPrimary.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { selectedHistoryItem = item }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Linha 1: Origem + Tag de Status
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = item.originAddress,
                                            color = FigmaTextWhite,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Light,
                                            maxLines = 1
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = statusLabel,
                                            color = statusColor,
                                            fontSize = 10.sp,
                                            fontWeight = if (isActiveTrip) FontWeight.Bold else FontWeight.Medium
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Icon(
                                            imageVector = statusIcon,
                                            contentDescription = null,
                                            tint = statusColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }

                                Spacer(Modifier.height(10.dp))

                                // Linha 2: Destino com pin verde-água (#10CEAB)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.WhereToVote,
                                        contentDescription = null,
                                        tint = FigmaTealPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = item.destinationAddress,
                                        color = FigmaTextWhite,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Light
                                    )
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
            val modalTitle = item.tripName.takeIf {
                it.isNotBlank() && it != "Rota até ${item.destinationAddress}"
            } ?: item.destinationAddress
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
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
                                Text("Abrir Mapa Ao Vivo", color = Color.White, fontWeight = FontWeight.Bold)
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
                                Text("Reentrar na Sala ${item.inviteCode}", color = Color.White, fontWeight = FontWeight.Bold)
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
                                Text("Repetir esta Rota", color = Color.White, fontWeight = FontWeight.Bold)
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
    isSupabaseConnected: Boolean = false,
    supabaseProjectUrl: String = "",
    isCurrentUserHost: Boolean = true,
    hasActiveRemoteTrip: Boolean = false,
    isDemoModeEnabled: Boolean = false,
    onUpdateMaxDistance: (Double) -> Unit,
    onToggleSharingLocation: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit = {},
    onToggleDemoMode: (Boolean) -> Unit = {},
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

            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Configurações de Sincronização",
                    color = FigmaTextWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Ajuste os alertas geoespaciais e permissões de localização.",
                    color = FigmaTextMuted,
                    fontSize = 12.sp
                )

                Spacer(Modifier.height(22.dp))

                // Card 1: Distância Máxima antes da Notificação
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
                            Text(
                                text = "Distância Máxima p/ Alerta",
                                color = FigmaTextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${(sliderVal * 10).roundToInt() / 10.0} km",
                                color = FigmaNeonCyan,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Usa consultas geoespaciais no PostgreSQL + PostGIS (geography(Point, 4326), ST_Distance e ST_DWithin) para disparar um alerta assim que a distância entre participantes ultrapassar este valor.",
                            color = FigmaTextMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        val canAdjustThreshold = !hasActiveRemoteTrip || isCurrentUserHost
                        Slider(
                            value = sliderVal,
                            enabled = canAdjustThreshold,
                            onValueChange = {
                                sliderVal = it
                                onUpdateMaxDistance((it * 10).roundToInt() / 10.0)
                            },
                            valueRange = 0.5f..15.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = FigmaTealPrimary,
                                activeTrackColor = FigmaTealPrimary
                            )
                        )
                        if (!canAdjustThreshold) {
                            Text(
                                text = "Durante uma viagem ativa, apenas o anfitrião da sala pode alterar o limite do grupo.",
                                color = FigmaTextSubtle,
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

                // Card 3: Status da Conexão Supabase PostGIS + Menu Desenvolvedor recolhido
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
                            Text(
                                text = "Banco Geoespacial (PostGIS)",
                                color = FigmaTextWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isSupabaseConnected) FigmaMintLogo else FigmaOrangeLogo)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isSupabaseConnected) "Conectado" else "Modo Local",
                                    color = if (isSupabaseConnected) FigmaMintLogo else FigmaOrangeLogo,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isSupabaseConnected)
                                "Conectado ao Supabase (PostGIS ativo). O Mapa de Ruas, Busca e Rotas já são gratuitos e funcionam sem chave de API."
                            else
                                "Modo Local ativo: o Mapa de Ruas, Busca e Rotas já funcionam gratuitamente sem chave de API. Para sincronizar vários celulares em tempo real, conecte um projeto gratuito do Supabase.",
                            color = FigmaTextMuted,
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
                            Text("Conectar Supabase PostGIS", color = FigmaTextWhite, fontWeight = FontWeight.Bold)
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
                                    shape = RoundedCornerShape(7.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FigmaTealPrimary,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedLabelColor = FigmaTealPrimary,
                                        unfocusedLabelColor = FigmaTextMuted,
                                        cursorColor = FigmaTealPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = keyInput,
                                    onValueChange = { keyInput = it },
                                    label = { Text("Anon Public Key (eyJ...)", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(7.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = FigmaTealPrimary,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedLabelColor = FigmaTealPrimary,
                                        unfocusedLabelColor = FigmaTextMuted,
                                        cursorColor = FigmaTealPrimary
                                    ),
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
                                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary)
                            ) {
                                Text("Salvar e Conectar", color = Color.White)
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
    var roleInput by remember(userRole) { mutableStateOf(userRole) }
    var savedBanner by remember { mutableStateOf(false) }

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
                    .background(Color(0xFFD9D9D9)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PersonOutline,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(44.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
            ) {
                Text(
                    text = "Seu Nome no Mapa",
                    color = FigmaTextWhite,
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
                    shape = RoundedCornerShape(7.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FigmaTealPrimary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = FigmaTealPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Identificação (Ex: Fiat Uno, A pé, Em Casa)",
                    color = FigmaTextWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = vehicleInput,
                    onValueChange = {
                        vehicleInput = it
                        savedBanner = false
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(7.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FigmaTealPrimary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = FigmaTealPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(18.dp))

                Text(
                    text = "Modo de Uso Principal",
                    color = FigmaTextWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))

                ParticipantRole.entries.forEach { role ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (roleInput == role) FigmaTealPrimary.copy(alpha = 0.2f) else FigmaSheetBg
                            )
                            .clickable {
                                roleInput = role
                                if (role == ParticipantRole.STATIONARY_HOST && vehicleInput == "Fiat Uno") {
                                    vehicleInput = "Em Casa (Aguardando)"
                                }
                            }
                            .padding(12.dp)
                    ) {
                        RadioButton(
                            selected = roleInput == role,
                            onClick = { roleInput = role },
                            colors = RadioButtonDefaults.colors(selectedColor = FigmaTealPrimary)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = role.label,
                            color = FigmaTextWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(FigmaTealPrimary)
                        .clickable {
                            onSaveProfile(nameInput, vehicleInput, roleInput)
                            savedBanner = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Salvar Perfil",
                        color = FigmaTextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (savedBanner) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Perfil atualizado com sucesso!",
                        color = FigmaTealPrimary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
