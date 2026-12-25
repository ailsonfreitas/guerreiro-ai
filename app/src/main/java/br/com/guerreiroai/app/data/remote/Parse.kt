package br.com.guerreiroai.app.data.remote

import br.com.guerreiroai.app.domain.*
import org.json.JSONArray
import org.json.JSONObject

/** Parse defensivo: campos desconhecidos são ignorados, formatos variam.
 *  Nunca usa optString em lista/objeto (isso virava "[]" na tela). */
object Parse {
    private fun str(o: JSONObject?, vararg keys: String): String {
        if (o == null) return ""
        for (k in keys) {
            val v = o.opt(k)
            if (v is String && v.isNotBlank()) return v
        }
        return ""
    }

    /** Texto de qualquer formato plausível: string, lista de partes ou objeto. */
    fun textOf(v: Any?): String = when (v) {
        is String -> v
        is JSONArray -> (0 until v.length()).joinToString("") { textOf(v.opt(it)) }
        is JSONObject -> {
            val t = str(v, "type").lowercase()
            when {
                t.contains("tool") || t.contains("reason") || t.contains("think") ||
                    t.contains("file") || t.contains("image") -> ""
                else -> str(v, "text", "content", "value", "output", "summary")
                    .ifBlank { textOf(v.opt("content")) }
                    .ifBlank { textOf(v.opt("parts")) }
            }
        }
        else -> ""
    }

    private fun errorOf(o: JSONObject?): String {
        if (o == null) return ""
        val e = o.opt("error") ?: o.optJSONObject("outcome")?.opt("error") ?: return ""
        return when (e) {
            is String -> e
            is JSONObject -> str(e, "message", "type", "name")
                .ifBlank { textOf(e.opt("response")) }
            else -> ""
        }
    }

