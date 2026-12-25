package br.com.guerreiroai.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Executa comandos no Termux instalado, via intent oficial RUN_COMMAND. */
object TermuxRunner {
    const val PACKAGE = "com.termux"
    const val SETUP_COMMAND = "echo \"allow-external-apps=true\" >> ~/.termux/termux.properties"

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /**
     * Roda o comando e espera o resultado, com timeout: nunca trava para
     * sempre (o teste nas Configurações usa o padrão de 30s; o agente passa
     * 120s). No timeout ou no cancelamento, o comando pode continuar rodando
     * no Termux — não há como matá-lo daqui.
     */
    suspend fun run(context: Context, command: String, timeoutMs: Long = 30_000): String =
        withTimeoutOrNull(timeoutMs) { runAndWait(context, command) }
            ?: "O Termux não respondeu em ${timeoutMs / 1000} segundos. O comando foi " +
                "abandonado aqui, mas pode continuar rodando no Termux. Confira se ele " +
                "está aberto e liberado (allow-external-apps=true)."

    private suspend fun runAndWait(context: Context, command: String): String =
        suspendCancellableCoroutine { continuation ->
            val action = "br.com.guerreiroai.app.TERMUX_RESULT_${System.nanoTime()}"
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    try { ctx.unregisterReceiver(this) } catch (e: Exception) { }
                    val bundle = intent.getBundleExtra("result")
                    if (bundle == null) {
                        if (continuation.isActive) continuation.resume(
                            "O Termux respondeu sem resultado (bundle vazio). " +
                                "Confira se ele está atualizado e liberado (allow-external-apps=true).")
                        return
                    }
                    val stdout = bundle.getString("stdout").orEmpty()
                    val stderr = bundle.getString("stderr").orEmpty()
                    val exit = if (bundle.containsKey("exitCode"))
                        bundle.getInt("exitCode") else null
                    val err = if (bundle.containsKey("err")) bundle.getInt("err") else 0
                    val errmsg = bundle.getString("errmsg").orEmpty()
                    val output = buildString {
                        if (stdout.isNotBlank()) append(stdout.trim())
                        if (stderr.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append(stderr.trim())
                        }
                        if (err != 0 || errmsg.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append("[erro do Termux")
                            if (err != 0) append(" $err")
                            if (errmsg.isNotBlank()) append(": ${errmsg.trim()}")
                            append("]")
                        }
                        if (isEmpty()) append("(sem saída)")
                        if (exit != null) append("\n[código de saída: $exit]")
                    }
                    if (continuation.isActive) continuation.resume(output)
                }
            }
            // Cancelar (ou o timeout) desregistra o receiver; o comando em si
            // pode continuar rodando no Termux, sem como pará-lo daqui.
            continuation.invokeOnCancellation {
                try { context.unregisterReceiver(receiver) } catch (e: Exception) { }
            }
            try {
                val filter = IntentFilter(action)
                if (Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    context.registerReceiver(receiver, filter)
                }
                val resultIntent = Intent(action).setPackage(context.packageName)
                val pending = PendingIntent.getBroadcast(
                    context, action.hashCode(), resultIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                val intent = Intent().apply {
                    component = ComponentName(PACKAGE, "com.termux.app.RunCommandService")
                    setAction("com.termux.RUN_COMMAND")
                    putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
                    putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", command))
                    putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
                    putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
                    putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pending)
                }
                if (context.startService(intent) == null) {
                    try { context.unregisterReceiver(receiver) } catch (ignored: Exception) { }
                    if (continuation.isActive) continuation.resume(
                        "Não consegui falar com o Termux: o serviço de comandos não foi " +
                            "encontrado. Confira se ele está instalado e atualizado.")
                }
            } catch (e: Exception) {
                try { context.unregisterReceiver(receiver) } catch (ignored: Exception) { }
                if (continuation.isActive) {
                    continuation.resume("Não consegui falar com o Termux: " +
                        "${e.message ?: e.javaClass.simpleName}. " +
                        "Confira se ele está instalado e se a liberação foi feita.")
                }
            }
        }
}
