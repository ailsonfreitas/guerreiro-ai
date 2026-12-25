package br.com.guerreiroai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import br.com.guerreiroai.app.domain.*
import br.com.guerreiroai.app.presentation.chat.ChatViewModel
import kotlinx.coroutines.launch

private val Bg = Color(0xFF070D1A)
private val Panel = Color(0xFF121C33)
private val Accent = Color(0xFF3B82F6)
private val Cyan = Color(0xFF22D3EE)
private val Muted = Color(0xFF94A3B8)
private val Glow = Brush.linearGradient(listOf(Accent, Cyan))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Bg, surface = Panel, primary = Accent)) {
                Surface(Modifier.fillMaxSize(), color = Bg) { App() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: ChatViewModel = viewModel()) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var showModels by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(vm.items.size, vm.items.lastOrNull()?.text?.length, vm.busy) {
        if (vm.items.isNotEmpty()) listState.animateScrollToItem(vm.items.size)
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(300.dp), drawerContainerColor = Panel) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(44)
                    Spacer(Modifier.width(12.dp))
                    Text("Guerreiro AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Button(onClick = { vm.newSession(); scope.launch { drawer.close() } },
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Nova sessão")
                }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(16.dp),
                    placeholder = { Text("Buscar conversas") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) }, shape = CircleShape)
                LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    items(vm.sessions.filter { it.title.contains(query, ignoreCase = true) }) { s ->
                        NavigationDrawerItem(
                            label = { Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            selected = s.id == vm.current?.id,
                            onClick = { vm.openSession(s); scope.launch { drawer.close() } })
                    }
                }
                TextButton(onClick = { showSettings = true; scope.launch { drawer.close() } },
                    Modifier.padding(12.dp)) {
                    Icon(Icons.Default.Settings, null); Spacer(Modifier.width(8.dp)); Text("Configurações")
                }
            }
        }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Sessões") }
                Column(Modifier.weight(1f).clickable { showModels = true; vm.loadModels() }) {
                    Text("GUERREIRO AI", fontWeight = FontWeight.Bold)
                    Text((vm.model?.label ?: "Escolher modelo") + " ▾", maxLines = 1,
                        style = MaterialTheme.typography.bodySmall, color = Cyan)
                }
                ContextDot(vm.contextPercent)
                IconButton(onClick = { vm.newSession() }, enabled = !vm.busy) {
                    Icon(Icons.Default.Add, "Nova sessão")
                }
            }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), state = listState,
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (vm.items.isEmpty()) item { Home { input = it } }
                items(vm.items, key = { it.id }) { Item(it) }
                if (vm.busy) item { Working(vm.status) }
            }
            Row(Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Panel)
                .border(1.dp, Glow, RoundedCornerShape(28.dp)).padding(6.dp),
                verticalAlignment = Alignment.Bottom) {
                TextField(input, { input = it }, Modifier.weight(1f),
                    placeholder = { Text("Peça algo ao Guerreiro...") }, maxLines = 5,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent))
                FilledIconButton(onClick = {
                    if (vm.busy) vm.stop() else {
                        vm.send(input)
                        if (vm.store.password.isNotEmpty()) input = ""
                    }
                }, Modifier.size(48.dp), enabled = vm.busy || input.isNotBlank()) {
                    if (vm.busy) Icon(Icons.Default.Stop, "Parar")
                    else Icon(Icons.Default.ArrowUpward, "Enviar")
                }
            }
        }
    }

    if (showModels) {
        var filter by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = { showModels = false }, containerColor = Panel) {
            OutlinedTextField(filter, { filter = it }, Modifier.fillMaxWidth().padding(16.dp),
                placeholder = { Text("Buscar modelo") }, singleLine = true)
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                if (vm.models.isEmpty()) item {
                    Text("Nenhum modelo ainda. Confira a conexão com o servidor.", Modifier.padding(16.dp))
                }
                items(vm.models.filter { it.label.contains(filter, ignoreCase = true) }) { m ->
                    ListItem(headlineContent = { Text(m.label) },
                        trailingContent = { if (m == vm.model) Icon(Icons.Default.Check, "Atual", tint = Cyan) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { vm.pickModel(m); showModels = false })
                }
            }
        }
    }

    if (showSettings) SettingsDialog(vm) { showSettings = false }

    vm.permission?.let { (_, title) ->
        AlertDialog(onDismissRequest = { vm.answerPermission(false) },
            title = { Text("Permissão") }, text = { Text(title) },
            confirmButton = { Button(onClick = { vm.answerPermission(true) }) { Text("Permitir") } },
            dismissButton = { TextButton(onClick = { vm.answerPermission(false) }) { Text("Recusar") } })
    }

    vm.notice?.let { msg ->
        AlertDialog(onDismissRequest = { vm.notice = null }, title = { Text("Aviso") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { vm.notice = null }) { Text("OK") } })
    }
}

