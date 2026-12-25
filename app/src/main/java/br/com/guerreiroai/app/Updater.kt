package br.com.guerreiroai.app

import android.content.Context
import android.content.Intent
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

    suspend fun check(currentVersionCode: Int): UpdateInfo? = withContext(Dispatchers.IO) {
        val connection = (URL(RELEASE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "GUERREIRO-AI")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Não consegui consultar atualizações (HTTP ${connection.responseCode}).")
            }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val body = json.optString("body", "")
            val remoteCode = Regex("versionCode\\s*=\\s*(\\d+)").find(body)
                ?.groupValues?.get(1)?.toIntOrNull() ?: return@withContext null
            if (remoteCode <= currentVersionCode) return@withContext null
            val assets = json.optJSONArray("assets") ?: return@withContext null
            var url: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                if (asset.optString("name") == "guerreiro-ai.apk") {
                    url = asset.optString("browser_download_url")
                }
            }
            url?.let { UpdateInfo(remoteCode, it) }
        } finally {
            connection.disconnect()
        }
    }

    /** Baixa o APK e abre o instalador do Android. */
    suspend fun downloadAndInstall(context: Context, info: UpdateInfo) {
        val file = withContext(Dispatchers.IO) {
            val target = File(context.cacheDir, "guerreiro-ai-update.apk")
            val connection = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "GUERREIRO-AI")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Falha ao baixar a atualização (HTTP ${connection.responseCode}).")
                }
                connection.inputStream.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            } finally {
                connection.disconnect()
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
