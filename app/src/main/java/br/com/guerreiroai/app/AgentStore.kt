package br.com.guerreiroai.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class Agent(val id: Long, val name: String, val instruction: String)

/** Agentes criados pelo usuário, salvos só neste aparelho. */
object AgentStore {
    private const val PREFS = "guerreiro_agents"
    private const val KEY = "agents_json"
    private const val BACKUP_KEY = "agents_json_backup_ilegivel"
    private const val CURRENT = "current_agent_id"

    val principal = Agent(
        0L,
        "Agente Principal",
        "Você é o GUERREIRO AI, um assistente pessoal inteligente, leal, adaptável e objetivo. " +
            "Ajude a planejar e resolver tarefas com clareza. " +
            "Não afirme que executou ações externas ou criou arquivos quando isso não aconteceu."
    )

    /**
     * Garante o principal presente sem congelá-lo: se ele já foi salvo com
     * nome/instrução editados, os valores salvos são mantidos (só campos
     * vazios voltam ao padrão). IDs duplicados ficam só com o primeiro.
     */
    internal fun ensurePrincipal(agents: List<Agent>): MutableList<Agent> {
        val unique = agents.distinctBy { it.id }.toMutableList()
        val index = unique.indexOfFirst { it.id == principal.id }
        if (index < 0) unique.add(0, principal)
        else unique[index] = unique[index].copy(
            name = unique[index].name.ifBlank { principal.name },
            instruction = unique[index].instruction.ifBlank { principal.instruction }
        )
        return unique
    }

    /** Agente atual que não existe mais volta para o principal (ou o primeiro). */
    internal fun fixCurrentId(agents: List<Agent>, currentId: Long): Long =
        if (agents.any { it.id == currentId }) currentId
        else agents.firstOrNull { it.id == principal.id }?.id ?: agents.firstOrNull()?.id ?: principal.id

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Aviso para a tela quando agentes foram restaurados do backup. */
    var lastRestoreNotice: String? = null
        private set

    private fun parse(stored: String): MutableList<Agent>? = try {
        val array = JSONArray(SecureKeyStore.decryptText(stored) ?: stored)
        ensurePrincipal(List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            Agent(obj.getLong("id"), obj.optString("name", "Agente"), obj.optString("instruction", ""))
        })
    } catch (e: Exception) {
        null
    }

    fun load(context: Context): MutableList<Agent> {
        val prefs = prefs(context)
        val stored = prefs.getString(KEY, null)
        var agents = stored?.let { parse(it) }
        if (stored != null && agents == null &&
            prefs.getString(BACKUP_KEY, null) == null
        ) {
            // Não destruir: preserva o bruto ilegível antes de qualquer save.
            prefs.edit().putString(BACKUP_KEY, stored).commit()
        }
        if (agents == null || agents.size <= 1) {
            // Leitura falhou ou só sobrou o principal: tenta o backup,
            // sem apagar o original guardado.
            val backup = prefs.getString(BACKUP_KEY, null)
            val restored = backup?.let { parse(it) }
            if (restored != null && restored.size > (agents?.size ?: 0)) {
                prefs.edit().putString(KEY, backup).apply()
                lastRestoreNotice = "Seus agentes foram restaurados do backup guardado neste aparelho."
                agents = restored
            }
        }
        agents = agents ?: mutableListOf(principal)
        // Corrige na abertura um agente atual inválido/excluído.
        val current = prefs.getLong(CURRENT, principal.id)
        val fixed = fixCurrentId(agents, current)
        if (fixed != current) prefs.edit().putLong(CURRENT, fixed).apply()
        return agents
    }

    fun save(context: Context, agents: List<Agent>) {
        val prefs = prefs(context)
        val safe = ensurePrincipal(agents)
        val array = JSONArray()
        safe.forEach { agent ->
            array.put(
                JSONObject().put("id", agent.id).put("name", agent.name)
                    .put("instruction", agent.instruction)
            )
        }
        val editor = prefs.edit().putString(KEY, SecureKeyStore.encryptText(array.toString()))
        // Excluir o agente atual limpa a seleção (volta ao principal).
        val current = prefs.getLong(CURRENT, principal.id)
        val fixed = fixCurrentId(safe, current)
        if (fixed != current) editor.putLong(CURRENT, fixed)
        editor.apply()
    }

    fun currentId(context: Context): Long =
        prefs(context).getLong(CURRENT, principal.id)

    fun saveCurrentId(context: Context, id: Long) {
        prefs(context).edit().putLong(CURRENT, id).apply()
    }
}
