package com.letsdrive.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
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
import com.letsdrive.app.generated.resources.*
import com.letsdrive.app.model.LatLng
import com.letsdrive.app.model.ParticipantRole
import com.letsdrive.app.model.Trip
import com.letsdrive.app.state.AppScreen
import com.letsdrive.app.ui.components.FigmaTopProfileBar
import com.letsdrive.app.ui.components.InteractiveRoadMapCanvas
import com.letsdrive.app.ui.theme.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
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
                    color = if (isCreatingRoute) Color.White else FigmaTextMuted,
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
                    color = if (!isCreatingRoute) Color.White else FigmaTextMuted,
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
    onSearchDestinationClick: () -> Unit,
    onEnterCodeClick: () -> Unit,
    onOpenActiveMapClick: () -> Unit,
    onNavigateMenu: (AppScreen) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 104.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FigmaTopProfileBar(
                userName = userHandle,
                vehicleOrRoleLabel = userVehicle,
                showBackButton = false,
                onProfileClick = { onNavigateMenu(AppScreen.PROFILE) }
            )

            Spacer(Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "Olá, $userName",
                    color = FigmaTextWhite,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Viaje em comboio vendo todos os veículos no mapa.",
                    color = FigmaTextMuted,
                    fontSize = 13.sp
                )
            }

            Spacer(Modifier.height(20.dp))

            if (hasActiveTrip) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(FigmaTealPrimary.copy(alpha = 0.16f))
                        .border(1.dp, FigmaTealPrimary.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
                        .clickable { onOpenActiveMapClick() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(FigmaNeonCyan)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Viagem em andamento • $activeTripCode",
                            color = FigmaNeonCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Rumo a $activeTripDestination",
                            color = FigmaTextWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Abrir mapa",
                        tint = FigmaTealPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.height(18.dp))
            }

            // Barra de busca estilo Uber/Maps
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(FigmaSheetBg)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .clickable { onSearchDestinationClick() }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Buscar destino",
                    tint = FigmaTealPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Para onde vocês vão?",
                    color = FigmaTextWhite.copy(alpha = 0.65f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.height(24.dp))

            HomeIllustrationCard(
                onClick = if (hasActiveTrip) onOpenActiveMapClick else onSearchDestinationClick
            )

            Spacer(Modifier.height(26.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = if (hasActiveTrip) onOpenActiveMapClick else onSearchDestinationClick,
                    colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(
                        imageVector = if (hasActiveTrip) Icons.Default.Map else Icons.Default.AddRoad,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasActiveTrip) "Voltar ao Mapa Ativo" else "Criar Nova Viagem",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onEnterCodeClick,
                    border = androidx.compose.foundation.BorderStroke(1.dp, FigmaTealPrimary.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = FigmaTealPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Entrar com Código ou QR",
                        color = FigmaTealPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun FigmaInsetSvgLayer(
    painter: Painter,
    boxWidthDp: Float,
    boxHeightDp: Float,
    groupTop: Float,
    groupLeft: Float,
    groupWidth: Float,
    groupHeight: Float,
    top: Float,
    right: Float,
    bottom: Float,
    left: Float
) {
    val xDp = ((left - groupLeft) / groupWidth) * boxWidthDp
    val yDp = ((top - groupTop) / groupHeight) * boxHeightDp
    val wDp = (((100f - right) - left) / groupWidth) * boxWidthDp
    val hDp = (((100f - bottom) - top) / groupHeight) * boxHeightDp

    Image(
        painter = painter,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier = Modifier
            .offset(x = xDp.dp, y = yDp.dp)
            .size(width = wDp.dp, height = hDp.dp)
    )
}

@Composable
private fun HomeIllustrationCard(onClick: () -> Unit) {
    val boxW = 210f
    val boxH = 230f
    val gTop = 33.07f
    val gLeft = 16.67f
    val gWidth = 67.02f
    val gHeight = 33.98f

    Box(
        modifier = Modifier
            .size(width = boxW.dp, height = boxH.dp)
            .clickable { onClick() }
    ) {
        FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_bg_complete), boxW, boxH, gTop, gLeft, gWidth, gHeight, 33.07f, 17.08f, 33.14f, 16.98f)
        FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_floor), boxW, boxH, gTop, gLeft, gWidth, gHeight, 66.86f, 16.61f, 33.07f, 16.98f)
        FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_plant), boxW, boxH, gTop, gLeft, gWidth, gHeight, 55.74f, 70.90f, 33.07f, 16.98f)
        FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_device), boxW, boxH, gTop, gLeft, gWidth, gHeight, 38.42f, 35.13f, 33.14f, 32.04f)
        FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_character), boxW, boxH, gTop, gLeft, gWidth, gHeight, 39.50f, 16.64f, 32.95f, 60.73f)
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
    var selectedRole by remember { mutableStateOf(defaultRole) }
    var showInviteHelperDialog by remember { mutableStateOf(false) }
    var pastedInviteInput by remember { mutableStateOf("") }
    var scanFeedback by remember { mutableStateOf<String?>(null) }
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TripFlowHeader(
            isCreatingRoute = false,
            onBack = { onNavigateMenu(AppScreen.HOME) },
            onSelectCreateRoute = onCreateNewRouteClick,
            onSelectJoinCode = {}
        )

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
                        color = FigmaTextWhite.copy(alpha = 0.35f),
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
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    focusedTextColor = FigmaTextWhite,
                    unfocusedTextColor = FigmaTextWhite
                ),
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

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Como você vai participar?",
                color = FigmaTextLightGray,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedRole == ParticipantRole.MOVING_VEHICLE,
                    onClick = { selectedRole = ParticipantRole.MOVING_VEHICLE },
                    label = { Text("Vou dirigindo", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FigmaTealPrimary.copy(alpha = 0.25f),
                        selectedLabelColor = FigmaTealPrimary,
                        selectedLeadingIconColor = FigmaTealPrimary
                    )
                )
                FilterChip(
                    selected = selectedRole == ParticipantRole.STATIONARY_HOST,
                    onClick = { selectedRole = ParticipantRole.STATIONARY_HOST },
                    label = { Text("Espero no destino", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FigmaTealPrimary.copy(alpha = 0.25f),
                        selectedLabelColor = FigmaTealPrimary,
                        selectedLeadingIconColor = FigmaTealPrimary
                    )
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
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

            Button(
                onClick = { onJoinTrip(tripCode, selectedRole) },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Entrando...", color = Color.White, fontWeight = FontWeight.Bold)
                } else {
                    Text("Entrar na Viagem", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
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
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FigmaTealPrimary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedPlaceholderColor = Color.White.copy(alpha = 0.45f),
                            unfocusedPlaceholderColor = Color.White.copy(alpha = 0.45f),
                            cursorColor = FigmaTealPrimary
                        ),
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
                    colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary)
                ) {
                    Text("Entrar Agora", color = Color.White)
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
    var selectedRole by remember { mutableStateOf(initialRole) }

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
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TripFlowHeader(
            isCreatingRoute = true,
            onBack = onBack,
            onSelectCreateRoute = {},
            onSelectJoinCode = { onNavigateMenu(AppScreen.JOIN_CODE) }
        )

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
                    Text("Minha localização atual", color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp)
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
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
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
                    Text("Digite rua, bairro, praia ou cidade...", color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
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
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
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
                        Text("Ex: Posto ou ponto de encontro", color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp)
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
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FigmaOrangeLogo,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1D1D1D))
                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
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
                        text = "Nenhum endereço sugerido — tente incluir a cidade (ex: Ponta Verde, Maceió)",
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
                                color = Color.White.copy(alpha = 0.06f),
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
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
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
                Text(
                    text = "Seu papel na viagem",
                    color = FigmaTextWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedRole == ParticipantRole.MOVING_VEHICLE,
                        onClick = { selectedRole = ParticipantRole.MOVING_VEHICLE },
                        label = { Text("Vou dirigindo", fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = selectedRole == ParticipantRole.STATIONARY_HOST,
                        onClick = { selectedRole = ParticipantRole.STATIONARY_HOST },
                        label = { Text("Vou esperar no local", fontSize = 12.sp) }
                    )
                }

                Spacer(Modifier.height(12.dp))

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
                Slider(
                    value = maxDistanceKm,
                    onValueChange = { maxDistanceKm = it },
                    valueRange = 0.5f..15.0f,
                    steps = 28,
                    colors = SliderDefaults.colors(
                        thumbColor = FigmaTealPrimary,
                        activeTrackColor = FigmaTealPrimary
                    )
                )

                if (showTripNameField) {
                    OutlinedTextField(
                        value = tripName,
                        onValueChange = { tripName = it },
                        label = { Text("Nome da viagem (opcional)", fontSize = 11.sp) },
                        placeholder = {
                            Text("Ex: Comboio Praia / Família", color = Color.White.copy(alpha = 0.4f), fontSize = 12.sp)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FigmaTealPrimary,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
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
                    selectedRole,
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
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Criando sala...", color = Color.White, fontWeight = FontWeight.Bold)
            } else {
                Text("Criar Sala da Viagem", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
    var copiedFeedback by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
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
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(FigmaSheetBg)
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Sala criada!",
                color = FigmaNeonCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Rumo a ${trip.destinationName}",
                color = FigmaTextWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (trip.name.isNotBlank() && trip.name != "Rota até ${trip.destinationName}") {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = trip.name,
                    color = FigmaTextMuted,
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(18.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(FigmaDarkBg.copy(alpha = 0.55f))
                    .clickable {
                        clipboardManager.setText(AnnotatedString(trip.inviteCode))
                        copiedFeedback = true
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copiar código",
                    tint = FigmaTealPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = trip.inviteCode,
                    color = FigmaTextWhite,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (copiedFeedback) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Código copiado para a área de transferência!",
                    color = FigmaTealPrimary,
                    fontSize = 11.sp
                )
            }

            Spacer(Modifier.height(16.dp))

            QrCodeGraphic(
                inviteCode = trip.inviteCode,
                modifier = Modifier.size(185.dp)
            )

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(FigmaDarkBg.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Participantes na sala (${trip.participants.size})",
                    color = FigmaNeonCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                trip.participants.forEach { participant ->
                    Text(
                        text = "• ${participant.displayName} (${participant.vehicleLabel})",
                        color = FigmaTextWhite,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Button(
                onClick = onOpenMapClick,
                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Abrir Mapa em Tempo Real", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                border = androidx.compose.foundation.BorderStroke(1.dp, FigmaTealPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, tint = FigmaTealPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Compartilhar Convite", color = FigmaTealPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(8.dp))

            TextButton(onClick = onCancelTripClick) {
                Text("Cancelar esta viagem", color = FigmaDangerRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
            .clip(RoundedCornerShape(12.dp))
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
