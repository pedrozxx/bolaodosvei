package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Coringa é um por dia e não sai de um jogo que já começou: o crédito do 2x não volta atrás. */
class LockedJokerOfDayTest {

    private val agora = 1_764_612_000_000L

    private fun jogo(id: String, status: MatchStatus = MatchStatus.SCHEDULED, kickoff: Long = agora + 3_600_000) = Match(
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
        kickoffEpochMillis = kickoff
    )

    private fun coringa(id: String) = Prediction(id, 1, 0, isJoker = true)

    /** Coringa no jogo A, que já terminou (e pagou 2x): não pode ir para o jogo B do mesmo dia. */
    @Test fun coringaEmJogoEncerradoSegura() {
        val a = jogo("A", MatchStatus.FINISHED)
        assertEquals(a, lockedJokerOfDay("B", listOf(a, jogo("B")), mapOf("A" to coringa("A")), agora))
    }

    /** Mesmo com o status velho em memória, passou da hora marcada: já começou. */
    @Test fun coringaEmJogoQueJaPassouDaHoraSegura() {
        val a = jogo("A", kickoff = agora - 60_000)
        assertEquals(a, lockedJokerOfDay("B", listOf(a, jogo("B")), mapOf("A" to coringa("A")), agora))
    }

    @Test fun coringaEmJogoQueNaoComecouPodeMudar() =
        assertNull(lockedJokerOfDay("B", listOf(jogo("A"), jogo("B")), mapOf("A" to coringa("A")), agora))

    @Test fun semCoringaNoDiaPodeMudar() =
        assertNull(lockedJokerOfDay("B", listOf(jogo("A", MatchStatus.FINISHED), jogo("B")), emptyMap(), agora))
}
