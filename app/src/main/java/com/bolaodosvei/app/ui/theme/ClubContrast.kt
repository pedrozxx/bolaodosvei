package com.bolaodosvei.app.ui.theme

import kotlin.math.pow
import kotlin.math.roundToLong

/*
 * Contraste da WCAG 2.x sobre cores ARGB (Long, como no catálogo de temas), sem depender do Android: o
 * ClubColorContractTest roda isto nos 68 temas. Mesmas contas do iOS (ClubThemeBackdrop.swift).
 */

private const val BLACK = 0xFF000000L
private const val WHITE = 0xFFFFFFFFL

/** Luminância relativa (0 = preto, 1 = branco); o alfa é ignorado. */
fun relativeLuminance(argb: Long): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

/** Razão de contraste entre duas cores, de 1:1 a 21:1. */
fun contrastRatio(a: Long, b: Long): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

/**
 * Preto ou branco sobre [bg], o de maior contraste. Preto puro, não o PitchDark: no pior fundo possível o par
 * preto/branco garante 4,58:1, e o PitchDark ficaria em 4,46:1.
 */
fun readableOnHex(bg: Long): Long =
    if (contrastRatio(BLACK, bg) >= contrastRatio(WHITE, bg)) BLACK else WHITE

/**
 * [fg] puxada para o branco (fundos escuros) ou para o preto (fundos claros) até passar de [min] sobre todos os
 * [bgs]. Cor que já passa volta igual: o ajuste só entra quando precisa.
 */
fun legibleHex(fg: Long, bgs: List<Long>, min: Double = 4.5): Long {
    if (bgs.all { contrastRatio(fg, it) >= min }) return fg
    val target = if (bgs.maxOf { relativeLuminance(it) } < 0.18) WHITE else BLACK
    for (step in 1..20) {
        val mixed = mix(fg, target, step / 20.0)
        if (bgs.all { contrastRatio(mixed, it) >= min }) return mixed
    }
    return target
}

private fun mix(a: Long, b: Long, t: Double): Long {
    fun channel(shift: Int): Long {
        val ca = (a shr shift) and 0xFF
        val cb = (b shr shift) and 0xFF
        return (ca + (cb - ca) * t).roundToLong().coerceIn(0, 255) shl shift
    }
    return 0xFF000000L or channel(16) or channel(8) or channel(0)
}
