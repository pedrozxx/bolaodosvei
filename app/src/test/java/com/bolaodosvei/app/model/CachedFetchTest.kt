package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Os dias seguintes e a tabela da ESPN valem um tempo; falha não fica guardada. */
class CachedFetchTest {

    private val cache = HashMap<String, Pair<Long, String>>()
    private var chamadas = 0
    private fun busca(resposta: String?): () -> String? = { chamadas++; resposta }

    @Test fun dentroDoPrazoNaoBuscaDeNovo() {
        cachedFetch(cache, "amanha", 600_000L, nowMillis = 0L, fetch = busca("v1"))
        assertEquals("v1", cachedFetch(cache, "amanha", 600_000L, nowMillis = 599_999L, fetch = busca("v2")))
        assertEquals(1, chamadas)
    }

    @Test fun passadoOPrazoBuscaDeNovo() {
        cachedFetch(cache, "amanha", 600_000L, nowMillis = 0L, fetch = busca("v1"))
        assertEquals("v2", cachedFetch(cache, "amanha", 600_000L, nowMillis = 600_000L, fetch = busca("v2")))
        assertEquals(2, chamadas)
    }

    @Test fun falhaNaoFicaGuardada() {
        assertNull(cachedFetch(cache, "amanha", 600_000L, nowMillis = 0L, fetch = busca(null)))
        assertEquals("v1", cachedFetch(cache, "amanha", 600_000L, nowMillis = 1L, fetch = busca("v1")))
        assertEquals(2, chamadas)
    }

    @Test fun relogioQueVoltaNaoCongelaOCache() {
        cachedFetch(cache, "tabela", 600_000L, nowMillis = 3_600_000L, fetch = busca("v1"))
        assertEquals("v2", cachedFetch(cache, "tabela", 600_000L, nowMillis = 0L, fetch = busca("v2")))
    }

    @Test fun oQueVenceuSaiDoCache() {
        cachedFetch(cache, "dia 1", 600_000L, nowMillis = 0L, fetch = busca("v1"))
        cachedFetch(cache, "dia 2", 600_000L, nowMillis = 600_000L, fetch = busca("v2"))
        assertEquals(setOf("dia 2"), cache.keys)
    }
}
