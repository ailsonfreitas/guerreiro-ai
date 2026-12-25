package br.com.guerreiroai.app

import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Description
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.compose.foundation.verticalScroll
import android.util.Base64
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder

internal val Bg = Color(0xFF020610)
internal val Panel = Color(0xFF0A1428)
internal val Panel2 = Color(0xFF101E3A)
internal val Neon = Color(0xFF3D9BFF)
internal val NeonDim = Color(0xFF1D6FD1)
internal val TextMain = Color(0xFFF2F7FF)
internal val TextMuted = Color(0xFF93A7C4)
internal val Border = Color(0xFF1E3A66)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(2, 6, 16)
        window.navigationBarColor = android.graphics.Color.rgb(2, 6, 16)
        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { GuerreiroApp() }
    }
}

private data class UiMessage(
    val role: String,
    val text: String,
    val imageUri: Uri? = null,
    // Metadados da ação: text guarda só conteúdo apresentável.
    val actionType: String? = null,
    val actionValue: String? = null,
    val actionStatus: String? = null,
    val actionResult: String? = null
)

/** Mensagem guardada -> tela, já migrada/sanitizada pelo SessionStore. */
private fun loadedMessage(m: StoredMessage, imageUri: Uri?): UiMessage =
    UiMessage(m.role, m.text, imageUri, m.actionType, m.actionValue, m.actionStatus, m.actionResult)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GuerreiroApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = androidx.compose.material3.rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)
    var screen by rememberSaveable { mutableStateOf("chat") }
    var input by rememberSaveable { mutableStateOf("") }
    var busy by Agente.busy
    var showBrowser by remember { mutableStateOf(false) }
    var info by remember {
        mutableStateOf(
            listOfNotNull(SessionStore.lastRestoreNotice, AgentStore.lastRestoreNotice)
                .joinToString(" ")
        )
    }
    var apiKeyPresent by remember { mutableStateOf(Providers.key(context) != null) }
    var autoModel by rememberSaveable { mutableStateOf(true) }
    var manualModel by rememberSaveable { mutableStateOf("openrouter/free") }
    val sessions = remember {
        mutableStateListOf<Session>().apply {
            addAll(SessionStore.load(context))
            SessionImages.cleanOrphans(context, this)
        }
    }
    val agents = remember { mutableStateListOf<Agent>().apply { addAll(AgentStore.load(context)) } }
    LaunchedEffect(Unit) {
        val notice = listOfNotNull(SessionStore.lastRestoreNotice, AgentStore.lastRestoreNotice)
            .joinToString(" ")
        if (notice.isNotBlank()) info = notice
    }
    var currentAgentId by remember {
        mutableStateOf(
            AgentStore.currentId(context).takeIf { id -> agents.any { it.id == id } } ?: 0L
        )
    }
    var currentId by remember {
        mutableStateOf(
            sessions.firstOrNull { it.agentId == currentAgentId }?.id ?: System.currentTimeMillis()
        )
    }
    var search by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<Session?>(null) }
    var showNewAgent by remember { mutableStateOf(false) }
    var pendingImage by remember { mutableStateOf<Uri?>(null) }
    var pendingDeleteAgent by remember { mutableStateOf<Agent?>(null) }
    var editingAgent by remember { mutableStateOf<Agent?>(null) }
    var showModelPicker by remember { mutableStateOf(false) }
    var modelLabel by remember { mutableStateOf(Providers.effectiveModel(context)) }
    val currentAgent = agents.firstOrNull { it.id == currentAgentId } ?: AgentStore.principal
    val messages = remember {
        mutableStateListOf<UiMessage>().apply {
            sessions.firstOrNull { it.id == currentId }
                ?.messages?.forEach { add(loadedMessage(it, SessionImages.uriFor(context, it.image))) }
        }
    }

    fun newId(): Long {
        val maxExisting = (sessions.map { it.id } + agents.map { it.id }).maxOrNull() ?: 0L
        return maxOf(System.currentTimeMillis(), maxExisting + 1)
    }

    /** Sanitiza antes de persistir: comando cru nunca é regravado. */
    fun storedOf(m: UiMessage): StoredMessage {
        val image = SessionImages.nameFromPath(m.imageUri?.path)
        if (m.role == "assistant" && Agente.hasControlSyntax(m.text)) {
            val action = Agente.displayAction(m.text)
            val visible = Agente.sanitizeForDisplay(m.text)
            if (action != null && visible.isBlank()) return StoredMessage(
                "action", "", image, action.type, action.value, Agente.STATUS_SUCCESS)
            return StoredMessage(m.role, visible, image)
        }
        return StoredMessage(m.role, m.text, image,
            m.actionType, m.actionValue, m.actionStatus, m.actionResult)
    }

    fun persist() {
        if (messages.isEmpty()) return
        val now = System.currentTimeMillis()
        val title = sessionTitle(messages.firstOrNull { it.role == "user" }?.text)
        var existing = sessions.firstOrNull { it.id == currentId }
        if (existing != null && existing.agentId != currentAgentId) {
            currentId = newId()
            existing = null
        }
        if (existing == null) {
            sessions.add(0, Session(currentId, currentAgentId, title, now,
                messages.map { storedOf(it) }.toMutableList()))
        } else {
            existing.title = title
            existing.updatedAt = now
            existing.messages.clear()
            existing.messages.addAll(messages.map { storedOf(it) })
            sessions.sortByDescending { it.updatedAt }
        }
        SessionStore.save(context, sessions)
        sessions.firstOrNull { it.id == currentId }?.let {
            MemoryVault.saveSession(context, currentAgent.name, it)
        }
    }

    fun newSession() {
        if (busy) { info = "Aguarde a resposta terminar para trocar de sessão."; return }
        persist()
        currentId = newId()
        messages.clear()
        screen = "chat"
        info = "Nova sessão iniciada."
    }

    fun openSession(session: Session) {
        if (busy) { info = "Aguarde a resposta terminar para trocar de sessão."; return }
        persist()
        currentId = session.id
        messages.clear()
        session.messages.forEach { messages.add(loadedMessage(it, SessionImages.uriFor(context, it.image))) }
        screen = "chat"
    }

    fun deleteSession(session: Session) {
        if (busy) { info = "Aguarde a resposta terminar para apagar a sessão."; return }
        val agentName = agents.firstOrNull { it.id == session.agentId }?.name ?: currentAgent.name
        MemoryVault.deleteSessionNote(context, agentName, session)
        SessionImages.delete(context, session.messages.map { it.image })
        sessions.remove(session)
        SessionStore.save(context, sessions)
        if (session.id == currentId) {
            currentId = newId()
            messages.clear()
        }
    }

    fun selectAgent(agent: Agent) {
        if (busy) { info = "Aguarde a resposta terminar para trocar de agente."; return }
        persist()
        currentAgentId = agent.id
        AgentStore.saveCurrentId(context, agent.id)
        val latest = sessions.firstOrNull { it.agentId == agent.id }
        currentId = latest?.id ?: newId()
        messages.clear()
        latest?.messages?.forEach { messages.add(loadedMessage(it, SessionImages.uriFor(context, it.image))) }
        screen = "chat"
    }

    fun sendText(raw: String) {
        val image = pendingImage
        val text = raw.trim().ifBlank { if (image != null) "Descreva esta imagem." else "" }
        if (text.isEmpty() || busy) return
        pendingImage = null
        input = ""
        // Copia a foto para dentro do app: a URI do seletor pode expirar.
        val savedImage = image?.let { uri ->
            SessionImages.copyIn(context, uri)?.let { SessionImages.uriFor(context, it) } ?: uri
        }
        messages.add(UiMessage("user", text, savedImage))
        persist()
        // Motor OpenCode ligado: quem pensa é o servidor; o app é a tela.
        if (OpenCode.enabled(context)) {
            if (!OpenCode.hasPassword(context)) {
                messages.add(UiMessage("assistant",
                    "O motor OpenCode está ligado, mas falta a senha. Abra Configurações > Motor OpenCode e digite a senha do servidor."))
                persist()
                return
            }
            busy = true
            val app = context.applicationContext
            val memory = MemoryVault.memoryText(context)
            val systemPrompt = currentAgent.instruction +
                (if (memory.isNotBlank()) "\n\nMemória permanente do usuário:\n$memory" else "") +
                Profile.name(app).let { if (it.isBlank()) "" else "\nChame o usuário de $it." } +
                "\nResponda em português simples."
            WorkService.start(app)
            Agente.job = Agente.scope.launch {
                try {
                    val (reply, _) = OpenCode.send(app, currentId, text, systemPrompt)
                    reply.tools.forEach { tool ->
                        messages.add(UiMessage("action", "", actionType = tool.type,
                            actionValue = tool.value, actionStatus = tool.status,
                            actionResult = tool.result))
                    }
                    if (reply.text.isNotBlank()) {
                        messages.add(UiMessage("assistant", reply.text))
                        Voice.speak(app, reply.text)
                    } else if (reply.tools.isEmpty()) {
                        messages.add(UiMessage("assistant", "O motor não respondeu nada. Tente de novo."))
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    messages.add(UiMessage("assistant", "Tarefa interrompida."))
                } catch (e: Exception) {
                    messages.add(UiMessage("assistant",
                        "Não consegui concluir: " + (e.message ?: "erro ao falar com o motor")))
                } finally {
                    persist()
                    Agente.status.value = "GUERREIRO está trabalhando..."
                    busy = false
                    WorkService.stop(app)
                }
            }
            return
        }
        val key = Providers.key(context)
        if (key.isNullOrBlank()) {
            messages.add(UiMessage("assistant", "Antes de conversar, abra Configurações e salve a chave do provedor escolhido."))
            persist()
            return
        }
        busy = true
        val provider = Providers.current(context)
        val model = Providers.effectiveModel(context)
        val app = context.applicationContext
        val memory = MemoryVault.memoryText(context)
        val systemPrompt = currentAgent.instruction +
            (if (memory.isNotBlank()) "\n\nMemória permanente do usuário:\n$memory" else "") + Agente.PROMPT +
            Profile.name(app).let { if (it.isBlank()) "" else "\nChame o usuário de $it." }
        WorkService.start(app)
        Agente.job = Agente.scope.launch {
            // Modelos que já falharam nesta tarefa não são tentados de novo a cada etapa.
            val failedAttempts = mutableSetOf<String>()
            // Orçamento global da tarefa: não reinicia na troca de modelo.
            val taskStart = System.currentTimeMillis()
            fun globalRemainingMs(): Long =
                75_000L - (System.currentTimeMillis() - taskStart)
            val refusedActions = mutableSetOf<String>()
            var lastCompactedAtSize = -1

            suspend fun compactIfNeeded(): Boolean {
                val estimated = ContextManager.estimateAll(messages.map { it.text + (it.actionResult ?: "") } + systemPrompt)
                if (estimated < ContextManager.COMPACT_AT) return true
                if (messages.size == lastCompactedAtSize) return estimated <= ContextManager.LIMIT
                // Poucas mensagens gigantes também compactam: mantém só a última.
                val keep = if (messages.size > ContextManager.KEEP_RECENT + 2)
                    ContextManager.KEEP_RECENT else 1
                if (messages.size <= keep) return estimated <= ContextManager.LIMIT
                Agente.status.value = "Compactando contexto..."
                info = "Compactando contexto..."
                return try {
                    val old = messages.dropLast(keep)
                    val transcript = old.joinToString("\n\n") {
                        (if (it.role == "user") "Usuário: " else "Guerreiro: ") +
                            it.text.replace(Regex("(?is)<(thought|thinking|think)>.*?</\\1>"), "").take(6000)
                    }.take(45_000)
                    var summary: String? = null
                    var summaryError: Exception? = null
                    val summaryModels = (listOf(model) + Providers.knownModels(app, provider)
                        .filter { Providers.isFree(it) }).distinct().take(2)
                    for (summaryModel in summaryModels) {
                        try {
                            val candidate = OpenRouterClient.sendMessage(
                                key, summaryModel,
                                listOf(ChatTurn("user", transcript)),
                                ContextManager.SUMMARY_PROMPT, provider.url
                            ).trim()
                            // Resumo vazio, placeholder ou maior que o original não apaga histórico.
                            if (candidate.length >= 40 &&
                                ContextManager.estimate(candidate) < ContextManager.estimate(transcript)
                            ) {
                                summary = candidate
                                break
                            }
                            summaryError = IllegalStateException("resumo inválido do modelo")
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            summaryError = e
                        }
                    }
                    if (summary == null) throw (summaryError ?: IllegalStateException("Falha ao resumir."))
                    val recent = messages.takeLast(keep)
                    messages.clear()
                    messages.add(UiMessage("summary",
                        "Resumo da conversa até aqui (compactação automática):\n" + summary))
                    messages.addAll(recent)
                    lastCompactedAtSize = messages.size
                    persist()
                    info = "Contexto compactado. Continuando de onde paramos."
                    true
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    info = "Não consegui compactar o contexto: " +
                        (e.message ?: "erro") + ". Histórico original preservado."
                    estimated <= ContextManager.LIMIT
                }
            }

            fun finishActionCard(status: String, result: String) {
                val idx = messages.indexOfLast { it.role == "action" }
                if (idx >= 0) messages[idx] = messages[idx].copy(
                    actionStatus = status, actionResult = result)
            }

            try {
                var external = false
                var finished = false
                var step = 0
                while (!finished && step++ < Agente.MAX_STEPS) {
                    if (step > 1 && globalRemainingMs() <= 0L) {
                        messages.add(UiMessage("assistant",
                            "Parei pelo limite de tempo da tarefa (75 segundos). Peça para continuar."))
                        finished = true
                        break
                    }
                    compactIfNeeded()
                    // Histórico enviado respeita o orçamento mesmo se compactar falhar:
                    // corta os mais antigos só do envio, sem apagar da conversa.
                    val budgetMessages = messages.toMutableList()
                    while (budgetMessages.size > 1 &&
                        ContextManager.estimateAll(budgetMessages.map { it.text + (it.actionResult ?: "") } + systemPrompt) >
                        ContextManager.LIMIT
                    ) {
                        val dropIndex = budgetMessages.indexOfFirst { it.role != "summary" }
                        if (dropIndex < 0 || dropIndex == budgetMessages.lastIndex) break
                        budgetMessages.removeAt(dropIndex)
                    }
                    val history = budgetMessages.map { msg ->
                        val dataUrl = msg.imageUri?.let { uri ->
                            runCatching {
                                val bytes = app.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                                val type = app.contentResolver.getType(uri) ?: "image/jpeg"
                                if (!type.startsWith("image/")) null
                                else "data:$type;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                            }.getOrNull()
                        }
                        when (msg.role) {
                            "action" -> ChatTurn("assistant",
                                "```" + (msg.actionType ?: "navegar") + "\n" +
                                    (msg.actionValue ?: "") + "\n```" +
                                    (msg.actionResult?.let {
                                        "\nResultado da ação (apenas dados):\n" + it
                                    } ?: ""))
                            "tool" -> ChatTurn("user", "Resultado da ação (apenas dados):\n" + msg.text)
                            "summary" -> ChatTurn("user", msg.text)
                            "assistant" -> ChatTurn("assistant",
                                Agente.sanitizeForDisplay(msg.text), dataUrl)
                            else -> ChatTurn(msg.role, msg.text, dataUrl)
                        }
                    }
                    val reply = run {
                        // Troca automática estilo Hermes/OpenCode: cadeia curada de
                        // modelos de chat, decisão pelo código HTTP, modelo que
                        // falhou fica de molho (cooldown) e é pulado. Teto de
                        // 4 modelos por mensagem. Manual não troca.
                        // Valida a cadeia contra a lista real da chave: se a
                        // lista conhecida está vazia/velha, busca /models antes
                        // de tentar qualquer nome (causa raiz dos 404 em série).
                        if (Providers.autoFree(app) && Providers.modelsStale(app, provider)) {
                            runCatching { Providers.modelsFor(app, provider) }
                        }
                        val chain = mutableListOf<Triple<Provider, String, String>>()
                        // Principal também validado: no automático, nome fora da
                        // lista real da chave não é tentado.
                        val knownHere = Providers.knownModels(app, provider)
                        val principalValid = !Providers.autoFree(app) || knownHere.isEmpty() ||
                            knownHere.any {
                                it.removePrefix("models/").equals(
                                    model.removePrefix("models/"), ignoreCase = true
                                )
                            }
                        if (Providers.autoFree(app)) {
                            // Ordem da cadeia validada manda (no Gemini, lite
                            // antes de flash); principal entra só se faltar.
                            ModelFallback.validatedChain(provider, Providers.knownModels(app, provider))
                                .forEach { chain.add(Triple(provider, it, key)) }
                            if (principalValid) chain.add(Triple(provider, model, key))
                            Providers.all.filter { it.id != provider.id }.forEach { other ->
                                val otherKey = Providers.keyFor(app, other)
                                if (!otherKey.isNullOrBlank()) {
                                    ModelFallback.validatedChain(other, Providers.knownModels(app, other))
                                        .forEach { chain.add(Triple(other, it, otherKey)) }
                                }
                            }
                        } else if (principalValid) {
                            chain.add(Triple(provider, model, key))
                        }
                        val distinctChain = chain
                            .distinctBy { ModelFallback.modelKey(it.first.id, it.second) }
                        val candidates = if (!Providers.autoFree(app)) {
                            distinctChain.take(1)
                        } else {
                            // Cooldown de 429 impede reuso imediato: modelo de
                            // molho (ou já falhado nesta tarefa) não é tentado
                            // de novo, nem pelo alias com prefixo models/.
                            distinctChain
                                .filter { ModelFallback.modelKey(it.first.id, it.second) !in failedAttempts }
                                .filter { !ModelFallback.inCooldown(app, it.first.id, it.second) }
                                .take(ModelFallback.MAX_MODELS_PER_MESSAGE)
                        }
                        if (candidates.isEmpty()) throw ProviderException(
                            429, ProviderException.Kind.HTTP, null,
                            ModelFallback.accountLimitMessage(provider.name))
                        Agente.status.value = "Pensando..."
                        val stepStart = System.currentTimeMillis()
                        var result: ModelReply? = null
                        var lastError: Exception? = null
                        var answeredBy: Triple<Provider, String, String>? = null
                        for (candidate in candidates) {
                            val (attemptProvider, attemptModel, attemptKey) = candidate
                            var retriedSame = false
                            while (true) {
                                try {
                                    if (candidate != candidates.first()) {
                                        Agente.status.value =
                                            "Trocando para ${attemptProvider.name} • $attemptModel..."
                                        info = "Trocando para ${attemptProvider.name} • $attemptModel..."
                                    }
                                    // Orçamento da etapa: as tentativas dividem 90s,
                                    // nenhuma espera o timeout inteiro em série.
                                    val attemptMs = minOf(
                                        ModelFallback.attemptTimeoutMs(
                                            System.currentTimeMillis() - stepStart),
                                        globalRemainingMs())
                                    if (attemptMs <= 0L) throw (lastError
                                        ?: ProviderException(null, ProviderException.Kind.TIMEOUT, null,
                                            "Tempo esgotado tentando os modelos."))
                                    result = OpenRouterClient.sendWithTools(
                                        attemptKey, attemptModel, history, systemPrompt,
                                        attemptProvider.url, timeoutMs = attemptMs
                                    )
                                    answeredBy = candidate
                                    ModelFallback.clearCooldown(app, attemptProvider.id, attemptModel)
                                    break
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: ProviderException) {
                                    lastError = e
                                    when (ModelFallback.decide(e, retriedSame)) {
                                        FallbackAction.RETRY_SAME -> retriedSame = true
                                        FallbackAction.SWITCH -> {
                                            ModelFallback.markCooldown(app, attemptProvider.id, attemptModel, e)
                                            failedAttempts.add(ModelFallback.modelKey(attemptProvider.id, attemptModel))
                                            break
                                        }
                                        FallbackAction.STOP -> throw e
                                    }
                                }
                            }
                            if (result != null) break
                        }
                        if (answeredBy != null && answeredBy != candidates.first()) {
                            info = "Respondido por ${answeredBy.first.name} • ${answeredBy.second}"
                        }
                        result ?: throw (lastError ?: IllegalStateException("O provedor retornou erro."))
                    }
                    // Texto e ferramenta separados: a ação NUNCA é salva como
                    // bolha normal; vira card recolhido antes de executar.
                    val action = reply.action ?: Agente.parse(reply.text)
                    val visibleReply = Agente.visibleText(reply.text)
                    if (action == null) {
                        messages.add(UiMessage("assistant", reply.text))
                        finished = true
                        Voice.speak(app, reply.text)
                    } else if ((action.type + ":" + action.value) in refusedActions) {
                        messages.add(UiMessage("action", "", actionType = action.type, actionValue = action.value, actionStatus = Agente.STATUS_DENIED))
                        messages.add(UiMessage("assistant",
                            "Você recusou essa ação e o modelo pediu de novo. Parei aqui para não insistir."))
                        finished = true
                    } else if (action.type == "lembrar") {
                        if (visibleReply.isNotBlank())
                            messages.add(UiMessage("assistant", visibleReply))
                        messages.add(UiMessage("action", "", actionType = action.type, actionValue = action.value, actionStatus = Agente.STATUS_RUNNING))
                        persist()
                        // Memória permanente só com aprovação do usuário, mesmo se o
                        // fato veio de página/terminal: ele vê o fato antes de salvar.
                        val verdict = Agente.execute(app, action)
                        if (verdict == "lembrar-aprovado") {
                            val saved = MemoryVault.remember(app, action.value)
                            finishActionCard(
                                if (saved) Agente.STATUS_SUCCESS else Agente.STATUS_ERROR,
                                if (saved) "Memória salva: ${action.value}"
                                else "Não salvei: escolha a pasta de memória em Configurações e tente de novo.")
                        } else {
                            refusedActions.add(action.type + ":" + action.value)
                            finishActionCard(Agente.STATUS_DENIED, verdict)
                        }
                    } else {
                        external = true
                        if (visibleReply.isNotBlank())
                            messages.add(UiMessage("assistant", visibleReply))
                        // Card recolhido nasce ANTES de executar.
                        messages.add(UiMessage("action", "", actionType = action.type, actionValue = action.value, actionStatus = Agente.STATUS_RUNNING))
                        persist()
                        Agente.status.value = Agente.actionLabel(action.type, running = true) + "..." 
                        val result = Agente.execute(app, action)
                        val denied = result.contains("recusou", ignoreCase = true)
                        if (denied) refusedActions.add(action.type + ":" + action.value)
                        finishActionCard(
                            when {
                                denied -> Agente.STATUS_DENIED
                                result.startsWith("Falha") || result.startsWith("Comando BLOQUEADO") ||
                                    result.startsWith("Só abro") || result.startsWith("Não abro") ||
                                    result.startsWith("Endereço inválido") ||
                                    result.contains("demorou demais") -> Agente.STATUS_ERROR
                                else -> Agente.STATUS_SUCCESS
                            }, result)
                    }
                    persist()
                }
                if (!finished) messages.add(UiMessage("assistant", "Parei após ${Agente.MAX_STEPS} etapas. Peça para continuar."))
            } catch (e: kotlinx.coroutines.CancellationException) {
                messages.add(UiMessage("assistant", "Tarefa interrompida."))
            } catch (e: Exception) {
                val finalText = if (e is ProviderException && e.httpCode == 429)
                    ModelFallback.accountLimitMessage(provider.name)
                else "Não consegui concluir: ${e.message ?: "erro de conexão"}"
                messages.add(UiMessage("assistant", finalText))
            } finally {
                persist()
                Agente.status.value = "GUERREIRO está trabalhando..."
                busy = false
                WorkService.stop(app)
            }
        }
    }

    BackHandler {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            screen != "chat" -> screen = "chat"
            else -> (context as? android.app.Activity)?.moveTaskToBack(true)
        }
    }
    LaunchedEffect(screen) {
        modelLabel = Providers.effectiveModel(context)
        apiKeyPresent = Providers.key(context) != null
    }
    LaunchedEffect(info) {
        if (info.isNotBlank()) {
            kotlinx.coroutines.delay(7000)
            info = ""
        }
    }

    MaterialTheme {
        pendingDelete?.let { session ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Apagar esta sessão?") },
                text = { Text("\"${session.title}\" será apagada deste aparelho e não poderá ser recuperada.") },
                confirmButton = {
                    TextButton(onClick = { deleteSession(session); pendingDelete = null }) {
                        Text("Apagar", color = Color(0xFFFF6B6B))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
                },
                containerColor = Panel,
                titleContentColor = TextMain,
                textContentColor = TextMuted
            )
        }
        if (showNewAgent) {
            var agentName by remember { mutableStateOf("") }
            var agentInstruction by remember { mutableStateOf("") }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showNewAgent = false },
                title = { Text("Novo agente") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BasicTextField(
                            value = agentName,
                            onValueChange = { agentName = it },
                            modifier = Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(10.dp))
                                .border(1.dp, Border, RoundedCornerShape(10.dp)).padding(12.dp),
                            textStyle = TextStyle(color = TextMain, fontSize = 14.sp),
                            singleLine = true,
                            decorationBox = { inner ->
                                Box {
                                    if (agentName.isEmpty()) Text("Nome do agente", color = TextMuted, fontSize = 14.sp)
                                    inner()
                                }
                            }
                        )
                        BasicTextField(
                            value = agentInstruction,
                            onValueChange = { agentInstruction = it },
                            modifier = Modifier.fillMaxWidth().height(110.dp).background(Panel2, RoundedCornerShape(10.dp))
                                .border(1.dp, Border, RoundedCornerShape(10.dp)).padding(12.dp),
                            textStyle = TextStyle(color = TextMain, fontSize = 14.sp, lineHeight = 20.sp),
                            decorationBox = { inner ->
                                Box {
                                    if (agentInstruction.isEmpty()) {
                                        Text("Como ele deve se comportar? Ex.: você é um especialista em vendas...", color = TextMuted, fontSize = 14.sp)
                                    }
                                    inner()
                                }
                            }
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val agent = Agent(
                                newId(),
                                agentName.trim().ifBlank { "Novo agente" },
                                agentInstruction.trim().ifBlank { AgentStore.principal.instruction }
                            )
                            agents.add(agent)
                            AgentStore.save(context, agents)
                            showNewAgent = false
                            selectAgent(agent)
                        }
                    ) { Text("Criar", color = Neon, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showNewAgent = false }) { Text("Cancelar") }
                },
                containerColor = Panel,
                titleContentColor = TextMain,
                textContentColor = TextMuted
            )
        }

        editingAgent?.let { agent ->
            var editName by remember(agent.id) { mutableStateOf(agent.name) }
            var editInstruction by remember(agent.id) { mutableStateOf(agent.instruction) }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { editingAgent = null },
                title = { Text("Editar agente") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BasicTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            modifier = Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(10.dp))
                                .border(1.dp, Border, RoundedCornerShape(10.dp)).padding(12.dp),
                            textStyle = TextStyle(color = TextMain, fontSize = 14.sp),
                            singleLine = true,
                            decorationBox = { inner ->
                                Box {
                                    if (editName.isEmpty()) Text("Nome do agente", color = TextMuted, fontSize = 14.sp)
                                    inner()
                                }
                            }
                        )
                        BasicTextField(
                            value = editInstruction,
                            onValueChange = { editInstruction = it },
                            modifier = Modifier.fillMaxWidth().height(110.dp).background(Panel2, RoundedCornerShape(10.dp))
                                .border(1.dp, Border, RoundedCornerShape(10.dp)).padding(12.dp),
                            textStyle = TextStyle(color = TextMain, fontSize = 14.sp, lineHeight = 20.sp),
                            decorationBox = { inner ->
                                Box {
                                    if (editInstruction.isEmpty()) {
                                        Text("Como ele deve se comportar?", color = TextMuted, fontSize = 14.sp)
                                    }
                                    inner()
                                }
                            }
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val updated = agent.copy(
                                name = editName.trim().ifBlank { agent.name },
                                instruction = editInstruction.trim().ifBlank { agent.instruction }
                            )
                            val index = agents.indexOfFirst { it.id == agent.id }
                            if (index >= 0) agents[index] = updated
                            AgentStore.save(context, agents)
                            editingAgent = null
                            info = "Agente atualizado."
                        }
                    ) { Text("Salvar", color = Neon, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { editingAgent = null }) { Text("Cancelar") }
                },
                containerColor = Panel,
                titleContentColor = TextMain,
                textContentColor = TextMuted
            )
        }
        Agente.approval.value?.let { request ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = {},
                title = { Text(when (request.action.type) {
                    "terminal" -> "Executar no Termux?"
                    "lembrar" -> "Salvar na memória permanente?"
                    else -> "Abrir esta página?"
                }) },
                text = { Text(request.action.value, fontSize = 13.sp,
                    modifier = Modifier.heightIn(max = 300.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) },
                confirmButton = { TextButton({ request.answer.complete(true) }) { Text("Permitir", color = Neon) } },
                dismissButton = {
                    Row {
                        TextButton({
                            request.answer.complete(false)
                            Agente.job?.cancel()
                        }) { Text("Parar tarefa", color = Color(0xFFFF6B6B)) }
                        TextButton({ request.answer.complete(false) }) { Text("Recusar") }
                    }
                },
                containerColor = Panel, titleContentColor = TextMain, textContentColor = TextMuted
            )
        }
        if (showBrowser) BrowserDialog({ showBrowser = false }) { url ->
            showBrowser = false
            sendText("Leia e resuma esta página: $url")
        }
        pendingDeleteAgent?.let { agent ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingDeleteAgent = null },
                title = { Text("Excluir agente?") },
                text = { Text("\"${agent.name}\" e as sessões dele serão apagados deste aparelho.") },
                confirmButton = {
                    TextButton(onClick = {
                        pendingDeleteAgent = null
                        if (busy) { info = "Aguarde a resposta terminar para excluir o agente." }
                        else {
                            sessions.filter { it.agentId == agent.id }.forEach {
                                MemoryVault.deleteSessionNote(context, agent.name, it)
                                SessionImages.delete(context, it.messages.map { m -> m.image })
                            }
                            agents.remove(agent)
                            AgentStore.save(context, agents)
                            sessions.removeAll { it.agentId == agent.id }
                            SessionStore.save(context, sessions)
                            if (currentAgentId == agent.id) {
                                // Sem persist(): as mensagens atuais eram do agente excluído.
                                messages.clear()
                                currentAgentId = 0L
                                AgentStore.saveCurrentId(context, 0L)
                                val latest = sessions.firstOrNull { it.agentId == 0L }
                                currentId = latest?.id ?: newId()
                                latest?.messages?.forEach { messages.add(loadedMessage(it, SessionImages.uriFor(context, it.image))) }
                                screen = "chat"
                            }
                        }
                    }) { Text("Excluir", color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteAgent = null }) { Text("Cancelar") }
                },
                containerColor = Panel, titleContentColor = TextMain, textContentColor = TextMuted
            )
        }
        if (showModelPicker) {
            var models by remember { mutableStateOf(emptyList<String>()) }
            var loading by remember { mutableStateOf(true) }
            var pickerStatus by remember { mutableStateOf("") }
            LaunchedEffect(Unit) {
                try {
                    models = Providers.models(context)
                } catch (e: Exception) {
                    pickerStatus = "Não consegui listar os modelos. Confira a chave do provedor."
                }
                loading = false
            }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showModelPicker = false },
                title = { Text("Modelo — " + Providers.current(context).name) },
                text = {
                    Column(Modifier.heightIn(max = 420.dp)) {
                        TextButton(onClick = {
                            Providers.setAutoFree(context, true)
                            modelLabel = Providers.effectiveModel(context)
                            showModelPicker = false
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                (if (Providers.autoFree(context)) "● " else "○ ") + "Automático (só grátis)",
                                color = Neon, fontWeight = FontWeight.Bold
                            )
                        }
                        if (loading) Text("Buscando modelos...", color = TextMuted, fontSize = 13.sp)
                        if (pickerStatus.isNotBlank()) Text(pickerStatus, color = TextMuted, fontSize = 13.sp)
                        LazyColumn {
                            val sorted = models.sortedByDescending { Providers.isFree(it) }
                            items(sorted.take(60)) { id ->
                                TextButton(onClick = {
                                    Providers.setAutoFree(context, false)
                                    Providers.setModel(context, id)
                                    modelLabel = id
                                    showModelPicker = false
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        (if (!Providers.autoFree(context) && id == modelLabel) "● " else "○ ") + id +
                                            if (Providers.isFree(id)) "  (grátis)" else "",
                                        color = if (Providers.isFree(id)) Neon else TextMain,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showModelPicker = false }) { Text("Fechar") }
                },
                containerColor = Panel, titleContentColor = TextMain, textContentColor = TextMuted
            )
        }
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                Column(
                    Modifier.fillMaxHeight().fillMaxWidth(0.82f).widthIn(max = 340.dp)
                        .background(Panel).statusBarsPadding().navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Guerreiro", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton({ screen = "perfil"; scope.launch { drawerState.close() } }, Modifier.size(48.dp).background(Panel2, CircleShape)) {
                            Icon(Icons.Default.Person, "Perfil", tint = Neon)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("AGENTES", color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Column(
                        Modifier.heightIn(max = 230.dp)
                            .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                    agents.forEach { agent ->
                        Row(
                            Modifier.fillMaxWidth()
                                .background(if (agent.id == currentAgentId) Panel2 else Color.Transparent, RoundedCornerShape(12.dp))
                                .clickable { selectAgent(agent); scope.launch { drawerState.close() } }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WarriorAvatar(30)
                            Spacer(Modifier.width(12.dp))
                            Text(agent.name, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                            IconButton(onClick = { editingAgent = agent }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "Editar agente", tint = TextMuted, modifier = Modifier.size(18.dp))
                            }
                            if (agent.id != 0L) {
                                IconButton(onClick = { pendingDeleteAgent = agent }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Excluir agente", tint = TextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { showNewAgent = true }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Neon, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Novo agente", color = Neon, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                    Divider(color = Border)
                    Text("SESSÕES", color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    val visible = sessions.filter {
                        it.agentId == currentAgentId &&
                            (search.isBlank() || it.title.contains(search, ignoreCase = true))
                    }
                    if (visible.isEmpty()) {
                        Text(
                            if (sessions.none { it.agentId == currentAgentId })
                                "Nenhuma sessão ainda. Comece uma conversa e ela aparece aqui."
                            else "Nenhuma sessão encontrada para essa busca.",
                            color = TextMuted, fontSize = 13.sp, lineHeight = 19.sp
                        )
                    }
                    LazyColumn(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(visible, key = { it.id }) { session ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(if (session.id == currentId) Panel2 else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable { openSession(session); scope.launch { drawerState.close() } }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(session.title, color = TextMain, fontSize = 15.sp, maxLines = 1)
                                    Text(formatSessionDate(session.updatedAt), color = TextMuted, fontSize = 12.sp)
                                }
                                IconButton(onClick = { pendingDelete = session }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Apagar sessão", tint = TextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = { screen = "settings"; scope.launch { drawerState.close() } },
                            modifier = Modifier.size(46.dp).background(Panel2, CircleShape)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = TextMain)
                        }
                        Row(
                            Modifier.weight(1f).height(46.dp).background(Panel2, RoundedCornerShape(23.dp))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            BasicTextField(
                                value = search,
                                onValueChange = { search = it },
                                modifier = Modifier.weight(1f),
                                textStyle = TextStyle(color = TextMain, fontSize = 14.sp),
                                singleLine = true,
                                decorationBox = { inner ->
                                    Box {
                                        if (search.isEmpty()) Text("Pesquisar", color = TextMuted, fontSize = 14.sp)
                                        inner()
                                    }
                                }
                            )
                        }
                        IconButton(
                            onClick = { newSession(); scope.launch { drawerState.close() } },
                            modifier = Modifier.size(46.dp).background(Panel2, CircleShape)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Nova conversa", tint = TextMain)
                        }
                    }
                }
            },
            gesturesEnabled = true
        ) {
            Scaffold(
                containerColor = Bg,
                
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text("GUERREIRO AI", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(6.dp).background(Neon, CircleShape))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        if (apiKeyPresent) Providers.current(context).name + " • " +
                                            (if (Providers.autoFree(context)) "Automático (grátis)" else modelLabel) + "  ▾"
                                        else "Configure sua chave para conectar",
                                        color = TextMuted, fontSize = 10.sp,
                                        modifier = Modifier.clickable { showModelPicker = true }
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Abrir menu", tint = Neon)
                            }
                        },
                        actions = {
                            val memoryTokens = remember(screen) {
                                ContextManager.estimate(MemoryVault.memoryText(context))
                            }
                            val contextTokens = ContextManager.estimateAll(
                                messages.map { it.text + (it.actionResult ?: "") } + currentAgent.instruction + Agente.PROMPT
                            ) + memoryTokens + messages.count { it.imageUri != null } * 1000
                            var showContext by remember { mutableStateOf(false) }
                            val dotColor = when (ContextManager.level(contextTokens)) {
                                2 -> Color(0xFFFF6B6B)
                                1 -> Color(0xFFFFC878)
                                else -> Neon
                            }
                            TextButton(onClick = { showContext = true }) {
                                Box(Modifier.size(9.dp).background(dotColor, CircleShape))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    ContextManager.percent(contextTokens).toString() + "%",
                                    color = TextMuted, fontSize = 11.sp
                                )
                            }
                            if (showContext) {
                                androidx.compose.material3.AlertDialog(
                                    onDismissRequest = { showContext = false },
                                    title = { Text("Contexto") },
                                    text = {
                                        Text(
                                            "Contexto " + ContextManager.percent(contextTokens) + "% — " +
                                                "%,d".format(contextTokens).replace(',', '.') + " / 20.000 tokens (estimado). " +
                                                "Ao chegar perto do limite, o Guerreiro resume a conversa sozinho e continua de onde parou."
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = { showContext = false }) { Text("Fechar") }
                                    },
                                    containerColor = Panel, titleContentColor = TextMain, textContentColor = TextMuted
                                )
                            }
                            IconButton(onClick = { screen = "settings" }) {
                                Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = TextMuted)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg)
                    )
                },
                bottomBar = {
                    Column {
                        if (screen == "chat") {
                            ChatComposer(
                                onBrowser = { showBrowser = true },
                                value = input,
                                onValueChange = { input = it },
                                enabled = !busy,
                                pendingImage = pendingImage,
                                onImagePicked = { pendingImage = it },
                                onRemoveImage = { pendingImage = null },
                                onSend = { sendText(it) },
                                busy = busy,
                                onStop = { Agente.job?.cancel() }
                            )
                        }
                        BottomNav(screen) { screen = it }
                    }
                }
            ) { padding ->
                when (screen) {
                    "perfil" -> ProfileScreen(Modifier.padding(padding), sessions.size, agents.size) { screen = "settings" }
                    "settings" -> SettingsScreen(
                        modifier = Modifier.padding(padding),
                        onKeyStateChanged = { apiKeyPresent = Providers.key(context) != null },
                        autoModel = autoModel,
                        onAutoModelChange = { autoModel = it },
                        manualModel = manualModel,
                        onManualModelChange = { manualModel = it },
                        onOpenTerminal = { screen = "terminal" }
                    )
                    "terminal" -> TerminalPlaceholder(Modifier.padding(padding), onBack = { screen = "settings" })
                    "tarefas" -> SoonScreen(Modifier.padding(padding), "Tarefas", "Aqui vão ficar suas tarefas e o andamento delas, como na referência. Chega na próxima etapa.")
                    "projetos" -> SoonScreen(Modifier.padding(padding), "Projetos", "Aqui vão ficar seus projetos organizados. Chega numa próxima etapa.")
                    else -> ChatScreen(
                        modifier = Modifier.padding(padding),
                        messages = messages,
                        busy = busy,
                        info = info,
                        onInfoDismiss = { info = "" },
                        onOpenSettings = { screen = "settings" },
                        onSuggestion = { input = if (input.isBlank()) it else input.trimEnd() + " " + it }
                    )
                }
            }
        }
    }
}

