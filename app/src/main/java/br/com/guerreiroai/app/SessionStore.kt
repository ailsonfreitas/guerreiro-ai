package br.com.guerreiroai.app

import android.content.Context
import android.content.SharedPreferences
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
    // Conteúdo que não deu para ler fica guardado aqui, intacto, em vez de
    // ser apagado pelo próximo save. Nunca é sobrescrito depois de criado.
    private const val BACKUP_KEY = "sessions_json_backup_ilegivel"
    const val MAX_SESSIONS = 100

    /** ID novo sem colisão com os existentes, mesmo no mesmo milissegundo. */
    fun nextId(existingIds: Collection<Long>, now: Long = System.currentTimeMillis()): Long =
        maxOf(now, (existingIds.maxOrNull() ?: 0L) + 1L)

    /** IDs duplicados (ex.: criados pelo relógio) ganham um ID novo. */
    internal fun normalizeIds(sessions: List<Session>): MutableList<Session> {
        val seen = mutableSetOf<Long>()
        var next = (sessions.maxOfOrNull { it.id } ?: 0L) + 1L
        return sessions.map { session ->
            if (seen.add(session.id)) session
            else session.copy(id = next++).also { seen.add(it.id) }
        }.toMutableList()
    }

    /** Só as [MAX_SESSIONS] sessões mais recentes são guardadas. */
    internal fun trimToLimit(sessions: List<Session>): List<Session> =
        sessions.sortedByDescending { it.updatedAt }.take(MAX_SESSIONS)

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Preserva o conteúdo ilegível uma única vez; nunca apaga um backup anterior. */
    private fun preserveUnreadable(prefs: SharedPreferences, stored: String) {
        if (prefs.getString(BACKUP_KEY, null) == null) {
            prefs.edit().putString(BACKUP_KEY, stored).commit()
        }
    }

    /** null = não deu para ler; segundo valor false = algum item foi pulado. */
    private fun parse(stored: String): Pair<MutableList<Session>, Boolean>? {
        // Versões antigas salvavam em texto comum; aceita os dois formatos.
        val raw = SecureKeyStore.decryptText(stored) ?: stored
        return try {
            val array = JSONArray(raw)
            val sessions = mutableListOf<Session>()
            var skipped = 0
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i)
                if (obj == null || !obj.has("id")) { skipped++; continue }
                val msgs = obj.optJSONArray("messages") ?: JSONArray()
                sessions += Session(
                    id = obj.optLong("id"),
                    agentId = obj.optLong("agentId", 0L),
                    title = obj.optString("title", "Sessão"),
                    updatedAt = obj.optLong("updatedAt", obj.optLong("id")),
                    messages = MutableList(msgs.length()) { j ->
                        val m = msgs.optJSONObject(j)
                        StoredMessage(
                            m?.optString("role", "user") ?: "user",
                            m?.optString("text", "") ?: ""
                        )
                    }
                )
            }
            // Item quebrado não derruba os outros, mas o bruto é preservado.
            normalizeIds(sessions.sortedByDescending { it.updatedAt }) to (skipped == 0)
        } catch (e: Exception) {
            null
        }
    }

    fun load(context: Context): MutableList<Session> {
        val prefs = prefs(context)
        val stored = prefs.getString(KEY, null) ?: return mutableListOf()
        val parsed = parse(stored)
        if (parsed == null) {
            // Não destruir: guarda o bruto e volta vazio sem tocar no original.
            preserveUnreadable(prefs, stored)
            return mutableListOf()
        }
        if (!parsed.second) preserveUnreadable(prefs, stored)
        return parsed.first
    }

    fun save(context: Context, sessions: List<Session>) {
        val prefs = prefs(context)
        // Se o que está guardado ficou ilegível, preserva antes de sobrescrever.
        prefs.getString(KEY, null)?.let { stored ->
            if (parse(stored)?.second != true) preserveUnreadable(prefs, stored)
        }
        val array = JSONArray()
        trimToLimit(sessions).forEach { session ->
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
        prefs.edit().putString(KEY, SecureKeyStore.encryptText(array.toString())).apply()
    }
}
