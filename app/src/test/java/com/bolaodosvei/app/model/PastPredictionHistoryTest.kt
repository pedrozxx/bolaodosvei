package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Filtro "Anteriores": só jogos encerrados em que você palpitou, do mais recente para o mais antigo. */
class PastPredictionHistoryTest {

    private fun jogo(id: String, dayOffset: Int, hora: String = "16:00", status: MatchStatus = MatchStatus.FINISHED) = Match(
        id = id,
        league = League.BRASILEIRAO,
        homeTeam = TeamInfo("Casa", "CAS", 0xFF000000),
        awayTeam = TeamInfo("Fora", "FOR", 0xFFFFFFFF),
        homeScore = 1,
        awayScore = 0,
        status = status,
        minute = 90,
        kickoffTime = hora,
        stadium = "Estádio",
        dayOffset = dayOffset
    )

    private fun palpite(id: String) = Prediction(id, 1, 0, false)

    @Test fun soJogosComPalpite() {
        val historico = pastPredictionHistory(listOf(jogo("a", -1), jogo("b", -1)), mapOf("a" to palpite("a")))
        assertEquals(listOf("a"), historico.map { it.id })
    }

    @Test fun maisRecentePrimeiroInclusiveNoMesmoDia() {
        val jogos = listOf(jogo("antigo", -5), jogo("ontem-cedo", -1, "13:00"), jogo("ontem-tarde", -1, "21:30"))
        val historico = pastPredictionHistory(jogos, jogos.associate { it.id to palpite(it.id) })
        assertEquals(listOf("ontem-tarde", "ontem-cedo", "antigo"), historico.map { it.id })
    }

    @Test fun jogoNaoEncerradoFicaDeFora() {
        val jogos = listOf(jogo("adiado", -2, status = MatchStatus.SCHEDULED))
        assertEquals(emptyList<Match>(), pastPredictionHistory(jogos, mapOf("adiado" to palpite("adiado"))))
    }
}