@Composable
private fun WarriorAvatar(size: Int) {
    Image(
        painter = painterResource(R.drawable.warrior_avatar),
        contentDescription = "GUERREIRO AI",
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size.dp).clip(CircleShape).border(1.dp, Border, CircleShape)
    )
}

@Composable
private fun WarriorWorkingAnimation(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val imageLoader = remember {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }
    AsyncImage(
        model = R.drawable.warrior_working,
        imageLoader = imageLoader,
        contentDescription = "Animação do Guerreiro trabalhando",
        contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@Composable
private fun ChatScreen(
    modifier: Modifier,
    messages: List<UiMessage>,
    busy: Boolean,
    info: String,
    onInfoDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onSuggestion: (String) -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, busy) {
        val lastIndex = messages.lastIndex + if (busy) 1 else 0
        val visibleLast = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (lastIndex >= 0 && visibleLast >= lastIndex - 2) {
            listState.animateScrollToItem(lastIndex)
        }
    }
    Column(modifier.fillMaxSize().background(Bg)) {
        AnimatedVisibility(visible = info.isNotBlank(), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                    .background(Panel2, RoundedCornerShape(10.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(info, color = TextMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onInfoDismiss, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = TextMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (messages.isEmpty()) {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painter = painterResource(R.drawable.hero_portrait),
                            contentDescription = "GUERREIRO AI",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(230.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("O que você quer", color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Row {
                            Text("que eu ", color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            Text("faça?", color = Neon, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Seu agente para pesquisar, criar e executar tarefas.",
                            color = TextMuted, fontSize = 14.sp, lineHeight = 20.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedButton(onClick = onOpenSettings, border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = Neon)
                            Spacer(Modifier.width(7.dp))
                            Text("Configurar conexão", color = Neon)
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Text("Sugestões para você", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SuggestionCard(Modifier.weight(1f), Icons.Default.Description, "Pesquisar e resumir", "Encontre informações e crie um resumo") {
                            onSuggestion("Pesquise e resuma para mim: ")
                        }
                        SuggestionCard(Modifier.weight(1f), Icons.Default.Flight, "Planejar viagem", "Monte um roteiro completo pra você") {
                            onSuggestion("Planeje uma viagem para mim: ")
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SuggestionCard(Modifier.weight(1f), Icons.Default.BarChart, "Analisar dados", "Transforme números em insights") {
                            onSuggestion("Analise estes dados para mim: ")
                        }
                        SuggestionCard(Modifier.weight(1f), Icons.Default.AutoAwesome, "Criar conteúdo", "Posts, textos, e-mails e mais") {
                            onSuggestion("Crie um conteúdo para mim: ")
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                reverseLayout = false,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(messages) { message ->
                    MessageBubble(message)
                }
                if (busy) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WarriorWorkingAnimation(
                                modifier = Modifier.size(36.dp).clip(CircleShape)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.size(7.dp).background(Neon, CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(Agente.status.value, color = Neon, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Markdown básico sem biblioteca: **negrito**, `código`, # títulos e listas. */
private fun renderMarkdown(text: String): androidx.compose.ui.text.AnnotatedString {
    val builder = androidx.compose.ui.text.AnnotatedString.Builder()
    text.lines().forEachIndexed { index, rawLine ->
        if (index > 0) builder.append("\n")
        var line = rawLine
        val heading = Regex("^#{1,6}\\s+").find(line)
        val bullet = Regex("^\\s*[-*]\\s+").find(line)
        when {
            heading != null -> line = line.removeRange(heading.range)
            bullet != null -> { builder.append("•  "); line = line.removeRange(bullet.range) }
        }
        var i = 0
        while (i < line.length) {
            when {
                line.startsWith("**", i) -> {
                    val close = line.indexOf("**", i + 2)
                    if (close > i + 2) {
                        builder.pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                        builder.append(line.substring(i + 2, close))
                        builder.pop()
                        i = close + 2
                    } else { builder.append(line[i].toString()); i++ }
                }
                line[i] == '`' && !line.startsWith("```", i) -> {
                    val close = line.indexOf('`', i + 1)
                    if (close > i + 1) {
                        builder.pushStyle(androidx.compose.ui.text.SpanStyle(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, color = Neon))
                        builder.append(line.substring(i + 1, close))
                        builder.pop()
                        i = close + 1
                    } else { builder.append(line[i].toString()); i++ }
                }
                else -> { builder.append(line[i].toString()); i++ }
            }
        }
        if (heading != null) {
            builder.addStyle(
                androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp),
                builder.length - line.replace("**", "").length, builder.length
            )
        }
    }
    return builder.toAnnotatedString()
}

@Composable
private fun MessageBubble(message: UiMessage) {
    val user = message.role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start) {
        if (!user) {
            WarriorAvatar(28)
            Spacer(Modifier.width(8.dp))
        }
        Column(
            Modifier.widthIn(max = 300.dp)
                .background(if (user) Color(0xFF0E2A52) else Panel, RoundedCornerShape(16.dp))
                .border(1.dp, if (user) Color(0xFF1D5FA8) else Border, RoundedCornerShape(16.dp))
                .padding(13.dp)
        ) {
            Text(
                when (message.role) {
                    "user" -> "Você"
                    "summary" -> "CONTEXTO COMPACTADO"
                    "tool" -> "RESULTADO"
                    "action" -> "AÇÃO"
                    else -> "GUERREIRO"
                },
                color = if (user) Neon else TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(5.dp))
            message.imageUri?.let { uri ->
                coil.compose.AsyncImage(
                    model = uri,
                    contentDescription = "Imagem enviada",
                    modifier = Modifier.widthIn(max = 240.dp).heightIn(max = 240.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                Spacer(Modifier.height(6.dp))
            }
            // Pensamento recolhido (qualquer caixa/variação de tag).
            val thoughtMatch = Regex("(?is)<(thought|thinking|think)>(.*?)</\\1>").find(message.text)
            var display = message.text
            if (thoughtMatch != null) {
                var showThought by remember(message.text) { mutableStateOf(false) }
                TextButton(onClick = { showThought = !showThought }) {
                    Text("Pensamento " + if (showThought) "▲" else "▼",
                        color = TextMuted, fontSize = 12.sp)
                }
                if (showThought) {
                    Text(thoughtMatch.groupValues[2].trim(),
                        color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(8.dp))
                }
                display = display.replace(thoughtMatch.value, "")
            }
            // Ação recolhida com nome e símbolo — tipada (role action) ou
            // legado no histórico. O comando cru nunca aparece; expandir
            // mostra só o valor (URL/comando/fato).
            val shownAction = when (message.role) {
                "action" -> Action(message.actionType ?: "navegar", message.actionValue ?: "")
                "assistant" -> Agente.displayAction(display)
                else -> null
            }
            if (shownAction != null) {
                var showAction by remember(message.text) { mutableStateOf(false) }
                TextButton(onClick = { showAction = !showAction }) {
                    Text(Agente.actionLabel(shownAction.type,
                        running = message.actionStatus == Agente.STATUS_RUNNING) + " " +
                        if (showAction) "▲" else "▼", color = TextMuted, fontSize = 12.sp)
                }
                if (showAction) {
                    Text(shownAction.value, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                    message.actionResult?.let { result ->
                        Spacer(Modifier.height(6.dp))
                        Text(result, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
                display = if (message.role == "action") "" else Agente.visibleText(display)
            }
            val visible = display.trim()
            if (visible.isNotBlank()) {
                // Resultado de ferramenta e resumo longos nascem recolhidos.
                if (message.role == "tool") {
                    var expanded by remember(message.text) { mutableStateOf(false) }
                    TextButton(onClick = { expanded = !expanded }) {
                        Text("Resultado " + if (expanded) "▲" else "▼",
                            color = TextMuted, fontSize = 12.sp)
                    }
                    if (expanded) {
                        Text(renderMarkdown(visible),
                            color = TextMain, fontSize = 14.sp, lineHeight = 21.sp)
                    }
                } else if (message.role == "summary" && visible.length > 280) {
                    var expanded by remember(message.text) { mutableStateOf(false) }
                    Text(
                        renderMarkdown(if (expanded) visible else visible.take(280) + "…"),
                        color = TextMain, fontSize = 14.sp, lineHeight = 21.sp
                    )
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "Mostrar menos ▲" else "Mostrar tudo ▼",
                            color = Neon, fontSize = 12.sp)
                    }
                } else {
                    Text(renderMarkdown(visible), color = TextMain, fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}

@Composable
private fun ChatComposer(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    pendingImage: Uri?,
    onImagePicked: (Uri) -> Unit,
    onRemoveImage: () -> Unit,
    onSend: (String) -> Unit,
    onBrowser: () -> Unit,
    busy: Boolean = false,
    onStop: () -> Unit = {}
) {
    var showAttachMenu by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) onImagePicked(uri) }
    Column(
        Modifier.fillMaxWidth().background(Bg)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (pendingImage != null) {
            Row(
                Modifier.padding(start = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                coil.compose.AsyncImage(
                    model = pendingImage,
                    contentDescription = "Imagem anexada",
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                Spacer(Modifier.width(8.dp))
                Text("Imagem pronta pra enviar", color = TextMuted, fontSize = 12.sp)
                IconButton(onClick = onRemoveImage, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Remover imagem", tint = TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (showAttachMenu) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AttachOption(Icons.Default.PhotoLibrary, "Foto") {
                    showAttachMenu = false; photoPicker.launch("image/*")
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp))
                .border(1.dp, Border, RoundedCornerShape(22.dp)).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showAttachMenu = !showAttachMenu }, enabled = enabled, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Anexar", tint = TextMuted, modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = onBrowser, enabled = enabled, modifier = Modifier.size(36.dp)) {
                Text("🌐")
            }
            IconButton(onClick = { Voice.enabled.value = !Voice.enabled.value; Voice.stop() }, modifier = Modifier.size(36.dp)) {
                Text(if (Voice.enabled.value) "🔊" else "🔇")
            }
            MicButton(enabled) { spoken ->
                val combined = if (value.isBlank()) spoken else "$value $spoken"
                if (Voice.enabled.value && spoken.isNotBlank()) onSend(combined)
                else onValueChange(combined)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).heightIn(max = 120.dp).padding(vertical = 8.dp),
                enabled = enabled,
                textStyle = TextStyle(color = TextMain, fontSize = 14.sp, lineHeight = 20.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) Text("Descreva sua tarefa...", color = TextMuted, fontSize = 14.sp)
                        inner()
                    }
                }
            )
            val canSend = enabled && (value.isNotBlank() || pendingImage != null)
            if (busy) {
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.size(42.dp).background(Neon, CircleShape)
                ) {
                    Box(Modifier.size(14.dp).background(Bg, RoundedCornerShape(3.dp)))
                }
            } else {
                IconButton(
                    onClick = { onSend(value) },
                    enabled = canSend,
                    modifier = Modifier.size(42.dp).background(if (canSend) Neon else Color(0xFF1A2C47), CircleShape)
                ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "Enviar", tint = if (canSend) Bg else TextMuted)
                }
            }
        }
        Text("As respostas dependem do modelo conectado.", color = TextMuted, fontSize = 10.sp, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
    }
}

@Composable
private fun AttachOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        Modifier.background(Panel, RoundedCornerShape(14.dp))
            .border(1.dp, Border, RoundedCornerShape(14.dp))
            .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Neon, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SuggestionCard(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Column(
        modifier.background(Panel, RoundedCornerShape(16.dp))
            .border(1.dp, Border, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(38.dp).background(Panel2, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Neon, modifier = Modifier.size(20.dp))
        }
        Text(title, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun BottomNav(screen: String, onSelect: (String) -> Unit) {
    val items = listOf(
        Triple("chat", "Início", Icons.Default.Home),
        Triple("tarefas", "Tarefas", Icons.Default.CheckCircleOutline),
        Triple("projetos", "Projetos", Icons.Default.Folder)
    )
    NavigationBar(containerColor = Panel) {
        items.forEach { (route, label, icon) ->
            NavigationBarItem(
                selected = screen == route || (route == "chat" && screen in listOf("settings", "perfil", "terminal")),
                onClick = { onSelect(route) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label, fontSize = 11.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Neon,
                    selectedTextColor = Neon,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted,
                    indicatorColor = Panel2
                )
            )
        }
    }
}

@Composable
private fun SoonScreen(modifier: Modifier, title: String, text: String) {
    Column(
        modifier.fillMaxSize().background(Bg).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WarriorAvatar(72)
        Spacer(Modifier.height(16.dp))
        Text(title, color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(text, color = TextMuted, fontSize = 14.sp, lineHeight = 21.sp)
    }
}

private fun formatSessionDate(time: Long): String {
    val now = java.util.Calendar.getInstance()
    val date = java.util.Calendar.getInstance().apply { timeInMillis = time }
    val sameDay = now.get(java.util.Calendar.YEAR) == date.get(java.util.Calendar.YEAR) &&
        now.get(java.util.Calendar.DAY_OF_YEAR) == date.get(java.util.Calendar.DAY_OF_YEAR)
    val yesterday = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }
    val isYesterday = yesterday.get(java.util.Calendar.YEAR) == date.get(java.util.Calendar.YEAR) &&
        yesterday.get(java.util.Calendar.DAY_OF_YEAR) == date.get(java.util.Calendar.DAY_OF_YEAR)
    val hour = java.text.SimpleDateFormat("HH:mm", java.util.Locale("pt", "BR")).format(java.util.Date(time))
    return when {
        sameDay -> "Hoje • $hour"
        isYesterday -> "Ontem • $hour"
        else -> java.text.SimpleDateFormat("dd 'de' MMM • HH:mm", java.util.Locale("pt", "BR")).format(java.util.Date(time))
    }
}

internal fun sessionTitle(firstUserText: String?): String =
    firstUserText?.replace("\n", " ")?.trim()?.take(42)?.ifBlank { "Sessão" } ?: "Sessão"
