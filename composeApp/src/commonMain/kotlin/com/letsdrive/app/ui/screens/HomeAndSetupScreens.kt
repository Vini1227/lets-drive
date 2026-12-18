package com.letsdrive.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.data.location.PlaceSuggestion
import com.letsdrive.app.data.location.RouteMetrics
import com.letsdrive.app.data.location.RouteSearchService
import com.letsdrive.app.data.share.InviteShareMessages
import com.letsdrive.app.data.share.PlatformShareAndQr
import com.letsdrive.app.data.share.QrCodeEncoder
import com.letsdrive.app.model.HistoricalTripItem
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.Trip
import com.letsdrive.app.state.AppScreen
import com.letsdrive.app.ui.components.FigmaAmicoIllustration
import com.letsdrive.app.ui.components.FigmaCuateIllustration
import com.letsdrive.app.ui.components.FigmaTopProfileBar
import com.letsdrive.app.ui.components.FintechDistanceSlider
import com.letsdrive.app.ui.components.InteractiveRoadMapCanvas
import com.letsdrive.app.ui.components.LetsDrivePrimaryButton
import com.letsdrive.app.ui.components.LetsDriveSecondaryButton
import com.letsdrive.app.ui.components.LetsDriveSurfaceCard
import com.letsdrive.app.ui.components.fintechTextFieldColors
import com.letsdrive.app.ui.components.transportAvatarIcon
import com.letsdrive.app.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Cabeçalho compartilhado e limpo para o fluxo de iniciar ou entrar em uma viagem.
 */
