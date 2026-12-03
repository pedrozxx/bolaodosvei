package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RankDeltasTest {

    private val eu = "u_eu"
    private val rival = "u_rival"

    @Test
    fun `quem sobe ganha seta para cima e quem cai ganha seta para baixo`() {
        val antes = mapOf(rival to 1, eu to 2)
        val agora = mapOf(eu to 1, rival to 2)
        assertEquals(mapOf(eu to 1, rival to -1), rankDeltas(antes, agora, shown = emptyMap()))
    }

    @Test
    fun `sem mudanca no ranking as setas que estao na tela continuam`() {
        // Bug: a sala e os jogos recalculam o ranking a cada 30 s, e a conta sem mudança zerava as setas
        // um segundo depois de aparecerem.
        val ranking = mapOf(eu to 1, rival to 2)
        val naTela = mapOf(eu to 1, rival to -1)
        assertEquals(naTela, rankDeltas(ranking, ranking, shown = naTela))
    }

    @Test
    fun `entrar alguem ou trocar de sala recomeca sem seta`() {
        val antes = mapOf(eu to 1, rival to 2)
        val agora = mapOf("u_novo" to 1, eu to 2, rival to 3)
        assertEquals(emptyMap<String, Int>(), rankDeltas(antes, agora, shown = mapOf(eu to 1)))
    }

    @Test
    fun `primeira conta nao tem com o que comparar`() {
        assertEquals(emptyMap<String, Int>(), rankDeltas(emptyMap(), mapOf(eu to 1), shown = emptyMap()))
    }
}
