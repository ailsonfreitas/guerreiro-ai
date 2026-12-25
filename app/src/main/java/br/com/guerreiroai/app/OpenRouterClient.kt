package br.com.guerreiroai.app

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ChatTurn(val role: String, val content: String, val imageDataUrl: String? = null)

/** Resposta separada: texto ao usuário x chamada de ferramenta estruturada. */
data class ModelReply(val text: String, val action: Action? = null)

object OpenRouterClient {
    private const val DEFAULT_BASE_URL = "https://openrouter.ai/api/v1"
    private const val SYSTEM_PROMPT = "Você é o GUERREIRO AI, um assistente pessoal inteligente, leal, adaptável e objetivo. Ajude a planejar e resolver tarefas com clareza. Não afirme que executou ações externas ou criou arquivos quando isso não aconteceu."

    suspend fun sendMessage(apiKey: String, model: String, history: List<ChatTurn>, systemPrompt: String = SYSTEM_PROMPT, baseUrl: String = DEFAULT_BASE_URL, timeoutMs: Long = ModelFallback.ATTEMPT_TIMEOUT_MS): String =
        sendWithTools(apiKey, model, history, systemPrompt, baseUrl, timeoutMs, useTools = false).text

    /** Modelos que já recusaram tools: não insistir, usa o parser de texto. */
    private val noToolsModels = mutableSetOf<String>()

    private fun toolDefinitions(): JSONArray {
        fun tool(name: String, desc: String, param: String, paramDesc: String) = JSONObject()
            .put("type", "function")
            .put("function", JSONObject()
                .put("name", name)
                .put("description", desc)
                .put("parameters", JSONObject()
                    .put("type", "object")
                    .put("properties", JSONObject().put(param, JSONObject()
                        .put("type", "string").put("description", paramDesc)))
                    .put("required", JSONArray().put(param))))
        return JSONArray()
            .put(tool("navegar", "Lê uma página https para pesquisar. Leitura, sem aprovação.", "url", "URL https completa"))
            .put(tool("terminal", "Executa comando no Termux. Pede aprovação do usuário.", "command", "Comando de terminal"))
            .put(tool("lembrar", "Salva fato duradouro sobre o usuário na memória. Pede aprovação.", "fact", "Fato a lembrar, sem senhas"))
    }

    /** Argumentos JSON da ferramenta -> ação interna (testável sem Android). */
    internal fun actionFromToolCall(name: String, argumentsJson: String): Action? {
        fun field(vararg keys: String): String? {
            for (k in keys) {
                val m = Regex("\"" + k + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
                    .find(argumentsJson) ?: continue
                return m.groupValues[1]
                    .replace("\\\"", "\"").replace("\\\\", "\\")
                    .replace("\\n", "\n").trim().ifBlank { null }
            }
            return null
        }
        return when (name.lowercase()) {
            "navegar", "web_search", "search_web", "pesquisar_web" -> {
                val url = field("url")
                val query = field("query", "q", "consulta")
                when {
                    url != null && url.startsWith("https://", true) ->
                        Action("navegar", "https://" + url.substring(8))
                    query != null -> Action("navegar",
                        "https://html.duckduckgo.com/html/?q=" +
                            java.net.URLEncoder.encode(query, "UTF-8"))
                    else -> null
                }
            }
            "terminal" -> field("command", "comando")?.let { Action("terminal", it) }
            "lembrar", "save_memory" -> field("fact", "content", "fato")?.let { Action("lembrar", it) }
            else -> null
        }
    }

    suspend fun sendWithTools(apiKey: String, model: String, history: List<ChatTurn>, systemPrompt: String = SYSTEM_PROMPT, baseUrl: String = DEFAULT_BASE_URL, timeoutMs: Long = ModelFallback.ATTEMPT_TIMEOUT_MS, useTools: Boolean = true): ModelReply =
        coroutineScope {
            currentCoroutineContext().ensureActive()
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
            val withTools = useTools && model !in noToolsModels
            fun makeBody(tools: Boolean) = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.7)
                .apply { if (tools) put("tools", toolDefinitions()) }
            val body = makeBody(withTools)
            // Sem retry interno: quem reage é o fallback. A tentativa tem teto
            // e é cancelável de verdade: no timeout ou no botão Parar, a
            // conexão é derrubada (disconnect) em vez de esperar o socket.
            val connectionRef = java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>()
            val deferred = async(Dispatchers.IO) {
                requestOnce(apiKey, body, "$baseUrl/chat/completions", connectionRef)
            }
            try {
                try {
                    withTimeout(timeoutMs.coerceAtLeast(1_000L)) { deferred.await() }
                } catch (e: ProviderException) {
                    // Provedor/modelo sem suporte a tools: marca e repete o
                    // mesmo pedido sem tools (parser de texto assume).
                    val msg = (e.message ?: "").lowercase()
                    if (withTools && e.httpCode == 400 &&
                        listOf("tool", "function").any { it in msg }) {
                        noToolsModels.add(model)
                        val retryRef = java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>()
                        val retry = async(Dispatchers.IO) {
                            requestOnce(apiKey, makeBody(false), "$baseUrl/chat/completions", retryRef)
                        }
                        try {
                            withTimeout(timeoutMs.coerceAtLeast(1_000L)) { retry.await() }
                        } catch (t: TimeoutCancellationException) {
                            retryRef.get()?.disconnect()
                            throw t
                        }
                    } else throw e
                }
            } catch (e: TimeoutCancellationException) {
                connectionRef.get()?.disconnect()
                if (!currentCoroutineContext().isActive) throw CancellationException()
                throw ProviderException(
                    null, ProviderException.Kind.TIMEOUT, null,
                    "O modelo $model não respondeu em ${timeoutMs / 1000} segundos."
                )
            } catch (e: CancellationException) {
                connectionRef.get()?.disconnect()
                throw e
            }
        }

