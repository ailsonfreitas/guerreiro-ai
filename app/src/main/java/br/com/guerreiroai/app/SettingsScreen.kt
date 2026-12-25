package br.com.guerreiroai.app

import android.content.Context

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun SettingsScreen(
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
            Text("Toque em um item para abrir", color = TextMuted, fontSize = 13.sp)
        }
        item { ProvidersCard { onKeyStateChanged(true) } }
        item {
            SettingsCard(title = if (saved) "🔑 OpenRouter ✓" else "🔑 OpenRouter", subtitle = "Sua chave é guardada neste aparelho usando o Android Keystore.") {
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
            MemoryCard()
        }
        item {
            TerminalCard()
        }
        item {
            SettingsCard(title = "🤖 Modelo de IA", subtitle = "Você pode deixar o Guerreiro escolher um modelo gratuito ou informar um modelo manual.") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = autoModel, onCheckedChange = onAutoModelChange)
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
            UpdateCard()
        }
    }
}

@Composable
internal fun SettingsCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).border(1.dp, Border, RoundedCornerShape(16.dp)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth()) {
            Text(title, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(if (open) "▲" else "▼", color = Neon)
        }
        if (open) {
            Text(subtitle, color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
            content()
        }
    }
}

@Composable
internal fun TerminalPlaceholder(modifier: Modifier, onBack: () -> Unit) {
    Column(modifier.fillMaxSize().background(Bg).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Terminal", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("O terminal ainda não está disponível. Ele será implementado como um ambiente isolado do aplicativo, sem depender do Termux.", color = TextMuted, fontSize = 14.sp, lineHeight = 21.sp)
        OutlinedButton(onClick = onBack) { Text("Voltar às Configurações", color = Neon) }
    }
}

