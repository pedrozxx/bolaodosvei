package com.bolaodosvei.app.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bolaodosvei.app.model.*
import com.bolaodosvei.app.ui.components.TeamCrest
import com.bolaodosvei.app.ui.components.UserAvatarBadge
import com.bolaodosvei.app.ui.theme.*

@Composable
fun FriendsScreen(
    participants: List<FriendBolao>,
    matches: List<Match>,
    roomState: RoomState,
    roomSyncStatus: String,
    onJoinRoom: (String) -> Unit,
    onCreateRoom: () -> Unit,
    onLeaveRoom: () -> Unit,
    onSyncNow: () -> Unit,
    currentWeekLabel: String = "",
    lastWeekResult: LastWeekResult? = null,
    roomPin: String = "",
    onSetRoomPin: (String) -> Unit = {},
    onRemoveParticipant: (userId: String, name: String) -> Unit = { _, _ -> },
    rankDeltas: Map<String, Int> = emptyMap()
) {
    val activeTheme = LocalBolaoTheme.current
    val ctaBg = activeTheme.brandFill
    val ctaFg = activeTheme.onBrandFill

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var codeInput by rememberSaveable(roomState.roomCode) { mutableStateOf(roomState.roomCode) }
    var pinInput by rememberSaveable(roomPin) { mutableStateOf(roomPin) }
    var duelFriend by remember { mutableStateOf<FriendBolao?>(null) }
    var kickTarget by remember { mutableStateOf<FriendBolao?>(null) }

    val ownerEntry = remember(participants) {
        participants.firstOrNull { it.isRoomOwner }
    }
    val isCurrentUserOwner = ownerEntry?.isCurrentUser == true

    val ranked = remember(participants, matches) {
        participants.map { person ->
            val livePts = matches.sumOf { m -> calculatePredictionPoints(m, person.predictions[m.id]) }
            val effectivePts = if (person.weeklyPoints > 0) person.weeklyPoints else livePts
            person to effectivePts
        }.sortedByDescending { it.second }
    }

    val currentUserEntry = remember(ranked) {
        ranked.firstOrNull { it.first.isCurrentUser }
    }

    var expandedId by remember(ranked.size) { mutableStateOf(ranked.firstOrNull()?.first?.id) }

    duelFriend?.let { opponent ->
        val me = currentUserEntry?.first
        val myPts = currentUserEntry?.second ?: 0
        val oppPts = ranked.firstOrNull { it.first.id == opponent.id }?.second ?: opponent.weeklyPoints
        if (me != null) {
            X1DuelDialog(
                me = me,
                myPoints = myPts,
                opponent = opponent,
                opponentPoints = oppPts,
                matches = matches,
                onDismiss = { duelFriend = null }
            )
        }
    }

    kickTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { kickTarget = null },
            containerColor = activeTheme.surfaceColor,
            titleContentColor = activeTheme.textPrimaryColor,
            textContentColor = activeTheme.textSecondaryColor,
            title = { Text("Remover da sala", fontWeight = FontWeight.Bold) },
            text = {
                Text("Tem certeza que deseja remover ${target.name} da sala ${roomState.roomCode}?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveParticipant(target.id, target.name)
                        kickTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LiveRed, contentColor = Color.White),
                    shape = CircleShape
                ) {
                    Text("Remover", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { kickTarget = null }) {
                    Text("Cancelar", color = activeTheme.textSecondaryColor)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Weekly Bolão Header Pill
        item(key = "weekly_header", contentType = "weekly_header") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = activeTheme.cardColor,
                border = BorderStroke(1.dp, activeTheme.borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = CircleShape,
                            color = EmeraldAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "BOLÃO SEMANAL • ${currentWeekLabel.ifBlank { "Semana Atual" }}",
                                color = EmeraldAccent,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.4.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Reseta toda segunda-feira · Ciclo de 7 dias",
                            color = activeTheme.textSecondaryColor,
                            fontSize = 11.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = GoldAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Double-Nested Bento Room Code + Optional PIN Card
        item(key = "room_header", contentType = "room_header") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = activeTheme.cardColor,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (roomState.isInRoom) EmeraldAccent.copy(alpha = 0.5f) else activeTheme.borderColor
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.MeetingRoom,
                                contentDescription = null,
                                tint = if (roomState.isInRoom) EmeraldAccent else GoldAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (roomState.isInRoom) "Sala ${roomState.roomCode}" else "Sala do Bolão",
                                color = activeTheme.textPrimaryColor,
                                fontSize = 15.sp,
                                fontFamily = if (roomState.isInRoom) FontFamily.Monospace else FontFamily.Default,
                                fontWeight = FontWeight.Black
                            )
                        }
                        if (roomState.isInRoom) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = activeTheme.surfaceColor,
                                    border = BorderStroke(1.dp, activeTheme.borderColor),
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val shareText = "Bora jogar no Bolão dos Véi! Baixe o app e entre na nossa sala usando o código: ${roomState.roomCode}"
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Compartilhar código da sala"))
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = "Compartilhar código",
                                            tint = GoldAccent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = activeTheme.surfaceColor,
                                    border = BorderStroke(1.dp, activeTheme.borderColor),
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { onSyncNow() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Atualizar sala",
                                            tint = EmeraldAccent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = roomSyncStatus,
                        color = activeTheme.textSecondaryColor,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Inset Room Controls Stage
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = activeTheme.surfaceColor,
                        border = BorderStroke(1.dp, activeTheme.borderColor.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = codeInput,
                                    onValueChange = { codeInput = it.uppercase() },
                                    placeholder = { Text("Ex: VEI-4829", fontSize = 13.sp, fontFamily = FontFamily.Monospace) },
                                    label = { Text("Código da Sala", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                val pasted = clipboardManager.getText()?.text?.trim()?.uppercase()
                                                if (!pasted.isNullOrBlank()) {
                                                    codeInput = pasted
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentPaste,
                                                contentDescription = "Colar código",
                                                tint = activeTheme.textSecondaryColor,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { onJoinRoom(codeInput) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ctaBg,
                                        contentColor = ctaFg
                                    ),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Entrar", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Optional Room PIN Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = pinInput,
                                    onValueChange = { if (it.length <= 16) pinInput = it },
                                    placeholder = { Text("PIN da sala (opcional)", fontSize = 12.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Key,
                                            contentDescription = null,
                                            tint = activeTheme.textSecondaryColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { onSetRoomPin(pinInput.trim()) },
                                    border = BorderStroke(1.dp, activeTheme.borderColor),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                                ) {
                                    Text("Aplicar PIN", color = activeTheme.textPrimaryColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onCreateRoom,
                                    border = BorderStroke(1.dp, activeTheme.borderColor),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddCircleOutline,
                                        contentDescription = null,
                                        tint = GoldAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Criar Nova Sala", color = activeTheme.textPrimaryColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                if (roomState.isInRoom) {
                                    OutlinedButton(
                                        onClick = onLeaveRoom,
                                        border = BorderStroke(1.dp, LiveRed.copy(alpha = 0.55f)),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text("Sair", color = LiveRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            if (roomState.isInRoom) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val shareText = "Bora jogar no Bolão dos Véi! Entre na nossa sala usando o código: ${roomState.roomCode}"
                                        val waIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                            setPackage("com.whatsapp")
                                        }
                                        try {
                                            context.startActivity(waIntent)
                                        } catch (_: Exception) {
                                            val fallback = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareText)
                                            }
                                            context.startActivity(Intent.createChooser(fallback, "Convidar no WhatsApp"))
                                        }
                                    },
                                    border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.55f)),
                                    shape = CircleShape,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Convidar no WhatsApp (${roomState.roomCode})",
                                        color = EmeraldAccent,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top-3 Weekly Podium Bento (Spell UI + Inspora)
        if (ranked.size >= 2) {
            item(key = "weekly_podium", contentType = "weekly_podium") {
                WeeklyPodiumBento(topThree = ranked.take(3))
            }
        }

        // "Resultado da Semana Passada" Recap Card
        item(key = "last_week_recap", contentType = "last_week_recap") {
            LastWeekRecapCard(lastWeekResult = lastWeekResult)
        }

        // Ranking Header
        item(key = "ranking_title", contentType = "ranking_title") {
            Column(modifier = Modifier.padding(top = 2.dp, start = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ranking Semanal (${ranked.size} participante${if (ranked.size == 1) "" else "s"})",
                        color = activeTheme.textPrimaryColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (roomState.isInRoom && ownerEntry != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = GoldAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WorkspacePremium,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Dono: ${ownerEntry.name} • Transfere após 3 dias inativo",
                                color = GoldAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (ranked.size <= 1) {
            item(key = "empty_friends", contentType = "empty_friends") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = activeTheme.cardColor,
                    border = BorderStroke(1.dp, activeTheme.borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Envie o Código da Sala para seus amigos! Assim que eles digitarem o mesmo código no app, os palpites e o pódio semanal aparecerão aqui automaticamente.",
                        color = activeTheme.textSecondaryColor,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Ranking Table with Profile Photos + X1 Pill
        itemsIndexed(
            items = ranked,
            key = { _, pair -> pair.first.id },
            contentType = { _, _ -> "friend_card" }
        ) { index, (person, totalPoints) ->
            val isExpanded = expandedId == person.id

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = activeTheme.cardColor,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (person.isCurrentUser) EmeraldAccent.copy(alpha = 0.65f) else activeTheme.borderColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable { expandedId = if (isExpanded) null else person.id }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "#${index + 1}",
                                color = when (index) {
                                    0 -> GoldAccent
                                    1 -> if (activeTheme.isLightTheme) Color(0xFF4B5563) else Color(0xFFD1D5DB)
                                    2 -> if (activeTheme.isLightTheme) Color(0xFF9A3412) else Color(0xFFCD7F32)
                                    else -> activeTheme.textSecondaryColor
                                },
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.width(28.dp)
                            )
                            val delta = rankDeltas[person.id] ?: 0
                            if (delta != 0) {
                                Text(
                                    text = if (delta > 0) "▲+$delta" else "▼${kotlin.math.abs(delta)}",
                                    color = if (delta > 0) EmeraldAccent else LiveRed,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                            UserAvatarBadge(
                                name = person.name,
                                colorHex = person.avatarColorHex,
                                photoPath = person.avatarImagePath,
                                photoBase64 = person.avatarPhotoBase64,
                                frameId = person.equippedFrameId,
                                size = 38.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = person.name,
                                        color = activeTheme.textPrimaryColor,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (person.isRoomOwner) {
                                        Surface(
                                            shape = CircleShape,
                                            color = GoldAccent.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f))
                                        ) {
                                            Text(
                                                text = "DONO",
                                                color = GoldAccent,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    if (!person.equippedTitle.isNullOrBlank()) {
                                        Surface(
                                            shape = CircleShape,
                                            color = EmeraldAccent.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.4f))
                                        ) {
                                            Text(
                                                text = person.equippedTitle,
                                                color = EmeraldAccent,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = person.subtitle,
                                    color = activeTheme.textSecondaryColor,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!person.isCurrentUser && currentUserEntry != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = activeTheme.surfaceColor,
                                    border = BorderStroke(1.dp, activeTheme.borderColor),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { duelFriend = person }
                                ) {
                                    Text(
                                        text = "X1",
                                        color = activeTheme.textPrimaryColor,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (isCurrentUserOwner && !person.isCurrentUser && roomState.isInRoom) {
                                IconButton(
                                    onClick = { kickTarget = person },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PersonRemove,
                                        contentDescription = "Remover ${person.name} da sala",
                                        tint = LiveRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "$totalPoints pts",
                                    color = GoldAccent,
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "${person.predictions.size} palp.",
                                    color = activeTheme.textSecondaryColor,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = activeTheme.textSecondaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (isExpanded) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(thickness = 1.dp, color = activeTheme.borderColor)
                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = activeTheme.surfaceColor,
                            border = BorderStroke(1.dp, activeTheme.borderColor.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (person.predictions.isEmpty()) {
                                    Text(
                                        text = "Nenhum palpite salvo ainda.",
                                        color = activeTheme.textSecondaryColor,
                                        fontSize = 12.sp
                                    )
                                } else {
                                    matches.forEach { match ->
                                        val pred = person.predictions[match.id]
                                        if (pred != null) {
                                            val pts = calculatePredictionPoints(match, pred)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 5.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    TeamCrest(match.homeTeam.name, match.homeTeam.shortName, match.homeTeam.logoUrl, match.homeTeam.colorHex, 18.dp)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    TeamCrest(match.awayTeam.name, match.awayTeam.shortName, match.awayTeam.logoUrl, match.awayTeam.colorHex, 18.dp)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column {
                                                        Text(
                                                            text = "${match.homeTeam.shortName} × ${match.awayTeam.shortName}",
                                                            color = activeTheme.textPrimaryColor,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                        val liveText = if (match.status == MatchStatus.SCHEDULED) {
                                                            "Começa às ${match.kickoffTime}"
                                                        } else {
                                                            "Real: ${match.homeScore}×${match.awayScore}"
                                                        }
                                                        Text(
                                                            text = liveText,
                                                            color = activeTheme.textSecondaryColor,
                                                            fontSize = 10.sp,
                                                            fontFamily = FontFamily.Monospace
                                                        )
                                                    }
                                                }

                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Surface(
                                                        color = activeTheme.cardColor,
                                                        shape = CircleShape,
                                                        border = BorderStroke(1.dp, activeTheme.borderColor)
                                                    ) {
                                                        Text(
                                                            text = "${pred.homeScore}×${pred.awayScore}",
                                                            color = GoldAccent,
                                                            fontSize = 12.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    if (pts > 0) {
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = "+$pts",
                                                            color = EmeraldAccent,
                                                            fontSize = 12.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = FontWeight.ExtraBold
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
                }
            }
        }
    }
}

@Composable
private fun WeeklyPodiumBento(
    topThree: List<Pair<FriendBolao, Int>>
) {
    val activeTheme = LocalBolaoTheme.current
    val goldGlowColor = GoldAccent
    val first = topThree.getOrNull(0)
    val second = topThree.getOrNull(1)
    val third = topThree.getOrNull(2)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = activeTheme.cardColor,
        border = BorderStroke(1.dp, activeTheme.borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val glow = Brush.radialGradient(
                        colors = listOf(
                            goldGlowColor.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.15f),
                        radius = size.width * 0.65f
                    )
                    onDrawBehind {
                        drawRect(brush = glow)
                    }
                }
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "PÓDIO DA SEMANA",
                    color = GoldAccent,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    if (second != null) {
                        PodiumColumn(
                            rankLabel = "2º",
                            person = second.first,
                            points = second.second,
                            ringColorHex = 0xFFD1D5DBL,
                            pedestalHeight = 76.dp,
                            avatarSize = 44.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (first != null) {
                        PodiumColumn(
                            rankLabel = "1º",
                            person = first.first,
                            points = first.second,
                            ringColorHex = 0xFFFFD600L,
                            pedestalHeight = 96.dp,
                            avatarSize = 54.dp,
                            isChampion = true,
                            modifier = Modifier.weight(1.12f)
                        )
                    }
                    if (third != null) {
                        PodiumColumn(
                            rankLabel = "3º",
                            person = third.first,
                            points = third.second,
                            ringColorHex = 0xFFCD7F32L,
                            pedestalHeight = 66.dp,
                            avatarSize = 42.dp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PodiumColumn(
    rankLabel: String,
    person: FriendBolao,
    points: Int,
    ringColorHex: Long,
    pedestalHeight: androidx.compose.ui.unit.Dp,
    avatarSize: androidx.compose.ui.unit.Dp,
    isChampion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val activeTheme = LocalBolaoTheme.current
    val ringColor = Color(ringColorHex)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            UserAvatarBadge(
                name = person.name,
                colorHex = person.avatarColorHex,
                photoPath = person.avatarImagePath,
                photoBase64 = person.avatarPhotoBase64,
                frameId = person.equippedFrameId,
                frameAccentHex = if (person.equippedFrameId == null) ringColorHex else null,
                size = avatarSize
            )
            Surface(
                shape = CircleShape,
                color = ringColor,
                modifier = Modifier.offset(y = 6.dp)
            ) {
                Text(
                    text = rankLabel,
                    color = Color(0xFF09090B),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = activeTheme.surfaceColor,
            border = BorderStroke(
                width = if (isChampion) 1.2.dp else 1.dp,
                color = if (isChampion) GoldAccent.copy(alpha = 0.6f) else activeTheme.borderColor.copy(alpha = 0.75f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(pedestalHeight)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = person.name.split(" ").firstOrNull().orEmpty().ifBlank { person.name },
                    color = activeTheme.textPrimaryColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$points pts",
                    color = if (isChampion) GoldAccent else activeTheme.textSecondaryColor,
                    fontSize = if (isChampion) 14.sp else 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@Composable
private fun LastWeekRecapCard(lastWeekResult: LastWeekResult?) {
    val activeTheme = LocalBolaoTheme.current
    val emeraldBleedColor = EmeraldAccent
    val goldBleedColor = GoldAccent
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = activeTheme.cardColor,
        border = BorderStroke(1.dp, activeTheme.borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = lastWeekResult != null && lastWeekResult.entries.isNotEmpty()) {
                expanded = !expanded
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val bleed = Brush.radialGradient(
                        colors = listOf(
                            emeraldBleedColor.copy(alpha = 0.14f),
                            goldBleedColor.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.2f),
                        radius = size.width * 0.75f
                    )
                    onDrawBehind {
                        drawRect(brush = bleed)
                    }
                }
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = EmeraldAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "RESULTADO DA SEMANA PASSADA",
                            color = activeTheme.textSecondaryColor,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp
                        )
                    }
                    if (lastWeekResult != null && lastWeekResult.entries.isNotEmpty()) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = activeTheme.textSecondaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = activeTheme.surfaceColor,
                    border = BorderStroke(1.dp, activeTheme.borderColor.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (lastWeekResult == null || lastWeekResult.entries.isEmpty()) {
                        Text(
                            text = "Primeira semana em andamento — o pódio da semana anterior aparecerá na próxima segunda!",
                            color = activeTheme.textSecondaryColor,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        val champion = lastWeekResult.entries.first()
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    UserAvatarBadge(
                                        name = champion.name,
                                        colorHex = champion.avatarColorHex,
                                        photoBase64 = champion.avatarPhotoBase64,
                                        frameId = champion.equippedFrameId,
                                        size = 42.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Surface(
                                            shape = CircleShape,
                                            color = GoldAccent.copy(alpha = 0.18f),
                                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f))
                                        ) {
                                            Text(
                                                text = "CAMPEÃO DA SEMANA · ${lastWeekResult.weekLabel}",
                                                color = GoldAccent,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = champion.name,
                                            color = activeTheme.textPrimaryColor,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "${champion.points} pts",
                                    color = GoldAccent,
                                    fontSize = 15.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black
                                )
                            }

                            if (expanded && lastWeekResult.entries.size > 1) {
                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider(thickness = 1.dp, color = activeTheme.borderColor.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(8.dp))
                                lastWeekResult.entries.forEachIndexed { idx, entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "#${idx + 1}",
                                                color = if (idx == 0) GoldAccent else activeTheme.textSecondaryColor,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.width(24.dp)
                                            )
                                            UserAvatarBadge(
                                                name = entry.name,
                                                colorHex = entry.avatarColorHex,
                                                photoBase64 = entry.avatarPhotoBase64,
                                                frameId = entry.equippedFrameId,
                                                size = 24.dp
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = entry.name,
                                                color = activeTheme.textPrimaryColor,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Text(
                                            text = "${entry.points} pts",
                                            color = if (idx == 0) GoldAccent else activeTheme.textSecondaryColor,
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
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
}

@Composable
private fun X1DuelDialog(
    me: FriendBolao,
    myPoints: Int,
    opponent: FriendBolao,
    opponentPoints: Int,
    matches: List<Match>,
    onDismiss: () -> Unit
) {
    val activeTheme = LocalBolaoTheme.current
    val emeraldGlowColor = EmeraldAccent
    val goldGlowColor = GoldAccent
    val myExactHits = remember(matches, me.predictions) {
        matches.count { m ->
            val pred = me.predictions[m.id]
            pointsWithoutJoker(calculatePredictionPoints(m, pred), pred?.isJoker == true) == 10
        }
    }
    val oppExactHits = remember(matches, opponent.predictions) {
        matches.count { m ->
            val pred = opponent.predictions[m.id]
            pointsWithoutJoker(calculatePredictionPoints(m, pred), pred?.isJoker == true) == 10
        }
    }
    val sharedMatches = remember(matches, me.predictions, opponent.predictions) {
        matches.filter { me.predictions.containsKey(it.id) || opponent.predictions.containsKey(it.id) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (activeTheme.isLightTheme) activeTheme.cardColor else Color(0xFF14161B),
            border = BorderStroke(1.dp, activeTheme.borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 560.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithCache {
                        val leftGlow = Brush.radialGradient(
                            colors = listOf(emeraldGlowColor.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.18f, size.height * 0.14f),
                            radius = size.width * 0.45f
                        )
                        val rightGlow = Brush.radialGradient(
                            colors = listOf(goldGlowColor.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.82f, size.height * 0.14f),
                            radius = size.width * 0.45f
                        )
                        onDrawBehind {
                            drawRect(leftGlow)
                            drawRect(rightGlow)
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DUELO X1 SEMANAL",
                            color = activeTheme.textSecondaryColor,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Surface(
                            shape = CircleShape,
                            color = activeTheme.surfaceColor,
                            border = BorderStroke(1.dp, activeTheme.borderColor),
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { onDismiss() }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Fechar",
                                    tint = activeTheme.textPrimaryColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Head-to-Head Hero Stage
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            UserAvatarBadge(
                                name = me.name,
                                colorHex = me.avatarColorHex,
                                photoPath = me.avatarImagePath,
                                photoBase64 = me.avatarPhotoBase64,
                                frameId = me.equippedFrameId,
                                size = 54.dp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Você",
                                color = activeTheme.textPrimaryColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "$myPoints pts · $myExactHits crav.",
                                color = EmeraldAccent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = activeTheme.surfaceColor,
                            border = BorderStroke(1.dp, activeTheme.borderColor)
                        ) {
                            Text(
                                text = "VS",
                                color = GoldAccent,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            UserAvatarBadge(
                                name = opponent.name,
                                colorHex = opponent.avatarColorHex,
                                photoPath = opponent.avatarImagePath,
                                photoBase64 = opponent.avatarPhotoBase64,
                                frameId = opponent.equippedFrameId,
                                size = 54.dp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = opponent.name.split(" ").firstOrNull().orEmpty().ifBlank { opponent.name },
                                color = activeTheme.textPrimaryColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$opponentPoints pts · $oppExactHits crav.",
                                color = GoldAccent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = activeTheme.borderColor)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Match-by-match side by side list
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = activeTheme.surfaceColor,
                        border = BorderStroke(1.dp, activeTheme.borderColor.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (sharedMatches.isEmpty()) {
                                Text(
                                    text = "Ainda não há palpites nos jogos de hoje para comparar.",
                                    color = activeTheme.textSecondaryColor,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                sharedMatches.forEach { match ->
                                    val mp = me.predictions[match.id]
                                    val op = opponent.predictions[match.id]
                                    val mPts = calculatePredictionPoints(match, mp)
                                    val oPts = calculatePredictionPoints(match, op)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (mp != null) "${mp.homeScore}×${mp.awayScore}" + if (mPts > 0) " (+$mPts)" else "" else "—",
                                            color = if (mPts >= oPts && mPts > 0) EmeraldAccent else activeTheme.textPrimaryColor,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(84.dp)
                                        )
                                        Text(
                                            text = "${match.homeTeam.shortName} × ${match.awayTeam.shortName}",
                                            color = activeTheme.textSecondaryColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (op != null) "${op.homeScore}×${op.awayScore}" + if (oPts > 0) " (+$oPts)" else "" else "—",
                                            color = if (oPts >= mPts && oPts > 0) GoldAccent else activeTheme.textPrimaryColor,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.width(84.dp)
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
}
