package com.letsdrive.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.letsdrive.app.ui.components.LetsDriveBrandLogo
import com.letsdrive.app.ui.theme.*

/**
 * Tela 1: iPhone 17 - 1 (Boas-vindas com Logo "LET'S DRIVE - Sem desvios.")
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
    var showQuickLoginDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp, vertical = 32.dp)
    ) {
        LetsDriveBrandLogo(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 150.dp)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!errorMessage.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = FigmaDangerRed.copy(alpha = 0.18f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.width(280.dp).padding(bottom = 12.dp)
                ) {
                    Text(
                        text = errorMessage,
                        color = FigmaDangerRed,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .width(280.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(FigmaTealPrimary)
                    .clickable(enabled = !isLoading) {
                        onClearError()
                        showQuickLoginDialog = true
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Conectando...",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Começar Rápido (Nome e Veículo)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .width(280.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(FigmaSheetBg)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .clickable(enabled = !isLoading) { onLoginClick() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Entrar com E-mail",
                    color = FigmaTextWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(6.dp))

            TextButton(
                onClick = onRegisterClick,
                enabled = !isLoading
            ) {
                Text(
                    text = "Criar conta com e-mail",
                    color = FigmaTealPrimary,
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
private fun QuickGuestLoginDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, vehicle: String) -> Unit
) {
    var guestName by remember { mutableStateOf("") }
    var guestVehicle by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FigmaSheetBg,
        title = {
            Text(
                text = "Entrada Rápida na Viagem",
                color = FigmaTextWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    text = "Entre direto sem senha para criar ou participar de uma viagem sincronizada em tempo real.",
                    color = FigmaTextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(12.dp))
                Text("Seu Nome", color = FigmaTextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = guestName,
                    onValueChange = { guestName = it },
                    placeholder = {
                        Text("Ex: Caio / Prof. Silva", color = FigmaTextWhite.copy(alpha = 0.3f), fontSize = 12.sp)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(7.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FigmaTealPrimary,
                        unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                        focusedTextColor = FigmaTextWhite,
                        unfocusedTextColor = FigmaTextWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text("Seu Veículo / Status", color = FigmaTextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = guestVehicle,
                    onValueChange = { guestVehicle = it },
                    placeholder = {
                        Text("Ex: Fiat Uno / Aguardando", color = FigmaTextWhite.copy(alpha = 0.3f), fontSize = 12.sp)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(7.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FigmaTealPrimary,
                        unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                        focusedTextColor = FigmaTextWhite,
                        unfocusedTextColor = FigmaTextWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(guestName, guestVehicle) },
                colors = ButtonDefaults.buttonColors(containerColor = FigmaTealPrimary)
            ) {
                Text("Entrar Agora", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = FigmaTextMuted)
            }
        }
    )
}

/**
 * Botão secundário reutilizável para entrada rápida sem necessidade de e-mail/OAuth.
 */
