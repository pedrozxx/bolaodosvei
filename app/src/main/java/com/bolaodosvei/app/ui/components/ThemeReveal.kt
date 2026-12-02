package com.bolaodosvei.app.ui.components

import kotlinx.coroutines.CancellationException
import android.util.Log
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max

/** Duração da revelação circular da troca de tema; a comemoração do clube começa quando ela termina. */
const val THEME_REVEAL_MS = 450

/** Curva "emphasized": arranca rápido e pousa devagar, cubic-bezier(0.2, 0, 0, 1). */
val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/**
 * "Remover animações" do sistema (escala de animação 0). O Compose já zera as durações sozinho; isto é só para o
 * que não é animação, como a faixa que acompanha a rolagem.
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Vibração de confirmação (Android 11+); antes disso, o toque curto de tecla. */
fun View.confirmHaptic() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.VIRTUAL_KEY
    )
}

/**
 * Troca de tema que nasce do toque: tira a foto da tela, aplica o tema novo e desenha a foto antiga por cima,
 * recortada por um círculo que cresce a partir do último toque até cobrir a tela ([THEME_REVEAL_MS]).
 * Só recorte e desenho de imagem, nada de layout. Com "Remover animações" a troca fica instantânea.
 *
 * O conteúdo recebe `changeTheme { ... }`: quem troca o tema passa a troca por ali.
 */
@Composable
fun ThemeRevealHost(content: @Composable (changeTheme: (apply: () -> Unit) -> Unit) -> Unit) {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(1f) }
    var snapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    var lastTouch by remember { mutableStateOf(Offset.Unspecified) }

    val changeTheme: (() -> Unit) -> Unit = remember {
        { apply ->
            scope.launch {
                // Sem a foto (falha do GPU), a troca é seca como antes: o tema muda de qualquer jeito, e fica no log.
                snapshot = try {
                    layer.toImageBitmap()
                } catch (e: CancellationException) {
                    apply() // a tela foi recriada no meio da foto: a escolha do time vale mesmo sem a revelação
                    throw e
                } catch (e: Exception) {
                    Log.w("ThemeReveal", "sem foto da tela, troca de tema sem revelação", e)
                    null
                }
                apply()
                if (snapshot != null) {
                    progress.snapTo(0f)
                    progress.animateTo(1f, tween(THEME_REVEAL_MS, easing = EmphasizedEasing))
                    snapshot = null
                }
            }
        }
    }

    Box(
        modifier = Modifier
            // Guarda onde foi o último toque, sem consumir nada: é dali que a cor nova nasce
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.firstOrNull { it.changedToDownIgnoreConsumed() }?.let { lastTouch = it.position }
                    }
                }
            }
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
                val shot = snapshot ?: return@drawWithContent
                val c = if (lastTouch.isSpecified) lastTouch else center
                val radius = hypot(max(c.x, size.width - c.x), max(c.y, size.height - c.y)) * progress.value
                clipPath(Path().apply { addOval(Rect(c, radius)) }, ClipOp.Difference) { drawImage(shot) }
            }
    ) {
        content(changeTheme)
    }
}
