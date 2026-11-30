package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** O card do palpite mostra a posição de cada time; o nome do placar e o da tabela vêm de endpoints diferentes da ESPN. */
class StandingRowForTest {

    private fun linha(pos: Int, nome: String, sigla: String) =
        StandingRow(pos, nome, sigla, 0xFF000000, "", 30, 15, 5, 10, 40, 30, 50)

    private val tabela = listOf(linha(1, "Botafogo", "BOT"), linha(2, "Flamengo", "FLA"), linha(5, "Atlético-MG", "CAM"))

    private fun time(nome: String, sigla: String) = TeamInfo(nome, sigla, 0xFF000000)

    @Test fun achaPeloNome() = assertEquals(2, tabela.rowFor(time("Flamengo", "XXX"))?.position)

    @Test fun nomeIgnoraMaiusculas() = assertEquals(2, tabela.rowFor(time("FLAMENGO", "XXX"))?.position)

    @Test fun siglaIgualNaoBastaParaMostrarPosicao() = assertNull(tabela.rowFor(time("Camboriú", "CAM")))

    @Test fun timeForaDaTabelaNaoMostraNada() = assertNull(tabela.rowFor(time("Getafe", "GET")))

    /** Copa (grupos e mata-mata) não mostra posição: a ESPN devolve a fase de grupos até na final. */
    @Test fun soPontosCorridosMostramPosicao() = assertEquals(
        setOf(League.BRASILEIRAO, League.PREMIER_LEAGUE, League.LA_LIGA),
        League.entries.filter { it.isRoundRobin }.toSet()
    )
}
