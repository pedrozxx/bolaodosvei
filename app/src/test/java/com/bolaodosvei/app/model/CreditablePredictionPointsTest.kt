package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Crédito na loja é permanente: só pode sair de placar final, nunca de placar parcial. */
class CreditablePredictionPointsTest {

    private fun jogo(status: MatchStatus) = Match(
        id = "m1",
        league = League.BRASILEIRAO,
        homeTeam = TeamInfo("Casa", "CAS", 0xFF000000),
        awayTeam = TeamInfo("Fora", "FOR", 0xFFFFFFFF),
        homeScore = 1,
        awayScore = 0,
        status = status,
        minute = 30,
        kickoffTime = "16:00",
        stadium = "Estádio"
    )

    private val cravada = Prediction("m1", 1, 0)

    @Test fun jogoAoVivoNaoCreditaPontos() =
        assertEquals(0, creditablePredictionPoints(jogo(MatchStatus.LIVE), cravada))

    @Test fun intervaloNaoCreditaPontos() =
        assertEquals(0, creditablePredictionPoints(jogo(MatchStatus.HALFTIME), cravada))

    @Test fun jogoEncerradoCreditaOsPontosDoPalpite() =
        assertEquals(10, creditablePredictionPoints(jogo(MatchStatus.FINISHED), cravada))

    @Test fun jogoEncerradoComCoringaCreditaODobro() =
        assertEquals(20, creditablePredictionPoints(jogo(MatchStatus.FINISHED), cravada.copy(isJoker = true)))
}
