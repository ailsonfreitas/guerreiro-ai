package br.com.guerreiroai.app

import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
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

private val Bg = Color(0xFF020610)
private val Panel = Color(0xFF0A1428)
private val Panel2 = Color(0xFF101E3A)
private val Neon = Color(0xFF3D9BFF)
private val NeonDim = Color(0xFF1D6FD1)
private val TextMain = Color(0xFFF2F7FF)
private val TextMuted = Color(0xFF93A7C4)
private val Border = Color(0xFF1E3A66)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(2, 6, 16)
        window.navigationBarColor = android.graphics.Color.rgb(2, 6, 16)
        setContent { GuerreiroApp() }
    }
}

private data class UiMessage(val role: String, val text: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GuerreiroApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = androidx.compose.material3.rememberDrawerState(androidx.compose.material3.DrawerValue.Closed)
    var screen by rememberSaveable { mutableStateOf("chat") }
    var input by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }
    var apiKeyPresent by remember { mutableStateOf(SecureKeyStore.exists(context)) }
    var autoModel by rememberSaveable { mutableStateOf(true) }
    var manualModel by rememberSaveable { mutableStateOf("openrouter/free") }
    val sessions = remember { mutableStateListOf<Session>().apply { addAll(SessionStore.load(context)) } }
    var currentId by rememberSaveable { mutableStateOf(sessions.firstOrNull()?.id ?: System.currentTimeMillis()) }
    var search by rememberSaveable { mutableStateOf("") }
    val messages = remember {
        mutableStateListOf<UiMessage>().apply {
            sessions.firstOrNull()?.messages?.forEach { add(UiMessage(it.role, it.text)) }
        }
    }

    fun persist() {
        if (messages.isEmpty()) return
        val now = System.currentTimeMillis()
        val title = messages.firstOrNull { it.role == "user" }?.text
            ?.replace("\n", " ")?.take(42)?.ifBlank { "Sessão" } ?: "Sessão"
        val existing = sessions.firstOrNull { it.id == currentId }
        if (existing == null) {
            sessions.add(0, Session(currentId, title, now,
                messages.map { StoredMessage(it.role, it.text) }.toMutableList()))
        } else {
            existing.title = title
            existing.updatedAt = now
            existing.messages.clear()
            existing.messages.addAll(messages.map { StoredMessage(it.role, it.text) })
            sessions.sortByDescending { it.updatedAt }
        }
        SessionStore.save(context, sessions)
    }

    fun newSession() {
        persist()
        currentId = System.currentTimeMillis()
        messages.clear()
        screen = "chat"
        info = "Nova sessão iniciada."
    }

    fun openSession(session: Session) {
        persist()
        currentId = session.id
        messages.clear()
        session.messages.forEach { messages.add(UiMessage(it.role, it.text)) }
        screen = "chat"
    }

    fun deleteSession(session: Session) {
        sessions.remove(session)
        SessionStore.save(context, sessions)
        if (session.id == currentId) {
            currentId = System.currentTimeMillis()
            messages.clear()
        }
    }

    fun sendText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || busy) return
        input = ""
        messages.add(UiMessage("user", text))
        persist()
        val key = SecureKeyStore.read(context)
        if (key.isNullOrBlank()) {
            messages.add(UiMessage("assistant", "Antes de conversar, abra Configurações e salve sua chave OpenRouter."))
            persist()
            return
        }
        busy = true
        val model = if (autoModel) "openrouter/free" else manualModel.trim().ifBlank { "openrouter/free" }
        val history = messages.map { ChatTurn(it.role, it.text) }
        scope.launch {
            try {
                val reply = try {
                    OpenRouterClient.sendMessage(key, model, history)
                } catch (firstError: Exception) {
                    if (!autoModel && model != "openrouter/free") {
                        info = "O modelo escolhido falhou. Tentando o roteador gratuito..."
                        OpenRouterClient.sendMessage(key, "openrouter/free", history)
                    } else throw firstError
                }
                messages.add(UiMessage("assistant", reply))
                persist()
            } catch (e: Exception) {
                messages.add(UiMessage("assistant", "Não consegui concluir a solicitação: ${e.message ?: "erro de conexão"}"))
                persist()
            } finally {
                busy = false
            }
        }
    }


    MaterialTheme {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                Column(
                    Modifier.fillMaxSize().background(Panel).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WarriorAvatar(52)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Guerreiro", color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).background(Color(0xFF35E065), CircleShape))
                                Spacer(Modifier.width(6.dp))
                                Text(if (apiKeyPresent) "Online • Agente de IA" else "Configure a chave • Agente de IA", color = TextMuted, fontSize = 12.sp)
                            }
                        }
                    }
                    BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(12.dp))
                            .border(1.dp, Border, RoundedCornerShape(12.dp)).padding(13.dp),
                        textStyle = TextStyle(color = TextMain, fontSize = 14.sp),
                        singleLine = true,
                        decorationBox = { inner ->
                            Box {
                                if (search.isEmpty()) Text("Buscar sessões...", color = TextMuted, fontSize = 14.sp)
                                inner()
                            }
                        }
                    )
                    Button(
                        onClick = { newSession(); scope.launch { drawerState.close() } },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Nova sessão", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Text("Sessões", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    val visible = sessions.filter {
                        search.isBlank() || it.title.contains(search, ignoreCase = true)
                    }
                    if (visible.isEmpty()) {
                        Text(
                            if (sessions.isEmpty()) "Nenhuma sessão ainda. Comece uma conversa e ela aparece aqui."
                            else "Nenhuma sessão encontrada para essa busca.",
                            color = TextMuted, fontSize = 13.sp, lineHeight = 19.sp
                        )
                    }
                    LazyColumn(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(visible, key = { it.id }) { session ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .background(if (session.id == currentId) Panel2 else Color.Transparent, RoundedCornerShape(12.dp))
                                    .border(1.dp, if (session.id == currentId) Border else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable { openSession(session); scope.launch { drawerState.close() } }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(session.title, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Text(formatSessionDate(session.updatedAt), color = TextMuted, fontSize = 12.sp)
                                }
                                IconButton(onClick = { deleteSession(session) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Apagar sessão", tint = TextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Divider(color = Border)
                    Row(
                        Modifier.fillMaxWidth().clickable { screen = "perfil"; scope.launch { drawerState.close() } }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WarriorAvatar(44)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Meu perfil", color = TextMain, fontWeight = FontWeight.SemiBold)
                            Text("Versão 0.3.0", color = Neon, fontSize = 12.sp)
                        }
                        Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = TextMuted)
                    }
                }
            },
            gesturesEnabled = true
        ) {
            Scaffold(
                containerColor = Bg,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text("GUERREIRO AI", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(6.dp).background(Neon, CircleShape))
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (apiKeyPresent) "OpenRouter configurável" else "Configure sua chave para conectar", color = TextMuted, fontSize = 10.sp)
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Abrir menu", tint = Neon)
                            }
                        },
                        actions = {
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
                                value = input,
                                onValueChange = { input = it },
                                enabled = !busy,
                                onSend = { sendText(input) }
                            )
                        }
                        BottomNav(screen) { screen = it }
                    }
                }
            ) { padding ->
                when (screen) {
                    "settings", "perfil" -> SettingsScreen(
                        modifier = Modifier.padding(padding),
                        onKeyStateChanged = { apiKeyPresent = it },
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
                        onSuggestion = { sendText(it) }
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
private fun Emblem(size: Int) {
    Box(
        Modifier.size(size.dp)
            .background(Brush.linearGradient(listOf(Color(0xFF123A6E), Color(0xFF04101F))), CircleShape)
            .border(1.dp, NeonDim, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Bolt, contentDescription = null, tint = Neon, modifier = Modifier.size((size * 0.55).dp))
    }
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
        if (lastIndex >= 0) listState.animateScrollToItem(lastIndex)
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
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WarriorWorkingAnimation(
                                modifier = Modifier.fillMaxWidth().height(270.dp)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).background(Neon, CircleShape))
                                Spacer(Modifier.width(8.dp))
                                Text("GUERREIRO está trabalhando...", color = Neon, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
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
            Text(if (user) "Você" else "GUERREIRO", color = if (user) Neon else TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(message.text, color = TextMain, fontSize = 14.sp, lineHeight = 21.sp)
        }
    }
}

@Composable
private fun ChatComposer(value: String, onValueChange: (String) -> Unit, enabled: Boolean, onSend: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Bg)
            .padding(horizontal = 12.dp, vertical = 10.dp)

    ) {
        Row(
            Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp))
                .border(1.dp, Border, RoundedCornerShape(22.dp)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = TextMuted, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Default.AttachFile, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Default.Mic, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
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
            IconButton(
                onClick = onSend,
                enabled = enabled && value.isNotBlank(),
                modifier = Modifier.size(42.dp).background(if (enabled && value.isNotBlank()) Neon else Color(0xFF1A2C47), CircleShape)
            ) {
                Icon(Icons.Default.ArrowUpward, contentDescription = "Enviar", tint = if (enabled && value.isNotBlank()) Bg else TextMuted)
            }
        }
        Text("As respostas dependem do modelo conectado.", color = TextMuted, fontSize = 10.sp, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier,
    onKeyStateChanged: (Boolean) -> Unit,
    autoModel: Boolean,
    onAutoModelChange: (Boolean) -> Unit,
    manualModel: String,
    onManualModelChange: (String) -> Unit,
    onOpenTerminal: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var keyText by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(SecureKeyStore.exists(context)) }
    var status by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }

    LazyColumn(modifier.fillMaxSize().background(Bg).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Configurações", color = TextMain, fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text("Conexão e comportamento do Guerreiro", color = TextMuted, fontSize = 13.sp)
        }
        item {
            SettingsCard(title = "OpenRouter", subtitle = "Sua chave é guardada neste aparelho usando o Android Keystore.") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(if (saved) Neon else TextMuted, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(if (saved) "Chave salva neste celular" else "Nenhuma chave salva", color = if (saved) Neon else TextMuted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                BasicTextField(
                    value = keyText,
                    onValueChange = { keyText = it },
                    modifier = Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(10.dp)).border(1.dp, Border, RoundedCornerShape(10.dp)).padding(13.dp),
                    textStyle = TextStyle(color = TextMain, fontSize = 13.sp),
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    decorationBox = { inner ->
                        Box {
                            if (keyText.isEmpty()) Text(if (saved) "Cole uma nova chave para substituir" else "sk-or-v1-...", color = TextMuted, fontSize = 13.sp)
                            inner()
                        }
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showKey = !showKey }) {
                        Icon(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null, tint = TextMuted)
                        Spacer(Modifier.width(5.dp))
                        Text(if (showKey) "Ocultar" else "Mostrar", color = TextMuted)
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        SecureKeyStore.delete(context); keyText = ""; saved = false; onKeyStateChanged(false); status = "Chave removida deste aparelho."
                    }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = TextMuted)
                        Text(" Remover", color = TextMuted)
                    }
                }
                Button(
                    onClick = {
                        try {
                            SecureKeyStore.save(context, keyText)
                            keyText = ""
                            saved = true
                            onKeyStateChanged(true)
                            status = "Chave criptografada e salva neste celular."
                        } catch (e: Exception) { status = e.message ?: "Não foi possível salvar a chave." }
                    },
                    enabled = keyText.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Bg)
                ) { Text("Salvar chave", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = {
                        val key = SecureKeyStore.read(context)
                        if (key.isNullOrBlank()) status = "Salve a chave antes de testar."
                        else {
                            testing = true; status = "Testando conexão..."
                            scope.launch {
                                try {
                                    val result = OpenRouterClient.testConnection(key)
                                    status = "Conexão funcionando. Resposta: $result"
                                } catch (e: Exception) {
                                    status = e.message ?: "Falha ao testar a conexão."
                                } finally { testing = false }
                            }
                        }
                    },
                    enabled = saved && !testing,
                    modifier = Modifier.fillMaxWidth(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Border)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Neon)
                    Spacer(Modifier.width(8.dp))
                    Text(if (testing) "Testando..." else "Testar conexão", color = Neon)
                }
                if (status.isNotBlank()) Text(status, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                Text("A chave não é sincronizada com o outro celular nesta versão inicial. Não compartilhe o APK com sua chave salva.", color = Color(0xFFFFC878), fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
        item {
            SettingsCard(title = "Modelos", subtitle = "Você pode deixar o Guerreiro escolher um modelo gratuito ou informar um modelo manual.") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(checked = autoModel, onCheckedChange = onAutoModelChange)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Escolha automática", color = TextMain, fontWeight = FontWeight.Medium)
                        Text("Usa openrouter/free", color = TextMuted, fontSize = 11.sp)
                    }
                }
                if (!autoModel) {
                    Spacer(Modifier.height(8.dp))
                    Text("Identificador do modelo", color = TextMuted, fontSize = 12.sp)
                    BasicTextField(
                        value = manualModel,
                        onValueChange = onManualModelChange,
                        modifier = Modifier.fillMaxWidth().background(Bg, RoundedCornerShape(10.dp)).border(1.dp, Border, RoundedCornerShape(10.dp)).padding(12.dp),
                        textStyle = TextStyle(color = TextMain, fontSize = 13.sp),
                        singleLine = true
                    )
                }
            }
        }
        item {
            SettingsCard(title = "Agente e ferramentas", subtitle = "A base atual está começando pelo chat online. Ferramentas de pesquisa, arquivos, execução e agentes especializados serão adicionadas em etapas.") {
                Text("Terminal", color = TextMain, fontWeight = FontWeight.SemiBold)
                Text("O terminal ficará escondido aqui e só será liberado quando o ambiente isolado estiver pronto.", color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                OutlinedButton(onClick = onOpenTerminal, enabled = false, modifier = Modifier.fillMaxWidth(), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
                    Text("Terminal — em desenvolvimento", color = TextMuted)
                }
            }
        }
        item {
            Text("Memória permanente, login Google, sincronização na nuvem, resumo automático de contexto e envio de arquivos ainda não estão implementados nesta base.", color = TextMuted, fontSize = 11.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 22.dp))
        }
    }
}

@Composable
private fun SettingsCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).border(1.dp, Border, RoundedCornerShape(16.dp)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(title, color = Neon, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
        Spacer(Modifier.height(3.dp))
        content()
    }
}

@Composable
private fun TerminalPlaceholder(modifier: Modifier, onBack: () -> Unit) {
    Column(modifier.fillMaxSize().background(Bg).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Terminal", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("O terminal ainda não está disponível. Ele será implementado como um ambiente isolado do aplicativo, sem depender do Termux.", color = TextMuted, fontSize = 14.sp, lineHeight = 21.sp)
        OutlinedButton(onClick = onBack) { Text("Voltar às Configurações", color = Neon) }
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
        Triple("projetos", "Projetos", Icons.Default.Folder),
        Triple("perfil", "Perfil", Icons.Default.Person)
    )
    NavigationBar(containerColor = Panel) {
        items.forEach { (route, label, icon) ->
            NavigationBarItem(
                selected = screen == route,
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
