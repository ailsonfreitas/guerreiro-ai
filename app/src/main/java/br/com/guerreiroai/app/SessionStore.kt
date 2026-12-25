package br.com.guerreiroai.app

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

data class StoredMessage(
    val role: String,
    val text: String,
    val image: String? = null,
    // Metadados da ação: text guarda só conteúdo apresentável.
    val actionType: String? = null,
    val actionValue: String? = null,
    val actionStatus: String? = null,
    val actionResult: String? = null
)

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
                            m?.optString("text", "") ?: "",
                            m?.optString("image", "")?.ifBlank { null },
                            m?.optString("actionType", "")?.ifBlank { null },
                            m?.optString("actionValue", "")?.ifBlank { null },
                            m?.optString("actionStatus", "")?.ifBlank { null },
                            m?.optString("actionResult", "")?.ifBlank { null }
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


    /**
     * Migração idempotente do histórico antigo: comando cru salvo como
     * bolha do assistente vira card de ação tipado (texto apresentável
     * separado), ação em execução ao fechar vira erro. Rodar de novo não
     * muda nada nem duplica.
     */
    internal fun migrateMessages(messages: List<StoredMessage>): Pair<List<StoredMessage>, Boolean> {
        var changed = false
        val out = mutableListOf<StoredMessage>()
        for (m in messages) {
            when {
                m.role == "action" && m.actionType == null -> {
                    changed = true
                    out += m.copy(
                        text = "",
                        actionType = m.text.substringBefore("\n").ifBlank { "navegar" },
                        actionValue = m.text.substringAfter("\n", ""),
                        actionStatus = m.actionStatus ?: Agente.STATUS_SUCCESS
                    )
                }
                m.role == "action" && m.actionStatus == Agente.STATUS_RUNNING -> {
                    changed = true
                    out += m.copy(actionStatus = Agente.STATUS_ERROR,
                        actionResult = m.actionResult ?: "Tarefa interrompida.")
                }
                m.role == "assistant" -> {
                    val action = Agente.displayAction(m.text)
                    val visible = Agente.sanitizeForDisplay(m.text)
                    if (action == null && !Agente.hasControlSyntax(m.text)) {
                        out += m
                    } else {
                        changed = true
                        if (visible.isNotBlank()) out += m.copy(text = visible)
                        if (action != null) out += StoredMessage(
                            role = "action", text = "",
                            actionType = action.type, actionValue = action.value,
                            actionStatus = Agente.STATUS_SUCCESS
                        )
                    }
                }
                else -> out += m
            }
        }
        return out to changed
    }

    /** Aplica a migração em todas as sessões; true se algo mudou. */
    internal fun migrateSessions(sessions: MutableList<Session>): Boolean {
        var changed = false
        sessions.forEach { session ->
            val (migrated, didChange) = migrateMessages(session.messages)
            if (didChange) {
                changed = true
                session.messages.clear()
                session.messages.addAll(migrated)
            }
        }
        return changed
    }

    /** Aviso para a tela quando sessões foram restauradas do backup. */
    var lastRestoreNotice: String? = null
        private set

    fun load(context: Context): MutableList<Session> {
        val prefs = prefs(context)
        val stored = prefs.getString(KEY, null)
        val parsed = stored?.let { parse(it) }
        if (parsed != null && parsed.first.isNotEmpty()) {
            if (!parsed.second) preserveUnreadable(prefs, stored!!)
            if (migrateSessions(parsed.first)) save(context, parsed.first)
            return parsed.first
        }
        if (stored != null && parsed == null) preserveUnreadable(prefs, stored)
        // Leitura normal falhou ou veio vazia: tenta o backup preservado,
        // sem apagar o original (o backup continua guardado).
        val backup = prefs.getString(BACKUP_KEY, null)
        val restored = backup?.let { parse(it) }?.first
        if (!restored.isNullOrEmpty()) {
            prefs.edit().putString(KEY, backup).apply()
            lastRestoreNotice = "Suas sessões foram restauradas do backup guardado neste aparelho."
            return restored
        }
        return parsed?.first ?: mutableListOf()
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
                val obj = JSONObject().put("role", m.role).put("text", m.text)
                m.image?.let { obj.put("image", it) }
                m.actionType?.let { obj.put("actionType", it) }
                m.actionValue?.let { obj.put("actionValue", it) }
                m.actionStatus?.let { obj.put("actionStatus", it) }
                m.actionResult?.let { obj.put("actionResult", it) }
                msgs.put(obj)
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

/** Fotos da conversa copiadas para dentro do app, para sobreviver ao seletor. */
object SessionImages {
    private fun dir(context: Context) = File(context.filesDir, "session_images").apply { mkdirs() }

    /** Nome de arquivo seguro a partir do tipo da imagem. */
    internal fun fileName(now: Long, mime: String?): String =
        "img_$now." + when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }

    /** Copia a imagem escolhida para o armazenamento interno; null se falhar. */
    fun copyIn(context: Context, uri: Uri): String? = runCatching {
        val name = fileName(System.currentTimeMillis(), context.contentResolver.getType(uri))
        val target = File(dir(context), name)
        context.contentResolver.openInputStream(uri)!!.use { input ->
            target.outputStream().use { input.copyTo(it) }
        }
        name
    }.getOrNull()

    fun uriFor(context: Context, name: String?): Uri? {
        if (name.isNullOrBlank()) return null
        val file = File(dir(context), File(name).name)
        return if (file.exists()) Uri.fromFile(file) else null
    }

    /** Nome guardado a partir da URI interna; null para URI externa. */
    internal fun nameFromPath(path: String?): String? =
        path?.takeIf { it.contains("/session_images/") }?.substringAfterLast('/')

    fun delete(context: Context, names: Collection<String?>) {
        names.filterNotNull().forEach { runCatching { File(dir(context), File(it).name).delete() } }
    }

    /** Apaga fotos que nenhuma sessão referencia mais. */
    fun cleanOrphans(context: Context, sessions: List<Session>) {
        val used = sessions.flatMap { it.messages }.mapNotNull { it.image }.toSet()
        runCatching {
            dir(context).listFiles()?.forEach { if (it.name !in used) it.delete() }
        }
    }
}
