package com.bolaodosvei.app

import com.bolaodosvei.app.model.FriendBolao
import com.bolaodosvei.app.model.League
import com.bolaodosvei.app.model.Match
import com.bolaodosvei.app.model.MatchStatus
import com.bolaodosvei.app.model.Prediction
import com.bolaodosvei.app.model.ROOM_OWNER_INACTIVITY_LIMIT_MS
import com.bolaodosvei.app.model.StandingRow
import com.bolaodosvei.app.model.StreakState
import com.bolaodosvei.app.model.TeamInfo
import com.bolaodosvei.app.model.buildPendingVaultResults
import com.bolaodosvei.app.model.calculatePredictionPoints
import com.bolaodosvei.app.model.computeLiveGoalThermometer
import com.bolaodosvei.app.model.computeMatchOracle
import com.bolaodosvei.app.model.isNewerVersion
import com.bolaodosvei.app.model.isValidEmail
import com.bolaodosvei.app.model.resolveRoomOwnerId
import com.bolaodosvei.app.model.selectGoldenMatchId
import com.bolaodosvei.app.model.updateStreakOnPrediction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BolaoCoreTest {

    private fun sampleMatch(
        homeScore: Int = 2,
        awayScore: Int = 1,
        status: MatchStatus = MatchStatus.FINISHED,
        homeName: String = "Flamengo",
        awayName: String = "Vasco",
        id: String = "m1"
    ): Match = Match(
        id = id,
        league = League.BRASILEIRAO,
        homeTeam = TeamInfo(homeName, "FLA", 0xFFE53935),
        awayTeam = TeamInfo(awayName, "VAS", 0xFF334155),
        homeScore = homeScore,
        awayScore = awayScore,
        status = status,
        minute = 90,
        kickoffTime = "16:00",
        stadium = "Maracanã"
    )

    @Test
    fun calculatePredictionPoints_baseAndJokerRules() {
        val finished = sampleMatch(homeScore = 2, awayScore = 1, status = MatchStatus.FINISHED)
        val scheduled = sampleMatch(homeScore = 0, awayScore = 0, status = MatchStatus.SCHEDULED)
        val drawMatch = sampleMatch(homeScore = 1, awayScore = 1, status = MatchStatus.LIVE)

        // Scheduled or null => 0
        assertEquals(0, calculatePredictionPoints(finished, null))
        assertEquals(0, calculatePredictionPoints(scheduled, Prediction("m1", 0, 0, isJoker = true)))

        // Exact score => 10 (20 with Joker)
        assertEquals(10, calculatePredictionPoints(finished, Prediction("m1", 2, 1)))
        assertEquals(20, calculatePredictionPoints(finished, Prediction("m1", 2, 1, isJoker = true)))

        // Same winner + same goal difference => 7 (14 with Joker)
        assertEquals(7, calculatePredictionPoints(finished, Prediction("m1", 1, 0)))
        assertEquals(14, calculatePredictionPoints(finished, Prediction("m1", 3, 2, isJoker = true)))

        // Same winner + different goal difference => 5 (10 with Joker)
        assertEquals(5, calculatePredictionPoints(finished, Prediction("m1", 3, 0)))
        assertEquals(10, calculatePredictionPoints(finished, Prediction("m1", 4, 1, isJoker = true)))

        // Non-exact draw => 7 (14 with Joker)
        assertEquals(7, calculatePredictionPoints(drawMatch, Prediction("m1", 0, 0)))
        assertEquals(14, calculatePredictionPoints(drawMatch, Prediction("m1", 2, 2, isJoker = true)))

        // Wrong outcome => 0 even with Joker
        assertEquals(0, calculatePredictionPoints(finished, Prediction("m1", 0, 2, isJoker = true)))
        assertEquals(0, calculatePredictionPoints(finished, Prediction("m1", 1, 1, isJoker = true)))
    }

    @Test
    fun computeMatchOracle_sumsTo100AndIdentifiesFavorite() {
        val match = sampleMatch(homeName = "Flamengo", awayName = "Vasco")

        // Fallback when standings empty
        val fallback = computeMatchOracle(match, emptyList())
        assertEquals(42, fallback.homeWinPct)
        assertEquals(28, fallback.drawPct)
        assertEquals(30, fallback.awayWinPct)
        assertEquals(100, fallback.homeWinPct + fallback.drawPct + fallback.awayWinPct)
        assertEquals("home", fallback.favorite)

        // Strong home vs weak away
        val standingsHomeFav = listOf(
            StandingRow(1, "Flamengo", "FLA", 0xFFE53935, "", 20, 16, 2, 2, 45, 12, 50),
            StandingRow(18, "Vasco", "VAS", 0xFF334155, "", 20, 3, 5, 12, 14, 38, 14)
        )
        val oracleHome = computeMatchOracle(match, standingsHomeFav)
        assertEquals(100, oracleHome.homeWinPct + oracleHome.drawPct + oracleHome.awayWinPct)
        assertEquals("home", oracleHome.favorite)
        assertTrue(oracleHome.homeWinPct > oracleHome.awayWinPct)

        // Weak home vs dominant away
        val standingsAwayFav = listOf(
            StandingRow(1, "Vasco", "VAS", 0xFF334155, "", 20, 17, 2, 1, 48, 10, 53),
            StandingRow(20, "Flamengo", "FLA", 0xFFE53935, "", 20, 2, 4, 14, 10, 42, 10)
        )
        val oracleAway = computeMatchOracle(match, standingsAwayFav)
        assertEquals(100, oracleAway.homeWinPct + oracleAway.drawPct + oracleAway.awayWinPct)
        assertEquals("away", oracleAway.favorite)
        assertTrue(oracleAway.awayWinPct > oracleAway.homeWinPct)
    }

    @Test
    fun isNewerVersion_comparesSemanticVersions() {
        assertTrue(isNewerVersion("1.2.0", "1.1.0"))
        assertTrue(isNewerVersion("v2.0.0", "1.9.9"))
        assertTrue(isNewerVersion("1.1.1", "1.1.0"))
        assertTrue(isNewerVersion("1.10.0", "1.2.0"))
        assertFalse(isNewerVersion("1.1.0", "1.1.0"))
        assertFalse(isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(isNewerVersion("1.0.9", "1.1.0"))
        assertFalse(isNewerVersion("0.9.9", "1.0.0"))
    }

    @Test
    fun isValidEmail_acceptsRealEmailsAndRejectsInvalidOnes() {
        assertTrue(isValidEmail("italo.silva@gmail.com"))
        assertTrue(isValidEmail("joao_123@hotmail.com"))
        assertTrue(isValidEmail("maria@outlook.com"))
        assertTrue(isValidEmail("torcedor@uol.com.br"))
        assertTrue(isValidEmail("contato@empresa.com.br"))
        assertTrue(isValidEmail("dev@proton.me"))

        assertFalse(isValidEmail(""))
        assertFalse(isValidEmail("semarroba"))
        assertFalse(isValidEmail("a@b"))
        assertFalse(isValidEmail("a@b.c"))
        assertFalse(isValidEmail("user@domain"))
        assertFalse(isValidEmail("a..b@gmail.com"))
        assertFalse(isValidEmail("user name@gmail.com"))
        assertFalse(isValidEmail("teste@teste.teste"))
        assertFalse(isValidEmail("user@fake.com"))
        assertFalse(isValidEmail("@gmail.com"))
    }

    @Test
    fun resolveRoomOwnerId_transfersAfterThreeDaysOfInactivity() {
        val dayMs = 24L * 60 * 60 * 1000
        val now = 1_700_000_000_000L

        val oldest = FriendBolao("u1", "Primeiro", "", 0xFF00C853, emptyMap(), joinedAt = now - 6 * dayMs, lastActiveAt = now - 1 * dayMs)
        val second = FriendBolao("u2", "Segundo", "", 0xFF3B82F6, emptyMap(), joinedAt = now - 4 * dayMs, lastActiveAt = now)
        val third = FriendBolao("u3", "Terceiro", "", 0xFFEF4444, emptyMap(), joinedAt = now - 2 * dayMs, lastActiveAt = now)

        assertEquals("u1", resolveRoomOwnerId(listOf(second, oldest, third), now))

        // Oldest inactive for > 3 days -> transfers to second oldest active member
        val inactiveOldest = oldest.copy(lastActiveAt = now - ROOM_OWNER_INACTIVITY_LIMIT_MS - 1000L)
        assertEquals("u2", resolveRoomOwnerId(listOf(third, inactiveOldest, second), now))

        // All inactive -> falls back to oldest member
        val allInactive = listOf(
            inactiveOldest,
            second.copy(lastActiveAt = now - ROOM_OWNER_INACTIVITY_LIMIT_MS - 5000L),
            third.copy(lastActiveAt = now - ROOM_OWNER_INACTIVITY_LIMIT_MS - 2000L)
        )
        assertEquals("u1", resolveRoomOwnerId(allInactive, now))
    }

    @Test
    fun buildPendingVaultResults_returnsUnclaimedFinishedMatchesWithPositiveSum() {
        val m1 = sampleMatch(homeScore = 2, awayScore = 1, status = MatchStatus.FINISHED).copy(id = "m1")
        val m2 = sampleMatch(homeScore = 1, awayScore = 0, status = MatchStatus.FINISHED).copy(id = "m2")
        val m3 = sampleMatch(homeScore = 0, awayScore = 0, status = MatchStatus.SCHEDULED).copy(id = "m3")
        val preds = mapOf(
            "m1" to Prediction("m1", 2, 1, isJoker = true), // 20 pts
            "m2" to Prediction("m2", 0, 2),                 // 0 pts
            "m3" to Prediction("m3", 1, 1)                  // scheduled -> ignored
        )

        val pending = buildPendingVaultResults(listOf(m1, m2, m3), preds, emptyMap())
        assertEquals(2, pending.size)
        assertEquals(20, pending.sumOf { it.points })

        // Once m1 is claimed, remaining m2 has 0 pts total -> vault stays hidden
        val afterClaim = buildPendingVaultResults(listOf(m1, m2, m3), preds, mapOf("m1" to 20))
        assertTrue(afterClaim.isEmpty())
    }

    @Test
    fun updateStreakOnPrediction_handlesContinueIceShieldAndReset() {
        val initial = StreakState()
        val day1 = updateStreakOnPrediction(initial, "20261201", emptyMap(), emptySet())
        assertEquals(1, day1.currentStreak)
        assertEquals(1, day1.bestStreak)
        assertEquals("20261201", day1.lastPlayedDay)

        // Same day again => unchanged
        val sameDay = updateStreakOnPrediction(day1, "20261201", emptyMap(), emptySet())
        assertEquals(day1, sameDay)

        // Next match day consecutive => increments
        val day2 = updateStreakOnPrediction(day1, "20261202", mapOf("20261201" to listOf("m1")), setOf("m1"))
        assertEquals(2, day2.currentStreak)
        assertEquals(2, day2.bestStreak)

        // Missed 20261203 (match day without a prediction), with 1 ice shield => consumes shield and increments
        val withShield = day2.copy(iceShields = 1)
        val savedByShield = updateStreakOnPrediction(withShield, "20261204", mapOf("20261203" to listOf("m3")), emptySet())
        assertEquals(3, savedByShield.currentStreak)
        assertEquals(0, savedByShield.iceShields)
        assertEquals(1, savedByShield.frozenDays)

        // Missed 20261205, without shield => resets to 1, preserves bestStreak
        val reset = updateStreakOnPrediction(savedByShield, "20261206", mapOf("20261205" to listOf("m5")), emptySet())
        assertEquals(1, reset.currentStreak)
        assertEquals(3, reset.bestStreak)
    }

    @Test
    fun selectGoldenMatchId_isDeterministicByDay() {
        val matches = listOf(
            sampleMatch(id = "m_b", status = MatchStatus.SCHEDULED),
            sampleMatch(id = "m_a", status = MatchStatus.LIVE),
            sampleMatch(id = "m_c", status = MatchStatus.SCHEDULED)
        )
        val pick1 = selectGoldenMatchId(matches, "20261203")
        val pick2 = selectGoldenMatchId(matches.reversed(), "20261203")
        assertTrue(pick1 != null)
        assertEquals(pick1, pick2)
        assertEquals(null, selectGoldenMatchId(emptyList(), "20261203"))
    }

    @Test
    fun computeLiveGoalThermometer_reportsExactOneGoalAwayAndScoring() {
        val live = sampleMatch(homeScore = 1, awayScore = 1, status = MatchStatus.LIVE)
        assertEquals("🎯 CRAVANDO +10 AGORA!", computeLiveGoalThermometer(live, Prediction("m1", 1, 1)))
        assertEquals("⚡ Falta 1 gol do FLA para cravar!", computeLiveGoalThermometer(live, Prediction("m1", 2, 1)))
        assertEquals("⚡ Falta 1 gol do VAS para cravar!", computeLiveGoalThermometer(live, Prediction("m1", 1, 2)))

        val liveLead = sampleMatch(homeScore = 2, awayScore = 0, status = MatchStatus.LIVE)
        assertEquals("✅ Pontuando (+5 pts)", computeLiveGoalThermometer(liveLead, Prediction("m1", 1, 0)))
        assertEquals(null, computeLiveGoalThermometer(liveLead, Prediction("m1", 0, 2)))
    }
}
