package com.bolaodosvei.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrato de contraste das cores de clube (WCAG 2.x), nos 68 temas e no padrão. Se um tema novo entrar com uma
 * cor que não passa, este teste diz qual: o número no DESIGN.md não apodrece em silêncio.
 */
class ClubColorContractTest {

    private val todos = (ClubThemesCatalog.allThemes + DefaultAppTheme).distinctBy { it.id }

    private fun falhas(minimo: Double, medida: (AppThemePreset) -> Double) =
        todos.map { it.id to medida(it) }.filter { it.second < minimo }
            .joinToString { "${it.first} %.2f:1".format(it.second) }

    @Test fun textoSobreODestaqueLegivel() =
        assertEquals("", falhas(4.5) { contrastRatio(it.onBrandFillHex, it.brandFillHex) })

    /** O destaque (chip, aba, botão) se distingue do card: 3:1, o mínimo de componente. */
    @Test fun destaqueSeDistingueDoCard() =
        assertEquals("", falhas(3.0) { contrastRatio(it.brandFillHex, it.cardHex) })

    @Test fun corDoClubeComoTextoLegivelNoCard() =
        assertEquals("", falhas(4.5) { contrastRatio(it.brandTextHex, it.cardHex) })

    @Test fun corDoClubeComoTextoLegivelNaSuperficie() =
        assertEquals("", falhas(4.5) { contrastRatio(it.brandTextHex, it.surfaceHex) })

    /** O valor da Sequência 🔥 no Perfil, na superfície do tema. */
    @Test fun laranjaDaSequenciaLegivelNaSuperficie() =
        assertEquals("", falhas(4.5) { contrastRatio(streakOrangeHex(it.isLightTheme), it.surfaceHex) })

    /**
     * A cor do vermelho de texto (liveRedTextHex) no card e sob a tinta de 16% do LiveRed, que é como o "LIVE 32'"
     * e o ▼ do ranking a usam. É o contrato da cor, não de onde ela é usada.
     */
    @Test fun vermelhoAoVivoLegivelNoCard() =
        assertEquals("", falhas(4.5) {
            val vermelho = liveRedTextHex(it.isLightTheme)
            minOf(contrastRatio(vermelho, it.cardHex), contrastRatio(vermelho, tinta(0xFFFF3D57L, 0.16, it.cardHex)))
        })

    /** [fg] com opacidade [alfa] por cima de [bg], canal a canal. */
    private fun tinta(fg: Long, alfa: Double, bg: Long): Long =
        listOf(16, 8, 0).fold(0xFF000000L) { cor, shift ->
            val c = ((fg shr shift) and 0xFF) * alfa + ((bg shr shift) and 0xFF) * (1 - alfa)
            cor or (Math.round(c) shl shift)
        }

    @Test fun contasDaWcag() {
        assertEquals(21.0, contrastRatio(0xFF000000, 0xFFFFFFFF), 0.01)
        assertEquals(1.0, contrastRatio(0xFF38BDF8, 0xFF38BDF8), 0.001)
        // Azul-céu (Grêmio, Brighton…): o limiar antigo (luminância > 0,45) dava branco a 2,14:1; o certo é preto.
        assertEquals(0xFF000000, readableOnHex(0xFF38BDF8))
        assertEquals(0xFFFFFFFF, readableOnHex(0xFF065F46))
    }

    /** Cor que já passa não muda: o ajuste só entra quando precisa (Flamengo no card escuro continua o vermelho). */
    @Test fun corQueJaPassaNaoMuda() {
        val ok = contrastRatio(0xFFFF2E3B, 0xFF171A24)
        assertTrue("pré-condição: vermelho no card escuro $ok", ok >= 4.5)
        assertEquals(0xFFFF2E3B, legibleHex(0xFFFF2E3B, listOf(0xFF171A24)))
    }
}