@Composable
private fun QuickGuestOutlineButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(FigmaSheetBg)
            .border(1.dp, FigmaTealPrimary.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
            .clickable(enabled = enabled) { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Bolt,
            contentDescription = null,
            tint = FigmaTealPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = FigmaTealPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * Tela 2: iPhone 17 - 2 ("Entre na sua conta" + Usuário + Senha + Entrar)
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
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var showQuickLoginDialog by remember { mutableStateOf(false) }
    var resetEmailInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 36.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = FigmaTextWhite)
            }
        }

        Spacer(Modifier.height(4.dp))

        LetsDriveBrandLogo()

        Spacer(Modifier.height(42.dp))

        Column(modifier = Modifier.widthIn(max = 296.dp).fillMaxWidth()) {
            Text(
                text = "Entre na sua conta",
                color = FigmaTextWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = FigmaDangerRed.copy(alpha = 0.18f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = FigmaDangerRed,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (!infoMessage.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = FigmaTealPrimary.copy(alpha = 0.18f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = infoMessage,
                        color = FigmaTealPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "E-mail",
                color = FigmaTextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it
                    onClearError()
                },
                placeholder = {
                    Text(
                        "Digite Seu E-mail",
                        color = FigmaTextWhite.copy(alpha = 0.25f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(7.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                    focusedTextColor = FigmaTextWhite,
                    unfocusedTextColor = FigmaTextWhite
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Senha",
                color = FigmaTextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    onClearError()
                },
                placeholder = {
                    Text(
                        "Digite Sua Senha",
                        color = FigmaTextWhite.copy(alpha = 0.25f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(7.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                    focusedTextColor = FigmaTextWhite,
                    unfocusedTextColor = FigmaTextWhite
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Esqueci a senha",
                color = FigmaTealPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.End)
                    .clickable(enabled = !isLoading) {
                        resetEmailInput = username
                        showForgotPasswordDialog = true
                    }
                    .padding(vertical = 2.dp)
            )

            Spacer(Modifier.height(24.dp))

            // Botão Entrar (#10CEAB, rounded 6px)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .shadow(2.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .background(FigmaTealPrimary)
                    .clickable(enabled = !isLoading) {
                        onLoginWithEmail(username, password)
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "Entrar",
                        color = FigmaTextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Divisor "Ou"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = FigmaTextWhite.copy(alpha = 0.3f)
                )
                Text(
                    text = "  Ou  ",
                    color = FigmaTextWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    color = FigmaTextWhite.copy(alpha = 0.3f)
                )
            }

            Spacer(Modifier.height(18.dp))

            QuickGuestOutlineButton(
                text = "Entrar Rápido sem E-mail",
                enabled = !isLoading,
                onClick = {
                    onClearError()
                    showQuickLoginDialog = true
                }
            )
        }

        Spacer(Modifier.height(40.dp))

        Text(
            text = "Não tem uma conta? Cadastre-se",
            color = FigmaTextWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable { onNavigateToRegister() }
        )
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
            containerColor = FigmaDarkBg,
            titleContentColor = FigmaTextWhite,
            textContentColor = FigmaTextWhite,
            title = {
                Text(
                    text = "Recuperar senha",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Informe o e-mail da sua conta para enviarmos o link de redefinição.",
                        color = FigmaTextWhite.copy(alpha = 0.78f),
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = resetEmailInput,
                        onValueChange = { resetEmailInput = it },
                        placeholder = {
                            Text(
                                "seuemail@exemplo.com",
                                color = FigmaTextWhite.copy(alpha = 0.3f),
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(7.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FigmaTealPrimary,
                            unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                            focusedTextColor = FigmaTextWhite,
                            unfocusedTextColor = FigmaTextWhite
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetPassword(resetEmailInput)
                        showForgotPasswordDialog = false
                    }
                ) {
                    Text("Enviar", color = FigmaTealPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotPasswordDialog = false }) {
                    Text("Cancelar", color = FigmaTextWhite.copy(alpha = 0.7f))
                }
            }
        )
    }
}

/**
 * Tela complementar de Cadastro seguindo o mesmo visual do Login (iPhone 17 - 2)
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
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var vehicle by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showQuickLoginDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FigmaDarkBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 36.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBackToLogin) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = FigmaTextWhite)
            }
        }

        LetsDriveBrandLogo()

        Spacer(Modifier.height(28.dp))

        Column(modifier = Modifier.widthIn(max = 296.dp).fillMaxWidth()) {
            Text(
                text = "Crie sua conta",
                color = FigmaTextWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = FigmaDangerRed.copy(alpha = 0.18f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = FigmaDangerRed,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Text("Seu Nome / Apelido", color = FigmaTextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    onClearError()
                },
                placeholder = {
                    Text("Ex: Caio", color = FigmaTextWhite.copy(alpha = 0.25f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                },
                singleLine = true,
                shape = RoundedCornerShape(7.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                    focusedTextColor = FigmaTextWhite,
                    unfocusedTextColor = FigmaTextWhite
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            Text("E-mail", color = FigmaTextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    onClearError()
                },
                placeholder = {
                    Text("seuemail@exemplo.com", color = FigmaTextWhite.copy(alpha = 0.25f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                },
                singleLine = true,
                shape = RoundedCornerShape(7.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                    focusedTextColor = FigmaTextWhite,
                    unfocusedTextColor = FigmaTextWhite
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            Text("Veículo ou Status Padrão", color = FigmaTextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = vehicle,
                onValueChange = { vehicle = it },
                placeholder = {
                    Text("Ex: Fiat Uno / Em Casa", color = FigmaTextWhite.copy(alpha = 0.25f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                },
                singleLine = true,
                shape = RoundedCornerShape(7.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                    focusedTextColor = FigmaTextWhite,
                    unfocusedTextColor = FigmaTextWhite
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            Text("Senha", color = FigmaTextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    onClearError()
                },
                placeholder = {
                    Text("Crie Uma Senha (mínimo 6 dígitos)", color = FigmaTextWhite.copy(alpha = 0.25f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(7.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FigmaTealPrimary,
                    unfocusedBorderColor = FigmaTextWhite.copy(alpha = 0.5f),
                    focusedTextColor = FigmaTextWhite,
                    unfocusedTextColor = FigmaTextWhite
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .shadow(2.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .background(FigmaTealPrimary)
                    .clickable(enabled = !isLoading) {
                        onRegisterWithEmail(name, email, vehicle, password)
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "Concluir Cadastro",
                        color = FigmaTextWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            QuickGuestOutlineButton(
                text = "Entrar Rápido sem E-mail",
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
