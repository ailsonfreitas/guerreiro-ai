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
        Provider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash", "https://aistudio.google.com/apikey"),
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
    /** Modelo que será usado: automático grátis ou o escolhido manualmente. */
    fun effectiveModel(c: Context): String =
        if (autoFree(c) && current(c).id == "openrouter") "openrouter/free" else model(c)
    fun isFree(modelId: String) = modelId.contains("free", ignoreCase = true)
    /** Modelos conhecidos do provedor (última lista buscada), grátis primeiro. */
    fun keyFor(c: Context, provider: Provider): String? =
        if (provider.id == "openrouter") SecureKeyStore.read(c)
        else prefs(c).getString("key_" + provider.id, null)?.let { SecureKeyStore.decryptText(it) }
    fun knownModels(c: Context, provider: Provider = current(c)): List<String> =
        prefs(c).getString("models_" + provider.id, "").orEmpty()
            .split("\n").filter { it.isNotBlank() }
            .sortedByDescending { isFree(it) }

    fun key(c: Context): String? {
        val id = current(c).id
        return if (id == "openrouter") SecureKeyStore.read(c)
        else prefs(c).getString("key_$id", null)?.let { SecureKeyStore.decryptText(it) }
    }

    fun saveKey(c: Context, key: String) {
        val id = current(c).id
        if (id == "openrouter") SecureKeyStore.save(c, key.trim())
        else prefs(c).edit().putString("key_$id", SecureKeyStore.encryptText(key.trim())).apply()
    }

    suspend fun models(c: Context): List<String> {
        val url = current(c).url + "/models"
        val key = key(c)
        return withContext(Dispatchers.IO) {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            if (key != null) connection.setRequestProperty("Authorization", "Bearer $key")
            val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONArray("data")
            val list = List(data.length()) { data.getJSONObject(it).getString("id") }
            prefs(c).edit().putString("models_" + current(c).id, list.joinToString("\n")).apply()
            list
        }
    }
}
