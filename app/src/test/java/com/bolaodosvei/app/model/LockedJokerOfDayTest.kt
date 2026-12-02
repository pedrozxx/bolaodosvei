package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Coringa é um por dia e não sai de um jogo que já começou: o crédito do 2x não volta atrás, e trocar de lugar
 * vendo o jogo rolar não vale. Só o jogo que a ESPN diz que foi adiado solta o Coringa.
 */
class LockedJokerOfDayTest {

    private val agora = 1_764_612_000_000L

    private fun jogo(
        id: String,
        status: MatchStatus = MatchStatus.SCHEDULED,
        kickoff: Long = agora + 3_600_000,
        adiado: Boolean = false
    ) = Match(
        id = id,
        league = League.BRASILEIRAO,
        homeTeam = TeamInfo("Casa", "CAS", 0xFF000000),
        awayTeam = TeamInfo("Fora", "FOR", 0xFFFFFFFF),
        homeScore = 0,
        awayScore = 0,
        status = status,
        minute = 0,
        kickoffTime = "16:00",
        stadium = "Estádio",
        kickoffEpochMillis = kickoff,
        postponed = adiado
    )

    private fun coringa(id: String) = Prediction(id, 1, 0, isJoker = true)

    private fun segura(a: Match) = lockedJokerOfDay("B", listOf(a, jogo("B")), mapOf(a.id to coringa(a.id)), agora)

    /** Coringa no jogo A, que já terminou (e pagou 2x): não pode ir para o jogo B do mesmo dia. */
    @Test fun coringaEmJogoEncerradoSegura() = jogo("A", MatchStatus.FINISHED).let { assertEquals(it, segura(it)) }

    @Test fun coringaEmJogoAoVivoSegura() = jogo("A", MatchStatus.LIVE).let { assertEquals(it, segura(it)) }

    /** Status velho em memória (ESPN fora do ar ou bloqueada), mas passou da hora: o jogo está rolando. */
    @Test fun statusVelhoDepoisDaHoraSegura() = jogo("A", kickoff = agora - 60_000).let { assertEquals(it, segura(it)) }

    /** Adiado: a ESPN manda "post" sem completed; não vai pagar nada, então o Coringa sai (com o PR do adiado). */
    @Test fun adiadoAgendadoSoltaOCoringa() = assertNull(segura(jogo("A", kickoff = agora - 60_000, adiado = true)))

    /** Sem o PR do adiado, "post" ainda vira encerrado e já pagou o 2x: soltar pagaria outro. Segura. */
    @Test fun adiadoTratadoComoEncerradoSegura() = jogo("A", MatchStatus.FINISHED, adiado = true).let { assertEquals(it, segura(it)) }

    @Test fun coringaEmJogoQueNaoComecouPodeMudar() = assertNull(segura(jogo("A")))

    /** Formato da ESPN: "post" sem completed=true é adiado ou cancelado; "post" com true é encerrado. */
    @Test fun espnAdiado() {
        assertEquals(true, espnPostponed("post", completed = false))
        assertEquals(true, espnPostponed("post", completed = null))
        assertEquals(false, espnPostponed("post", completed = true))
        assertEquals(false, espnPostponed("in", completed = false))
    }

    @Test fun semCoringaNoDiaPodeMudar() =
        assertNull(lockedJokerOfDay("B", listOf(jogo("A", MatchStatus.FINISHED), jogo("B")), emptyMap(), agora))
}
