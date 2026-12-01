package com.bolaodosvei.app.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** O palpite fecha no apito inicial, mesmo que o app ainda não tenha atualizado o status do jogo. */
class IsPredictionLockedTest {

    private val inicio = 1_764_612_000_000L // horário marcado do jogo (epoch ms)

    private fun jogo(status: MatchStatus, kickoff: Long = inicio) = Match(
        id = "m1",
        league = League.BRASILEIRAO,
        homeTeam = TeamInfo("Casa", "CAS", 0xFF000000),
        awayTeam = TeamInfo("Fora", "FOR", 0xFFFFFFFF),
        homeScore = 0,
        awayScore = 0,
        status = status,
        minute = 0,
        kickoffTime = "16:00",
        stadium = "Estádio",
        kickoffEpochMillis = kickoff
    )

    @Test fun agendadoAntesDoInicioEstaAberto() =
        assertFalse(isPredictionLocked(jogo(MatchStatus.SCHEDULED), nowMillis = inicio - 60_000))

    @Test fun agendadoDepoisDoInicioTravaMesmoComStatusVelho() =
        assertTrue(isPredictionLocked(jogo(MatchStatus.SCHEDULED), nowMillis = inicio))

    @Test fun aoVivoTrava() = assertTrue(isPredictionLocked(jogo(MatchStatus.LIVE), nowMillis = inicio - 60_000))

    @Test fun encerradoTrava() = assertTrue(isPredictionLocked(jogo(MatchStatus.FINISHED), nowMillis = inicio - 60_000))

    @Test fun semHorarioConhecidoDecidePeloStatus() =
        assertFalse(isPredictionLocked(jogo(MatchStatus.SCHEDULED, kickoff = 0), nowMillis = inicio))
}
