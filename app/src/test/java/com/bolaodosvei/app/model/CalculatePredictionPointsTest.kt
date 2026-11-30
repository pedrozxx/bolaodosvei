package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Regra exibida no app: 10 pts cravada • 7 pts saldo • 5 pts vencedor; Coringa dobra. */
class CalculatePredictionPointsTest {

    private fun jogo(casa: Int, fora: Int, status: MatchStatus = MatchStatus.FINISHED) = Match(
        id = "m1",
        league = League.BRASILEIRAO,
        homeTeam = TeamInfo("Casa", "CAS", 0xFF000000),
        awayTeam = TeamInfo("Fora", "FOR", 0xFFFFFFFF),
        homeScore = casa,
        awayScore = fora,
        status = status,
        minute = 90,
        kickoffTime = "16:00",
        stadium = "Estádio"
    )

    private fun palpite(casa: Int, fora: Int, coringa: Boolean = false) = Prediction("m1", casa, fora, coringa)

    private fun pontos(jogo: Match, palpite: Prediction?) = calculatePredictionPoints(jogo, palpite)

    @Test fun placarExatoVale10() = assertEquals(10, pontos(jogo(2, 1), palpite(2, 1)))

    @Test fun vencedorESaldoCertosValem7() = assertEquals(7, pontos(jogo(3, 2), palpite(2, 1)))

    @Test fun empateComOutroPlacarValem7PorqueOSaldoBate() = assertEquals(7, pontos(jogo(1, 1), palpite(0, 0)))

    @Test fun soOVencedorCertoVale5() = assertEquals(5, pontos(jogo(3, 0), palpite(1, 0)))

    @Test fun visitanteVencedorCertoVale5() = assertEquals(5, pontos(jogo(0, 2), palpite(1, 4)))

    @Test fun resultadoErradoVale0() = assertEquals(0, pontos(jogo(2, 1), palpite(1, 1)))

    @Test fun empateRealComPalpiteDeVitoriaVale0() = assertEquals(0, pontos(jogo(1, 1), palpite(2, 0)))

    @Test fun vitoriaDoVisitanteComPalpiteDeEmpateVale0() = assertEquals(0, pontos(jogo(0, 2), palpite(1, 1)))

    @Test fun vitoriaDoVisitanteComPalpiteDoMandanteVale0() = assertEquals(0, pontos(jogo(0, 2), palpite(2, 0)))

    /** O card e o ranking mostram pontos provisórios durante o jogo. */
    @Test fun jogoAoVivoJaContaPontos() = assertEquals(10, pontos(jogo(1, 0, MatchStatus.LIVE), palpite(1, 0)))

    @Test fun coringaDobraOPlacarExato() = assertEquals(20, pontos(jogo(2, 1), palpite(2, 1, coringa = true)))

    @Test fun coringaDobraOSaldo() = assertEquals(14, pontos(jogo(3, 2), palpite(2, 1, coringa = true)))

    @Test fun coringaNaoSalvaResultadoErrado() = assertEquals(0, pontos(jogo(2, 1), palpite(0, 3, coringa = true)))

    @Test fun semPalpiteVale0() = assertEquals(0, pontos(jogo(2, 1), null))

    @Test fun jogoAgendadoVale0() = assertEquals(0, pontos(jogo(0, 0, MatchStatus.SCHEDULED), palpite(0, 0)))
}
