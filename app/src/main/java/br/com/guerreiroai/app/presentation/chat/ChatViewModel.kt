package br.com.guerreiroai.app.presentation.chat

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.guerreiroai.app.data.local.GuerreiroDb
import br.com.guerreiroai.app.data.remote.OpenCodeApi
import br.com.guerreiroai.app.data.remote.Parse
import br.com.guerreiroai.app.data.repository.Repository
import br.com.guerreiroai.app.domain.*
import br.com.guerreiroai.app.security.SecureStore
import kotlinx.coroutines.*
import java.util.UUID

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    val store = SecureStore(app)
    private val repo = Repository(
        OpenCodeApi({ store.serverUrl }, { store.password }),
        GuerreiroDb.create(app).dao()
    )

    var items by mutableStateOf<List<ChatItem>>(emptyList()); private set
    var sessions by mutableStateOf<List<SessionInfo>>(emptyList()); private set
    var current by mutableStateOf<SessionInfo?>(null); private set
    var models by mutableStateOf<List<ModelInfo>>(emptyList()); private set
    var model by mutableStateOf<ModelInfo?>(null); private set
    var busy by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    var notice by mutableStateOf<String?>(null)
    var permission by mutableStateOf<Pair<String, String>?>(null); private set // id to title

    private var workJob: Job? = null
    @Volatile private var idleSeen = false
    val contextPercent: Int get() =
        ((items.sumOf { it.text.length + it.detail.length } / 3) * 100 / 20_000).coerceIn(0, 100)

    init { viewModelScope.launch { sessions = runCatching { repo.localSessions() }.getOrDefault(emptyList()) } }

    fun testConnection(url: String, password: String) {
        store.serverUrl = url; store.password = password
        viewModelScope.launch {
            status = "Acordando o motor..."
            notice = runCatching { repo.testConnection() }.getOrElse { friendly(it) }
            status = ""
            if (notice?.contains("✅") == true) loadModels()
        }
    }

    fun loadModels() = viewModelScope.launch {
        runCatching { repo.models() }.onSuccess { models = it; if (model == null) model = it.firstOrNull() }
            .onFailure { notice = friendly(it) }
    }

    fun pickModel(m: ModelInfo) {
        model = m
        current?.let { s -> viewModelScope.launch { runCatching { repo.setModel(s.id, m) }.onFailure { notice = friendly(it) } } }
    }

    fun newSession() {
        if (busy) return
        viewModelScope.launch {
            runCatching { repo.createSession() }.onSuccess {
                current = it; items = emptyList(); sessions = repo.localSessions()
            }.onFailure { notice = friendly(it) }
        }
    }

    fun openSession(s: SessionInfo) {
        if (busy) return
        current = s
        viewModelScope.launch {
            items = repo.localItems(s.id)
            runCatching { repo.remoteItems(s.id) }.onSuccess { remote ->
                if (remote.isNotEmpty()) { items = remote; repo.saveLocal(s, remote) }
            }
        }
    }

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || busy) return
        if (store.password.isEmpty()) { notice = "Digite a senha do motor nas Configurações primeiro."; return }
        busy = true; status = "Pensando..."
        val userItem = ChatItem(UUID.randomUUID().toString(), ItemRole.USER, clean)
        items = items + userItem
        workJob = viewModelScope.launch {
            try {
                val session = current ?: repo.createSession().also { current = it }
                if (items.size == 1) {
                    val titled = session.copy(title = clean.take(40)); current = titled
                }
                val wake = launch { delay(8_000); if (busy) status = "Acordando o motor... (plano grátis dorme)" }
                val streamed = StringBuilder()
                val streamId = UUID.randomUUID().toString()
                val sse = launch {
                    runCatching {
                        repo.events { ev -> viewModelScope.launch { onEvent(ev, session.id, streamId, streamed) } }
                    }
                }
                idleSeen = false
                val baselineAssistant = items.filter { it.role == ItemRole.ASSISTANT }
                    .joinToString("\n") { it.text }
                val baselineCount = items.count { it.role == ItemRole.ASSISTANT }
                val baselineErrors = items.count { it.role == ItemRole.SYSTEM }
                repo.prompt(session.id, clean)
                wake.cancel()
                // O prompt V2 só é aceito na hora; a resposta vem depois.
                // Busca as mensagens até responder, dar erro ou estourar o tempo.
                val deadline = System.currentTimeMillis() + 180_000
                var lastAssistant = ""
                var stablePolls = 0
                var lastError: Throwable? = null
                var answered = false
                while (System.currentTimeMillis() < deadline) {
                    delay(2_500)
                    val remote = runCatching { repo.remoteItems(session.id) }
                        .onFailure { lastError = it }.getOrNull() ?: continue
                    val merged = mergeLocalCards(remote)
                    val withUser = if (merged.any { it.role == ItemRole.USER && it.text == clean }) merged
                        else merged + userItem
                    if (withUser != items) items = withUser
                    val sysError = remote.filter { it.role == ItemRole.SYSTEM }
                        .drop(baselineErrors).lastOrNull()
                    if (sysError != null) { notice = sysError.text; answered = true; break }
                    val assistant = remote.filter { it.role == ItemRole.ASSISTANT }
                        .joinToString("\n") { it.text }
                    if (assistant.isNotBlank() && remote.none { it.running } &&
                        (assistant != baselineAssistant ||
                            remote.count { it.role == ItemRole.ASSISTANT } > baselineCount)) {
                        stablePolls = if (assistant == lastAssistant) stablePolls + 1 else 0
                        lastAssistant = assistant
                        if (idleSeen || stablePolls >= 1) { answered = true; break }
                    }
                }
                if (!answered) notice = lastError?.let { friendly(it) }
                    ?: "O motor aceitou a mensagem, mas não respondeu a tempo. " +
                        "Ele pode estar acordando ou a chave do modelo pode estar errada. Tente de novo."
                sse.cancel()
                items = items.map { if (it.running) it.copy(running = false) else it }
                current?.let { repo.saveLocal(it, items); sessions = repo.localSessions() }
            } catch (e: CancellationException) {
                items = items + ChatItem(UUID.randomUUID().toString(), ItemRole.SYSTEM, "Tarefa parada.")
            } catch (e: Exception) {
                notice = friendly(e)
            } finally { busy = false; status = "" }
        }
    }

    private fun mergeLocalCards(remote: List<ChatItem>): List<ChatItem> {
        val localCards = items.filter { it.role == ItemRole.CARD }
        val remoteIds = remote.map { it.id }.toSet()
        return remote + localCards.filter { it.id !in remoteIds }
    }

    private fun onEvent(ev: Parse.Event, sessionId: String, streamId: String, streamed: StringBuilder) {
        when (ev) {
            is Parse.Event.TextDelta -> {
                if (ev.sessionId.isNotBlank() && ev.sessionId != sessionId) return
                streamed.append(ev.text); status = "Pensando..."
                val existing = items.firstOrNull { it.id == streamId }
                items = if (existing == null) items + ChatItem(streamId, ItemRole.ASSISTANT, streamed.toString())
                        else items.map { if (it.id == streamId) it.copy(text = streamed.toString()) else it }
            }
            is Parse.Event.Tool -> {
                val kind = kindForTool(ev.tool); status = statusFor(kind)
                val id = "tool-${ev.tool}"
                val card = ChatItem(id, ItemRole.CARD, kind = kind, running = ev.running, detail = ev.detail)
                items = if (items.any { it.id == id }) items.map { if (it.id == id) card else it } else items + card
            }
            is Parse.Event.Permission -> permission = ev.permissionId to ev.title
            is Parse.Event.Idle -> { idleSeen = true; status = "Pensando..." }
            Parse.Event.Other -> Unit
        }
    }

    fun answerPermission(allow: Boolean) {
        val p = permission ?: return
        permission = null
        current?.let { s -> viewModelScope.launch { runCatching { repo.permission(s.id, p.first, allow) } } }
    }

    fun stop() {
        repo.cancelActive()
        current?.let { s -> viewModelScope.launch { repo.interrupt(s.id) } }
        workJob?.cancel()
        busy = false; status = ""
    }

    private fun friendly(e: Throwable): String = when {
        e.message?.contains("Unable to resolve host") == true -> "Sem internet ou endereço errado."
        e.message?.contains("timeout", true) == true -> "O motor demorou demais. Ele pode estar acordando; tente de novo."
        else -> e.message ?: "Algo deu errado."
    }
}
