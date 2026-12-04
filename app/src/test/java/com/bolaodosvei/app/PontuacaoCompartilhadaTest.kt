package com.bolaodosvei.app

import com.bolaodosvei.app.model.League
import com.bolaodosvei.app.model.Match
import com.bolaodosvei.app.model.MatchStatus
import com.bolaodosvei.app.model.Prediction
import com.bolaodosvei.app.model.StreakState
import com.bolaodosvei.app.model.TeamInfo
import com.bolaodosvei.app.model.calculatePredictionPoints
import com.bolaodosvei.app.model.creditablePredictionPoints
import com.bolaodosvei.app.model.pointsWithoutJoker
import com.bolaodosvei.app.model.selectGoldenMatchId
import com.bolaodosvei.app.model.streakLootBoxes
import com.bolaodosvei.app.model.updateStreakOnPrediction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Roda os casos de testdata/pontuacao.tsv, testdata/jogo-de-ouro.tsv e testdata/sequencia.tsv, os mesmos que o iOS roda em
 * ios/Tests/PontuacaoCheck.swift.
 */
class PontuacaoCompartilhadaTest {

    private val tab = Char(9)

    private fun placar(texto: String): Pair<Int, Int> =
        texto.split('x').let { (casa, fora) -> casa.toInt() to fora.toInt() }

    private fun casos(nome: String, minimo: Int): List<List<String>> {
        // O Gradle roda o teste de dentro de app/; as tabelas ficam na raiz do repositório.
        val arquivo = File("../testdata/$nome")
        assertTrue("tabela não encontrada: ${arquivo.absolutePath}", arquivo.exists())
        val casos = arquivo.readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split(tab) }
        assertTrue("$nome com poucos casos: ${casos.size}", casos.size >= minimo)
        return casos
    }

    private fun jogo(id: String, status: MatchStatus, casa: Int = 0, fora: Int = 0, dayOffset: Int = 0) = Match(
        id = id,
        league = League.BRASILEIRAO,
        homeTeam = TeamInfo("Mandante", "MAN", 0xFF000000),
        awayTeam = TeamInfo("Visitante", "VIS", 0xFFFFFFFF),
        homeScore = casa,
        awayScore = fora,
        status = status,
        minute = 0,
        kickoffTime = "16:00",
        stadium = "",
        dayOffset = dayOffset
    )

    @Test
    fun `pontuacao bate com a tabela compartilhada com o iOS`() {
        val erros = casos("pontuacao.tsv", minimo = 10).mapNotNull { colunas ->
            assertEquals("colunas no caso: ${colunas.first()}", 8, colunas.size)
            val (caso, status, real, palpite, coringa) = colunas
            val (casa, fora) = placar(real)
            val partida = jogo("m1", MatchStatus.valueOf(status), casa, fora)
            val pred = if (palpite == "-") null else placar(palpite).let { (c, f) ->
                Prediction("m1", c, f, isJoker = coringa == "sim")
            }
            val pontos = calculatePredictionPoints(partida, pred)
            val obtido = Triple(pontos, creditablePredictionPoints(partida, pred), pointsWithoutJoker(pontos, pred?.isJoker == true))
            val esperado = Triple(colunas[5].toInt(), colunas[6].toInt(), colunas[7].toInt())
            if (obtido == esperado) null else "$caso: esperava $esperado (pontos, creditáveis, acerto), veio $obtido"
        }
        assertTrue(erros.joinToString(separator = " | "), erros.isEmpty())
    }

    @Test
    fun `jogo de ouro bate com a tabela compartilhada com o iOS`() {
        val erros = casos("jogo-de-ouro.tsv", minimo = 5).mapNotNull { colunas ->
            assertEquals("colunas no caso: ${colunas.first()}", 4, colunas.size)
            val (caso, dia, lista, esperado) = colunas
            val jogos = if (lista == "-") emptyList() else lista.split(',').map { item ->
                val (id, dayOffset, status) = item.split(':')
                jogo(id, MatchStatus.valueOf(status), dayOffset = dayOffset.toInt())
            }
            val obtido = selectGoldenMatchId(jogos, dia) ?: "-"
            if (obtido == esperado) null else "$caso: esperava $esperado, veio $obtido"
        }
        assertTrue(erros.joinToString(separator = " | "), erros.isEmpty())
    }

    @Test
    fun `sequencia e escudo de gelo batem com a tabela compartilhada com o iOS`() {
        fun lista(texto: String) = if (texto == "-") emptyList() else texto.split(',')
        val erros = casos("sequencia.tsv", minimo = 10).mapNotNull { colunas ->
            assertEquals("colunas no caso: ${colunas.first()}", 8, colunas.size)
            val (seq, melhor, escudos, congelados, marca) = colunas[1].split('/').map { it.toInt() }
            val antes = StreakState(seq, melhor, escudos, colunas[2].takeIf { it != "-" }, congelados)
            val hoje = colunas[3]
            val diasComJogo = lista(colunas[4]).map { it.split('@') }.groupBy({ it[1] }, { it[0] })
            val depois = updateStreakOnPrediction(antes, hoje, diasComJogo, lista(colunas[5]).toSet())
            val (caixas, marcaNova) = streakLootBoxes(marca, depois.currentStreak)
            val obtido = with(depois) { "$currentStreak/$bestStreak/$iceShields/$frozenDays/$marcaNova $caixas" }
            val esperado = "${colunas[6]} ${colunas[7]}"
            if (obtido == esperado && depois.lastPlayedDay == hoje) null
            else "${colunas[0]}: esperava $esperado, veio $obtido (último dia ${depois.lastPlayedDay})"
        }
        assertTrue(erros.joinToString(separator = " | "), erros.isEmpty())
    }
}