    fun models(json: String): List<ModelInfo> {
        val out = mutableListOf<ModelInfo>()
        fun add(o: JSONObject, provider: String = "") {
            val id = str(o, "id", "modelID", "model")
            if (id.isBlank()) return
            val prov = str(o, "providerID", "provider").ifBlank { provider }
            out += ModelInfo(id, prov, str(o, "name").ifBlank { id })
        }
        fun walk(v: Any?, provider: String = "") {
            when (v) {
                is JSONArray -> for (i in 0 until v.length()) walk(v.opt(i), provider)
                is JSONObject -> {
                    val prov = str(v, "id").takeIf { v.has("models") } ?: provider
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
        val inner = o.optJSONObject("data") ?: o.optJSONObject("session") ?: o
        val id = str(inner, "id", "sessionID")
        if (id.isBlank()) null else SessionInfo(id, str(inner, "title").ifBlank { "Nova sessão" })
    }.getOrNull()

    fun sessions(json: String): List<SessionInfo> {
        val arr = runCatching {
            if (json.trimStart().startsWith("[")) JSONArray(json)
            else JSONObject(json).let { it.optJSONArray("data") ?: it.optJSONArray("sessions") ?: JSONArray() }
        }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { session(arr.optJSONObject(it)?.toString() ?: "") }
    }

    /** Itens de mensagens V2 ({data:[{type:user,text},{type:assistant,content:[...]}]})
     *  e do formato antigo ({info,parts}). Lista vazia nunca vira bolha. */
    fun messages(json: String): List<ChatItem> {
        val arr = runCatching {
            if (json.trimStart().startsWith("[")) JSONArray(json)
            else JSONObject(json).let {
                it.optJSONArray("data") ?: it.optJSONArray("messages") ?: it.optJSONArray("items") ?: JSONArray()
            }
        }.getOrDefault(JSONArray())
        val out = mutableListOf<ChatItem>()
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val info = m.optJSONObject("info") ?: m
            val kind = str(info, "type", "role").lowercase().ifBlank { str(m, "type", "role").lowercase() }
            val mid = str(info, "id", "messageID").ifBlank { str(m, "id").ifBlank { "m$i" } }
            val role = when {
                kind.contains("user") -> ItemRole.USER
                kind.contains("assistant") -> ItemRole.ASSISTANT
                kind.contains("system") || kind.contains("synthetic") -> continue
                kind.contains("idle") || kind.contains("error") || kind.contains("fail") -> {
                    val err = errorOf(m).ifBlank { errorOf(info) }
                    if (err.isNotBlank()) out += ChatItem(mid, ItemRole.SYSTEM,
                        "O motor não conseguiu responder: $err")
                    continue
                }
                kind.contains("compaction") -> {
                    val s = textOf(m.opt("summary")).ifBlank { str(m, "summary") }
                    if (s.isNotBlank()) out += ChatItem(mid, ItemRole.CARD, kind = CardKind.THOUGHT, detail = s)
                    continue
                }
                kind.isBlank() || kind.contains("agent") || kind.contains("model") ||
                    kind.contains("shell") -> continue
                else -> ItemRole.ASSISTANT
            }
            val err = errorOf(m).ifBlank { errorOf(info) }
            val blocks = m.optJSONArray("content") ?: info.optJSONArray("content")
                ?: m.optJSONArray("parts") ?: info.optJSONArray("parts")
            if (blocks == null) {
                val text = str(info, "text").ifBlank { textOf(info.opt("content")) }
                    .ifBlank { str(m, "text") }
                if (text.isNotBlank()) out += ChatItem(mid, role, text)
            } else {
                for (j in 0 until blocks.length()) {
                    val p = blocks.optJSONObject(j)
                    if (p == null) {
                        textOf(blocks.opt(j)).takeIf { it.isNotBlank() }
                            ?.let { out += ChatItem("$mid-$j", role, it) }
                        continue
                    }
                    val type = str(p, "type", "kind").lowercase()
                    val pid = str(p, "id", "callID").ifBlank { "$mid-$j" }
                    when {
                        type.contains("tool") -> {
                            val tool = str(p, "tool", "name", "toolName")
                            val state = p.optJSONObject("state")
                            val status = str(state, "status", "type").lowercase()
                                .ifBlank { str(p, "status").lowercase() }
                            val detail = textOf(state?.opt("content"))
                                .ifBlank { textOf(state?.opt("output")) }
                                .ifBlank { errorOf(state) }
                                .ifBlank { textOf(p.opt("content")) }
                            out += ChatItem(pid, ItemRole.CARD, kind = kindForTool(tool),
                                running = status in setOf("running", "pending", "streaming"),
                                detail = detail)
                        }
                        type.contains("reason") || type.contains("think") ->
                            out += ChatItem(pid, ItemRole.CARD, kind = CardKind.THOUGHT,
                                detail = textOf(p.opt("text")).ifBlank { str(p, "text") })
                        type.contains("file") || type.contains("image") ||
                            type.contains("step") || type.contains("snapshot") ||
                            type.contains("patch") || type.contains("retry") -> Unit
                        else -> textOf(p).takeIf { it.isNotBlank() }
                            ?.let { out += ChatItem(pid, role, it) }
                    }
                }
            }
            if (err.isNotBlank() && role == ItemRole.ASSISTANT &&
                out.none { it.id.startsWith(mid) && it.role == ItemRole.ASSISTANT }) {
                out += ChatItem("$mid-err", ItemRole.SYSTEM, "O motor não conseguiu responder: $err")
            }
        }
        return out.filter { it.role == ItemRole.CARD || it.text.isNotBlank() }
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
        val type = str(o, "type").lowercase()
        val sid = str(props, "sessionID", "sessionId", "session_id")
            .ifBlank { str(props.optJSONObject("session"), "id") }
        return when {
            type.contains("permission") -> Event.Permission(sid,
                str(props, "id", "permissionID", "permissionId"),
                str(props, "title", "action").ifBlank { "O motor pede permissão" })
            type.contains("idle") || type.contains("complete") || type.contains("done") ||
                type.contains("step.ended") || type.contains("step.failed") -> Event.Idle(sid)
            type.contains("tool") -> {
                val part = props.optJSONObject("part") ?: props
                val state = part.optJSONObject("state")
                val status = str(state, "status", "type").lowercase()
                Event.Tool(sid, str(part, "tool", "name", "toolName"),
                    !type.contains("success") && !type.contains("failed") && !type.contains("ended") &&
                        status !in setOf("completed", "error", "failed"),
                    textOf(props.opt("content")).ifBlank { textOf(state?.opt("content")) }
                        .ifBlank { errorOf(props) })
            }
            type.contains("text") || type.contains("delta") || type.contains("part") -> {
                if (type.contains("reason") || type.contains("think")) return Event.Other
                val delta = str(props, "delta", "text")
                    .ifBlank { textOf(props.opt("delta")) }
                    .ifBlank { str(props.optJSONObject("part"), "text") }
                if (delta.isBlank() || type.endsWith("started") || type.endsWith("ended")) Event.Other
                else Event.TextDelta(sid, delta)
            }
            else -> Event.Other
        }
    }
}
