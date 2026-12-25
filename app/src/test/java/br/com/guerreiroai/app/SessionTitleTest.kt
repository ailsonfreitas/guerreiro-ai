package br.com.guerreiroai.app

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTitleTest {
    @Test
    fun `titulo usa o comeco da primeira mensagem`() {
        assertEquals("Planeje minha viagem", sessionTitle("Planeje minha viagem"))
    }

    @Test
    fun `titulo corta em 42 caracteres e remove quebras de linha`() {
        val title = sessionTitle("Linha um\nLinha dois com um texto bem longo para passar do limite")
        assertEquals(42, title.length)
        assertEquals(false, title.contains("\n"))
    }

    @Test
    fun `titulo vazio vira Sessao`() {
        assertEquals("Sessão", sessionTitle("   "))
        assertEquals("Sessão", sessionTitle(null))
    }
}
