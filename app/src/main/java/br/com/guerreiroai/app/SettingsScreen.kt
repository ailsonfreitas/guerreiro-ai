package br.com.guerreiroai.app

import android.content.Context

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// autoModel/manualModel/onOpenTerminal são legado do MainActivity: o modelo
// real vem de Providers. Mantidos só para não quebrar a chamada; podem sair
// da assinatura junto com os estados equivalentes no MainActivity.
@Suppress("UNUSED_PARAMETER")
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
    LazyColumn(modifier.fillMaxSize().background(Bg).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Configurações", color = TextMain, fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text("Toque em um item para abrir", color = TextMuted, fontSize = 13.sp)
        }
        item { OpenCodeCard() }
        item { ProvidersCard { onKeyStateChanged(it) } }
        item {
            MemoryCard()
        }
        item {
            TerminalCard()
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
    val versionCode = remember { Updater.currentVersionCode(context) }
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
    // Estado real: pasta escolhida E acessível agora (isReady abre a pasta).
    var savedUri by remember { mutableStateOf(MemoryVault.savedUri(context)) }
    var ready by remember { mutableStateOf(MemoryVault.isReady(context)) }
    var status by remember { mutableStateOf("") }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            ready = MemoryVault.setup(context, uri)
            savedUri = MemoryVault.savedUri(context)
            status = if (ready)
                "Memória criada. Abra a pasta \"Guerreiro AI - Memoria\" no Obsidian para ver o cérebro."
            else "Não consegui criar a memória nessa pasta. Tente outra."
        }
    }
    val folder = savedUri?.let { android.net.Uri.decode(it.lastPathSegment ?: "") }
    SettingsCard(
        title = when {
            ready -> "🧠 Memória ✓"
            savedUri != null -> "🧠 Memória ⚠ sem acesso"
            else -> "🧠 Memória"
        },
        subtitle = when {
            ready -> "Ativa e acessível${folder?.let { " em $it" } ?: ""}. As conversas são salvas em Markdown nessa pasta e a nota Memoria.md entra em todas as respostas."
            savedUri != null -> "Uma pasta foi escolhida${folder?.let { " ($it)" } ?: ""}, mas o app não consegue abri-la agora (foi movida, apagada ou a permissão caiu). Escolha a pasta de novo."
            else -> "Nenhuma pasta escolhida ainda. Escolha a pasta Documentos: o app cria \"Guerreiro AI - Memoria\" com notas Markdown que o Obsidian abre como cérebro."
        }
    ) {
        if (status.isNotBlank()) Text(status, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        Button(
            onClick = { picker.launch(null) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Color.White)
        ) { Text(if (savedUri != null) "Trocar pasta da memória" else "Criar memória nos Documentos", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun TerminalCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    val installed = remember { TermuxRunner.isInstalled(context) }
    // Sem esta permissão o Android bloqueia o comando para o Termux.
    var permitted by remember {
        mutableStateOf(
            context.checkSelfPermission("com.termux.permission.RUN_COMMAND") ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }
    fun runTest() {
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
    }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        permitted = granted
        if (granted) runTest()
        else status = "Permissão negada. Sem ela o app não consegue mandar comandos para o Termux; libere em Ajustes > Apps > GUERREIRO AI > Permissões."
    }
    SettingsCard(
        title = "💻 Terminal (avançado)",
        subtitle = if (installed)
            "Termux encontrado. Se ainda não liberou, toque em configurar, cole o comando no Termux e aperte Enter uma única vez."
        else
            "Instale o Termux pela F-Droid (a versão da Play Store está abandonada). Depois volte aqui para configurar."
    ) {
        if (status.isNotBlank()) Text(status, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
        if (!permitted) {
            OutlinedButton(
                onClick = { permission.launch("com.termux.permission.RUN_COMMAND") },
                modifier = Modifier.fillMaxWidth(),
                border = androidx.compose.foundation.BorderStroke(1.dp, Border)
            ) { Text("Permitir acesso ao Termux", color = Neon) }
        }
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
                if (permitted) runTest()
                else permission.launch("com.termux.permission.RUN_COMMAND")
            },
            enabled = !testing,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Neon, contentColor = Color.White)
        ) { Text(if (testing) "Testando..." else "Testar terminal", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun ProvidersCard(onChanged: (Boolean) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf(Providers.current(context)) }
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(Providers.model(context)) }
    var auto by remember { mutableStateOf(Providers.autoFree(context)) }
    // Só é verdade se a chave estiver salva de verdade neste aparelho.
    var hasKey by remember { mutableStateOf(!Providers.key(context).isNullOrBlank()) }
    var list by remember { mutableStateOf(emptyList<String>()) }
    var status by remember { mutableStateOf("") }
    // Modelo que realmente será usado nas respostas.
    val effective = Providers.effectiveModel(context)
    SettingsCard(
        "🌍 Provedores grátis: " + current.name + if (hasKey) " ✓" else "",
        "Escolha um, crie a chave no site dele e cole aqui. Limites gratuitos podem mudar."
    ) {
        Providers.all.forEach { p ->
            TextButton({
                Providers.select(context, p.id); current = p; model = Providers.model(context)
                auto = Providers.autoFree(context)
                hasKey = !Providers.key(context).isNullOrBlank()
                key = ""; list = emptyList(); status = ""; onChanged(hasKey)
            }, Modifier.fillMaxWidth()) { Text((if (p == current) "● " else "○ ") + p.name, color = if (p == current) Neon else TextMain) }
        }
        TextButton({
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(current.site))) }
        }) { Text("Criar chave no site ↗", color = Neon) }
        if (hasKey) Text("✓ Chave de ${current.name} salva neste aparelho.", color = Neon, fontSize = 13.sp)
        else Text("Nenhuma chave salva para ${current.name}.", color = TextMuted, fontSize = 13.sp)
        androidx.compose.material3.OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Chave de " + current.name) }, visualTransformation = PasswordVisualTransformation(),
            textStyle = TextStyle(color = TextMain))
        Button({
            val clean = key.trim()
            if (clean.length < 10 || clean.any { it.isWhitespace() }) {
                status = "Essa chave parece incompleta: confira se copiou inteira, sem espaços."
            } else {
                try {
                    Providers.saveKey(context, clean)
                    // Confirma relendo o que foi salvo antes de dizer que conectou.
                    hasKey = Providers.key(context) == clean
                    status = if (hasKey) "Chave salva." else "Não consegui salvar a chave. Tente de novo."
                    if (hasKey) key = ""
                    onChanged(hasKey)
                } catch (e: Exception) {
                    status = e.message ?: "Não consegui salvar a chave. Tente de novo."
                }
            }
        }, enabled = key.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Salvar chave") }
        if (hasKey) {
            OutlinedButton({
                Providers.deleteKey(context)
                hasKey = !Providers.key(context).isNullOrBlank()
                status = if (hasKey) "Não consegui apagar a chave." else "Chave de ${current.name} apagada deste aparelho."
                onChanged(hasKey)
            }, Modifier.fillMaxWidth(), border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
                Text("Apagar chave de ${current.name}", color = Color(0xFFFF6B6B))
            }
        }
        RowSwitch(auto) { value ->
            Providers.setAutoFree(context, value); auto = value; onChanged(hasKey)
        }
        Text("Modelo em uso: $effective" + if (auto && current.id == "openrouter") " (automático grátis)" else "", color = TextMain)
        TextButton({
            status = "Buscando modelos..."
            scope.launch {
                status = runCatching { list = Providers.models(context); "Toque em um modelo para usar ele." }
                    .getOrDefault("Não consegui listar. Confira a chave.")
            }
        }) { Text("Ver modelos", color = Neon) }
        list.take(40).forEach { id ->
            TextButton({
                // Escolher um modelo desliga o automático: a escolha vale de verdade.
                Providers.setAutoFree(context, false); auto = false
                Providers.setModel(context, id); model = Providers.model(context)
                list = emptyList(); status = "Modelo escolhido: $model"; onChanged(hasKey)
            }) { Text((if (id == effective) "● " else "○ ") + id, color = if (id == effective) Neon else TextMuted) }
        }
        if (status.isNotBlank()) Text(status, color = TextMuted)
    }
}

