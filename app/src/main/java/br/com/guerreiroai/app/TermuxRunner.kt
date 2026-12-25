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

    suspend fun run(context: Context, command: String): String =
        suspendCancellableCoroutine { continuation ->
            val action = "br.com.guerreiroai.app.TERMUX_RESULT_${System.nanoTime()}"
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    try { ctx.unregisterReceiver(this) } catch (e: Exception) { }
                    val bundle = intent.getBundleExtra("result")
                    val stdout = bundle?.getString("stdout").orEmpty()
                    val stderr = bundle?.getString("stderr").orEmpty()
                    val exit = bundle?.getInt("exitCode", -1) ?: -1
                    val output = buildString {
                        if (stdout.isNotBlank()) append(stdout.trim())
                        if (stderr.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append(stderr.trim())
                        }
                        if (isEmpty()) append("(sem saída, código $exit)")
                    }
                    if (continuation.isActive) continuation.resume(output)
                }
            }
            val filter = IntentFilter(action)
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, filter)
            }
            val resultIntent = Intent(action).setPackage(context.packageName)
            val pending = PendingIntent.getBroadcast(
                context, 0, resultIntent,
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
            try {
                context.startService(intent)
            } catch (e: Exception) {
                try { context.unregisterReceiver(receiver) } catch (ignored: Exception) { }
                if (continuation.isActive) {
                    continuation.resume("Não consegui falar com o Termux: ${e.message}. " +
                        "Confira se ele está instalado e se a liberação foi feita.")
                }
            }
            continuation.invokeOnCancellation {
                try { context.unregisterReceiver(receiver) } catch (e: Exception) { }
            }
        }
}
