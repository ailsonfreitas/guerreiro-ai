package br.com.guerreiroai.app

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference

/** Ferramenta que o motor OpenCode usou, já no formato dos cards do app. */
data class OpenCodeTool(
    val type: String,
    val value: String,
    val status: String,
    val result: String?
)

data class OpenCodeReply(val text: String, val tools: List<OpenCodeTool>)

/**
 * Motor OpenCode: o servidor (opencode serve) pensa e usa ferramentas;
 * o Guerreiro é a tela. Endereço e interruptor ficam nas preferências;
 * a senha fica criptografada com a mesma chave do cofre do Android.
 */
object OpenCode {
    const val DEFAULT_URL = "https://opencode-server-j8ft.onrender.com"
    private const val PREFS = "guerreiro_opencode"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun url(c: Context): String =
        prefs(c).getString("url", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_URL

    fun setUrl(c: Context, value: String) =
        prefs(c).edit().putString("url", normalizeUrl(value)).apply()

    fun enabled(c: Context): Boolean = prefs(c).getBoolean("enabled", false)

    fun setEnabled(c: Context, value: Boolean) =
        prefs(c).edit().putBoolean("enabled", value).apply()

    fun password(c: Context): String? =
        prefs(c).getString("password", null)?.let { SecureKeyStore.decryptText(it) }

    fun savePassword(c: Context, value: String) {
        require(value.isNotBlank()) { "A senha está vazia." }
        prefs(c).edit().putString("password", SecureKeyStore.encryptText(value.trim())).apply()
    }

    fun hasPassword(c: Context): Boolean = !password(c).isNullOrBlank()

    /** Sessão do OpenCode ligada a cada conversa do app (continuidade). */
    fun sessionFor(c: Context, appSessionId: Long): String? =
        prefs(c).getString("session_$appSessionId", null)

    fun saveSession(c: Context, appSessionId: Long, ocSessionId: String) =
        prefs(c).edit().putString("session_$appSessionId", ocSessionId).apply()

    /** Endereço limpo: sem espaços, sem barra no fim, https se faltar esquema. */
    internal fun normalizeUrl(raw: String): String {
        var u = raw.trim().trimEnd('/')
        if (u.isNotEmpty() && !u.startsWith("http://", true) && !u.startsWith("https://", true)) {
            u = "https://$u"
        }
        return u
    }

    /** Cabeçalho de senha do servidor: usuário fixo "opencode". */
    internal fun authHeader(password: String): String =
        "Basic " + Base64.getEncoder()
            .encodeToString("opencode:$password".toByteArray(Charsets.UTF_8))

    /** Nome da ferramenta do OpenCode -> tipo de card do app. */
    internal fun toolType(toolName: String): String = when (toolName.lowercase()) {
        "websearch", "webfetch", "web_search", "search", "fetch" -> "navegar"
        "bash", "shell", "terminal" -> "terminal"
        else -> "ferramenta"
    }

    /**
     * Resposta do servidor (info + parts) -> texto + cards.
     * Parte de texto vira resposta; ferramenta vira card recolhido;
     * raciocínio vira Pensamento recolhido; o resto é ignorado.
     */
    internal fun parseReply(jsonText: String): OpenCodeReply {
        val json = runCatching { JSONObject(jsonText) }.getOrElse {
            throw IllegalStateException("O motor respondeu de um jeito que não entendi.")
        }
        val parts = json.optJSONArray("parts") ?: JSONArray()
        val text = StringBuilder()
        val tools = mutableListOf<OpenCodeTool>()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            when (part.optString("type")) {
                "text" -> {
                    val t = part.optString("text").trim()
                    if (t.isNotEmpty()) {
                        if (text.isNotEmpty()) text.append("\n\n")
                        text.append(t)
                    }
                }
                "reasoning" -> {
                    val t = part.optString("text").trim()
                    if (t.isNotEmpty()) {
                        if (text.isNotEmpty()) text.append("\n\n")
                        text.append("<thought>").append(t).append("</thought>")
                    }
                }
                "tool" -> {
                    val name = part.optString("tool").ifBlank { "ferramenta" }
                    val state = part.optJSONObject("state")
                    val input = state?.optJSONObject("input")
                    val value = listOf("url", "query", "command", "filePath", "pattern", "description")
                        .firstNotNullOfOrNull { k ->
                            input?.optString(k)?.takeIf { it.isNotBlank() }
                        } ?: state?.optString("title")?.takeIf { it.isNotBlank() } ?: name
                    val status = when (state?.optString("status")) {
                        "completed" -> Agente.STATUS_SUCCESS
                        "error" -> Agente.STATUS_ERROR
                        "running", "pending" -> Agente.STATUS_RUNNING
                        else -> Agente.STATUS_SUCCESS
                    }
                    val result = state?.optString("output")?.takeIf { it.isNotBlank() }
                        ?: state?.optString("error")?.takeIf { it.isNotBlank() }
                    tools.add(OpenCodeTool(toolType(name), value, status, result?.take(6000)))
                }
            }
        }
        return OpenCodeReply(text.toString().trim(), tools)
    }

