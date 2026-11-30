package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** A lista do chat usa o id como chave do LazyColumn: id repetido derruba a tela inteira. */
class RecentUniqueChatTest {

    private fun msg(id: String, ts: Long, text: String = "oi") = ChatMessage(
        id = id,
        senderId = "u1",
        senderName = "Véi",
        senderAvatarColorHex = 0xFF00C853,
        text = text,
        timestampMillis = ts
    )

    /** O horário vem do cliente: uma cópia com horário forjado para trás não toma o lugar da original. */
    @Test fun idRepetidoFicaComAPrimeiraNaOrdemDoServidor() {
        val original = msg("x", 2, "original")
        val copiaComHorarioForjado = msg("x", 1, "copia")
        assertEquals("original", listOf(original, copiaComHorarioForjado).recentUniqueChat().single().text)
    }

    @Test fun idRepetidoApareceUmaVezSo() {
        val chat = listOf(msg("x", 1), msg("x", 2), msg("y", 3)).recentUniqueChat()
        assertEquals(listOf("x", "y"), chat.map { it.id })
    }

    @Test fun ordenaPorHorario() {
        val chat = listOf(msg("c", 30), msg("a", 10), msg("b", 20)).recentUniqueChat()
        assertEquals(listOf("a", "b", "c"), chat.map { it.id })
    }

    @Test fun guardaSoAsCemMaisRecentes() {
        val chat = (1..150L).map { msg("m$it", it) }.recentUniqueChat()
        assertEquals(100, chat.size)
        assertEquals("m51", chat.first().id)
        assertEquals("m150", chat.last().id)
    }
}
