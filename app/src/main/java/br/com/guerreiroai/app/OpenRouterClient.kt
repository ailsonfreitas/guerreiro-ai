package br.com.guerreiroai.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

 data class ChatTurn(val role: String, val content: String, val imageDataUrl: String? = null)

object OpenRouterClient {
    private const val CHAT_URL = "https://openrouter.ai/api/v1/chat/completions"
    private const val SYSTEM_PROMPT = "Você é o GUERREIRO AI, um assistente pessoal inteligente, leal, adaptável e objetivo. Ajude a planejar e resolver tarefas com clareza. Não afirme que executou ações externas ou criou arquivos quando isso não aconteceu."

    suspend fun sendMessage(apiKey: String, model: String, history: List<ChatTurn>, systemPrompt: String = SYSTEM_PROMPT, baseUrl: String = "https://openrouter.ai/api/v1"): String =
        withContext(Dispatchers.IO) {
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                history.forEach { turn ->
                    if (turn.imageDataUrl == null) {
                        put(JSONObject().put("role", turn.role).put("content", turn.content))
                    } else {
                        val parts = JSONArray()
                            .put(JSONObject().put("type", "text").put("text", turn.content))
                            .put(
                                JSONObject().put("type", "image_url")
                                    .put("image_url", JSONObject().put("url", turn.imageDataUrl))
                            )
                        put(JSONObject().put("role", turn.role).put("content", parts))
                    }
                }
            }
            val body = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.7)
            request(apiKey, body, "$baseUrl/chat/completions")
        }

    suspend fun testConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val messages = JSONArray()
            .put(JSONObject().put("role", "user").put("content", "Responda somente: conexão OK."))
        val body = JSONObject()
            .put("model", "openrouter/free")
            .put("messages", messages)
            .put("max_tokens", 20)
        request(apiKey, body)
    }

    private fun request(apiKey: String, body: JSONObject, url: String = CHAT_URL): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("X-Title", "GUERREIRO AI")
        }

        return try {
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching {
                    JSONObject(responseText).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                throw IllegalStateException(
                    when (code) {
                        401 -> "Chave do provedor inválida ou sem autorização. Confira a chave nas Configurações."
                        402 -> "O provedor recusou a solicitação por saldo ou limite da conta."
                        429 -> "Limite de solicitações atingido. Tente novamente mais tarde."
                        else -> "O provedor retornou erro HTTP $code${if (detail.isNotBlank()) ": $detail" else "."}"
                    }
                )
            }
            val json = JSONObject(responseText)
            val content = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            content.ifBlank { "O modelo respondeu sem conteúdo de texto." }
        } finally {
            connection.disconnect()
        }
    }
}
