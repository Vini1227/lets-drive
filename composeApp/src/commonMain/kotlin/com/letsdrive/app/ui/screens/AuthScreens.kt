package com.letsdrive.app.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.ui.components.FigmaAmicoIllustration
import com.letsdrive.app.ui.components.LetsDriveBrandLogo
import com.letsdrive.app.ui.components.LetsDrivePrimaryButton
import com.letsdrive.app.ui.components.LetsDriveSecondaryButton
import com.letsdrive.app.ui.components.LetsDriveSurfaceCard
import com.letsdrive.app.ui.components.VehicleSelectorField
import com.letsdrive.app.ui.components.fintechTextFieldColors
import com.letsdrive.app.ui.theme.*

/**
 * Tela 1: Boas-vindas com Logo "LET'S DRIVE - Sem desvios.", ilustração Figma e ações na thumb zone.
 */
@Composable
fun WelcomeScreen(
    onLoginClick: () -> Unit,
    onRegisterClick: () -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    onQuickGuestLogin: (name: String, vehicle: String) -> Unit = { _, _ -> }
) {
    val colors = LetsDriveThemeTokens.colors
    var showQuickLoginDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(16.dp))

        LetsDriveBrandLogo()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            FigmaAmicoIllustration(
                width = 232.dp,
                showGlow = true
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Siga junto no mapa em tempo real,\nsem perder ninguém no caminho.",
                color = colors.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!errorMessage.isNullOrBlank()) {
                AuthFeedbackBanner(
                    message = errorMessage,
                    isError = true,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            LetsDrivePrimaryButton(
                text = "Começar rápido",
                leadingIcon = Icons.Default.Bolt,
                isLoading = isLoading,
                loadingText = "Conectando...",
                enabled = !isLoading,
                onClick = {
                    onClearError()
                    showQuickLoginDialog = true
                }
            )

            Spacer(Modifier.height(12.dp))

            LetsDriveSecondaryButton(
                text = "Entrar com e-mail",
                enabled = !isLoading,
                onClick = onLoginClick
            )

            Spacer(Modifier.height(8.dp))

            TextButton(
                onClick = onRegisterClick,
                enabled = !isLoading,
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text(
                    text = "Criar conta com e-mail",
                    color = colors.highlightText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showQuickLoginDialog) {
        QuickGuestLoginDialog(
            onDismiss = { showQuickLoginDialog = false },
            onConfirm = { guestName, guestVehicle ->
                showQuickLoginDialog = false
                onQuickGuestLogin(guestName, guestVehicle)
            }
        )
    }
}

@Composable
private fun AuthFeedbackBanner(
    message: String,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LetsDriveThemeTokens.colors
    val tint = if (isError) colors.danger else colors.accent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isError) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = message,
            color = if (isError) colors.textPrimary else colors.highlightText,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun QuickGuestLoginDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, vehicle: String) -> Unit
) {
    var guestName by remember { mutableStateOf("") }
    var guestVehicle by remember { mutableStateOf("") }
    val colors = LetsDriveThemeTokens.colors

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Entrada rápida",
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "Informe como deseja aparecer no mapa e qual veículo vai usar.",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Seu nome",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = guestName,
                    onValueChange = { guestName = it },
                    placeholder = {
                        Text("Ex: Anderson / Caio", fontSize = 12.sp)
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
                    vehicleLabel = guestVehicle,
                    onVehicleChange = { guestVehicle = it },
                    compact = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(guestName, guestVehicle.ifBlank { "Meu Veículo" }) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text("Entrar Agora", color = colors.onAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text("Cancelar", color = colors.textSecondary)
            }
        }
    )
}

/**
 * Tela 2: Login com e-mail dentro de surface card limpo e 8pt grid.
 */