@Composable
private fun UpdateCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    val versionCode = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        } catch (e: Exception) { 0 }
    }
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) { "" }
    }
    SettingsCard(
        title = "⬆️ Atualização",
        subtitle = "Versão instalada: $versionName. O app consulta a página de download no GitHub."
    ) {
        if (status.isNotBlank()) Text(status, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        if (update == null) {
            OutlinedButton(
                onClick = {
                    checking = true; status = "Procurando atualização..."
                    scope.launch {
                        try {
                            val found = Updater.check(versionCode)
                            if (found == null) status = "Você já está na versão mais recente."
                            else {
                                update = found
                                status = "Nova versão disponível. Toque em baixar e instalar."
                            }
                        } catch (e: Exception) {
                            status = e.message ?: "Não consegui consultar atualizações."
                        } finally { checking = false }
                    }
                },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth(),
                border = androidx.compose.foundation.BorderStroke(1.dp, Border)
            ) { Text(if (checking) "Procurando..." else "Procurar atualização", color = Neon) }
        } else {
            Button(
                onClick = {
                    checking = true; status = "Baixando atualização..."
                    scope.launch {
                        try {
                            Updater.downloadAndInstall(context, update!!)
                            status = "Download pronto. Confirme a instalação na tela do Android."
                        } catch (e: Exception) {
                            status = e.message ?: "Falha ao baixar a atualização."
                        } finally { checking = false }
                    }
                },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Color.White)
            ) { Text("Baixar e instalar", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun MemoryCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var ready by remember { mutableStateOf(MemoryVault.isReady(context)) }
    var status by remember { mutableStateOf("") }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            ready = MemoryVault.setup(context, uri)
            status = if (ready)
                "Memória criada. Abra a pasta \"Guerreiro AI - Memoria\" no Obsidian para ver o cérebro."
            else "Não consegui criar a memória nessa pasta. Tente outra."
        }
    }
    SettingsCard(
        title = if (ready) "🧠 Memória ✓" else "🧠 Memória",
        subtitle = if (ready)
            "Ativa. As conversas são salvas em Markdown na pasta escolhida e a nota Memoria.md entra em todas as respostas."
        else
            "Escolha a pasta Documentos: o app cria \"Guerreiro AI - Memoria\" com notas Markdown que o Obsidian abre como cérebro."
    ) {
        if (status.isNotBlank()) Text(status, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        Button(
            onClick = { picker.launch(null) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Color.White)
        ) { Text(if (ready) "Trocar pasta da memória" else "Criar memória nos Documentos", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun TerminalCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    val installed = remember { TermuxRunner.isInstalled(context) }
    SettingsCard(
        title = "💻 Terminal (avançado)",
        subtitle = if (installed)
            "Termux encontrado. Se ainda não liberou, toque em configurar, cole o comando no Termux e aperte Enter uma única vez."
        else
            "Instale o Termux pela F-Droid (a versão da Play Store está abandonada). Depois volte aqui para configurar."
    ) {
        if (status.isNotBlank()) Text(status, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        OutlinedButton(
            onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                    as android.content.ClipboardManager
                clipboard.setPrimaryClip(
                    android.content.ClipData.newPlainText("termux", TermuxRunner.SETUP_COMMAND)
                )
                val launch = context.packageManager.getLaunchIntentForPackage(TermuxRunner.PACKAGE)
                if (launch != null) {
                    context.startActivity(launch)
                    status = "Comando copiado. Cole no Termux, aperte Enter, feche e abra o Termux de novo."
                } else {
                    status = "Termux não encontrado. Instale pela F-Droid primeiro."
                }
            },
            modifier = Modifier.fillMaxWidth(),
            border = androidx.compose.foundation.BorderStroke(1.dp, Border)
        ) { Text("Configurar terminal (copia o comando)", color = Neon) }
        Button(
            onClick = {
                testing = true; status = "Testando o terminal..."
                scope.launch {
                    status = try {
                        val out = TermuxRunner.run(context, "echo Guerreiro conectado ao Termux")
                        "Resposta do Termux: $out"
                    } catch (e: Exception) {
                        e.message ?: "Falha no teste do terminal."
                    }
                    testing = false
                }
            },
            enabled = !testing,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Color.White)
        ) { Text(if (testing) "Testando..." else "Testar terminal", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun ProvidersCard(onChanged: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf(Providers.current(context)) }
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(Providers.model(context)) }
    var list by remember { mutableStateOf(emptyList<String>()) }
    var status by remember { mutableStateOf("") }
    SettingsCard("🌍 Provedores grátis: " + current.name, "Escolha um, crie a chave no site dele e cole aqui. Limites gratuitos podem mudar.") {
        Providers.all.forEach { p ->
            TextButton({
                Providers.select(context, p.id); current = p; model = Providers.model(context)
                key = ""; list = emptyList(); status = ""; onChanged()
            }, Modifier.fillMaxWidth()) { Text((if (p == current) "● " else "○ ") + p.name, color = if (p == current) Neon else TextMain) }
        }
        TextButton({
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(current.site))) }
        }) { Text("Criar chave no site ↗", color = Neon) }
        androidx.compose.material3.OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Chave de " + current.name) }, visualTransformation = PasswordVisualTransformation(),
            textStyle = TextStyle(color = TextMain))
        Button({ Providers.saveKey(context, key); key = ""; status = "Chave salva."; onChanged() },
            enabled = key.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Salvar chave") }
        if (current.id != "openrouter") {
            Text("Modelo: $model", color = TextMain)
            TextButton({
                status = "Buscando modelos..."
                scope.launch {
                    status = runCatching { list = Providers.models(context); "Toque em um modelo." }
                        .getOrDefault("Não consegui listar. Confira a chave.")
                }
            }) { Text("Ver modelos", color = Neon) }
            list.take(40).forEach { id -> TextButton({ Providers.setModel(context, id); model = id; list = emptyList() }) { Text(id, color = TextMuted) } }
        }
        if (status.isNotBlank()) Text(status, color = TextMuted)
    }
}
