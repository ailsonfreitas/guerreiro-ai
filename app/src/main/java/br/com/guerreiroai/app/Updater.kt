package br.com.guerreiroai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val versionCode: Int, val downloadUrl: String)

/** Atualização pelo GitHub: lê a release "latest" do repositório público. */
object Updater {
    private const val RELEASE_URL =
        "https://api.github.com/repos/ailsonfreitas/guerreiro-ai/releases/tags/latest"

    /**
     * VersionCode instalado sem crash no Android 8/8.1 (API 26/27), onde
     * `longVersionCode` ainda não existe (chegou na API 28).
     */
    @Suppress("DEPRECATION")
    fun currentVersionCode(context: Context): Int {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
    }

    /** Lê `versionCode = N` do corpo da release; null se não estiver lá. */
    internal fun remoteVersionCode(releaseBody: String): Int? =
        Regex("""versionCode\s*=\s*(\d+)""").find(releaseBody)
            ?.groupValues?.get(1)?.toIntOrNull()

    suspend fun check(context: Context): UpdateInfo? = check(currentVersionCode(context))

    /**
     * Null só quando já está na versão mais recente. Release ilegível, sem
     * versionCode ou sem APK lança IllegalStateException — erro de leitura
     * nunca vira "já está atualizado".
     */
    suspend fun check(currentVersionCode: Int): UpdateInfo? = withContext(Dispatchers.IO) {
        val connection = (URL(RELEASE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "GUERREIRO-AI")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.errorStream?.close()
                throw IllegalStateException("Não consegui consultar atualizações (HTTP $code).")
            }
            val json = runCatching {
                JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            }.getOrElse {
                throw IllegalStateException("Não consegui ler a resposta de atualizações. Tente de novo.")
            }
            val remoteCode = remoteVersionCode(json.optString("body", ""))
                ?: throw IllegalStateException(
                    "Não consegui identificar a versão da atualização publicada. Tente de novo mais tarde."
                )
            if (remoteCode <= currentVersionCode) return@withContext null
            val assets = json.optJSONArray("assets")
            var url: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    if (asset.optString("name") == "guerreiro-ai.apk") {
                        url = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                    }
                }
            }
            val downloadUrl = url?.takeIf { it.startsWith("https://") }
                ?: throw IllegalStateException(
                    "Há uma versão nova, mas não encontrei o arquivo de instalação dela. Tente de novo mais tarde."
                )
            UpdateInfo(remoteCode, downloadUrl)
        } finally {
            connection.disconnect()
        }
    }

    /** O Android permite este app instalar APKs? (permissão "instalar apps desconhecidos") */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Baixa o APK e abre o instalador do Android. */
    suspend fun downloadAndInstall(context: Context, info: UpdateInfo) {
        if (!info.downloadUrl.startsWith("https://")) {
            throw IllegalStateException("Endereço de download da atualização inválido.")
        }
        // Sem permissão, o instalador nem abre: manda para a tela certa do
        // Android antes de baixar, e avisa para tocar de novo depois.
        if (!canInstall(context)) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            throw IllegalStateException(
                "Permita o GUERREIRO AI instalar atualizações na tela que abriu, volte aqui e toque em \"Baixar e instalar\" de novo."
            )
        }
        val file = withContext(Dispatchers.IO) {
            val target = File(context.cacheDir, "guerreiro-ai-update.apk")
            val connection = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "GUERREIRO-AI")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    connection.errorStream?.close()
                    throw IllegalStateException("Falha ao baixar a atualização (HTTP $code).")
                }
                connection.inputStream.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            } finally {
                connection.disconnect()
            }
            if (target.length() == 0L) {
                throw IllegalStateException("O download da atualização veio vazio. Tente de novo.")
            }
            target
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