@Composable
fun LoginScreen(
    onLoginSuccess: (String) -> Unit,
    onNavigateToRegister: () -> Unit,
    onBack: () -> Unit,
    errorMessage: String? = null,
    infoMessage: String? = null,
    isLoading: Boolean = false,
    onClearError: () -> Unit = {},
    onLoginWithEmail: (email: String, pass: String) -> Unit = { _, _ -> },
    onQuickGuestLogin: (name: String, vehicle: String) -> Unit = { _, _ -> },
    onResetPassword: (email: String) -> Unit = {}
) {
    val colors = LetsDriveThemeTokens.colors
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var showQuickLoginDialog by remember { mutableStateOf(false) }
    var resetEmailInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        LetsDriveBrandLogo()

        Spacer(Modifier.height(24.dp))

        LetsDriveSurfaceCard(
            modifier = Modifier.widthIn(max = 380.dp),
            contentPadding = PaddingValues(20.dp)
        ) {
            Text(
                text = "Entre na sua conta",
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Sincronize suas viagens e seu veículo em qualquer aparelho.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(16.dp))
                AuthFeedbackBanner(message = errorMessage, isError = true)
            }

            if (!infoMessage.isNullOrBlank()) {
                Spacer(Modifier.height(16.dp))
                AuthFeedbackBanner(message = infoMessage, isError = false)
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "E-mail",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it
                    onClearError()
                },
                placeholder = {
                    Text("seuemail@exemplo.com", fontSize = 12.sp)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fintechTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Senha",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    onClearError()
                },
                placeholder = {
                    Text("Sua senha", fontSize = 12.sp)
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fintechTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isLoading) {
                        resetEmailInput = username
                        showForgotPasswordDialog = true
                    }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Esqueci minha senha",
                    color = colors.highlightText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(12.dp))

            LetsDrivePrimaryButton(
                text = "Entrar",
                isLoading = isLoading,
                enabled = !isLoading,
                onClick = { onLoginWithEmail(username, password) }
            )

            Spacer(Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = colors.borderSubtle
                )
                Text(
                    text = "  Ou  ",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = colors.borderSubtle
                )
            }

            Spacer(Modifier.height(16.dp))

            LetsDriveSecondaryButton(
                text = "Entrar Rápido sem E-mail",
                leadingIcon = Icons.Default.Bolt,
                accentTinted = true,
                enabled = !isLoading,
                onClick = {
                    onClearError()
                    showQuickLoginDialog = true
                }
            )
        }

        Spacer(Modifier.height(16.dp))

        TextButton(
            onClick = onNavigateToRegister,
            modifier = Modifier.heightIn(min = 44.dp)
        ) {
            Text(
                text = "Não tem uma conta? Cadastre-se",
                color = colors.highlightText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (showQuickLoginDialog) {
        QuickGuestLoginDialog(
            onDismiss = { showQuickLoginDialog = false },
            onConfirm = { guestName, guestVehicle ->
                showQuickLoginDialog = false
                onQuickGuestLogin(guestName, guestVehicle)
            }
        )
    }

    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showForgotPasswordDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Recuperar senha",
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Informe o e-mail da sua conta para enviarmos o link de redefinição.",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = resetEmailInput,
                        onValueChange = { resetEmailInput = it },
                        placeholder = {
                            Text("seuemail@exemplo.com", fontSize = 12.sp)
                        },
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
                        onResetPassword(resetEmailInput)
                        showForgotPasswordDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("Enviar", color = colors.onAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotPasswordDialog = false },
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("Cancelar", color = colors.textSecondary)
                }
            }
        )
    }
}

/**
 * Tela complementar de Cadastro com card unificado, 8pt grid e seletor de veículo.
 */
@Composable
fun RegisterScreen(
    onRegisterSuccess: (name: String, vehicle: String) -> Unit,
    onBackToLogin: () -> Unit,
    errorMessage: String? = null,
    isLoading: Boolean = false,
    onClearError: () -> Unit = {},
    onRegisterWithEmail: (name: String, email: String, vehicle: String, pass: String) -> Unit = { _, _, _, _ -> },
    onQuickGuestLogin: (name: String, vehicle: String) -> Unit = { _, _ -> }
) {
    val colors = LetsDriveThemeTokens.colors
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var vehicle by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showQuickLoginDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .clickable(onClick = onBackToLogin),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        LetsDriveBrandLogo()

        Spacer(Modifier.height(24.dp))

        LetsDriveSurfaceCard(
            modifier = Modifier.widthIn(max = 380.dp),
            contentPadding = PaddingValues(20.dp)
        ) {
            Text(
                text = "Crie sua conta",
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Configure seu perfil e o ícone que aparece no mapa.",
                color = colors.textSecondary,
                fontSize = 12.sp
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(16.dp))
                AuthFeedbackBanner(message = errorMessage, isError = true)
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Seu Nome / Apelido",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    onClearError()
                },
                placeholder = {
                    Text("Ex: Anderson / Caio", fontSize = 12.sp)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fintechTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "E-mail",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    onClearError()
                },
                placeholder = {
                    Text("seuemail@exemplo.com", fontSize = 12.sp)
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
                vehicleLabel = vehicle,
                onVehicleChange = { vehicle = it },
                compact = true
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Senha",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    onClearError()
                },
                placeholder = {
                    Text("Mínimo de 6 dígitos", fontSize = 12.sp)
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fintechTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(24.dp))

            LetsDrivePrimaryButton(
                text = "Concluir Cadastro",
                isLoading = isLoading,
                enabled = !isLoading,
                onClick = {
                    onRegisterWithEmail(name, email, vehicle.ifBlank { "Meu Veículo" }, password)
                }
            )

            Spacer(Modifier.height(12.dp))

            LetsDriveSecondaryButton(
                text = "Entrar Rápido sem E-mail",
                leadingIcon = Icons.Default.Bolt,
                accentTinted = true,
                enabled = !isLoading,
                onClick = {
                    onClearError()
                    showQuickLoginDialog = true
                }
            )
        }
    }

    if (showQuickLoginDialog) {
        QuickGuestLoginDialog(
            onDismiss = { showQuickLoginDialog = false },
            onConfirm = { guestName, guestVehicle ->
                showQuickLoginDialog = false
                onQuickGuestLogin(guestName, guestVehicle)
            }
        )
    }
}
