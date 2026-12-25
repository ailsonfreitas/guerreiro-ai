package br.com.guerreiroai.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditFixesTest {
    @Test
    fun `isFree so aceita marcacao de verdade`() {
        assertTrue(Providers.isFree("openrouter/free"))
        assertTrue(Providers.isFree("meta-llama/llama-3.3-70b-instruct:free"))
        assertTrue(Providers.isFree("algum/modelo/free"))
        assertFalse(Providers.isFree("freedom-7b"))
        assertFalse(Providers.isFree("openai/gpt-oss-20b"))
        assertFalse(Providers.isFree("modelo-free"))
    }

    @Test
    fun `freeModels e conservador sem marcacao`() {
        val groq = Providers.all.first { it.id == "groq" }
        assertEquals(
            listOf("x:free"),
            Providers.freeModelsFrom(listOf("pago", "x:free"), groq)
        )
        assertTrue(Providers.freeModelsFrom(listOf("pago"), groq).isEmpty())
        val openRouter = Providers.all.first { it.id == "openrouter" }
        assertEquals(listOf("openrouter/free"), Providers.freeModelsFrom(emptyList(), openRouter))
    }

    @Test
    fun `knownModels ordena gratis primeiro`() {
        assertEquals(
            listOf("b:free", "a", "c"),
            Providers.sortFreeFirst(listOf("a", "b:free", "c", "a"))
        )
    }

    @Test
    fun `validateKey limpa e rejeita invalida`() {
        assertEquals("sk-abc", Providers.validateKey("  sk-abc\n"))
        assertThrows(IllegalArgumentException::class.java) { Providers.validateKey("   ") }
        assertThrows(IllegalArgumentException::class.java) { Providers.validateKey("sk abc") }
    }

    @Test
    fun `normalizeThoughts padroniza tags`() {
        assertEquals(
            "<thought>pensando</thought>Resposta",
            OpenRouterClient.normalizeThoughts("<thinking>pensando</thinking>Resposta")
        )
        assertEquals(
            "<thought>pensando</thought>Resposta",
            OpenRouterClient.normalizeThoughts("<THOUGHT>pensando</THOUGHT>Resposta")
        )
        assertEquals(
            "<thought>sem fechar</thought>",
            OpenRouterClient.normalizeThoughts("<think>sem fechar")
        )
    }

    @Test
    fun `contexto conta imagem e percentual real`() {
        assertEquals(ContextManager.IMAGE_TOKENS, ContextManager.estimate("", imageCount = 1))
        assertEquals(150, ContextManager.percent(30_000))
        assertEquals(999, ContextManager.percent(Int.MAX_VALUE))
        assertEquals(0, ContextManager.percent(-5))
    }

    @Test
    fun `needsCompaction cobre poucas mensagens gigantes`() {
        assertFalse(ContextManager.needsCompaction(10_000, 50))
        assertTrue(ContextManager.needsCompaction(16_000, 20))
        assertFalse(ContextManager.needsCompaction(16_000, 8))
        assertTrue(ContextManager.needsCompaction(25_000, 7))
        assertFalse(ContextManager.needsCompaction(25_000, 6))
    }

    @Test
    fun `trimToBudget descarta antigas e mantem recentes`() {
        val items = listOf("a".repeat(300), "b".repeat(300), "c".repeat(300))
        assertEquals(
            listOf(items[1], items[2]),
            ContextManager.trimToBudget(items, budget = 250, keepRecent = 1) { ContextManager.estimate(it) }
        )
        assertEquals(
            items,
            ContextManager.trimToBudget(items, budget = 1, keepRecent = 3) { ContextManager.estimate(it) }
        )
    }

    @Test
    fun `remoteVersionCode le corpo da release`() {
        assertEquals(97, Updater.remoteVersionCode("novidades\nversionCode = 97\n"))
        assertNull(Updater.remoteVersionCode("sem versao aqui"))
    }
}
