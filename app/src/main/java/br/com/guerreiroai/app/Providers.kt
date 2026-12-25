package br.com.guerreiroai.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Provider(val id: String, val name: String, val url: String, val model: String, val site: String)

/** Provedores com API compatível com OpenAI e algum uso gratuito (os limites mudam). */
object Providers {
    val all = listOf(
        Provider("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openrouter/free", "https://openrouter.ai/keys"),
        Provider("groq", "Groq", "https://api.groq.com/openai/v1", "openai/gpt-oss-20b", "https://console.groq.com/keys"),
        Provider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-flash-latest", "https://aistudio.google.com/apikey"),
        Provider("nvidia", "NVIDIA NIM", "https://integrate.api.nvidia.com/v1", "google/gemma-3-12b-it", "https://build.nvidia.com"),
        Provider("sambanova", "SambaNova", "https://api.sambanova.ai/v1", "gpt-oss-120b", "https://cloud.sambanova.ai"),
        Provider("cohere", "Cohere", "https://api.cohere.ai/compatibility/v1", "command-a-03-2025", "https://dashboard.cohere.com/api-keys"),
        Provider("cerebras", "Cerebras (teste)", "https://api.cerebras.ai/v1", "gpt-oss-120b", "https://cloud.cerebras.ai"),
        Provider("mistral", "Mistral (teste)", "https://api.mistral.ai/v1", "mistral-small-latest", "https://console.mistral.ai"),
        Provider("hf", "Hugging Face (créditos)", "https://router.huggingface.co/v1", "openai/gpt-oss-20b", "https://huggingface.co/settings/tokens"),
        Provider("zai", "Z.ai", "https://api.z.ai/api/paas/v4", "glm-4.5-flash", "https://z.ai")
    )

    private fun prefs(c: Context) = c.getSharedPreferences("guerreiro_providers", Context.MODE_PRIVATE)
    fun current(c: Context) = all.firstOrNull { it.id == prefs(c).getString("current", "") } ?: all[0]
    fun select(c: Context, id: String) = prefs(c).edit().putString("current", id).apply()
    fun model(c: Context) = prefs(c).getString("model_" + current(c).id, null) ?: current(c).model
    fun setModel(c: Context, model: String) = prefs(c).edit().putString("model_" + current(c).id, model.trim()).apply()
    fun autoFree(c: Context) = prefs(c).getBoolean("auto_free", true)
    fun setAutoFree(c: Context, value: Boolean) = prefs(c).edit().putBoolean("auto_free", value).apply()

    /**
     * Grátis "de verdade" é só o que o próprio id marca: sufixo `:free` ou `/free`
     * (ex.: `openrouter/free`, `meta-llama/...:free`). Nome contendo "free" no meio
     * (ex.: "freedom-7b") NÃO conta. Provedores sem marcação (Groq, Gemini etc.)
     * têm cota gratuita na conta, mas o modelo em si não é garantia de custo zero.
     */
    fun isFree(modelId: String): Boolean {
        val id = modelId.trim().lowercase()
        return id.endsWith(":free") || id.endsWith("/free")
    }

    /** Grátis primeiro, mantendo a ordem original dentro de cada grupo. */
    internal fun sortFreeFirst(models: List<String>): List<String> =
        models.distinct().sortedByDescending { isFree(it) }

    /**
     * Só os modelos sabidamente grátis do provedor: os marcados como grátis na
     * última lista buscada, mais o padrão do provedor se ele próprio for marcado
     * (hoje só `openrouter/free`). Conservador de propósito: para provedores sem
     * marcação, retorna vazio em vez de fingir que a lista conhecida é grátis —
     * quem chama decide se usa o padrão (free-tier, sem garantia) como último recurso.
     */
    fun freeModels(c: Context, provider: Provider = current(c)): List<String> =
        freeModelsFrom(knownModels(c, provider), provider)

