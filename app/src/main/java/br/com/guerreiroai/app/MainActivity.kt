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
import br.com.guerreiroai.app.domain.*
import br.com.guerreiroai.app.presentation.chat.ChatViewModel
import kotlinx.coroutines.launch

private val Bg = Color(0xFF0B1220)
private val Card = Color(0xFF16213A)
private val Accent = Color(0xFF3B82F6)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Bg, surface = Card, primary = Accent)) {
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
    val listState = rememberLazyListState()

    LaunchedEffect(vm.items.size) {
        if (vm.items.isNotEmpty()) listState.animateScrollToItem(vm.items.size - 1)
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(Modifier.width(300.dp), drawerContainerColor = Card) {
                Text("Guerreiro", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp))
                Text("SESSÕES", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 16.dp))
                LazyColumn(Modifier.weight(1f)) {
                    items(vm.sessions) { s ->
                        ListItem(
                            headlineContent = { Text(s.title, maxLines = 1) },
                            modifier = Modifier.clickable { vm.openSession(s); scope.launch { drawer.close() } },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(onClick = { showSettings = true; scope.launch { drawer.close() } }) {
                        Icon(Icons.Default.Settings, "Configurações")
                    }
                    Button(onClick = { vm.newSession(); scope.launch { drawer.close() } }) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Nova sessão")
                    }
                }
            }
        }
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Default.Menu, "Sessões") }
                Column(Modifier.weight(1f).clickable { showModels = true; vm.loadModels() }) {
                    Text("GUERREIRO AI", style = MaterialTheme.typography.titleMedium)
                    Text((vm.model?.label ?: "Escolher modelo") + " ▾",
                        style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
                }
                ContextDot(vm.contextPercent)
            }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (vm.items.isEmpty()) item {
                    Text("O que você quer que eu faça?",
                        style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 48.dp))
                }
                items(vm.items, key = { it.id }) { Item(it) }
                if (vm.busy) item { Working(vm.status) }
            }
            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f),
                    placeholder = { Text("Mensagem...") }, maxLines = 5,
                    shape = RoundedCornerShape(24.dp))
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = {
                    if (vm.busy) vm.stop() else { vm.send(input); input = "" }
                }, Modifier.size(52.dp)) {
                    if (vm.busy) Icon(Icons.Default.Stop, "Parar")
                    else Icon(Icons.AutoMirrored.Filled.Send, "Enviar")
                }
            }
        }
    }

    if (showModels) {
        AlertDialog(onDismissRequest = { showModels = false },
            title = { Text("Modelo") },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    if (vm.models.isEmpty()) item { Text("Nenhum modelo ainda. Confira a conexão e a chave no servidor.") }
                    items(vm.models) { m ->
                        ListItem(headlineContent = { Text(m.label) },
                            modifier = Modifier.clickable { vm.pickModel(m); showModels = false })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showModels = false }) { Text("Fechar") } })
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
private fun Working(status: String) {
    val alpha by rememberInfiniteTransition(label = "w").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "a")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
        Box(Modifier.size(14.dp).alpha(alpha).clip(CircleShape).background(Accent))
        Spacer(Modifier.width(8.dp))
        Text(status.ifBlank { "Pensando..." }, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Item(item: ChatItem) {
    when (item.role) {
        ItemRole.USER -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(color = Accent, shape = RoundedCornerShape(18.dp), modifier = Modifier.widthIn(max = 300.dp)) {
                Text(item.text, Modifier.padding(12.dp), color = Color.White)
            }
        }
        ItemRole.CARD -> {
            var expanded by remember(item.id) { mutableStateOf(false) }
            Surface(color = Card, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.clickable { expanded = !expanded }.padding(12.dp)) {
                    Text(item.cardLabel + if (expanded) " ▲" else " ▼")
                    if (expanded && item.detail.isNotBlank())
                        Text(item.detail, style = MaterialTheme.typography.bodySmall, color = Color.LightGray,
                            modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        ItemRole.SYSTEM -> Text(item.text, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
        ItemRole.ASSISTANT -> Text(item.text, Modifier.padding(vertical = 4.dp))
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
