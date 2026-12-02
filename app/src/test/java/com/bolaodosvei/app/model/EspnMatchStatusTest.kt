package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Status da ESPN: jogo adiado vem como "post" com completed=false e placar 0x0, e não pode pagar pontos. */
class EspnMatchStatusTest {

    @Test fun encerradoDeVerdade() = assertEquals(MatchStatus.FINISHED, espnMatchStatus("post", "FT", completed = true))

    /** Formato real (bra.1 401840998, STATUS_POSTPONED): "post", completed=false. */
    @Test fun adiadoNaoEstaEncerrado() =
        assertEquals(MatchStatus.SCHEDULED, espnMatchStatus("post", "Postponed", completed = false))

    @Test fun aoVivo() = assertEquals(MatchStatus.LIVE, espnMatchStatus("in", "67'", completed = false))

    @Test fun intervalo() = assertEquals(MatchStatus.HALFTIME, espnMatchStatus("in", "HT", completed = false))

    @Test fun agendado() = assertEquals(MatchStatus.SCHEDULED, espnMatchStatus("pre", "Sat 16:00", completed = false))
}