    private fun errorMessage(code: Int): String = when (code) {
        401, 403 -> "Senha do motor recusada. Confira a senha em Configurações > Motor OpenCode: ela tem que ser a mesma que você colocou no servidor."
        404 -> "Não achei o motor nesse endereço. Confira o endereço em Configurações > Motor OpenCode."
        429 -> "Limite do modelo atingido no motor. Tente de novo mais tarde."
        in 500..599 -> "O motor teve um problema interno (erro $code). Tente de novo em alguns segundos."
        else -> "O motor respondeu com erro $code."
    }

    private fun request(
        baseUrl: String, password: String, method: String, path: String,
        body: JSONObject?, connectionRef: AtomicReference<HttpURLConnection?>,
        readTimeoutMs: Int
    ): String {
        val connection = (URL(normalizeUrl(baseUrl) + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            setRequestProperty("Authorization", authHeader(password))
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (body != null) doOutput = true
        }
        connectionRef.set(connection)
        return try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException(errorMessage(code))
            text
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw IllegalStateException(
                "O motor demorou demais para responder. No plano grátis ele dorme e acorda devagar; tente de novo.")
        } catch (e: java.io.IOException) {
            throw IllegalStateException(
                "Não consegui falar com o motor. Confira sua internet e o endereço em Configurações.")
        } finally {
            connection.disconnect()
        }
    }

    /** Testa se o motor está no ar e a senha confere. */
    suspend fun testConnection(baseUrl: String, password: String): String = coroutineScope {
        val ref = AtomicReference<HttpURLConnection?>()
        val wake = launch {
            delay(8_000)
            if (isActive) Agente.status.value = "Acordando o motor..."
        }
        try {
            val text = async(Dispatchers.IO) {
                request(baseUrl, password, "GET", "/global/health", null, ref, 90_000)
            }.await()
            val healthy = runCatching { JSONObject(text).optBoolean("healthy") }.getOrDefault(false)
            if (healthy) "Motor no ar e senha certa. ✓"
            else "O motor respondeu, mas não confirmou que está saudável."
        } catch (e: CancellationException) {
            ref.get()?.disconnect()
            throw e
        } finally {
            wake.cancel()
        }
    }

    /**
     * Manda a mensagem para o motor e espera a resposta completa.
     * Cria a sessão na primeira vez e reaproveita nas seguintes.
     * Devolve a resposta e o id da sessão usada.
     */
    suspend fun send(
        context: Context, appSessionId: Long, text: String, systemPrompt: String
    ): Pair<OpenCodeReply, String> = coroutineScope {
        val baseUrl = url(context)
        val password = password(context)
            ?: throw IllegalStateException(
                "Falta a senha do motor. Abra Configurações > Motor OpenCode e digite a senha do servidor.")
        val ref = AtomicReference<HttpURLConnection?>()
        Agente.status.value = "Falando com o motor..."
        val wake = launch {
            delay(8_000)
            if (isActive) Agente.status.value = "Acordando o motor... (plano grátis dorme)"
        }
        try {
            val sessionId = sessionFor(context, appSessionId) ?: run {
                val created = async(Dispatchers.IO) {
                    request(baseUrl, password, "POST", "/session",
                        JSONObject().put("title", "GUERREIRO AI"), ref, 90_000)
                }.await()
                val id = runCatching { JSONObject(created).optString("id") }.getOrDefault("")
                if (id.isBlank()) throw IllegalStateException("O motor não criou a conversa.")
                saveSession(context, appSessionId, id)
                id
            }
            val body = JSONObject()
                .put("system", systemPrompt)
                .put("parts", JSONArray().put(
                    JSONObject().put("type", "text").put("text", text)))
            val response = async(Dispatchers.IO) {
                request(baseUrl, password, "POST", "/session/$sessionId/message",
                    body, ref, 240_000)
            }.await()
            val reply = parseReply(response)
            if (reply.text.isBlank() && reply.tools.isEmpty()) {
                throw IllegalStateException("O motor respondeu vazio. Tente de novo.")
            }
            reply to sessionId
        } catch (e: CancellationException) {
            // Botão parar: derruba a conexão na hora.
            ref.get()?.disconnect()
            if (!currentCoroutineContext().isActive) throw e
            throw e
        } finally {
            wake.cancel()
        }
    }
}
