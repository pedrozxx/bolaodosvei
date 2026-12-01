package com.bolaodosvei.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

/** Mensagem minha que ainda não chegou à sala: fica na conversa até a lista do servidor mostrar o id dela. */
class ChatOutboxTest {
    private fun msg(id: String, t: Long, texto: String = id) = ChatMessage(
        id = id, senderId = "u", senderName = "U", senderAvatarColorHex = 0, text = texto, timestampMillis = t
    )

    @Test fun naoChegouContinuaNaConversaEmOrdem() {
        val (conversa, chegaram) = mergeChatOutbox(listOf(msg("a", 1), msg("b", 3)), listOf(msg("minha", 2)))
        assertEquals(listOf("a", "minha", "b"), conversa.map { it.id })
        assertEquals(emptySet<String>(), chegaram)
    }

    /** POST que estourou o tempo mas chegou: sai do outbox e a cópia do servidor é a que aparece. */
    @Test fun chegouSaiDoOutboxECopiaDoServidorVence() {
        val (conversa, chegaram) = mergeChatOutbox(listOf(msg("m", 5, "do servidor")), listOf(msg("m", 4, "local")))
        assertEquals(listOf("do servidor"), conversa.map { it.text })
        assertEquals(setOf("m"), chegaram)
    }

    /** Resposta de uma busca velha (sem a mensagem): a mensagem não pisca, continua vindo do outbox. */
    @Test fun buscaVelhaNaoApagaAMensagem() {
        val (conversa, chegaram) = mergeChatOutbox(emptyList(), listOf(msg("m", 1)))
        assertEquals(listOf("m"), conversa.map { it.id })
        assertEquals(emptySet<String>(), chegaram)
    }
}
