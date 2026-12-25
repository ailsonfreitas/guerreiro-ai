package br.com.guerreiroai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class StoredMessage(val role: String, val text: String)

data class Session(
    val id: Long,
    val agentId: Long = 0L,
    var title: String,
    var updatedAt: Long,
    val messages: MutableList<StoredMessage> = mutableListOf()
)

/** Sessões salvas só neste aparelho, criptografadas com o cofre do Android. */
object SessionStore {
    private const val PREFS = "guerreiro_sessions"
    private const val KEY = "sessions_json"

    fun load(context: Context): MutableList<Session> {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return mutableListOf()
        // Versões antigas salvavam em texto comum; aceita os dois formatos.
        val raw = SecureKeyStore.decryptText(stored) ?: stored
        return try {
            val array = JSONArray(raw)
            MutableList(array.length()) { i ->
                val obj = array.getJSONObject(i)
                val msgs = obj.optJSONArray("messages") ?: JSONArray()
                Session(
                    id = obj.getLong("id"),
                    agentId = obj.optLong("agentId", 0L),
                    title = obj.optString("title", "Sessão"),
                    updatedAt = obj.optLong("updatedAt", obj.getLong("id")),
                    messages = MutableList(msgs.length()) { j ->
                        val m = msgs.getJSONObject(j)
                        StoredMessage(m.optString("role", "user"), m.optString("text", ""))
                    }
                )
            }.sortedByDescending { it.updatedAt }.toMutableList()
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun save(context: Context, sessions: List<Session>) {
        val array = JSONArray()
        sessions.forEach { session ->
            val msgs = JSONArray()
            session.messages.forEach { m ->
                msgs.put(JSONObject().put("role", m.role).put("text", m.text))
            }
            array.put(
                JSONObject()
                    .put("id", session.id)
                    .put("agentId", session.agentId)
                    .put("title", session.title)
                    .put("updatedAt", session.updatedAt)
                    .put("messages", msgs)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, SecureKeyStore.encryptText(array.toString())).apply()
    }
}
