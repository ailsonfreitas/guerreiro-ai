package br.com.guerreiroai.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Separação texto x ferramenta, permissão por efeito e function calling. */
class ToolSeparationTest {

    @Test
    fun `pesquisa nao pede aprovacao, terminal e memoria pedem`() {
        assertFalse(Agente.needsApproval("navegar"))
        assertTrue(Agente.needsApproval("terminal"))
        assertTrue(Agente.needsApproval("lembrar"))
    }

    @Test
    fun `rotulos recolhidos durante e depois`() {
        assertEquals("Pesquisando 🔍", Agente.actionLabel("navegar", running = true))
        assertEquals("Pesquisado 🔍", Agente.actionLabel("navegar"))
        assertEquals("Terminal ⏣", Agente.actionLabel("terminal"))
        assertEquals("Memória 🧠", Agente.actionLabel("lembrar"))
    }

    @Test
    fun `parse aceita cerca de uma crase e til`() {
        assertEquals(Action("navegar", "https://exemplo.com"),
            Agente.parse("`navegar\nhttps://exemplo.com\n`"))
        assertEquals(Action("terminal", "ls"),
            Agente.parse("~~~terminal\nls\n~~~"))
        assertEquals(Action("navegar", "https://exemplo.com"),
            Agente.parse("``navegar\nhttps://exemplo.com\n``"))
    }

    @Test
    fun `historico antigo cru vira acao de exibicao e some do texto`() {
        val legado = "`navegar\nhttps://www.espn.com.br/futebol\n`"
        assertEquals(Action("navegar", "https://www.espn.com.br/futebol"),
            Agente.displayAction(legado))
        assertEquals("", Agente.visibleText(legado))
        val comTexto = "Vou verificar.\n```navegar\nhttps://exemplo.com\n```"
        assertEquals(Action("navegar", "https://exemplo.com"),
            Agente.displayAction(comTexto))
        assertEquals("Vou verificar.", Agente.visibleText(comTexto))
        assertNull(Agente.displayAction("Resposta normal sobre o Corinthians."))
        assertEquals("Resposta normal.", Agente.visibleText("Resposta normal."))
    }

    @Test
    fun `function calling vira acao interna`() {
        assertEquals(Action("navegar", "https://exemplo.com"),
            OpenRouterClient.actionFromToolCall("navegar", """{"url":"https://exemplo.com"}"""))
        assertEquals(Action("terminal", "ls -la"),
            OpenRouterClient.actionFromToolCall("terminal", """{"command":"ls -la"}"""))
        assertEquals(Action("lembrar", "Torce pro Corinthians"),
            OpenRouterClient.actionFromToolCall("lembrar", """{"fact":"Torce pro Corinthians"}"""))
        val busca = OpenRouterClient.actionFromToolCall("web_search", """{"query":"jogo corinthians"}""")
        assertEquals("navegar", busca?.type)
        assertTrue(busca!!.value.startsWith("https://html.duckduckgo.com/html/?q="))
        assertNull(OpenRouterClient.actionFromToolCall("apagar", """{"x":"y"}"""))
        assertNull(OpenRouterClient.actionFromToolCall("navegar", """{"url":"http://inseguro.com"}"""))
    }
}
