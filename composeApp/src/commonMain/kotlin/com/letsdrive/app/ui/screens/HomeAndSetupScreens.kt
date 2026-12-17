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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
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
import com.letsdrive.app.ui.components.FigmaTopProfileBar
import com.letsdrive.app.ui.components.FintechDistanceSlider
import com.letsdrive.app.ui.components.InteractiveRoadMapCanvas
import com.letsdrive.app.ui.components.fintechTextFieldColors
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(FigmaSheetBg)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = FigmaTextWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Nova Viagem",
                color = FigmaTextWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(14.dp))

        val onAccent = LetsDriveThemeTokens.colors.onAccent
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(FigmaSheetBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isCreatingRoute) FigmaTealPrimary else Color.Transparent)
                    .clickable { onSelectCreateRoute() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Criar Rota",
                    color = if (isCreatingRoute) onAccent else FigmaTextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (!isCreatingRoute) FigmaTealPrimary else Color.Transparent)
                    .clickable { onSelectJoinCode() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Usar Código / QR",
                    color = if (!isCreatingRoute) onAccent else FigmaTextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Tela Inicial limpa: busca rápida de destino, card de viagem ativa e atalhos claros.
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
                .padding(top = 18.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Olá, $userName",
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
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
                    shape = RoundedCornerShape(16.dp),
                    color = colors.accentSoft,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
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
                shape = RoundedCornerShape(16.dp),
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
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Buscar destino",
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Para onde vamos?",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Defina o destino e crie o comboio",
                            color = colors.textTertiary,
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Ação complementar única: Entrar em uma sala existente via código ou QR
            Surface(
                onClick = onEnterCodeClick,
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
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
                        color = colors.textTertiary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                    recentDestinations.forEach { item ->
                        Surface(
                            onClick = { onRepeatTripClick(item) },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.destinationAddress,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.originAddress.isNotBlank()) {
                                        Text(
                                            text = "De ${item.originAddress}",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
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
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShareLocation,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Compartilhe o código da sala para acompanhar todos os carros em tempo real.",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Tela para entrar em viagem via Código ou QR Code (tela cheia limpa).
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
    var tripCode by remember { mutableStateOf("") }
    var showInviteHelperDialog by remember { mutableStateOf(false) }
    var pastedInviteInput by remember { mutableStateOf("") }
    var scanFeedback by remember { mutableStateOf<String?>(null) }
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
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
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(FigmaSheetBg)
                .padding(18.dp)
        ) {
            Text(
                text = "Código da sala",
                color = FigmaTextWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = tripCode,
                onValueChange = {
                    tripCode = it.uppercase()
                    onClearError()
                },
                placeholder = {
                    Text(
                        text = "Ex: #AB12CD34",
                        fontSize = 13.sp
                    )
                },
                trailingIcon = {
                    if (tripCode.isNotEmpty()) {
                        IconButton(onClick = {
                            tripCode = ""
                            onClearError()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpar", tint = FigmaTextMuted)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = fintechTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            if (scanFeedback != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = scanFeedback.orEmpty(),
                    color = FigmaNeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(FigmaDangerRed.copy(alpha = 0.16f))
                        .border(1.dp, FigmaDangerRed.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = FigmaDangerRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = errorMessage,
                        color = FigmaTextWhite,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            val joinOnAccent = LetsDriveThemeTokens.colors.onAccent
            Button(
                onClick = { onJoinTrip(tripCode, ParticipantRole.MOVING_VEHICLE) },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = joinOnAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Entrando...", color = joinOnAccent, fontWeight = FontWeight.Bold)
                } else {
                    Text("Entrar na Viagem", color = joinOnAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = {
                    PlatformShareAndQr.launchQrScanner(
                        onCodeDetected = { detected ->
                            tripCode = detected
                            scanFeedback = "Código $detected lido com sucesso!"
                            onJoinTrip(detected, ParticipantRole.MOVING_VEHICLE)
                        },
                        onFallbackNeeded = {
                            pastedInviteInput = clipboardManager.getText()?.text.orEmpty()
                            showInviteHelperDialog = true
                        }
                    )
                },
                border = androidx.compose.foundation.BorderStroke(1.dp, FigmaTealPrimary.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = null,
                    tint = FigmaTealPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Escanear QR Code pela Câmera", color = FigmaTealPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }

            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = {
                    pastedInviteInput = clipboardManager.getText()?.text.orEmpty()
                    showInviteHelperDialog = true
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    text = "Ou colar texto/link de convite",
                    color = FigmaTextMuted,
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
            containerColor = FigmaSheetBg,
            title = {
                Text("Colar Link ou Convite", color = FigmaTextWhite, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    Text(
                        text = "Cole abaixo a mensagem ou link recebido no WhatsApp:",
                        color = FigmaTextMuted,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pastedInviteInput,
                        onValueChange = { pastedInviteInput = it },
                        placeholder = { Text("Ex: letsdrive://join/AB12CD34", fontSize = 12.sp) },
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        colors = fintechTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (extractedPreview != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Código extraído: $extractedPreview",
                            color = FigmaNeonCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                val modalBtnTextColor = LetsDriveThemeTokens.colors.onAccent
                Button(
                    onClick = {
                        val codeToUse = extractedPreview ?: pastedInviteInput.trim()
                        if (codeToUse.isNotBlank()) {
                            tripCode = codeToUse
                            scanFeedback = "Convite aplicado: $codeToUse"
                            showInviteHelperDialog = false
                            onJoinTrip(codeToUse, ParticipantRole.MOVING_VEHICLE)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary)
                ) {
                    Text("Entrar Agora", color = modalBtnTextColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showInviteHelperDialog = false }) {
                    Text("Fechar", color = FigmaTextMuted)
                }
            }
        )
    }
}

/**
 * Tela de Busca de Origem/Destino estilo Uber/Maps com Photon + Nominatim em tempo real.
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
            .background(FigmaDarkBg)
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
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(6.dp))

        // Card principal de Endereços (Origem, Parada opcional, Destino)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(FigmaSheetBg)
                .padding(14.dp)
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
                leadingIcon = {
                    Icon(Icons.Default.TripOrigin, contentDescription = null, tint = FigmaNeonCyan, modifier = Modifier.size(18.dp))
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
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Limpar origem", tint = FigmaTextMuted, modifier = Modifier.size(16.dp))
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
                            modifier = Modifier.size(34.dp)
                        ) {
                            if (isResolvingGpsOrigin) {
                                CircularProgressIndicator(color = FigmaTealPrimary, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.MyLocation, contentDescription = "Usar meu GPS", tint = FigmaTealPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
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

            Spacer(Modifier.height(10.dp))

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
                leadingIcon = {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = FigmaTealPrimary, modifier = Modifier.size(20.dp))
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
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Limpar destino", tint = FigmaTextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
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

            if (showExtraStop) {
                Spacer(Modifier.height(10.dp))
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
                        Icon(Icons.Default.AddLocationAlt, contentDescription = null, tint = FigmaOrangeLogo, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                extraStop = ""
                                selectedStopCoords = null
                                showExtraStop = false
                                if (activeSearchTarget == "stop") showSuggestionsList = false
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Remover parada", tint = FigmaTextMuted, modifier = Modifier.size(16.dp))
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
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
                TextButton(
                    onClick = {
                        showExtraStop = true
                        activeSearchTarget = "stop"
                        showSuggestionsList = true
                    },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = FigmaTealPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Adicionar parada intermediária", color = FigmaTealPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Lista vertical limpa de resultados de busca estilo Uber/Maps
        if (showSuggestionsList && activeSearchTarget != null) {
            Spacer(Modifier.height(10.dp))
            val suggestionsColors = LetsDriveThemeTokens.colors
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(suggestionsColors.surfaceElevated)
                    .border(1.dp, suggestionsColors.borderSubtle, RoundedCornerShape(14.dp))
            ) {
                if (isSearchingPlaces) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = FigmaTealPrimary,
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Buscando endereços...", color = FigmaTextMuted, fontSize = 12.sp)
                    }
                }

                if (placeSuggestions.isEmpty() && !isSearchingPlaces && activeQuery.trim().length >= 3) {
                    Text(
                        text = "Nenhum endereço sugerido — tente incluir bairro e cidade",
                        color = FigmaTextMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                } else {
                    placeSuggestions.forEachIndexed { idx, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    routeSearchService.registerKnownPlace(suggestion.fullAddress, suggestion.coordinates)
                                    when (activeSearchTarget) {
                                        "origin" -> {
                                            origin = suggestion.fullAddress
                                            selectedOriginCoords = suggestion.coordinates
                                        }
                                        "stop" -> {
                                            extraStop = suggestion.fullAddress
                                            selectedStopCoords = suggestion.coordinates
                                        }
                                        else -> {
                                            destination = suggestion.fullAddress
                                            selectedDestCoords = suggestion.coordinates
                                        }
                                    }
                                    showSuggestionsList = false
                                    focusManager.clearFocus()
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(FigmaTealPrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Place,
                                    contentDescription = null,
                                    tint = FigmaTealPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = suggestion.title,
                                    color = FigmaTextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = suggestion.subtitle,
                                    color = FigmaTextMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (idx < placeSuggestions.lastIndex) {
                            HorizontalDivider(
                                color = LetsDriveThemeTokens.colors.borderSubtle,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Resumo discreto da rota calculada
        routeMetrics?.let { metrics ->
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(FigmaTealPrimary.copy(alpha = 0.14f))
                    .border(1.dp, FigmaTealPrimary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Icon(Icons.Default.Route, contentDescription = null, tint = FigmaTealPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = metrics.mainHighwayName,
                        color = FigmaTextWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${metrics.distanceKm} km • ~${metrics.durationMinutes} min",
                    color = FigmaNeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(175.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, LetsDriveThemeTokens.colors.borderSubtle, RoundedCornerShape(14.dp))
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

        Spacer(Modifier.height(14.dp))

        // Configurações enxutas da viagem
        Card(
            colors = CardDefaults.cardColors(containerColor = FigmaSheetBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Alerta de afastamento máximo",
                        color = FigmaTextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${(maxDistanceKm * 10).roundToInt() / 10.0} km",
                        color = FigmaNeonCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.height(6.dp))
                FintechDistanceSlider(
                    value = maxDistanceKm,
                    onValueChange = { maxDistanceKm = it },
                    valueRange = 0.5f..15.0f,
                    steps = 28,
                    modifier = Modifier.fillMaxWidth()
                )

                if (showTripNameField) {
                    OutlinedTextField(
                        value = tripName,
                        onValueChange = { tripName = it },
                        label = { Text("Nome da viagem (opcional)", fontSize = 11.sp) },
                        placeholder = {
                            Text("Ex: Comboio Praia / Família", fontSize = 12.sp)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fintechTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    TextButton(
                        onClick = { showTripNameField = true },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = "+ Dar um nome à viagem (opcional)",
                            color = FigmaTealPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FigmaDangerRed.copy(alpha = 0.16f))
                    .border(1.dp, FigmaDangerRed.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = FigmaDangerRed, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(text = errorMessage, color = FigmaTextWhite, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }

        Spacer(Modifier.height(18.dp))

        val confirmOnAccent = LetsDriveThemeTokens.colors.onAccent
        Button(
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
            },
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(52.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = confirmOnAccent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Criando sala...", color = confirmOnAccent, fontWeight = FontWeight.Bold)
            } else {
                Text("Criar Sala da Viagem", color = confirmOnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        }
    }
}

/**
 * Tela de Sala Criada com Código + QR Code e compartilhamento limpo.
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Convite da viagem",
                        color = colors.highlightText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Rumo a ${trip.destinationName}",
                        color = colors.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    if (trip.name.isNotBlank() && trip.name != "Rota até ${trip.destinationName}") {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = trip.name,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    Surface(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(trip.inviteCode))
                            copiedFeedback = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copiar código",
                                tint = colors.accent,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = trip.inviteCode,
                                color = colors.textPrimary,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp
                            )
                        }
                    }

                    if (copiedFeedback) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Código copiado para a área de transferência",
                            color = colors.highlightText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    QrCodeGraphic(
                        inviteCode = trip.inviteCode,
                        modifier = Modifier
                            .size(188.dp)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(18.dp))
                    )

                    Spacer(Modifier.height(18.dp))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Participantes (${trip.participants.size})",
                                color = colors.highlightText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            trip.participants.forEach { participant ->
                                Text(
                                    text = "• ${participant.displayName} (${participant.vehicleLabel})",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Button(
                        onClick = onOpenMapClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text(
                            text = "Abrir Mapa da Viagem",
                            color = colors.onAccent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            val inviteMsg = InviteShareMessages.buildInviteText(
                                inviteCode = trip.inviteCode,
                                destinationName = trip.destinationName,
                                inviteLink = trip.inviteLink
                            )
                            clipboardManager.setText(AnnotatedString(inviteMsg))
                            copiedFeedback = true
                            onShareInviteClick()
                        },
                        border = BorderStroke(1.dp, colors.borderStrong),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Compartilhar Convite",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    TextButton(onClick = onCancelTripClick) {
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