@Composable
private fun TripFlowHeader(
    isCreatingRoute: Boolean,
    onBack: () -> Unit,
    onSelectCreateRoute: () -> Unit,
    onSelectJoinCode: () -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Nova Viagem",
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCreatingRoute) colors.accent else Color.Transparent)
                    .clickable { onSelectCreateRoute() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Criar Rota",
                    color = if (isCreatingRoute) colors.onAccent else colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (!isCreatingRoute) colors.accent else Color.Transparent)
                    .clickable { onSelectJoinCode() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Usar Código / QR",
                    color = if (!isCreatingRoute) colors.onAccent else colors.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Tela Inicial limpa: busca rápida de destino, entrada na sala e ilustração Figma do comboio.
 */
@Composable
fun HomeScreen(
    userName: String,
    userHandle: String,
    userVehicle: String,
    hasActiveTrip: Boolean = false,
    activeTripCode: String = "",
    activeTripDestination: String = "",
    recentTrips: List<HistoricalTripItem> = emptyList(),
    onSearchDestinationClick: () -> Unit,
    onEnterCodeClick: () -> Unit,
    onOpenActiveMapClick: () -> Unit,
    onRepeatTripClick: (HistoricalTripItem) -> Unit = {},
    onNavigateMenu: (AppScreen) -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    val recentDestinations = remember(recentTrips) {
        recentTrips
            .filter { it.destinationAddress.isNotBlank() }
            .distinctBy { it.destinationAddress.trim().lowercase() }
            .take(2)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
    ) {
        FigmaTopProfileBar(
            userName = userHandle,
            vehicleOrRoleLabel = userVehicle,
            showBackButton = false,
            onProfileClick = { onNavigateMenu(AppScreen.PROFILE) }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 12.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Olá, $userName",
                    color = colors.textPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = "Combine o trajeto e siga junto no mapa.",
                    color = colors.textSecondary,
                    fontSize = 14.sp
                )
            }

            if (hasActiveTrip) {
                Surface(
                    onClick = onOpenActiveMapClick,
                    shape = RoundedCornerShape(20.dp),
                    color = colors.accentSoft,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Viagem em andamento • $activeTripCode",
                                color = colors.highlightText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Rumo a $activeTripDestination",
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Mapa",
                            color = colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Voltar ao mapa",
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Barra de busca principal estilo Uber (ação única para criar rota / comboio)
            Surface(
                onClick = onSearchDestinationClick,
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderStrong),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Buscar destino",
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Para onde vamos?",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Defina o destino e crie o comboio",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Ação complementar única: Entrar em uma sala existente via código ou QR
            Surface(
                onClick = onEnterCodeClick,
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Entrar em uma sala",
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Digite o código ou escaneie o QR Code do grupo",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (recentDestinations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Recentes",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                    recentDestinations.forEach { item ->
                        val cleanDestination = RouteSearchService.sanitizeUserFacingAddress(
                            item.destinationAddress,
                            fallback = "Destino"
                        )
                        val cleanOrigin = RouteSearchService.sanitizeUserFacingAddress(
                            item.originAddress,
                            fallback = ""
                        )
                        Surface(
                            onClick = { onRepeatTripClick(item) },
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surface,
                            border = BorderStroke(1.dp, colors.borderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cleanDestination,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (cleanOrigin.isNotBlank()) {
                                        Text(
                                            text = "De $cleanOrigin",
                                            color = colors.textSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Repetir destino",
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                LetsDriveSurfaceCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FigmaAmicoIllustration(
                            width = 108.dp,
                            showGlow = true
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Comboio em tempo real",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Todos os veículos na mesma rota com avisos automáticos.",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            } else {
                LetsDriveSurfaceCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        FigmaAmicoIllustration(
                            width = 188.dp,
                            showGlow = true
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Viaje em comboio sem desvios",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Crie uma rota ou entre com o código do grupo para acompanhar todos em tempo real.",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tela para entrar em viagem via Código ou QR Code com ilustração Figma Cuate.
 */
@Composable
fun JoinCodeScreen(
    userHandle: String,
    userVehicle: String,
    defaultRole: ParticipantRole,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    onJoinTrip: (code: String, role: ParticipantRole) -> Unit,
    onCreateNewRouteClick: () -> Unit,
    onNavigateMenu: (AppScreen) -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    var tripCode by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(ParticipantRole.MOVING_VEHICLE) }
    var showInviteHelperDialog by remember { mutableStateOf(false) }
    var pastedInviteInput by remember { mutableStateOf("") }
    var scanFeedback by remember { mutableStateOf<String?>(null) }
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TripFlowHeader(
            isCreatingRoute = false,
            onBack = { onNavigateMenu(AppScreen.HOME) },
            onSelectCreateRoute = onCreateNewRouteClick,
            onSelectJoinCode = {}
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FigmaCuateIllustration(
                width = 184.dp,
                showGlow = true
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = "Entrar em um comboio",
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Participe inserindo o código ou lendo o QR Code do grupo.",
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(Modifier.height(20.dp))

            LetsDriveSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                Text(
                    text = "Código da sala",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = tripCode,
                    onValueChange = {
                        tripCode = it.uppercase()
                        onClearError()
                    },
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp
                    ),
                    placeholder = {
                        Text(
                            text = "#AB12CD34",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 16.sp,
                            letterSpacing = 2.sp
                        )
                    },
                    trailingIcon = {
                        if (tripCode.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    tripCode = ""
                                    onClearError()
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Limpar",
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fintechTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (scanFeedback != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = scanFeedback.orEmpty(),
                        color = colors.highlightText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.danger.copy(alpha = 0.14f))
                            .border(1.dp, colors.danger.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = errorMessage,
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Como você vai entrar?",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.inputBg)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple(ParticipantRole.MOVING_VEHICLE, "Motorista", Icons.Default.DirectionsCar),
                        Triple(ParticipantRole.STATIONARY_HOST, "Acompanhante", Icons.Default.Visibility)
                    ).forEach { (roleOption, label, icon) ->
                        val isSelected = selectedRole == roleOption
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) colors.accent else Color.Transparent)
                                .clickable { selectedRole = roleOption },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) colors.onAccent else colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = label,
                                color = if (isSelected) colors.onAccent else colors.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
                if (selectedRole == ParticipantRole.STATIONARY_HOST) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Só acompanha o comboio ao vivo no mapa, sem rota própria ou alertas.",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }

                Spacer(Modifier.height(20.dp))

                LetsDrivePrimaryButton(
                    text = if (selectedRole == ParticipantRole.STATIONARY_HOST) "Acompanhar Viagem" else "Entrar na Viagem",
                    isLoading = isLoading,
                    loadingText = "Entrando...",
                    enabled = !isLoading,
                    onClick = { onJoinTrip(tripCode, selectedRole) }
                )

                Spacer(Modifier.height(12.dp))

                LetsDriveSecondaryButton(
                    text = "Escanear QR Code",
                    leadingIcon = Icons.Default.QrCodeScanner,
                    accentTinted = true,
                    enabled = !isLoading,
                    onClick = {
                        PlatformShareAndQr.launchQrScanner(
                            onCodeDetected = { detected ->
                                tripCode = detected
                                scanFeedback = "Código $detected lido com sucesso!"
                                onJoinTrip(detected, selectedRole)
                            },
                            onFallbackNeeded = {
                                pastedInviteInput = clipboardManager.getText()?.text.orEmpty()
                                showInviteHelperDialog = true
                            }
                        )
                    }
                )

                Spacer(Modifier.height(4.dp))

                TextButton(
                    onClick = {
                        pastedInviteInput = clipboardManager.getText()?.text.orEmpty()
                        showInviteHelperDialog = true
                    },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .heightIn(min = 44.dp)
                ) {
                    Text(
                        text = "Ou colar texto/link de convite",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    if (showInviteHelperDialog) {
        val extractedPreview = QrCodeEncoder.extractInviteCode(pastedInviteInput)
        AlertDialog(
            onDismissRequest = { showInviteHelperDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Colar Link ou Convite",
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Cole abaixo a mensagem ou link recebido:",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pastedInviteInput,
                        onValueChange = { pastedInviteInput = it },
                        placeholder = { Text("Ex: letsdrive://join/AB12CD34", fontSize = 12.sp) },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        colors = fintechTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (extractedPreview != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Código extraído: $extractedPreview",
                            color = colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val codeToUse = extractedPreview ?: pastedInviteInput.trim()
                        if (codeToUse.isNotBlank()) {
                            tripCode = codeToUse
                            scanFeedback = "Convite aplicado: $codeToUse"
                            showInviteHelperDialog = false
                            onJoinTrip(codeToUse, selectedRole)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("Entrar Agora", color = colors.onAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showInviteHelperDialog = false },
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("Fechar", color = colors.textSecondary)
                }
            }
        )
    }
}

/**
 * Tela de Busca de Origem/Destino estilo Uber/Maps com conector visual de trajeto e prévia no mapa.
 */
@Composable
fun ConfirmRouteScreen(
    userHandle: String,
    userVehicle: String,
    initialTripName: String = "",
    initialOrigin: String,
    initialDestination: String,
    initialMaxDistanceKm: Double,
    initialRole: ParticipantRole,
    initialExtraStop: String? = null,
    currentUserLocation: LatLng = LatLng(-9.6498, -35.7089),
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    onConfirmRoute: (
        tripName: String,
        origin: String,
        destination: String,
        extraStop: String?,
        maxDistKm: Double,
        role: ParticipantRole,
        explicitOriginCoords: LatLng?,
        explicitDestCoords: LatLng?,
        explicitStopCoords: LatLng?
    ) -> Unit,
    onBack: () -> Unit,
    onNavigateMenu: (AppScreen) -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    var tripName by remember(initialTripName, initialOrigin, initialDestination, initialExtraStop) { mutableStateOf(initialTripName) }
    var showTripNameField by remember(initialTripName, initialOrigin, initialDestination, initialExtraStop) { mutableStateOf(initialTripName.isNotBlank()) }
    var origin by remember(initialTripName, initialOrigin, initialDestination, initialExtraStop) { mutableStateOf(initialOrigin) }
    var destination by remember(initialTripName, initialOrigin, initialDestination, initialExtraStop) { mutableStateOf(initialDestination) }
    var extraStop by remember(initialTripName, initialOrigin, initialDestination, initialExtraStop) { mutableStateOf(initialExtraStop.orEmpty()) }
    var showExtraStop by remember(initialTripName, initialOrigin, initialDestination, initialExtraStop) { mutableStateOf(!initialExtraStop.isNullOrBlank()) }
    var activeSearchTarget by remember(initialDestination) { mutableStateOf<String?>(if (initialDestination.isBlank()) "dest" else null) }
    var showSuggestionsList by remember { mutableStateOf(false) }
    var isSearchingPlaces by remember { mutableStateOf(false) }
    var isResolvingGpsOrigin by remember { mutableStateOf(false) }

    var selectedOriginCoords by remember(initialOrigin) { mutableStateOf<LatLng?>(null) }
    var selectedDestCoords by remember(initialDestination) { mutableStateOf<LatLng?>(null) }
    var selectedStopCoords by remember(initialExtraStop) { mutableStateOf<LatLng?>(null) }

    var maxDistanceKm by remember { mutableStateOf(initialMaxDistanceKm.toFloat()) }

    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val routeSearchService = remember { RouteSearchService() }
    var placeSuggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var routeMetrics by remember { mutableStateOf<RouteMetrics?>(null) }

    val activeQuery = when (activeSearchTarget) {
        "origin" -> origin
        "stop" -> extraStop
        "dest" -> destination
        else -> ""
    }

    LaunchedEffect(activeSearchTarget, activeQuery, showSuggestionsList) {
        val target = activeSearchTarget
        if (target == null || !showSuggestionsList) {
            isSearchingPlaces = false
            return@LaunchedEffect
        }
        val clean = activeQuery.trim()
        if (clean.length >= 2) {
            isSearchingPlaces = true
            kotlinx.coroutines.delay(280L)
        } else {
            isSearchingPlaces = false
        }
        placeSuggestions = routeSearchService.searchPlaces(clean, proximity = currentUserLocation)
        isSearchingPlaces = false
    }

    LaunchedEffect(origin, destination, extraStop, showExtraStop, selectedOriginCoords, selectedDestCoords, selectedStopCoords) {
        if (destination.trim().length < 2) {
            routeMetrics = null
            return@LaunchedEffect
        }
        val stopOrNull = if (showExtraStop) extraStop.trim().takeIf { it.isNotBlank() } else null
        val oCoords = selectedOriginCoords
        val dCoords = selectedDestCoords
        val sCoords = selectedStopCoords

        if (oCoords != null && dCoords != null && (stopOrNull == null || sCoords != null)) {
            routeMetrics = routeSearchService.calculateRouteByCoordinates(
                originCoords = oCoords,
                destCoords = dCoords,
                stopCoords = sCoords,
                stopAddress = stopOrNull
            )
            return@LaunchedEffect
        }

        val allCached = routeSearchService.isAddressCachedOrPreset(origin) &&
            routeSearchService.isAddressCachedOrPreset(destination) &&
            (stopOrNull == null || routeSearchService.isAddressCachedOrPreset(stopOrNull))
        kotlinx.coroutines.delay(if (allCached) 150L else 700L)
        routeMetrics = routeSearchService.calculateRoute(
            originText = origin,
            destinationText = destination,
            extraStopText = stopOrNull,
            fallbackOriginCoords = currentUserLocation
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TripFlowHeader(
            isCreatingRoute = true,
            onBack = onBack,
            onSelectCreateRoute = {},
            onSelectJoinCode = { onNavigateMenu(AppScreen.JOIN_CODE) }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 4.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Card principal de Endereços com conector visual Origem -> Destino
            LetsDriveSurfaceCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Coluna visual do conector vertical (● — ●)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors.textSecondary)
                        )
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(48.dp)
                                .background(colors.borderStrong)
                        )
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = origin,
                            onValueChange = {
                                origin = it
                                selectedOriginCoords = null
                                activeSearchTarget = "origin"
                                showSuggestionsList = true
                            },
                            label = { Text("Origem", fontSize = 11.sp) },
                            placeholder = {
                                Text("Minha localização atual", fontSize = 12.sp)
                            },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (origin.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                origin = ""
                                                selectedOriginCoords = null
                                                activeSearchTarget = "origin"
                                                showSuggestionsList = true
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Limpar origem",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (!isResolvingGpsOrigin) {
                                                isResolvingGpsOrigin = true
                                                coroutineScope.launch {
                                                    val addr = routeSearchService.reverseGeocode(currentUserLocation)
                                                    origin = addr
                                                    selectedOriginCoords = currentUserLocation
                                                    routeSearchService.registerKnownPlace(addr, currentUserLocation)
                                                    showSuggestionsList = false
                                                    isResolvingGpsOrigin = false
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        if (isResolvingGpsOrigin) {
                                            CircularProgressIndicator(
                                                color = colors.accent,
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                Icons.Default.MyLocation,
                                                contentDescription = "Usar meu GPS",
                                                tint = colors.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = fintechTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        activeSearchTarget = "origin"
                                        showSuggestionsList = true
                                    }
                                }
                        )

                        OutlinedTextField(
                            value = destination,
                            onValueChange = {
                                destination = it
                                selectedDestCoords = null
                                activeSearchTarget = "dest"
                                showSuggestionsList = true
                                onClearError()
                            },
                            label = { Text("Destino", fontSize = 11.sp) },
                            placeholder = {
                                Text("Digite rua, bairro, praia ou cidade...", fontSize = 12.sp)
                            },
                            trailingIcon = {
                                if (destination.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            destination = ""
                                            selectedDestCoords = null
                                            activeSearchTarget = "dest"
                                            showSuggestionsList = true
                                        },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Limpar destino",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = fintechTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { state ->
                                    if (state.isFocused) {
                                        activeSearchTarget = "dest"
                                        showSuggestionsList = true
                                    }
                                }
                        )
                    }
                }

                if (showExtraStop) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = extraStop,
                        onValueChange = {
                            extraStop = it
                            selectedStopCoords = null
                            activeSearchTarget = "stop"
                            showSuggestionsList = true
                        },
                        label = { Text("Parada intermediária (opcional)", fontSize = 11.sp) },
                        placeholder = {
                            Text("Ex: Posto ou ponto de encontro", fontSize = 12.sp)
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.AddLocationAlt,
                                contentDescription = null,
                                tint = colors.warmAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    extraStop = ""
                                    selectedStopCoords = null
                                    showExtraStop = false
                                    if (activeSearchTarget == "stop") showSuggestionsList = false
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Remover parada",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fintechTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { state ->
                                if (state.isFocused) {
                                    activeSearchTarget = "stop"
                                    showSuggestionsList = true
                                }
                            }
                    )
                } else {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            showExtraStop = true
                            activeSearchTarget = "stop"
                            showSuggestionsList = true
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = colors.highlightText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Adicionar parada intermediária",
                            color = colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Lista limpa de resultados de busca estilo Uber/Maps
            if (showSuggestionsList && activeSearchTarget != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
                ) {
                    if (isSearchingPlaces) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = colors.accent,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Text("Buscando endereços...", color = colors.textSecondary, fontSize = 12.sp)
                        }
                    }

                    if (placeSuggestions.isEmpty() && !isSearchingPlaces && activeQuery.trim().length >= 3) {
                        Text(
                            text = "Nenhum endereço sugerido — tente incluir bairro e cidade",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    } else {
                        placeSuggestions.forEachIndexed { idx, suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable {
                                        val targetField = activeSearchTarget
                                        when (targetField) {
                                            "origin" -> origin = suggestion.fullAddress
                                            "stop" -> extraStop = suggestion.fullAddress
                                            else -> destination = suggestion.fullAddress
                                        }
                                        showSuggestionsList = false
                                        focusManager.clearFocus()

                                        if (suggestion.mapboxId != null) {
                                            when (targetField) {
                                                "origin" -> selectedOriginCoords = null
                                                "stop" -> selectedStopCoords = null
                                                else -> selectedDestCoords = null
                                            }
                                            coroutineScope.launch {
                                                val resolvedCoords = routeSearchService.resolveSuggestionCoordinates(
                                                    suggestion = suggestion,
                                                    proximity = currentUserLocation
                                                )
                                                routeSearchService.registerKnownPlace(suggestion.fullAddress, resolvedCoords)
                                                when (targetField) {
                                                    "origin" -> selectedOriginCoords = resolvedCoords
                                                    "stop" -> selectedStopCoords = resolvedCoords
                                                    else -> selectedDestCoords = resolvedCoords
                                                }
                                            }
                                        } else {
                                            routeSearchService.registerKnownPlace(suggestion.fullAddress, suggestion.coordinates)
                                            when (targetField) {
                                                "origin" -> selectedOriginCoords = suggestion.coordinates
                                                "stop" -> selectedStopCoords = suggestion.coordinates
                                                else -> selectedDestCoords = suggestion.coordinates
                                            }
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Place,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = suggestion.title,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = suggestion.subtitle,
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (idx < placeSuggestions.lastIndex) {
                                HorizontalDivider(
                                    color = colors.borderSubtle,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Resumo da rota calculada + prévia no mapa
            routeMetrics?.let { metrics ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.accentSoft)
                        .border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.Route,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = metrics.mainHighwayName,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${metrics.distanceKm} km • ~${metrics.durationMinutes} min",
                        color = colors.highlightText,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(20.dp))
                ) {
                    InteractiveRoadMapCanvas(
                        participants = emptyList(),
                        isSimulatingSeparation = false,
                        focusedParticipantId = null,
                        selectedMeetingPointName = null,
                        destinationName = destination.substringBefore(",").trim().ifBlank { "Destino" },
                        originCoordinates = metrics.originCoordinates,
                        destinationCoordinates = metrics.destinationCoordinates,
                        intermediateStopName = metrics.intermediateStopAddress,
                        intermediateStopCoordinates = metrics.intermediateStopCoordinates,
                        routeGeometry = metrics.routeGeometry,
                        maxSeparationDistanceKm = ((maxDistanceKm * 10).roundToInt() / 10.0),
                        interactiveGestures = false,
                        showMapControls = false,
                        onSelectParticipant = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Configurações da viagem: destaque no valor numérico da distância máxima
            LetsDriveSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Distância máxima de alerta",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = "${(maxDistanceKm * 10).roundToInt() / 10.0} km",
                        color = colors.highlightText,
                        fontSize = 22.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(Modifier.height(8.dp))

                FintechDistanceSlider(
                    value = maxDistanceKm,
                    onValueChange = { maxDistanceKm = it },
                    valueRange = 0.5f..15.0f,
                    steps = 28,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showTripNameField) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = tripName,
                        onValueChange = { tripName = it },
                        label = { Text("Nome da viagem (opcional)", fontSize = 11.sp) },
                        placeholder = {
                            Text("Ex: Comboio Praia / Família", fontSize = 12.sp)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fintechTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    TextButton(
                        onClick = { showTripNameField = true },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = "+ Dar um nome à viagem (opcional)",
                            color = colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.danger.copy(alpha = 0.14f))
                        .border(1.dp, colors.danger.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = errorMessage,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            LetsDrivePrimaryButton(
                text = "Criar Sala da Viagem",
                isLoading = isLoading,
                loadingText = "Criando sala...",
                enabled = !isLoading,
                onClick = {
                    onClearError()
                    focusManager.clearFocus()
                    val roundedDist = (maxDistanceKm * 10).roundToInt() / 10.0
                    val activeStop = extraStop.trim().takeIf { showExtraStop && it.isNotBlank() }
                    onConfirmRoute(
                        tripName,
                        origin,
                        destination,
                        activeStop,
                        roundedDist,
                        ParticipantRole.MOVING_VEHICLE,
                        selectedOriginCoords,
                        selectedDestCoords,
                        if (activeStop != null) selectedStopCoords else null
                    )
                }
            )
        }
    }
}

/**
 * Tela de Sala Criada (Peak-End Moment): confirmação celebratória, QR Code destacado e convite rápido.
 */
@Composable
fun RoomCreatedScreen(
    trip: Trip,
    userHandle: String,
    userVehicle: String,
    onOpenMapClick: () -> Unit,
    onShareInviteClick: () -> Unit = {},
    onCancelTripClick: () -> Unit,
    onNavigateMenu: (AppScreen) -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    var copiedFeedback by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .navigationBarsPadding()
    ) {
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Badge celebratório Peak-End
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.accentSoft)
                            .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Sala pronta para o comboio",
                            color = colors.highlightText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = "Rumo a ${trip.destinationName}",
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    if (trip.name.isNotBlank() && trip.name != "Rota até ${trip.destinationName}") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = trip.name,
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    // Código grande em monospace com confirmação tátil ao tocar
                    Surface(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(trip.inviteCode))
                            copiedFeedback = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (copiedFeedback) colors.accent else colors.borderSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = trip.inviteCode,
                                color = colors.textPrimary,
                                fontSize = 28.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 4.sp
                            )
                            Spacer(Modifier.width(12.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (copiedFeedback) colors.accent else colors.accentSoft)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (copiedFeedback) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = "Copiar código",
                                        tint = if (copiedFeedback) colors.onAccent else colors.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (copiedFeedback) "Copiado!" else "Copiar",
                                        color = if (copiedFeedback) colors.onAccent else colors.highlightText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    // QR Code com brilho radial sutil ao fundo
                    Box(
                        modifier = Modifier
                            .size(212.dp)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f),
                                        Color.Transparent
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        QrCodeGraphic(
                            inviteCode = trip.inviteCode,
                            modifier = Modifier
                                .size(192.dp)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(18.dp))
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    // Participantes na sala com ícone real do transporte
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Participantes (${trip.participants.size})",
                                color = colors.highlightText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            trip.participants.forEach { participant ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(colors.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = transportAvatarIcon(participant.vehicleLabel),
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "${participant.displayName} • ${participant.vehicleLabel}",
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    LetsDrivePrimaryButton(
                        text = "Abrir Mapa da Viagem",
                        leadingIcon = Icons.Default.Map,
                        onClick = onOpenMapClick
                    )

                    Spacer(Modifier.height(12.dp))

                    LetsDriveSecondaryButton(
                        text = "Compartilhar Convite",
                        leadingIcon = Icons.Default.Share,
                        onClick = {
                            val inviteMsg = InviteShareMessages.buildInviteText(
                                inviteCode = trip.inviteCode,
                                destinationName = trip.destinationName,
                                inviteLink = trip.inviteLink
                            )
                            clipboardManager.setText(AnnotatedString(inviteMsg))
                            copiedFeedback = true
                            onShareInviteClick()
                        }
                    )

                    Spacer(Modifier.height(4.dp))

                    TextButton(
                        onClick = onCancelTripClick,
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = "Cancelar esta viagem",
                            color = colors.danger,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QrCodeGraphic(
    inviteCode: String,
    modifier: Modifier = Modifier
) {
    val payload = remember(inviteCode) { QrCodeEncoder.buildQrPayload(inviteCode) }
    val matrix = remember(payload) { QrCodeEncoder.encodeVersion2EccL(payload) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val grid = matrix.size
            val cellSize = size.width / grid.toFloat()
            val bleed = 0.5f

            for (r in 0 until grid) {
                for (c in 0 until grid) {
                    if (matrix[r][c]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(c * cellSize, r * cellSize),
                            size = Size(cellSize + bleed, cellSize + bleed)
                        )
                    }
                }
            }
        }
    }
}
