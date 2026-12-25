package br.com.guerreiroai.app.data.remote

import br.com.guerreiroai.app.domain.*
import org.json.JSONArray
import org.json.JSONObject

/** Parse defensivo: campos desconhecidos são ignorados, formatos variam. */
object Parse {
    fun models(json: String): List<ModelInfo> {
        val out = mutableListOf<ModelInfo>()
        fun add(o: JSONObject, provider: String = "") {
            val id = o.optString("id").ifBlank { o.optString("modelID") }.ifBlank { o.optString("model") }
            if (id.isBlank()) return
            val prov = o.optString("providerID").ifBlank { o.optString("provider") }.ifBlank { provider }
            out += ModelInfo(id, prov, o.optString("name").ifBlank { id })
        }
        fun walk(v: Any?, provider: String = "") {
            when (v) {
                is JSONArray -> for (i in 0 until v.length()) walk(v.opt(i), provider)
                is JSONObject -> {
                    val prov = v.optString("id").takeIf { v.has("models") } ?: provider
                    if (v.has("models")) walk(v.opt("models"), prov)
                    else if (v.has("data") || v.has("items")) { walk(v.opt("data"), provider); walk(v.opt("items"), provider) }
                    else add(v, provider)
                }
            }
        }
        runCatching { walk(if (json.trimStart().startsWith("[")) JSONArray(json) else JSONObject(json)) }
        return out.distinctBy { it.provider + "/" + it.id }
    }

    fun session(json: String): SessionInfo? = runCatching {
        val o = JSONObject(json)
        val inner = o.optJSONObject("session") ?: o.optJSONObject("data") ?: o
        val id = inner.optString("id").ifBlank { inner.optString("sessionID") }
        if (id.isBlank()) null else SessionInfo(id, inner.optString("title").ifBlank { "Nova sessão" })
    }.getOrNull()

    fun sessions(json: String): List<SessionInfo> {
        val arr = runCatching {
            if (json.trimStart().startsWith("[")) JSONArray(json)
            else JSONObject(json).let { it.optJSONArray("sessions") ?: it.optJSONArray("data") ?: JSONArray() }
        }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { session(arr.optJSONObject(it)?.toString() ?: "") }
    }

    /** Extrai itens de uma lista de mensagens do servidor. */
    fun messages(json: String): List<ChatItem> {
        val arr = runCatching {
            if (json.trimStart().startsWith("[")) JSONArray(json)
            else JSONObject(json).let { it.optJSONArray("messages") ?: it.optJSONArray("data") ?: JSONArray() }
        }.getOrDefault(JSONArray())
        val out = mutableListOf<ChatItem>()
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val info = m.optJSONObject("info") ?: m
            val role = info.optString("role").lowercase()
            val mid = info.optString("id").ifBlank { "m$i" }
            val parts = m.optJSONArray("parts") ?: info.optJSONArray("parts")
            if (parts == null) {
                val text = info.optString("content").ifBlank { info.optString("text") }
                if (text.isNotBlank()) out += ChatItem(mid, if (role == "user") ItemRole.USER else ItemRole.ASSISTANT, text)
                continue
            }
            for (j in 0 until parts.length()) {
                val p = parts.optJSONObject(j) ?: continue
                val type = p.optString("type").lowercase()
                val pid = p.optString("id").ifBlank { "$mid-$j" }
                when {
                    type == "text" -> p.optString("text").takeIf { it.isNotBlank() }?.let {
                        out += ChatItem(pid, if (role == "user") ItemRole.USER else ItemRole.ASSISTANT, it)
                    }
                    type.contains("tool") -> {
                        val tool = p.optString("tool").ifBlank { p.optString("name") }
                        val state = p.optJSONObject("state")
                        val running = state?.optString("status") in setOf("running", "pending")
                        out += ChatItem(pid, ItemRole.CARD, kind = kindForTool(tool), running = running,
                            detail = state?.optString("output") ?: "")
                    }
                    type.contains("reason") || type.contains("think") ->
                        out += ChatItem(pid, ItemRole.CARD, kind = CardKind.THOUGHT, detail = p.optString("text"))
                }
            }
        }
        return out
    }

    sealed interface Event {
        data class TextDelta(val sessionId: String, val text: String) : Event
        data class Tool(val sessionId: String, val tool: String, val running: Boolean, val detail: String = "") : Event
        data class Idle(val sessionId: String) : Event
        data class Permission(val sessionId: String, val permissionId: String, val title: String) : Event
        data object Other : Event
    }

    fun event(line: String): Event {
        val o = runCatching { JSONObject(line.removePrefix("data:").trim()) }.getOrNull() ?: return Event.Other
        val props = o.optJSONObject("properties") ?: o.optJSONObject("data") ?: o
        val type = o.optString("type").lowercase()
        val sid = props.optString("sessionID").ifBlank { props.optString("sessionId") }
        return when {
            type.contains("permission") -> Event.Permission(sid,
                props.optString("id").ifBlank { props.optString("permissionID") },
                props.optString("title").ifBlank { "O motor pede permissão" })
            type.contains("idle") || type.contains("complete") || type.contains("done") -> Event.Idle(sid)
            type.contains("tool") -> {
                val part = props.optJSONObject("part") ?: props
                val state = part.optJSONObject("state")
                Event.Tool(sid, part.optString("tool").ifBlank { part.optString("name") },
                    state?.optString("status") in setOf("running", "pending", ""),
                    state?.optString("output") ?: "")
            }
            type.contains("text") || type.contains("delta") || type.contains("part") -> {
                val delta = props.optString("delta").ifBlank {
                    props.optJSONObject("part")?.optString("text") ?: ""
                }
                if (delta.isBlank()) Event.Other else Event.TextDelta(sid, delta)
            }
            else -> Event.Other
        }
    }
}
