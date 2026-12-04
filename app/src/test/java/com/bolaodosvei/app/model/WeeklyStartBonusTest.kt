package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A Cerimônia promete +5 pts na loja no 1º palpite da semana: pagos uma vez por semana. O iOS roda os mesmos casos. */
class WeeklyStartBonusTest {

    @Test fun primeiroPalpiteDaSemanaPagaCinco() =
        assertEquals(mapOf("401" to 10, "largada_2026-W49" to 5), withWeeklyStartBonus(mapOf("401" to 10), "2026-W49"))

    @Test fun segundoPalpiteDaMesmaSemanaNaoPagaDeNovo() =
        assertNull(withWeeklyStartBonus(mapOf("401" to 10, "largada_2026-W49" to 5), "2026-W49"))

    @Test fun semanaNovaPagaDeNovo() =
        assertEquals(5, withWeeklyStartBonus(mapOf("largada_2026-W49" to 5), "2026-W50")?.get("largada_2026-W50"))
}