@Composable
private fun RowSwitch(auto: Boolean, onChange: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text("Modelo automático grátis", color = TextMain, modifier = Modifier.weight(1f))
        Switch(checked = auto, onCheckedChange = onChange)
    }
}

@Composable
private fun OpenCodeCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf(OpenCode.url(context)) }
    var password by remember { mutableStateOf("") }
    var hasPassword by remember { mutableStateOf(OpenCode.hasPassword(context)) }
    var enabled by remember { mutableStateOf(OpenCode.enabled(context)) }
    var status by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    SettingsCard(
        title = "⚙️ Motor OpenCode" + if (enabled) " ✓ ligado" else "",
        subtitle = "O motor que pensa e troca de modelo sozinho, rodando no servidor. " +
            "Digite a mesma senha que você colocou no servidor, teste a conexão e ligue o interruptor. " +
            "Desligado, o app usa o motor atual, igual a antes."
    ) {
        androidx.compose.material3.OutlinedTextField(
            address, { address = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Endereço do servidor") },
            textStyle = TextStyle(color = TextMain)
        )
        if (hasPassword) Text("✓ Senha do motor salva neste aparelho.", color = Neon, fontSize = 13.sp)
        else Text("Nenhuma senha salva ainda.", color = TextMuted, fontSize = 13.sp)
        androidx.compose.material3.OutlinedTextField(
            password, { password = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Senha do motor") },
            visualTransformation = PasswordVisualTransformation(),
            textStyle = TextStyle(color = TextMain)
        )
        Button({
            try {
                OpenCode.setUrl(context, address)
                address = OpenCode.url(context)
                if (password.isNotBlank()) {
                    OpenCode.savePassword(context, password)
                    hasPassword = OpenCode.hasPassword(context)
                    password = ""
                }
                status = if (hasPassword) "Endereço e senha salvos. Agora teste a conexão."
                else "Endereço salvo. Falta digitar a senha do servidor."
            } catch (e: Exception) {
                status = e.message ?: "Não consegui salvar. Tente de novo."
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Salvar endereço e senha") }
        OutlinedButton({
            OpenCode.setUrl(context, address)
            address = OpenCode.url(context)
            val pass = password.ifBlank { OpenCode.password(context).orEmpty() }
            if (pass.isBlank()) {
                status = "Digite a senha do servidor antes de testar."
            } else {
                testing = true
                status = "Testando... no plano grátis o motor pode demorar para acordar."
                scope.launch {
                    status = try {
                        OpenCode.testConnection(address, pass)
                    } catch (e: Exception) {
                        e.message ?: "Não consegui falar com o motor."
                    }
                    testing = false
                }
            }
        }, enabled = !testing, modifier = Modifier.fillMaxWidth(),
            border = androidx.compose.foundation.BorderStroke(1.dp, Border)) {
            Text(if (testing) "Testando..." else "Testar conexão", color = Neon)
        }
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text("Usar OpenCode como motor", color = TextMain, modifier = Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = { value ->
                OpenCode.setEnabled(context, value)
                enabled = value
                status = if (value) {
                    if (hasPassword) "Motor OpenCode ligado. Mande uma mensagem no chat."
                    else "Ligado, mas falta a senha: digite e salve acima."
                } else "Motor OpenCode desligado. Voltou o motor atual."
            })
        }
        if (status.isNotBlank()) Text(status, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}
