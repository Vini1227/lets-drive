package com.letsdrive.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.generated.resources.*
import com.letsdrive.app.model.TransportAvatarType
import com.letsdrive.app.model.VehicleCatalog
import com.letsdrive.app.ui.theme.*
import org.jetbrains.compose.resources.painterResource

/**
 * Logo oficial Let's Drive ("Sem desvios.") adaptado para tema escuro e claro.
 */
@Composable
fun LetsDriveBrandLogo(modifier: Modifier = Modifier) {
    val colors = LetsDriveThemeTokens.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(Res.drawable.ic_logo_ld),
                contentDescription = "Logo Let's Drive",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.size(width = 64.dp, height = 50.dp)
            )

            Spacer(Modifier.width(8.dp))

            Column {
                Text(
                    text = "LET’S",
                    color = colors.warmAccent,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    lineHeight = 27.sp
                )
                Text(
                    text = "DRIVE",
                    color = colors.accent,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                    lineHeight = 27.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = "Sem desvios.",
            color = colors.textSecondary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 4.6.sp
        )
    }
}

fun transportAvatarIcon(vehicleLabel: String): ImageVector {
    return when (VehicleCatalog.detectAvatarType(vehicleLabel)) {
        TransportAvatarType.CAR -> Icons.Default.DirectionsCar
        TransportAvatarType.MOTORCYCLE -> Icons.Default.TwoWheeler
        TransportAvatarType.PERSON -> Icons.Default.Person
    }
}

/**
 * Topo limpo com botão voltar opcional à esquerda e atalho de perfil à direita.
 */
@Composable
fun FigmaTopProfileBar(
    userName: String,
    vehicleOrRoleLabel: String,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    onProfileClick: () -> Unit = {}
) {
    val colors = LetsDriveThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBackButton) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .clickable { onBackClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Spacer(Modifier.size(44.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surface)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(22.dp))
                .clickable { onProfileClick() }
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = userName,
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 14.sp
                )
                Text(
                    text = vehicleOrRoleLabel,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 13.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = transportAvatarIcon(vehicleOrRoleLabel),
                    contentDescription = "Perfil",
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Botão primário padrão thumb-zone (52dp, gradiente sutil de brilho superior e raio 16dp).
 */
@Composable
fun LetsDrivePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    loadingText: String? = null,
    leadingIcon: ImageVector? = null
) {
    val colors = LetsDriveThemeTokens.colors
    val containerColor = if (enabled) colors.accent else colors.accent.copy(alpha = 0.45f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent)
                ),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(enabled = enabled && !isLoading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = colors.onAccent,
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                if (!loadingText.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = loadingText,
                        color = colors.onAccent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = colors.onAccent,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    color = colors.onAccent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Botão secundário limpo com alvo mínimo de toque confortável (48dp) e borda sutil.
 */
@Composable
fun LetsDriveSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    accentTinted: Boolean = false
) {
    val colors = LetsDriveThemeTokens.colors
    val borderColor = if (accentTinted) colors.accent.copy(alpha = 0.45f) else colors.borderStrong
    val bgColor = if (accentTinted) colors.accent.copy(alpha = 0.06f) else colors.surface
    val contentColor = if (accentTinted) colors.highlightText else colors.textPrimary
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Card padrão do sistema visual Let's Drive (bordas 20dp, padding 8pt e contorno sutil).
 */
@Composable
fun LetsDriveSurfaceCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    val border = BorderStroke(
        width = 1.dp,
        color = if (highlighted) colors.accent.copy(alpha = 0.45f) else colors.borderSubtle
    )
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            border = border,
            modifier = modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surface,
            border = border,
            modifier = modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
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

/**
 * Ilustração vetorial Figma ("Cuate") de participante entrando pelo código/mapa.
 */
@Composable
fun FigmaCuateIllustration(
    modifier: Modifier = Modifier,
    width: Dp = 196.dp,
    showGlow: Boolean = true
) {
    val colors = LetsDriveThemeTokens.colors
    val boxW = width.value
    val boxH = boxW * (230f / 210f)
    val gTop = 33.07f
    val gLeft = 16.67f
    val gWidth = 67.02f
    val gHeight = 33.98f

    Box(
        modifier = modifier.size(width = boxW.dp, height = boxH.dp),
        contentAlignment = Alignment.Center
    ) {
        if (showGlow) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
        Box(modifier = Modifier.fillMaxSize()) {
            FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_bg_complete), boxW, boxH, gTop, gLeft, gWidth, gHeight, 33.07f, 17.08f, 33.14f, 16.98f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_floor), boxW, boxH, gTop, gLeft, gWidth, gHeight, 66.86f, 16.61f, 33.07f, 16.98f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_plant), boxW, boxH, gTop, gLeft, gWidth, gHeight, 55.74f, 70.90f, 33.07f, 16.98f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_device), boxW, boxH, gTop, gLeft, gWidth, gHeight, 38.42f, 35.13f, 33.14f, 32.04f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.cuate_character), boxW, boxH, gTop, gLeft, gWidth, gHeight, 39.50f, 16.64f, 32.95f, 60.73f)
        }
    }
}

/**
 * Ilustração vetorial Figma ("Amico") isométrica do carro saindo do mapa no smartphone.
 */
