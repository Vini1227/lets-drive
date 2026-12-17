package com.letsdrive.app.ui.components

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
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.generated.resources.Res
import com.letsdrive.app.generated.resources.ic_logo_ld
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
            .padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBackButton) {
            Box(
                modifier = Modifier
                    .size(40.dp)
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
            Spacer(Modifier.size(40.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surface)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(22.dp))
                .clickable { onProfileClick() }
                .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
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
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PersonOutline,
                    contentDescription = "Perfil",
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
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
