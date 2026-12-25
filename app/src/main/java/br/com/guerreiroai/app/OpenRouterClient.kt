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

    suspend fun sendMessage(apiKey: String, model: String, history: List<ChatTurn>, systemPrompt: String = SYSTEM_PROMPT, baseUrl: String = "https://openrouter.ai/api/v1", fallbackModels: List<String> = emptyList()): String =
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
            val candidates = (listOf(model) + fallbackModels).distinct().take(4)
            var lastError: Exception? = null
            for (candidate in candidates) {
                try {
                    val body = JSONObject()
                        .put("model", candidate)
                        .put("messages", messages)
                        .put("temperature", 0.7)
                    return@withContext request(apiKey, body, "$baseUrl/chat/completions")
                } catch (e: IllegalStateException) {
                    lastError = e
                    // Só troca de modelo sozinho na mensagem de sobrecarga do provedor,
                    // seja qual for o número do erro (503 hoje, pode mudar).
                    val msg = e.message.orEmpty().lowercase()
                    val overloaded = listOf(
                        "sobrecarregado", "overloaded", "high demand", "unavailable",
                        "try again later", "temporarily"
                    ).any { msg.contains(it) }
                    if (!overloaded) throw e
                }
            }
            throw lastError ?: IllegalStateException("Falha ao falar com o provedor.")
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
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                return requestOnce(apiKey, body, url)
            } catch (e: IllegalStateException) {
                lastError = e
                val msg = e.message.orEmpty()
                val retryable = msg.contains("503") || msg.contains("429") ||
                    msg.contains("Limite de solicitações")
                if (!retryable || attempt == 2) throw e
                Thread.sleep(2000L * (attempt + 1))
            }
        }
        throw lastError ?: IllegalStateException("Falha ao falar com o provedor.")
    }

    private fun requestOnce(apiKey: String, body: JSONObject, url: String): String {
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
                        429 -> "Limite de solicitações atingido (429). Tente novamente mais tarde."
                        503 -> "O provedor está sobrecarregado agora (503). Tente de novo em alguns segundos ou troque o modelo na setinha do topo."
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