    /** Teste rápido de conexão com qualquer provedor compatível (padrão: OpenRouter grátis). */
    suspend fun testConnection(apiKey: String, baseUrl: String = DEFAULT_BASE_URL, model: String = "openrouter/free"): String =
        coroutineScope {
            val messages = JSONArray()
                .put(JSONObject().put("role", "user").put("content", "Responda somente: conexão OK."))
            val body = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("max_tokens", 20)
            val connectionRef = java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>()
            async(Dispatchers.IO) {
                requestOnce(apiKey, body, "$baseUrl/chat/completions", connectionRef)
            }.await().text
        }

    /**
     * Normaliza o raciocínio interno para `<thought>...</thought>`, que a tela
     * mostra recolhido: aceita think/thinking/thought/reasoning, qualquer caixa,
     * com ou sem atributos. Fecha a tag se o modelo esquecer de fechar.
     */
    internal fun normalizeThoughts(content: String): String {
        var text = Regex("""(?i)<(/?)\s*(?:think|thinking|thought|reasoning)\b[^>]*>""")
            .replace(content) { if (it.groupValues[1] == "/") "</thought>" else "<thought>" }
            .trim()
        val opens = text.split("<thought>").size - 1
        val closes = text.split("</thought>").size - 1
        if (opens > closes) text += "</thought>".repeat(opens - closes)
        return text
    }

    private fun requestOnce(
        apiKey: String, body: JSONObject, url: String,
        connectionRef: java.util.concurrent.atomic.AtomicReference<HttpURLConnection?>? = null
    ): ModelReply {
        val model = body.optString("model")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 40_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("X-Title", "GUERREIRO AI")
        }
        connectionRef?.set(connection)

        return try {
            try {
                connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching {
                    val error = JSONObject(responseText).opt("error")
                    if (error is JSONObject) error.optString("message") else error?.toString().orEmpty()
                }.getOrNull().orEmpty()
                val suffix = if (detail.isNotBlank()) " Detalhe do provedor: $detail" else ""
                val retryAfter = connection.getHeaderField("Retry-After")?.toLongOrNull()
                throw ProviderException(
                    code, ProviderException.Kind.HTTP, retryAfter,
                    when (code) {
                        400 -> "O provedor recusou o pedido (400). O modelo $model pode não aceitar esta conversa.$suffix"
                        401 -> "Chave do provedor inválida ou sem autorização (401). Confira a chave nas Configurações.$suffix"
                        402 -> "Saldo ou limite da conta insuficiente no provedor (402). Troque de provedor ou aguarde a cota renovar.$suffix"
                        403 -> "Acesso negado pelo provedor (403). A chave pode não ter permissão para o modelo $model.$suffix"
                        404 -> "Modelo não encontrado no provedor (404): $model. Escolha outro modelo.$suffix"
                        429 -> "Limite da sua conta no provedor atingido (429). Adicione a chave de outro provedor grátis em Configurações ou tente novamente mais tarde.$suffix"
                        503 -> "O provedor está sobrecarregado agora (503). Tente de novo em alguns segundos ou troque o modelo na setinha do topo.$suffix"
                        else -> "O provedor retornou erro HTTP $code.$suffix"
                    }
                )
            }
            val json = runCatching { JSONObject(responseText) }.getOrElse {
                throw ProviderException(
                    code, ProviderException.Kind.INVALID, null,
                    "O provedor retornou erro: resposta inválida (HTTP $code) do modelo $model."
                )
            }
            val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            // Content pode vir como texto ou como lista de partes {type:text, text:...}.
            val content = when (val raw = message?.opt("content")) {
                is String -> raw
                is JSONArray -> (0 until raw.length()).joinToString("") {
                    raw.optJSONObject(it)?.optString("text").orEmpty()
                }
                else -> ""
            }
            val normalized = normalizeThoughts(content)
            // Function calling nativo: chamada estruturada, separada do texto.
            val toolCall = message?.optJSONArray("tool_calls")?.optJSONObject(0)
                ?.optJSONObject("function")
            val action = toolCall?.let {
                actionFromToolCall(it.optString("name"), it.optString("arguments"))
            }
            // 200 sem texto e sem ferramenta é falha do modelo: lança para o
            // fallback tentar outro em vez de mostrar um balão vazio.
            if (action == null &&
                (normalized.isBlank() || normalized == "<thought></thought>")) {
                throw ProviderException(
                    code, ProviderException.Kind.EMPTY, null,
                    "O provedor retornou erro: resposta vazia (HTTP $code) do modelo $model."
                )
            }
            ModelReply(normalized, action)
            } catch (e: ProviderException) {
                throw e
            } catch (e: java.net.SocketTimeoutException) {
                throw ProviderException(
                    null, ProviderException.Kind.TIMEOUT, null,
                    "O provedor demorou demais para responder (timeout) no modelo $model."
                )
            } catch (e: java.io.IOException) {
                throw ProviderException(
                    null, ProviderException.Kind.NETWORK, null,
                    "Falha de rede ao falar com o provedor no modelo $model: ${e.message ?: "sem conexão"}."
                )
            }
        } finally {
            connection.disconnect()
        }
    }
}