@Composable
private fun ContextDot(percent: Int) {
    var show by remember { mutableStateOf(false) }
    val color = when { percent >= 90 -> Color.Red; percent >= 70 -> Color.Yellow; else -> Color.Green }
    Row(Modifier.clickable { show = true }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp)); Text("$percent%", style = MaterialTheme.typography.bodySmall)
    }
    if (show) AlertDialog(onDismissRequest = { show = false }, title = { Text("Contexto") },
        text = { Text("Contexto $percent% — cerca de ${percent * 200} / 20.000 tokens") },
        confirmButton = { TextButton(onClick = { show = false }) { Text("OK") } })
}

@Composable
private fun Avatar(size: Int) {
    Image(painterResource(R.mipmap.ic_launcher), "Guerreiro",
        Modifier.size(size.dp).clip(CircleShape).border((1 + size / 60).dp, Glow, CircleShape),
        contentScale = ContentScale.Crop)
}

@Composable
private fun Home(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(132)
        Text("O que você quer que eu faça?", style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text("Toque numa ideia ou escreva a sua", color = Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Idea(Icons.Default.Code, "Programar", "Me ajude a escrever um código que ", onPick, Modifier.weight(1f))
            Idea(Icons.Default.TravelExplore, "Pesquisar", "Pesquise sobre ", onPick, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Idea(Icons.Default.EditNote, "Escrever", "Escreva um texto sobre ", onPick, Modifier.weight(1f))
            Idea(Icons.Default.Lightbulb, "Planejar", "Monte um plano passo a passo para ", onPick, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Idea(icon: ImageVector, title: String, prompt: String, onPick: (String) -> Unit, modifier: Modifier) {
    Surface(onClick = { onPick(prompt) }, modifier = modifier, color = Panel, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = Cyan)
            Text(title, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Working(status: String) {
    val alpha by rememberInfiniteTransition(label = "w").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "a")
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.alpha(alpha)) { Avatar(36) }
        Spacer(Modifier.width(10.dp))
        Text(status.ifBlank { "Pensando..." }, color = Cyan)
    }
}

@Composable
private fun Item(item: ChatItem) {
    when (item.role) {
        ItemRole.USER -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp))
                .background(Accent).padding(14.dp)) {
                SelectionContainer { Text(item.text, color = Color.White) }
            }
        }
        ItemRole.ASSISTANT -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(28); Spacer(Modifier.width(8.dp))
                Text("Guerreiro", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                CopyButton(item.text)
            }
            Answer(item.text)
        }
        ItemRole.CARD -> {
            var expanded by remember(item.id) { mutableStateOf(false) }
            Surface(onClick = { expanded = !expanded }, color = Panel, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row {
                        Text(item.cardLabel, Modifier.weight(1f))
                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = Muted)
                    }
                    if (item.running) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    if (expanded && item.detail.isNotBlank())
                        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        }
        ItemRole.SYSTEM -> Text(item.text, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun CopyButton(text: String) {
    val context = LocalContext.current
    IconButton(onClick = {
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Guerreiro", text))
    }, Modifier.size(32.dp)) {
        Icon(Icons.Default.ContentCopy, "Copiar", Modifier.size(16.dp), tint = Muted)
    }
}

/** Markdown simples: blocos de código, títulos, listas e **negrito**. */
@Composable
private fun Answer(text: String) {
    text.split("```").forEachIndexed { index, block ->
        if (block.isBlank()) return@forEachIndexed
        if (index % 2 == 1) {
            val code = block.substringAfter('\n', block).trimEnd()
            Surface(color = Color.Black, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Box(Modifier.align(Alignment.End)) { CopyButton(code) }
                    SelectionContainer {
                        Text(code, Modifier.horizontalScroll(rememberScrollState()),
                            fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else SelectionContainer {
            Text(buildAnnotatedString {
                block.trim().lines().forEachIndexed { n, raw ->
                    if (n > 0) append('\n')
                    val heading = raw.startsWith("#")
                    val line = when {
                        heading -> raw.trimStart('#', ' ')
                        raw.startsWith("- ") || raw.startsWith("* ") -> "•  " + raw.drop(2)
                        else -> raw
                    }
                    line.split("**").forEachIndexed { i, piece ->
                        if (heading || i % 2 == 1)
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(piece) }
                        else append(piece)
                    }
                }
            })
        }
    }
}

@Composable
private fun SettingsDialog(vm: ChatViewModel, onClose: () -> Unit) {
    var url by remember { mutableStateOf(vm.store.serverUrl) }
    var password by remember { mutableStateOf(vm.store.password) }
    AlertDialog(onDismissRequest = onClose, title = { Text("⚙️ Motor OpenCode") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(url, { url = it }, label = { Text("Endereço do servidor") }, singleLine = true)
                OutlinedTextField(password, { password = it }, label = { Text("Senha do motor") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation())
                Text("A senha fica guardada criptografada neste aparelho.",
                    style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
            }
        },
        confirmButton = {
            Button(onClick = { vm.testConnection(url, password); onClose() }) { Text("Salvar e testar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Fechar") } })
}
