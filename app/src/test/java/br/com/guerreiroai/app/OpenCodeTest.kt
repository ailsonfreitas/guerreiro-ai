package br.com.guerreiroai.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Motor OpenCode: endereço, senha, leitura da resposta e cards. */
class OpenCodeTest {

    @Test
    fun `endereco limpo com https e sem barra no fim`() {
        assertEquals("https://opencode-server-j8ft.onrender.com",
            OpenCode.normalizeUrl("  opencode-server-j8ft.onrender.com/ "))
        assertEquals("https://exemplo.com",
            OpenCode.normalizeUrl("https://exemplo.com///"))
        assertEquals("http://127.0.0.1:4096",
            OpenCode.normalizeUrl("http://127.0.0.1:4096/"))
        assertEquals("", OpenCode.normalizeUrl("   "))
    }

    @Test
    fun `senha vira cabecalho basic com usuario opencode`() {
        // "opencode:senha123" em base64
        assertEquals("Basic b3BlbmNvZGU6c2VuaGExMjM=", OpenCode.authHeader("senha123"))
    }

    @Test
    fun `ferramenta do motor vira tipo de card do app`() {
        assertEquals("navegar", OpenCode.toolType("websearch"))
        assertEquals("navegar", OpenCode.toolType("webfetch"))
        assertEquals("terminal", OpenCode.toolType("bash"))
        assertEquals("ferramenta", OpenCode.toolType("edit"))
        assertEquals("Pesquisado 🔍", Agente.actionLabel("navegar"))
        assertEquals("Ferramenta 🛠", Agente.actionLabel("ferramenta"))
        assertEquals("Memória 🧠", Agente.actionLabel("lembrar"))
    }

    @Test
    fun `resposta com texto e ferramenta separa card da resposta`() {
        val json = """
        {"info":{"id":"msg_1","role":"assistant"},"parts":[
          {"type":"step-start"},
          {"type":"reasoning","text":"vou pesquisar"},
          {"type":"tool","tool":"websearch","state":{"status":"completed",
            "input":{"query":"proximo jogo corinthians"},
            "output":"Corinthians x Novorizontino"}},
          {"type":"text","text":"O próximo jogo é contra o Novorizontino."},
          {"type":"step-finish"}
        ]}
        """.trimIndent()
        val reply = OpenCode.parseReply(json)
        assertTrue(reply.text.contains("<thought>vou pesquisar</thought>"))
        assertTrue(reply.text.contains("O próximo jogo é contra o Novorizontino."))
        assertEquals(1, reply.tools.size)
        assertEquals("navegar", reply.tools[0].type)
        assertEquals("proximo jogo corinthians", reply.tools[0].value)
        assertEquals(Agente.STATUS_SUCCESS, reply.tools[0].status)
        assertEquals("Corinthians x Novorizontino", reply.tools[0].result)
    }

    @Test
    fun `ferramenta com erro vira card de erro e texto puro passa`() {
        val json = """
        {"info":{},"parts":[
          {"type":"tool","tool":"bash","state":{"status":"error",
            "input":{"command":"ls /nada"},"error":"sem permissao"}},
          {"type":"text","text":"Não consegui listar."}
        ]}
        """.trimIndent()
        val reply = OpenCode.parseReply(json)
        assertEquals("Não consegui listar.", reply.text)
        assertEquals("terminal", reply.tools[0].type)
        assertEquals(Agente.STATUS_ERROR, reply.tools[0].status)
        assertEquals("sem permissao", reply.tools[0].result)

        val puro = OpenCode.parseReply(
            """{"info":{},"parts":[{"type":"text","text":"Olá, Ailson!"}]}""")
        assertEquals("Olá, Ailson!", puro.text)
        assertTrue(puro.tools.isEmpty())
    }
}
