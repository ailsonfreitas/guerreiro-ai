package br.com.guerreiroai.app

import org.junit.Assert.assertEquals
import org.junit.Test

class StoresTest {
    @Test
    fun `nextId nao colide no mesmo milissegundo`() {
        assertEquals(1001L, SessionStore.nextId(listOf(1000L), now = 1000L))
        assertEquals(2000L, SessionStore.nextId(listOf(1000L), now = 2000L))
        assertEquals(5L, SessionStore.nextId(emptyList(), now = 5L))
    }

    @Test
    fun `ids duplicados sao normalizados no load`() {
        val sessions = listOf(
            Session(10L, title = "a", updatedAt = 10L),
            Session(10L, title = "b", updatedAt = 9L),
            Session(11L, title = "c", updatedAt = 8L)
        )
        val ids = SessionStore.normalizeIds(sessions).map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        assertEquals(10L, ids[0])
    }

    @Test
    fun `limite mantem as 100 mais recentes`() {
        val sessions = (1L..150L).map { Session(it, title = "s$it", updatedAt = it) }
        val kept = SessionStore.trimToLimit(sessions)
        assertEquals(100, kept.size)
        assertEquals(150L, kept.first().id)
        assertEquals(51L, kept.last().id)
    }

    @Test
    fun `agente atual invalido volta ao principal`() {
        val agents = listOf(AgentStore.principal, Agent(7L, "Vendas", "x"))
        assertEquals(0L, AgentStore.fixCurrentId(agents, 99L))
        assertEquals(7L, AgentStore.fixCurrentId(agents, 7L))
    }

    @Test
    fun `principal editado nao congela e vazio volta ao padrao`() {
        val edited = AgentStore.ensurePrincipal(listOf(Agent(0L, "Meu Chefe", "Seja direto.")))
        assertEquals("Meu Chefe", edited[0].name)
        assertEquals("Seja direto.", edited[0].instruction)
        val blank = AgentStore.ensurePrincipal(listOf(Agent(0L, "", "")))
        assertEquals(AgentStore.principal.name, blank[0].name)
        assertEquals(1, AgentStore.ensurePrincipal(emptyList()).size)
    }

    @Test
    fun `plural correto`() {
        assertEquals("1 conversa", plural(1, "conversa", "conversas"))
        assertEquals("0 conversas", plural(0, "conversa", "conversas"))
        assertEquals("2 agentes", plural(2, "agente", "agentes"))
    }
}

class SessionImagesTest {
    @org.junit.Test
    fun `nome de arquivo por tipo e caminho interno`() {
        org.junit.Assert.assertEquals("img_5.jpg", SessionImages.fileName(5L, "image/jpeg"))
        org.junit.Assert.assertEquals("img_5.png", SessionImages.fileName(5L, "image/png"))
        org.junit.Assert.assertEquals("img_5.jpg", SessionImages.fileName(5L, null))
        org.junit.Assert.assertEquals(
            "img_5.jpg",
            SessionImages.nameFromPath("/data/user/0/app/files/session_images/img_5.jpg")
        )
        org.junit.Assert.assertNull(SessionImages.nameFromPath("/storage/emulated/0/DCIM/foto.jpg"))
        org.junit.Assert.assertNull(SessionImages.nameFromPath(null))
    }
}
