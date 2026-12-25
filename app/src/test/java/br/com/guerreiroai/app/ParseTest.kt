package br.com.guerreiroai.app

import br.com.guerreiroai.app.data.remote.Parse
import br.com.guerreiroai.app.domain.*
import org.junit.Assert.*
import org.junit.Test

class ParseTest {
    @Test fun modelsFlatAndGrouped() {
        val flat = Parse.models("""[{"id":"gemini-flash-latest","providerID":"google","name":"Flash","extra":1}]""")
        assertEquals(1, flat.size); assertEquals("google • Flash", flat[0].label)
        val grouped = Parse.models("""{"data":[{"id":"google","models":[{"id":"a"},{"id":"b"}]}]}""")
        assertEquals(listOf("a", "b"), grouped.map { it.id })
        assertTrue(grouped.all { it.provider == "google" })
    }

    @Test fun messagesTextToolThought() {
        val items = Parse.messages("""[{"info":{"id":"1","role":"user"},"parts":[{"type":"text","text":"oi"}]},
        {"info":{"id":"2","role":"assistant"},"parts":[
          {"type":"reasoning","text":"segredo"},
          {"type":"tool","tool":"websearch","state":{"status":"completed","output":"ok"}},
          {"type":"text","text":"resposta"}]}]""")
        assertEquals(ItemRole.USER, items[0].role)
        assertEquals(CardKind.THOUGHT, items[1].kind)
        assertEquals("Pesquisado 🔍", items[2].cardLabel)
        assertEquals("resposta", items[3].text)
    }

    @Test fun events() {
        assertTrue(Parse.event("""data: {"type":"message.part.delta","properties":{"sessionID":"s1","delta":"Olá"}}""")
            is Parse.Event.TextDelta)
        val tool = Parse.event("""data: {"type":"tool.updated","properties":{"sessionID":"s1","part":{"tool":"bash","state":{"status":"running"}}}}""")
        assertTrue(tool is Parse.Event.Tool && (tool as Parse.Event.Tool).running)
        assertTrue(Parse.event("data: lixo") is Parse.Event.Other)
        assertTrue(Parse.event("""data: {"type":"session.idle","properties":{"sessionID":"s1"}}""") is Parse.Event.Idle)
    }

    @Test fun sessionAndKinds() {
        assertEquals("abc", Parse.session("""{"session":{"id":"abc","title":"Oi"}}""")?.id)
        assertEquals(CardKind.TERMINAL, kindForTool("bash"))
        assertEquals(CardKind.MEMORY, kindForTool("memory_save"))
        assertEquals("Pesquisando 🔍...", statusFor(CardKind.SEARCH))
    }
}
