package com.bolaodosvei.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bolaodosvei.app.model.VaultMatchResult
import com.bolaodosvei.app.model.pointsWithoutJoker
import com.bolaodosvei.app.ui.theme.EmeraldAccent
import com.bolaodosvei.app.ui.theme.GoldAccent
import com.bolaodosvei.app.ui.theme.GoldNeon
import com.bolaodosvei.app.ui.theme.LocalBolaoTheme
import kotlinx.coroutines.delay

@Composable
fun RoundVaultTriggerCard(
    pendingResults: List<VaultMatchResult>,
    onOpenVault: () -> Unit
) {
    if (pendingResults.isEmpty()) return

    val activeTheme = LocalBolaoTheme.current
    val totalPendingPts = remember(pendingResults) { pendingResults.sumOf { it.points } }
    val pulseTransition = rememberInfiniteTransition(label = "vault_pulse")
    val borderAlpha by pulseTransition.animateFloat(
        initialValue = 0.38f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "vault_border_alpha"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = activeTheme.cardColor,
        border = BorderStroke(1.5.dp, GoldNeon.copy(alpha = borderAlpha)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onOpenVault() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            GoldNeon.copy(alpha = 0.14f),
                            Color(0xFF22C55E).copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = GoldNeon.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, GoldNeon.copy(alpha = 0.55f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CardGiftcard,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "COFRE DA RODADA PRONTO",
                            color = GoldAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = "${pendingResults.size} jogo(s) encerrado(s) • +$totalPendingPts pts esperando",
                            color = activeTheme.textPrimaryColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = onOpenVault,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeTheme.brandFill,
                        contentColor = activeTheme.onBrandFill
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tocar para Resgatar Pontos",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
fun RoundVaultRevealDialog(
    items: List<VaultMatchResult>,
    shopBalance: Int,
    currentRank: Int,
    onConfirmClaim: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var revealedCount by remember(items) { mutableIntStateOf(0) }
    val allRevealed = revealedCount >= items.size
    val rawRevealedPoints = items.take(revealedCount).sumOf { it.points }
    val animatedTotal by animateIntAsState(
        targetValue = rawRevealedPoints,
        animationSpec = tween(durationMillis = 420),
        label = "vault_points_counter"
    )

    LaunchedEffect(items) {
        revealedCount = 0
        items.forEachIndexed { index, result ->
            delay(420L)
            revealedCount = index + 1
            if (pointsWithoutJoker(result.points, result.isJoker) == 10) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            } else if (result.points > 0) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF14151A),
            border = BorderStroke(1.dp, GoldNeon.copy(alpha = 0.45f)),
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = GoldNeon,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Cofre da Rodada",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF22C55E).copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "+$animatedTotal PTS",
                            color = Color(0xFF22C55E),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(items, key = { _, item -> item.matchId }) { index, item ->
                        AnimatedVisibility(
                            visible = index < revealedCount,
                            enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.92f, animationSpec = tween(240))
                        ) {
                            val hit = pointsWithoutJoker(item.points, item.isJoker)
                            val stampText = when {
                                hit == 10 -> "🎯 CRAVOU! +${item.points}"
                                hit == 7 -> "⚡ SALDO! +${item.points}"
                                item.points > 0 -> "✅ ACERTOU +${item.points}"
                                else -> "0 pts"
                            }
                            val stampColor = when {
                                hit == 10 -> GoldNeon
                                item.points > 0 -> Color(0xFF22C55E)
                                else -> Color(0xFF71717A)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF09090B),
                                border = BorderStroke(
                                    1.dp,
                                    if (hit == 10) GoldNeon.copy(alpha = 0.45f) else Color(0xFF27272A)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${item.homeShort} ${item.homeScore} × ${item.awayScore} ${item.awayShort}",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Seu palpite: ${item.predictedHome} × ${item.predictedAway}" +
                                                if (item.isJoker) " • ★ Coringa 2x" else "",
                                            color = Color(0xFFA1A1AA),
                                            fontSize = 11.sp
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = stampColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, stampColor.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = stampText,
                                            color = stampColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (allRevealed) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0E1117),
                        border = BorderStroke(1.dp, Color(0xFF27272A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Saldo na Loja", color = Color(0xFFA1A1AA), fontSize = 11.sp)
                                Text(
                                    text = "$shopBalance pts",
                                    color = Color.White,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Ranking na Sala", color = Color(0xFFA1A1AA), fontSize = 11.sp)
                                Text(
                                    text = "#$currentRank",
                                    color = GoldNeon,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onConfirmClaim,
                    enabled = allRevealed,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF09090B)
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = if (allRevealed) "Confirmar Resgate (+$rawRevealedPoints pts)" else "Revelando resultados...",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}
