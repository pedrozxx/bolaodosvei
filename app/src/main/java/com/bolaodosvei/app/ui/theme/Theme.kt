package com.bolaodosvei.app.ui.theme

import android.os.Build
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bolaodosvei.app.R

val PitchDark = Color(0xFF09090B)
val BlackGradientMid = Color(0xFF0D0D10)
val BlackGradientBottom = Color(0xFF111114)
val PitchSurface = Color(0xFF111114)
val PitchCard = Color(0xFF141418)
val PitchCardBorder = Color(0xFF222226)

/** Verde e dourado neon. Use direto só sobre fundo que é escuro em qualquer tema (ex.: overlay de gol). */
val EmeraldNeon = Color(0xFF00E676)
val GoldNeon = Color(0xFFFFD600)

// Destaques que acompanham o tema: são cor de TEXTO e ícone sobre o card/superfície do tema atual.
// O neon como texto some no card dos temas claros (1,2:1 a 1,7:1); nos claros vale a versão escura,
// #065F46 e #92400E. Medido nos 32 fundos (card e superfície) dos 16 temas claros, inclusive sob a
// tinta de até 18% da própria cor (pílulas "Salvo 2×1", "+10 exato"): pior caso 5,00:1 e 4,64:1.
// Sobre fundo que é escuro em qualquer tema, use EmeraldNeon/GoldNeon.
val EmeraldAccent: Color
    @Composable @ReadOnlyComposable
    get() = if (LocalBolaoTheme.current.isLightTheme) Color(0xFF065F46) else EmeraldNeon
val GoldAccent: Color
    @Composable @ReadOnlyComposable
    get() = if (LocalBolaoTheme.current.isLightTheme) Color(0xFF92400E) else GoldNeon
val LiveRed = Color(0xFFFF3D57)

/**
 * Vermelho como TEXTO no card do tema (o "LIVE" sobre a tinta de 16% dele mesmo, o ▼ do ranking). O LiveRed dá
 * 2,8 a 3,5:1 nos temas claros e 4,0 a 4,5:1 nos escuros, por causa da tinta. Valem os do iOS (crimson): pior caso
 * 5,25:1 nos claros e 4,96:1 nos escuros, conferido pelo ClubColorContractTest.
 */
fun liveRedTextHex(isLightTheme: Boolean): Long = if (isLightTheme) 0xFFB91C1CL else 0xFFF87171L

/** Laranja da sequência 🔥 como texto na superfície: o #F97316 dá 2,4 a 2,6:1 nos claros; o #9A3412, 6,26:1. */
fun streakOrangeHex(isLightTheme: Boolean): Long = if (isLightTheme) 0xFF9A3412L else 0xFFF97316L
val TextPrimary = Color(0xFFF5F7FA)
val TextSecondary = Color(0xFF98A0B3)

val BlackBackgroundBrush = Brush.verticalGradient(
    colors = listOf(PitchDark, BlackGradientMid, BlackGradientBottom)
)

val BolaoDisplayFontFamily = FontFamily(
    Font(R.font.bolao_display)
)

val LocalBolaoTheme = staticCompositionLocalOf { DefaultAppTheme }

@Composable
fun BolaoDosVeiTheme(
    themePreset: AppThemePreset = DefaultAppTheme,
    /** Ícones escuros nas barras do sistema: só quando o que está atrás delas é o fundo claro do tema. */
    lightSystemBars: Boolean = themePreset.isLightTheme,
    content: @Composable () -> Unit
) {
    val colorScheme = if (themePreset.isLightTheme) {
        lightColorScheme(
            primary = themePreset.brandText,
            onPrimary = Color(readableOnHex(themePreset.brandTextHex)),
            secondary = themePreset.secondaryColor,
            onSecondary = Color.White,
            tertiary = LiveRed,
            background = Color(themePreset.gradientTopHex),
            onBackground = themePreset.textPrimaryColor,
            surface = themePreset.surfaceColor,
            onSurface = themePreset.textPrimaryColor,
            surfaceVariant = themePreset.cardColor,
            onSurfaceVariant = themePreset.textSecondaryColor,
            outline = themePreset.borderColor
        )
    } else {
        darkColorScheme(
            primary = themePreset.brandText,
            onPrimary = Color(readableOnHex(themePreset.brandTextHex)),
            secondary = themePreset.secondaryColor,
            onSecondary = Color(0xFF1A1500),
            tertiary = LiveRed,
            background = Color(themePreset.gradientTopHex),
            onBackground = themePreset.textPrimaryColor,
            surface = themePreset.surfaceColor,
            onSurface = themePreset.textPrimaryColor,
            surfaceVariant = themePreset.cardColor,
            onSurfaceVariant = themePreset.textSecondaryColor,
            outline = themePreset.borderColor
        )
    }

    // Ícones das barras do sistema escuros nos temas claros, só no Android 15+: lá o targetSdk 36 força o edge-to-edge,
    // a barra fica transparente sobre o fundo claro do app e a hora sumia. Até o 14 o themes.xml pinta as barras de
    // preto, e ícone escuro ali é que sumiria: lá eles continuam brancos.
    val view = LocalView.current
    if (!view.isInEditMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightSystemBars
                isAppearanceLightNavigationBars = lightSystemBars
            }
        }
    }

    CompositionLocalProvider(LocalBolaoTheme provides themePreset) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}

fun premiumGlassBorder(
    accent: Color,
    baseBorder: Color,
    width: Dp = 1.dp
): BorderStroke = BorderStroke(
    width = width,
    brush = Brush.linearGradient(
        colors = listOf(
            accent.copy(alpha = 0.45f),
            baseBorder,
            accent.copy(alpha = 0.22f)
        )
    )
)

fun premiumCardBrush(theme: AppThemePreset): Brush = Brush.verticalGradient(
    colors = listOf(
        theme.cardColor,
        theme.surfaceColor.copy(alpha = if (theme.isLightTheme) 0.94f else 0.96f)
    )
)
