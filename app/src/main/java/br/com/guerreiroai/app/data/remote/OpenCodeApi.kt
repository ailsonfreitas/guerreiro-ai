package br.com.guerreiroai.app.data.remote

import android.util.Base64
import br.com.guerreiroai.app.domain.ModelInfo
import br.com.guerreiroai.app.domain.SessionInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class ApiException(val code: Int, message: String) : Exception(message)

/** Cliente do OpenCode V2: só rotas /api/..., HTTPS + Basic auth. */
class OpenCodeApi(private val baseUrl: () -> String, private val password: () -> String) {

    @Volatile private var active: HttpURLConnection? = null
    fun cancelActive() { runCatching { active?.disconnect() } }

    private fun open(path: String, method: String = "GET", readTimeout: Int = 60_000): HttpURLConnection {
        val url = baseUrl().trimEnd('/') + path
        require(url.startsWith("https://")) { "O endereço precisa começar com https://" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            this.readTimeout = readTimeout
            setRequestProperty("Authorization", "Basic " + Base64.encodeToString(
                "opencode:${password()}".toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
            setRequestProperty("Accept", "application/json")
        }
    }

    private suspend fun request(path: String, method: String = "GET", body: JSONObject? = null): String =
        withContext(Dispatchers.IO) {
            val conn = open(path, method)
            active = conn
            try {
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) throw ApiException(code, friendly(code, text))
                text
            } finally { conn.disconnect(); if (active === conn) active = null }
        }

    private fun friendly(code: Int, body: String): String = when (code) {
        401, 403 -> "Senha recusada pelo motor. Confira a senha nas Configurações."
        404 -> "O motor não achou esse caminho (404). O servidor pode estar em outra versão."
        429 -> "Limite atingido no provedor do modelo (429). Tente mais tarde ou troque de modelo."
        in 500..599 -> "O motor respondeu com erro ($code). Tente de novo em instantes."
        else -> "Erro $code do motor." + if (body.isNotBlank()) " ${body.take(160)}" else ""
    }

    suspend fun info(): String = request("/api/info")
    suspend fun models(): List<ModelInfo> = Parse.models(request("/api/model"))
    suspend fun sessions(): List<SessionInfo> = Parse.sessions(request("/api/session"))
    suspend fun createSession(): SessionInfo =
        Parse.session(request("/api/session", "POST", JSONObject())) ?: throw ApiException(0, "O motor não devolveu a sessão.")
    suspend fun messages(sessionId: String): String = request("/api/session/$sessionId/message?order=asc&limit=200")
    suspend fun prompt(sessionId: String, text: String) {
        request("/api/session/$sessionId/prompt", "POST", JSONObject().put("text", text))
    }
    suspend fun interrupt(sessionId: String) { runCatching { request("/api/session/$sessionId/interrupt", "POST", JSONObject()) } }
    suspend fun setModel(sessionId: String, model: ModelInfo) {
        request("/api/session/$sessionId/model", "POST",
            JSONObject().put("providerID", model.provider).put("modelID", model.id).put("id", model.id))
    }
    suspend fun permissionReply(sessionId: String, permissionId: String, allow: Boolean) {
        request("/api/session/$sessionId/permission/$permissionId/reply", "POST",
            JSONObject().put("reply", if (allow) "once" else "reject"))
    }
    suspend fun compact(sessionId: String) { request("/api/session/$sessionId/compact", "POST", JSONObject()) }

    /** SSE: chama onEvent para cada evento até cancelar ou fechar. */
    suspend fun events(onEvent: (Parse.Event) -> Unit) = withContext(Dispatchers.IO) {
        val conn = open("/api/event", readTimeout = 0)
        conn.setRequestProperty("Accept", "text/event-stream")
        active = conn
        try {
            if (conn.responseCode !in 200..299) throw ApiException(conn.responseCode, friendly(conn.responseCode, ""))
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (line.startsWith("data:")) onEvent(Parse.event(line))
                }
            }
        } finally { conn.disconnect(); if (active === conn) active = null }
    }
}
