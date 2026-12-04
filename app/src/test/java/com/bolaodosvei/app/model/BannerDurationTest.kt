package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O aviso fica o tempo de ler: os curtos, os 4 s de antes; os longos, mais. O iOS usa a mesma conta. */
class BannerDurationTest {

    @Test fun avisoCurtoFicaOs4SegundosDeAntes() =
        assertEquals(4000, bannerDurationMillis("Palpite salvo: 2 x 1"))

    @Test fun avisoLongoFicaOTempoDeLer() {
        val semConexao = "Palpite salvo no celular, mas não chegou à sala (sem conexão). Tento de novo sozinho."
        assertEquals(1000 + 60 * semConexao.length, bannerDurationMillis(semConexao))
        assertTrue(bannerDurationMillis(semConexao) > 6000)
    }
}
