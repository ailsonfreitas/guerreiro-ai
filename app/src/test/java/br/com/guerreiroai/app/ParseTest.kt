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

    @Test fun messagesV2RealShape() {
        // Formato real V2: envelope data, user com text, assistant com content[].
        val items = Parse.messages("""{"data":[
          {"id":"m1","type":"user","text":"Olá"},
          {"id":"m2","type":"assistant","content":[
            {"type":"reasoning","text":"pensando"},
            {"type":"tool","id":"c1","tool":"websearch","state":{"type":"completed","content":[{"type":"text","text":"achou"}]}},
            {"type":"text","text":"Olá, Ailson!"}]},
          {"id":"m3","type":"idle","outcome":{"type":"completed"}}],"cursor":null}""")
        assertEquals(listOf("Olá", "Olá, Ailson!"),
            items.filter { it.role != ItemRole.CARD }.map { it.text })
        assertEquals("Pesquisado 🔍", items.first { it.kind == CardKind.SEARCH }.cardLabel)
        assertEquals("achou", items.first { it.kind == CardKind.SEARCH }.detail)
    }

    @Test fun emptyContentNeverBecomesBrackets() {
        // Regressão do teste real: content vazio virava bolha "[]".
        val items = Parse.messages("""{"data":[
          {"id":"m1","type":"assistant","content":[]},
          {"id":"m2","type":"user","text":"Olá"},
          {"id":"m3","type":"assistant","content":"resposta em string"},
          {"id":"m4","type":"assistant","content":[{"type":"text","content":[{"text":"aninhado"}]}]}]}""")
        assertTrue(items.none { it.text == "[]" || it.text == "{}" })
        assertEquals(listOf("Olá", "resposta em string", "aninhado"), items.map { it.text })
    }

    @Test fun idleErrorAndAssistantErrorShown() {
        val items = Parse.messages("""{"data":[
          {"id":"m1","type":"user","text":"oi"},
          {"id":"m2","type":"idle","outcome":{"type":"error","error":{"type":"provider.auth","message":"chave inválida"}}}]}""")
        assertEquals(ItemRole.SYSTEM, items.last().role)
        assertTrue(items.last().text.contains("chave inválida"))
        val a = Parse.messages("""[{"type":"assistant","content":[],"error":{"message":"sem cota"}}]""")
        assertTrue(a.single().text.contains("sem cota"))
    }

    @Test fun eventsV2() {
        val d = Parse.event("""data: {"type":"session.text.delta","properties":{"sessionID":"s1","assistantMessageID":"m2","ordinal":0,"delta":"Oi"}}""")
        assertTrue(d is Parse.Event.TextDelta && (d as Parse.Event.TextDelta).text == "Oi")
        assertTrue(Parse.event("""data: {"type":"session.text.started","properties":{"sessionID":"s1"}}""") is Parse.Event.Other)
        assertTrue(Parse.event("""data: {"type":"session.idle","properties":{"sessionID":"s1"}}""") is Parse.Event.Idle)
        val t = Parse.event("""data: {"type":"session.tool.success","properties":{"sessionID":"s1","tool":"websearch","content":[{"type":"text","text":"ok"}]}}""")
        assertTrue(t is Parse.Event.Tool && !(t as Parse.Event.Tool).running && t.detail == "ok")
    }
}
