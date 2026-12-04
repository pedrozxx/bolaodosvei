package com.bolaodosvei.app.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A atualização dos placares só reenvia o meu bolão para a sala quando a pontuação da semana muda, ou a cada 6 h
 * para o lastActiveAt (que decide o dono da sala). Antes ia o participante inteiro a cada minuto.
 */
class ShouldRepushBolaoTest {

    private val agora = 10 * BOLAO_KEEPALIVE_MS

    @Test fun nadaMudouNaoReenvia() =
        assertFalse(shouldRepushBolao("2026-W49" to 12, "2026-W49" to 12, lastPushMillis = agora - 60_000L, nowMillis = agora))

    @Test fun pontuacaoMudouReenvia() =
        assertTrue(shouldRepushBolao("2026-W49" to 12, "2026-W49" to 19, lastPushMillis = agora - 60_000L, nowMillis = agora))

    @Test fun semanaVirouReenvia() =
        assertTrue(shouldRepushBolao("2026-W49" to 0, "2026-W50" to 0, lastPushMillis = agora - 60_000L, nowMillis = agora))

    @Test fun seisHorasSemEnvioReenvia() =
        assertTrue(shouldRepushBolao("2026-W49" to 12, "2026-W49" to 12, lastPushMillis = agora - BOLAO_KEEPALIVE_MS, nowMillis = agora))
}
