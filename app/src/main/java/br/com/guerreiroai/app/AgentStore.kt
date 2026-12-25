package br.com.guerreiroai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Agent(val id: Long, val name: String, val instruction: String)

/** Agentes criados pelo usuário, salvos só neste aparelho. */
object AgentStore {
    private const val PREFS = "guerreiro_agents"
    private const val KEY = "agents_json"
    private const val CURRENT = "current_agent_id"

    val principal = Agent(
        0L,
        "Agente Principal",
        "Você é o GUERREIRO AI, um assistente pessoal inteligente, leal, adaptável e objetivo. " +
            "Ajude a planejar e resolver tarefas com clareza. " +
            "Não afirme que executou ações externas ou criou arquivos quando isso não aconteceu."
    )

    fun load(context: Context): MutableList<Agent> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return mutableListOf(principal)
        return try {
            val array = JSONArray(SecureKeyStore.decryptText(raw) ?: raw)
            val agents = MutableList(array.length()) { i ->
                val obj = array.getJSONObject(i)
                Agent(obj.getLong("id"), obj.optString("name", "Agente"), obj.optString("instruction", ""))
            }
            if (agents.none { it.id == 0L }) agents.add(0, principal)
            agents
        } catch (e: Exception) {
            mutableListOf(principal)
        }
    }

    fun save(context: Context, agents: List<Agent>) {
        val array = JSONArray()
        agents.forEach { agent ->
            array.put(
                JSONObject().put("id", agent.id).put("name", agent.name)
                    .put("instruction", agent.instruction)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, SecureKeyStore.encryptText(array.toString())).apply()
    }

    fun currentId(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(CURRENT, 0L)

    fun saveCurrentId(context: Context, id: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(CURRENT, id).apply()
    }
}
