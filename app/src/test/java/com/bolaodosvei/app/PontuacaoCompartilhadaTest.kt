package com.bolaodosvei.app

import com.bolaodosvei.app.model.League
import com.bolaodosvei.app.model.Match
import com.bolaodosvei.app.model.MatchStatus
import com.bolaodosvei.app.model.Prediction
import com.bolaodosvei.app.model.TeamInfo
import com.bolaodosvei.app.model.calculatePredictionPoints
import com.bolaodosvei.app.model.creditablePredictionPoints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Roda os casos de testdata/pontuacao.tsv, os mesmos que o iOS roda em ios/Tests/PontuacaoCheck.swift. */
class PontuacaoCompartilhadaTest {

    private val tab = Char(9)

    private fun placar(texto: String): Pair<Int, Int> =
        texto.split('x').let { (casa, fora) -> casa.toInt() to fora.toInt() }

    @Test
    fun `pontuacao bate com a tabela compartilhada com o iOS`() {
        // O Gradle roda o teste de dentro de app/; a tabela fica na raiz do repositório.
        val arquivo = File("../testdata/pontuacao.tsv")
        assertTrue("tabela não encontrada: ${arquivo.absolutePath}", arquivo.exists())
        val casos = arquivo.readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split(tab) }
        assertTrue("tabela com poucos casos: ${casos.size}", casos.size >= 10)

        val erros = casos.mapNotNull { colunas ->
            assertEquals("colunas no caso: ${colunas.first()}", 7, colunas.size)
            val (caso, status, real, palpite, coringa) = colunas
            val (casa, fora) = placar(real)
            val jogo = Match(
                id = "m1",
                league = League.BRASILEIRAO,
                homeTeam = TeamInfo("Mandante", "MAN", 0xFF000000),
                awayTeam = TeamInfo("Visitante", "VIS", 0xFFFFFFFF),
                homeScore = casa,
                awayScore = fora,
                status = MatchStatus.valueOf(status),
                minute = 0,
                kickoffTime = "16:00",
                stadium = ""
            )
            val pred = if (palpite == "-") null else placar(palpite).let { (c, f) ->
                Prediction("m1", c, f, isJoker = coringa == "sim")
            }
            val obtido = calculatePredictionPoints(jogo, pred) to creditablePredictionPoints(jogo, pred)
            val esperado = colunas[5].toInt() to colunas[6].toInt()
            if (obtido == esperado) null else "$caso: esperava $esperado (pontos, creditáveis), veio $obtido"
        }
        assertTrue(erros.joinToString(separator = " | "), erros.isEmpty())
    }
}
