package com.bolaodosvei.app.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Em segundo plano o app só consulta a ESPN se ainda houver notificação para dar hoje. */
class ShouldPollInBackgroundTest {

    private fun jogo(status: MatchStatus, dayOffset: Int = 0, league: League = League.BRASILEIRAO) = Match(
        id = "m-$status-$dayOffset-$league",
        league = league,
        homeTeam = TeamInfo("Casa", "CAS", 0xFF000000),
        awayTeam = TeamInfo("Fora", "FOR", 0xFFFFFFFF),
        homeScore = 0,
        awayScore = 0,
        status = status,
        minute = 0,
        kickoffTime = "16:00",
        stadium = "Estádio",
        dayOffset = dayOffset
    )

    private val tudoLigado = NotificationSettings()

    @Test fun jogoAoVivoConsulta() = assertTrue(shouldPollInBackground(listOf(jogo(MatchStatus.LIVE)), tudoLigado))

    @Test fun jogoDeHojeAindaPorComecarConsulta() =
        assertTrue(shouldPollInBackground(listOf(jogo(MatchStatus.SCHEDULED)), tudoLigado))

    @Test fun soJogosEncerradosNaoConsulta() =
        assertFalse(shouldPollInBackground(listOf(jogo(MatchStatus.FINISHED)), tudoLigado))

    @Test fun jogoSoAmanhaNaoConsulta() =
        assertFalse(shouldPollInBackground(listOf(jogo(MatchStatus.SCHEDULED, dayOffset = 1)), tudoLigado))

    @Test fun ligaComNotificacaoDesligadaNaoConsulta() = assertFalse(
        shouldPollInBackground(
            listOf(jogo(MatchStatus.LIVE)),
            NotificationSettings(League.entries.associateWith { it != League.BRASILEIRAO })
        )
    )

    @Test fun semJogosNaoConsulta() = assertFalse(shouldPollInBackground(emptyList(), tudoLigado))
}