    internal fun freeModelsFrom(known: List<String>, provider: Provider): List<String> =
        (known.filter { isFree(it) } + listOfNotNull(provider.model.takeIf { isFree(it) })).distinct()

    /**
     * Modelo que será usado. Manual: o escolhido. Automático: o padrão marcado
     * grátis (OpenRouter), senão o primeiro marcado grátis da lista conhecida,
     * senão o padrão do provedor (pensado para o free-tier, sem garantia) —
     * nunca o modelo pago escolhido manualmente em outro momento.
     */
    fun effectiveModel(c: Context): String {
        val provider = current(c)
        if (!autoFree(c)) return model(c)
        if (isFree(provider.model)) return provider.model
        return freeModels(c, provider).firstOrNull() ?: provider.model
    }

    /** Modelos conhecidos do provedor (última lista buscada), grátis primeiro. */
    fun knownModels(c: Context, provider: Provider = current(c)): List<String> =
        sortFreeFirst(
            prefs(c).getString("models_" + provider.id, "").orEmpty()
                .split("\n").filter { it.isNotBlank() }
        )

    fun keyFor(c: Context, provider: Provider): String? =
        if (provider.id == "openrouter") SecureKeyStore.read(c)
        else prefs(c).getString("key_" + provider.id, null)?.let { SecureKeyStore.decryptText(it) }

    fun key(c: Context): String? = keyFor(c, current(c))

    /** Valida e devolve a chave limpa; lança IllegalArgumentException com motivo em português. */
    fun validateKey(key: String): String {
        val clean = key.trim()
        require(clean.isNotEmpty()) { "A chave está vazia. Cole a chave do provedor antes de salvar." }
        require(clean.none { it.isWhitespace() }) {
            "A chave tem espaços no meio. Confira se colou a chave inteira, sem quebras de linha."
        }
        return clean
    }

    fun saveKey(c: Context, key: String) {
        val clean = validateKey(key)
        val id = current(c).id
        if (id == "openrouter") SecureKeyStore.save(c, clean)
        else prefs(c).edit().putString("key_$id", SecureKeyStore.encryptText(clean)).apply()
    }

    /** Apaga a chave salva do provedor (padrão: o atual). */
    fun deleteKey(c: Context, provider: Provider = current(c)) {
        if (provider.id == "openrouter") SecureKeyStore.delete(c)
        else prefs(c).edit().remove("key_" + provider.id).apply()
    }

    /** Lista conhecida está velha/vazia? (mais de 24h ou nunca buscada) */
    fun modelsStale(c: Context, provider: Provider): Boolean {
        val at = prefs(c).getLong("models_at_" + provider.id, 0L)
        return knownModels(c, provider).isEmpty() ||
            System.currentTimeMillis() - at > 24 * 60 * 60_000L
    }

    suspend fun models(c: Context): List<String> = modelsFor(c, current(c))

    suspend fun modelsFor(c: Context, provider: Provider): List<String> {
        val key = keyFor(c, provider)
        return withContext(Dispatchers.IO) {
            val connection = (URL(provider.url + "/models").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                if (key != null) setRequestProperty("Authorization", "Bearer $key")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    connection.errorStream?.close()
                    throw IllegalStateException(
                        "Não consegui listar os modelos de ${provider.name} (HTTP $code). " +
                            "Confira a chave salva e tente de novo."
                    )
                }
                val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    .optJSONArray("data")
                    ?: throw IllegalStateException("O provedor ${provider.name} respondeu sem a lista de modelos.")
                val list = sortFreeFirst(
                    List(data.length()) { data.optJSONObject(it)?.optString("id").orEmpty() }
                        .filter { it.isNotBlank() }
                )
                prefs(c).edit()
                    .putString("models_" + provider.id, list.joinToString("\n"))
                    .putLong("models_at_" + provider.id, System.currentTimeMillis())
                    .apply()
                list
            } finally {
                connection.disconnect()
            }
        }
    }
}