@Composable
fun FigmaAmicoIllustration(
    modifier: Modifier = Modifier,
    width: Dp = 224.dp,
    showGlow: Boolean = true
) {
    val colors = LetsDriveThemeTokens.colors
    val boxW = width.value
    val boxH = boxW * (280.38f / 284.66f)
    val gTop = 35.47f
    val gLeft = 14.68f
    val gWidth = 70.81f
    val gHeight = 32.08f

    Box(
        modifier = modifier.size(width = boxW.dp, height = boxH.dp),
        contentAlignment = Alignment.Center
    ) {
        if (showGlow) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = if (colors.isDark) 0.17f else 0.12f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
        Box(modifier = Modifier.fillMaxSize()) {
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_building), boxW, boxH, gTop, gLeft, gWidth, gHeight, 42.81f, 17.46f, 44.76f, 17.63f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_floor), boxW, boxH, gTop, gLeft, gWidth, gHeight, 48.74f, 14.51f, 32.45f, 14.68f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_shadow), boxW, boxH, gTop, gLeft, gWidth, gHeight, 51.85f, 22.40f, 45.42f, 67.52f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_tree), boxW, boxH, gTop, gLeft, gWidth, gHeight, 44.41f, 74.36f, 47.35f, 16.72f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_bush), boxW, boxH, gTop, gLeft, gWidth, gHeight, 52.02f, 77.75f, 47.00f, 19.68f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_city_lights), boxW, boxH, gTop, gLeft, gWidth, gHeight, 40.59f, 77.44f, 44.82f, 17.54f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_clouds), boxW, boxH, gTop, gLeft, gWidth, gHeight, 36.05f, 36.68f, 60.73f, 35.79f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_sun), boxW, boxH, gTop, gLeft, gWidth, gHeight, 35.47f, 72.89f, 61.67f, 20.90f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_char_bottom), boxW, boxH, gTop, gLeft, gWidth, gHeight, 46.57f, 23.94f, 46.38f, 69.05f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_char_top), boxW, boxH, gTop, gLeft, gWidth, gHeight, 43.33f, 23.09f, 52.42f, 67.36f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_mobile), boxW, boxH, gTop, gLeft, gWidth, gHeight, 47.28f, 15.51f, 35.26f, 24.82f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_map), boxW, boxH, gTop, gLeft, gWidth, gHeight, 48.25f, 32.22f, 41.38f, 28.61f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_options), boxW, boxH, gTop, gLeft, gWidth, gHeight, 54.32f, 26.34f, 39.86f, 51.79f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_button), boxW, boxH, gTop, gLeft, gWidth, gHeight, 56.46f, 22.62f, 38.76f, 61.62f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_pin), boxW, boxH, gTop, gLeft, gWidth, gHeight, 41.05f, 61.71f, 52.18f, 28.84f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_road), boxW, boxH, gTop, gLeft, gWidth, gHeight, 57.19f, 37.75f, 33.58f, 15.08f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_car_shadow), boxW, boxH, gTop, gLeft, gWidth, gHeight, 57.61f, 59.90f, 36.04f, 16.40f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_car_interiors), boxW, boxH, gTop, gLeft, gWidth, gHeight, 56.03f, 65.06f, 38.91f, 17.78f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_car_back), boxW, boxH, gTop, gLeft, gWidth, gHeight, 56.17f, 67.51f, 38.04f, 16.32f)
            FigmaInsetSvgLayer(painterResource(Res.drawable.amico_car_front), boxW, boxH, gTop, gLeft, gWidth, gHeight, 57.20f, 60.84f, 36.67f, 25.73f)
        }
    }
}

/**
 * Tokens visuais unificados para campos de texto em estilo fintech (Dark e Light).
 */
@Composable
fun fintechTextFieldColors(): TextFieldColors {
    val colors = LetsDriveThemeTokens.colors
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.borderStrong,
        focusedContainerColor = colors.inputBg,
        unfocusedContainerColor = colors.inputBg,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.textSecondary,
        focusedPlaceholderColor = colors.textTertiary,
        unfocusedPlaceholderColor = colors.textTertiary,
        cursorColor = colors.accent
    )
}

/**
 * Slider minimalista padrão fintech/Uber (trilha fina contínua sem pontos ou barra vertical gigante do M3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FintechDistanceSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0.5f..15.0f,
    steps: Int = 28,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = LetsDriveThemeTokens.colors
    val activeTrack = if (enabled) colors.accent else colors.textTertiary
    val inactiveTrack = colors.borderStrong

    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        steps = steps,
        enabled = enabled,
        modifier = modifier,
        colors = SliderDefaults.colors(
            thumbColor = activeTrack,
            activeTrackColor = activeTrack,
            inactiveTrackColor = inactiveTrack
        ),
        thumb = {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(2.5.dp, activeTrack, CircleShape)
            )
        },
        track = { sliderState ->
            val fraction = if (valueRange.endInclusive > valueRange.start) {
                ((sliderState.value - valueRange.start) / (valueRange.endInclusive - valueRange.start))
                    .coerceIn(0f, 1f)
            } else {
                0f
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
            ) {
                val trackHeight = 4.dp.toPx()
                val topY = (size.height - trackHeight) / 2f
                val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                drawRoundRect(
                    color = inactiveTrack,
                    topLeft = Offset(0f, topY),
                    size = Size(size.width, trackHeight),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = activeTrack,
                    topLeft = Offset(0f, topY),
                    size = Size(size.width * fraction, trackHeight),
                    cornerRadius = corner
                )
            }
        }
    )
}
