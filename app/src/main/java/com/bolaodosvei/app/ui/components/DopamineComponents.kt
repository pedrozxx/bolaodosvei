package com.bolaodosvei.app.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.bolaodosvei.app.model.LastWeekResult
import kotlinx.coroutines.delay
import com.bolaodosvei.app.model.LiveReactionEvent
import com.bolaodosvei.app.model.LootBoxReward
import com.bolaodosvei.app.ui.theme.EmeraldAccent
import com.bolaodosvei.app.ui.theme.GoldAccent
import java.io.File
import java.io.FileOutputStream

@Composable
fun FloatingLiveReactionsOverlay(
    reactions: List<LiveReactionEvent>,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (reactions.isEmpty()) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(end = 18.dp, bottom = 96.dp),
        contentAlignment = Alignment.BottomEnd
    ) {
        reactions.takeLast(6).forEachIndexed { idx, event ->
            key(event.id) {
                FloatingReactionBubble(
                    event = event,
                    horizontalShiftDp = ((idx % 3) * -26),
                    onFinished = { onDismiss(event.id) }
                )
            }
        }
    }
}

@Composable
private fun FloatingReactionBubble(
    event: LiveReactionEvent,
    horizontalShiftDp: Int,
    onFinished: () -> Unit
) {
    val progress = remember(event.id) { Animatable(0f) }
    val reduceMotion = rememberReduceMotion()

    LaunchedEffect(event.id) {
        // Com "Remover animações" o tween acaba no 1º quadro, já transparente, e a bolha nunca aparecia:
        // ela fica parada o mesmo tempo
        if (reduceMotion) {
            delay(2200)
        } else {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing)
            )
        }
        onFinished()
    }

    val p = progress.value
    val yOffset = (-220f * p).dp
    val alpha = if (p < 0.72f) 1f else ((1f - p) / 0.28f).coerceIn(0f, 1f)

    Surface(
        shape = CircleShape,
        color = Color(0xE614161D),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        shadowElevation = 8.dp,
        modifier = Modifier
            .offset(x = horizontalShiftDp.dp, y = yOffset)
            .alpha(alpha)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(text = event.emoji, fontSize = 18.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = event.senderName,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun MysteryLootBoxDialog(
    pendingCount: Int,
    lastReward: LootBoxReward?,
    onOpenBox: () -> LootBoxReward?,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var openedReward by remember { mutableStateOf(lastReward) }

    val pulseTransition = rememberInfiniteTransition(label = "loot_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "loot_scale"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF14161B),
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
            shadowElevation = 24.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = GoldAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (openedReward == null) "CAIXA MISTERIOSA • $pendingCount DISPONÍVEL" else "RECOMPENSA DESBLOQUEADA",
                        color = GoldAccent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (openedReward == null) "🎁" else "✨",
                    fontSize = 54.sp,
                    modifier = Modifier.scale(if (openedReward == null) pulseScale else 1f)
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (openedReward == null) {
                    Text(
                        text = "Você ganhou uma Caixa por Mérito!",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Abra agora para ganhar pontos bônus ou itens lendários exclusivos.",
                        color = Color(0xFFA0A6B2),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            openedReward = onOpenBox()
                        },
                        enabled = pendingCount > 0,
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
                            text = "Abrir Caixa Misteriosa",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    val reward = openedReward!!
                    Text(
                        text = reward.title,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = reward.description,
                        color = Color(0xFFA0A6B2),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (reward.bonusPoints > 0) {
                            Surface(
                                shape = CircleShape,
                                color = EmeraldAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "+${reward.bonusPoints} pts",
                                    color = EmeraldAccent,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        reward.unlockedItem?.let { item ->
                            Surface(
                                shape = CircleShape,
                                color = GoldAccent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = item.name,
                                    color = GoldAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF09090B)
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text(
                            text = "Continuar",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                if (openedReward == null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(onClick = onDismiss) {
                        Text("Depois", color = Color(0xFFA0A6B2), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun WeeklyCeremonyDialog(
    lastWeekResult: LastWeekResult?,
    onDismiss: () -> Unit
) {
    if (lastWeekResult == null) return
    val context = LocalContext.current
    var slideIndex by remember { mutableIntStateOf(0) }
    val champion = lastWeekResult.entries.firstOrNull()
    val bestExact = lastWeekResult.entries.maxByOrNull { it.exactHits }
    val runnerUp = lastWeekResult.entries.getOrNull(1)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF14161B),
            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
            shadowElevation = 24.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = GoldAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "CERIMÔNIA DE PÓDIO • ${lastWeekResult.weekLabel.uppercase()}",
                        color = GoldAccent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                when (slideIndex) {
                    0 -> {
                        Text(text = "🏆", fontSize = 44.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Campeão da Semana",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        if (champion != null) {
                            UserAvatarBadge(
                                name = champion.name,
                                colorHex = champion.avatarColorHex,
                                photoBase64 = champion.avatarPhotoBase64,
                                frameId = champion.equippedFrameId,
                                size = 68.dp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = champion.name,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${champion.points} pts • ${champion.exactHits} cravadas",
                                color = EmeraldAccent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = { shareCeremonyStoryBitmap(context, lastWeekResult) },
                            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.65f)),
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = EmeraldAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Compartilhar no WhatsApp",
                                color = EmeraldAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    1 -> {
                        Text(text = "🎯", fontSize = 44.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Destaques da Rodada",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF0E1015),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Melhor Cravada: ${bestExact?.name ?: "-"} (${bestExact?.exactHits ?: 0} exatos)",
                                    color = GoldAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Maior Virada / Vice: ${runnerUp?.name ?: "-"} (${runnerUp?.points ?: 0} pts)",
                                    color = EmeraldAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    else -> {
                        Text(text = "🚀", fontSize = 44.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Nova Semana Valendo!",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "O placar foi zerado e a disputa recomeçou. Garanta +5 pts bônus no seu 1º palpite da semana!",
                            color = Color(0xFFA0A6B2),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Slide indicator dots
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0..2) {
                        Box(
                            modifier = Modifier
                                .size(if (i == slideIndex) 16.dp else 6.dp, 6.dp)
                                .clip(CircleShape)
                                .background(if (i == slideIndex) GoldAccent else Color(0xFF3F3F46))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (slideIndex < 2) slideIndex++ else onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF09090B)
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = if (slideIndex < 2) "Próximo" else "Bora Palpitar!",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

private fun shareCeremonyStoryBitmap(context: Context, result: LastWeekResult) {
    runCatching {
        val width = 1080
        val height = 1920
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)
        canvas.drawColor(0xFF09090B.toInt())

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 68f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF59E0B.toInt()
            textSize = 54f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF22C55E.toInt()
            textSize = 44f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE4E4E7.toInt()
            textSize = 42f
            textAlign = Paint.Align.CENTER
        }

        canvas.drawText("BOLÃO DOS VÉI", width / 2f, 260f, titlePaint)
        canvas.drawText("CAMPEÃO • ${result.weekLabel.uppercase()}", width / 2f, 360f, goldPaint)

        val champion = result.entries.firstOrNull()
        if (champion != null) {
            canvas.drawText("🏆 ${champion.name}", width / 2f, 700f, titlePaint)
            canvas.drawText("${champion.points} PTS • ${champion.exactHits} CRAVADAS", width / 2f, 790f, subPaint)
        }

        result.entries.take(5).forEachIndexed { idx, entry ->
            canvas.drawText("${idx + 1}º ${entry.name} — ${entry.points} pts", width / 2f, 1060f + idx * 96f, rowPaint)
        }

        val outFile = File(context.cacheDir, "bolao_ceremony_story.png")
        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Pódio Oficial da ${result.weekLabel} no Bolão dos Véi!")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar Pódio no WhatsApp"))
    }
}
