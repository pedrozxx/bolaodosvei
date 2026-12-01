package com.bolaodosvei.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bolaodosvei.app.model.League
import com.bolaodosvei.app.model.SavedAccountSummary
import com.bolaodosvei.app.model.UserAccount
import com.bolaodosvei.app.model.isValidEmail
import com.bolaodosvei.app.ui.components.BolaoLogoBadge
import com.bolaodosvei.app.ui.components.UserAvatarBadge
import com.bolaodosvei.app.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private val AuthAccentGreen = Color(0xFF00C853)

@Composable
fun LoginScreen(
    onLogin: suspend (String, String) -> Result<UserAccount>,
    onRegister: suspend (String, String, String, Long, League) -> Result<UserAccount>,
    savedAccounts: List<SavedAccountSummary> = emptyList(),
    onResetPassword: suspend (email: String, accountName: String, newPassword: String) -> Result<UserAccount> = { _, _, _ ->
        Result.failure(IllegalStateException("Indisponível"))
    }
) {
    val scope = rememberCoroutineScope()
    var isSubmitting by remember { mutableStateOf(false) }
    var isRegisterMode by rememberSaveable { mutableStateOf(savedAccounts.isEmpty()) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") } // senha fora do estado salvo: ao girar, só ela é redigitada
    var passwordVisible by remember { mutableStateOf(false) }
    var selectedColor by rememberSaveable { mutableLongStateOf(0xFF00C853L) }
    var selectedLeague by rememberSaveable { mutableStateOf(League.BRASILEIRAO) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var successMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var showResetDialog by rememberSaveable { mutableStateOf(false) }

    val emailLooksInvalid = email.isNotBlank() && !isValidEmail(email)

    // Nome de cada cor para o TalkBack (a cor sozinha não diz nada a quem não a vê).
    val badgeColors = listOf(
        0xFF00C853L to "verde",
        0xFFFFD600L to "amarelo",
        0xFF3B82F6L to "azul",
        0xFFEF4444L to "vermelho",
        0xFFA855F7L to "roxo",
        0xFFF97316L to "laranja"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF09090B))
    ) {
        // Templens radial dot-matrix aura + stadium spotlight cached at 60/120fps
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height
                    val step = 28f
                    val centerX = w * 0.5f
                    val centerY = h * 0.16f
                    val maxRadius = (w * 0.85f).coerceAtLeast(1f)
                    val spotlight = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF22C55E).copy(alpha = 0.16f),
                            Color(0xFFF59E0B).copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(centerX, centerY),
                        radius = maxRadius
                    )
                    val dots = buildList {
                        var y = step * 0.5f
                        while (y < h * 0.72f) {
                            var x = step * 0.5f
                            while (x < w) {
                                val dx = x - centerX
                                val dy = y - centerY
                                val dist = sqrt(dx * dx + dy * dy)
                                val falloff = (1f - (dist / maxRadius)).coerceIn(0f, 1f)
                                if (falloff > 0.02f) {
                                    add(Offset(x, y) to (0.09f * falloff * falloff))
                                }
                                x += step
                            }
                            y += step
                        }
                    }
                    onDrawBehind {
                        drawRect(brush = spotlight)
                        dots.forEach { (pos, alpha) ->
                            drawCircle(
                                color = Color.White.copy(alpha = alpha),
                                radius = 1.6f,
                                center = pos
                            )
                        }
                    }
                }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BolaoLogoBadge(size = 96.dp)

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "BOLÃO DOS VÉI",
                style = TextStyle(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White, Color(0xFFA1A1AA))
                    ),
                    fontFamily = BolaoDisplayFontFamily,
                    fontSize = 30.sp,
                    letterSpacing = (-0.3).sp
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Brasileirão • Premier League • La Liga • Champions",
                color = Color(0xFFA1A1AA),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Double-nested Bento Auth Shell
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF111114),
                border = BorderStroke(1.dp, Color(0xFF222226)),
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // OriginKit Segmented Switch inside inset stage
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF09090B),
                        border = BorderStroke(1.dp, Color(0xFF1F1F23)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isRegisterMode) Color.White else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        isRegisterMode = true
                                        errorMessage = null
                                        successMessage = null
                                    }
                            ) {
                                Text(
                                    text = "Criar Conta",
                                    color = if (isRegisterMode) Color(0xFF09090B) else Color(0xFFA1A1AA),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (!isRegisterMode) Color.White else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        isRegisterMode = false
                                        errorMessage = null
                                        successMessage = null
                                    }
                            ) {
                                Text(
                                    text = "Entrar",
                                    color = if (!isRegisterMode) Color(0xFF09090B) else Color(0xFFA1A1AA),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (!isRegisterMode) {
                        if (savedAccounts.isNotEmpty()) {
                            Text(
                                text = "Contas cadastradas neste aparelho",
                                color = Color(0xFFA1A1AA),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(savedAccounts, key = { it.id }) { account ->
                                    val selected = email.trim().equals(account.email, ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) Color(0xFF1A1F1B) else Color(0xFF09090B),
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) AuthAccentGreen else Color(0xFF27272A)
                                        ),
                                        modifier = Modifier
                                            .widthIn(min = 148.dp, max = 210.dp)
                                            .clickable {
                                                email = account.email
                                                errorMessage = null
                                                successMessage = null
                                            }
                                            .semantics {
                                                contentDescription = "Selecionar conta ${account.name}, ${account.email}"
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            UserAvatarBadge(
                                                name = account.name,
                                                colorHex = account.avatarColorHex,
                                                size = 34.dp,
                                                photoPath = account.avatarImagePath
                                            )
                                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                                Text(
                                                    text = account.name,
                                                    color = Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = account.email,
                                                    color = Color(0xFFA1A1AA),
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                        } else {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF09090B),
                                border = BorderStroke(1.dp, Color(0xFF27272A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Nenhuma conta neste aparelho ainda.",
                                        color = Color(0xFFA1A1AA),
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            isRegisterMode = true
                                            errorMessage = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Criar Conta",
                                            color = AuthAccentGreen,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }

                    if (isRegisterMode) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Seu nome ou apelido") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Cor do seu escudo de perfil",
                            color = Color(0xFFA1A1AA),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            badgeColors.forEach { (hex, colorName) ->
                                val chosen = hex == selectedColor
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (chosen) 2.5.dp else 1.dp,
                                            color = if (chosen) Color.White else Color(0xFF27272A),
                                            shape = CircleShape
                                        )
                                        .selectable(selected = chosen, role = Role.RadioButton) { selectedColor = hex }
                                        .semantics { contentDescription = "Cor $colorName" }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Liga favorita",
                            color = Color(0xFFA1A1AA),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(League.entries) { league ->
                                FilterChip(
                                    selected = selectedLeague == league,
                                    onClick = { selectedLeague = league },
                                    label = { Text(league.shortName, fontSize = 11.sp, maxLines = 1) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                        },
                        label = { Text("E-mail") },
                        placeholder = { Text("seu@gmail.com") },
                        isError = emailLooksInvalid,
                        supportingText = if (emailLooksInvalid) {
                            {
                                Text(
                                    text = "Use um e-mail real (ex: seu@gmail.com)",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.sp
                                )
                            }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        label = { Text("Senha") },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (passwordVisible) "Ocultar senha" else "Mostrar senha",
                                    tint = Color(0xFFA1A1AA)
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!isRegisterMode) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            TextButton(
                                onClick = { showResetDialog = true },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Esqueci minha senha?",
                                    color = AuthAccentGreen,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (successMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0F291A),
                            border = BorderStroke(1.dp, AuthAccentGreen.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = successMessage!!,
                                color = AuthAccentGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMessage!!,
                            color = LiveRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = {
                            if (isSubmitting) return@Button
                            successMessage = null
                            errorMessage = null
                            isSubmitting = true
                            scope.launch {
                                try {
                                    val res = if (isRegisterMode) {
                                        onRegister(name, email, password, selectedColor, selectedLeague)
                                    } else {
                                        onLogin(email, password)
                                    }
                                    errorMessage = res.exceptionOrNull()?.message
                                } finally {
                                    isSubmitting = false
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF09090B)
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF09090B)
                            )
                        } else {
                            Text(
                                text = if (isRegisterMode) "Criar Conta e Entrar" else "Entrar no Bolão",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Sua conta fica salva na nuvem para você entrar com seu e-mail e senha em qualquer aparelho.",
                color = Color(0xFF71717A),
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }

    if (showResetDialog) {
        ResetPasswordDialog(
            initialEmail = email,
            savedAccounts = savedAccounts,
            onDismiss = { showResetDialog = false },
            onConfirmReset = { resetEmail, resetName, newPass ->
                val result = onResetPassword(resetEmail, resetName, newPass)
                result.onSuccess {
                    email = resetEmail.trim().lowercase()
                    password = ""
                    errorMessage = null
                    successMessage = "Senha redefinida com sucesso! Entre com sua nova senha."
                    showResetDialog = false
                }
                result
            }
        )
    }
}

@Composable
private fun ResetPasswordDialog(
    initialEmail: String,
    savedAccounts: List<SavedAccountSummary>,
    onDismiss: () -> Unit,
    onConfirmReset: suspend (email: String, accountName: String, newPassword: String) -> Result<UserAccount>
) {
    val scope = rememberCoroutineScope()
    var isResetting by remember { mutableStateOf(false) }
    var resetEmail by rememberSaveable { mutableStateOf(initialEmail) }
    var resetName by rememberSaveable { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showNewPassword by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF16181D),
        shape = RoundedCornerShape(24.dp),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFA1A1AA),
        title = {
            Text(
                text = "Redefinir senha",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Confirme o e-mail e o nome cadastrado na sua conta para definir uma nova senha.",
                    fontSize = 12.sp,
                    color = Color(0xFFA1A1AA)
                )

                if (savedAccounts.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(savedAccounts, key = { it.id }) { account ->
                            val selected = resetEmail.trim().equals(account.email, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    resetEmail = account.email
                                    dialogError = null
                                },
                                label = {
                                    Text(
                                        text = account.email,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = resetEmail,
                    onValueChange = {
                        resetEmail = it
                        dialogError = null
                    },
                    label = { Text("E-mail cadastrado") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = resetName,
                    onValueChange = {
                        resetName = it
                        dialogError = null
                    },
                    label = { Text("Nome / Apelido cadastrado") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        dialogError = null
                    },
                    label = { Text("Nova senha (mín. 6 caracteres)") },
                    visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showNewPassword = !showNewPassword }) {
                            Icon(
                                imageVector = if (showNewPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showNewPassword) "Ocultar senha" else "Mostrar senha",
                                tint = Color(0xFFA1A1AA)
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        dialogError = null
                    },
                    label = { Text("Confirmar nova senha") },
                    visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (dialogError != null) {
                    Text(
                        text = dialogError!!,
                        color = LiveRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isResetting) return@Button
                    if (newPassword != confirmPassword) {
                        dialogError = "As senhas não coincidem."
                        return@Button
                    }
                    isResetting = true
                    dialogError = null
                    scope.launch {
                        try {
                            val res = onConfirmReset(resetEmail, resetName, newPassword)
                            dialogError = res.exceptionOrNull()?.message
                        } finally {
                            isResetting = false
                        }
                    }
                },
                enabled = !isResetting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF09090B)
                ),
                shape = CircleShape
            ) {
                if (isResetting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF09090B)
                    )
                } else {
                    Text("Salvar nova senha", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = Color(0xFFA1A1AA))
            }
        }
    )
}
