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
    private val agora = 1_764_612_000_000L

    /** Dado velho: consulta mesmo sem jogo, para enxergar os jogos do dia seguinte (senão o laço parava). */
    @Test fun dadoComMaisDe30MinConsultaMesmoSemJogo() =
        assertTrue(shouldPollInBackground(emptyList(), tudoLigado, agora - 31 * 60_000, agora))

    /** Todas as ligas desligadas no app: não há notificação para dar, nem com o dado velho. */
    @Test fun todasAsLigasDesligadasNaoConsulta() = assertFalse(
        shouldPollInBackground(emptyList(), NotificationSettings(League.entries.associateWith { false }), 0L, agora)
    )

    @Test fun nuncaBuscouConsulta() = assertTrue(shouldPollInBackground(emptyList(), tudoLigado, 0L, agora))

    @Test fun jogoAoVivoConsulta() = assertTrue(shouldPollInBackground(listOf(jogo(MatchStatus.LIVE)), tudoLigado, agora, agora))

    @Test fun jogoDeHojeAindaPorComecarConsulta() =
        assertTrue(shouldPollInBackground(listOf(jogo(MatchStatus.SCHEDULED)), tudoLigado, agora, agora))

    @Test fun soJogosEncerradosNaoConsulta() =
        assertFalse(shouldPollInBackground(listOf(jogo(MatchStatus.FINISHED)), tudoLigado, agora, agora))

    @Test fun jogoSoAmanhaNaoConsulta() =
        assertFalse(shouldPollInBackground(listOf(jogo(MatchStatus.SCHEDULED, dayOffset = 1)), tudoLigado, agora, agora))

    @Test fun ligaComNotificacaoDesligadaNaoConsulta() = assertFalse(
        shouldPollInBackground(
            listOf(jogo(MatchStatus.LIVE)),
            NotificationSettings(League.entries.associateWith { it != League.BRASILEIRAO }),
            agora,
            agora
        )
    )

    @Test fun semJogosNaoConsulta() = assertFalse(shouldPollInBackground(emptyList(), tudoLigado, agora, agora))
}
