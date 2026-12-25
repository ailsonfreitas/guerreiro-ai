package br.com.guerreiroai.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Profile {
    const val MAX_NAME = 40
    private fun prefs(context: Context) = context.getSharedPreferences("guerreiro_profile", Context.MODE_PRIVATE)
    fun name(context: Context) = prefs(context).getString("name", "").orEmpty().take(MAX_NAME)
    fun save(context: Context, name: String) =
        prefs(context).edit().putString("name", name.trim().take(MAX_NAME)).apply()
}

/** "1 conversa", "2 conversas" — plural certo também para agente. */
internal fun plural(count: Int, singular: String, plural: String): String =
    "$count ${if (count == 1) singular else plural}"

@Composable
internal fun ProfileScreen(modifier: Modifier, sessions: Int, agents: Int, onSettings: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(Profile.name(context)) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("⚔️", fontSize = 56.sp)
        Text(if (name.isBlank()) "Seu perfil" else "Olá, ${name.trim()}", color = Color.White, fontSize = 22.sp)
        OutlinedTextField(
            name, { name = it.take(Profile.MAX_NAME); Profile.save(context, name) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Como quer ser chamado?") },
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
        )
        Text("${plural(sessions, "conversa", "conversas")}  •  ${plural(agents, "agente", "agentes")}", color = Color.LightGray)
        Button(onSettings, Modifier.fillMaxWidth()) { Text("Configurações") }
    }
}

/** Reconhecimento de voz dentro do app, mostrando o motivo quando falha. */
@Composable
internal fun MicButton(enabled: Boolean, onText: (String) -> Unit) {
    val context = LocalContext.current
    val deliver by rememberUpdatedState(onText)
    var listening by remember { mutableStateOf(false) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    fun warn(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun release() { recognizer?.destroy(); recognizer = null; listening = false }
    DisposableEffect(Unit) { onDispose { recognizer?.destroy() } }

    fun listen() {
        release()
        Voice.stop()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            warn("Este celular não tem reconhecimento de voz. Instale ou ative o app Google."); return
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    release()
                    if (!text.isNullOrBlank()) deliver(text)
                }
                override fun onError(error: Int) {
                    release()
                    warn(when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Não ouvi nada. Tente de novo."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Sem internet para a voz."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permita o microfone nos ajustes do Android."
                        else -> "Falha na voz (código $error)."
                    })
                }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR"))
        }
        listening = true
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) listen() else warn("Sem permissão do microfone. Ative em Ajustes > Apps > GUERREIRO AI.")
    }
    IconButton({
        if (listening) release()
        else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Icon(if (listening) Icons.Default.Stop else Icons.Default.Mic, if (listening) "Parar de ouvir" else "Falar",
            tint = if (listening) Color.Red else Color.LightGray, modifier = Modifier.size(22.dp))
    }
}
