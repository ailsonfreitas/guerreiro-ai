package br.com.guerreiroai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * Memória permanente numa pasta escolhida pelo usuário (ex.: Documentos),
 * em Markdown, para abrir no Obsidian como um cofre ("cérebro").
 */
object MemoryVault {
    private const val PREFS = "guerreiro_memory"
    private const val KEY_URI = "vault_uri"
    const val FOLDER_NAME = "Guerreiro AI - Memoria"

    fun savedUri(context: Context): Uri? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URI, null)?.let { Uri.parse(it) }

    /** Guarda a pasta escolhida e cria a estrutura inicial do cofre. */
    fun setup(context: Context, treeUri: Uri): Boolean {
        return try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_URI, treeUri.toString()).apply()
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return false
            val vault = if (root.name == FOLDER_NAME) root
            else root.findFile(FOLDER_NAME)?.takeIf { it.isDirectory }
                ?: root.createDirectory(FOLDER_NAME) ?: return false
            writeIfAbsent(context, vault, "Inicio.md", """
                # Guerreiro AI — Cérebro

                Esta é a memória permanente do seu agente. Abra esta pasta no Obsidian
                para ver as notas e as ligações entre elas.

                - [[Memoria]] — o que o agente deve lembrar sempre
                - [[Agentes]] — agentes criados
                - As conversas ficam na pasta `Sessoes`
            """.trimIndent())
            writeIfAbsent(context, vault, "Memoria.md", """
                # Memoria

                Escreva aqui o que o Guerreiro deve lembrar em todas as conversas.
                Ele lê esta nota antes de responder.

                - Meu nome é Ailson.
            """.trimIndent())
            writeIfAbsent(context, vault, "Agentes.md", "# Agentes\n\n- [[Agente Principal]]\n")
            if (vault.findFile("Sessoes") == null) vault.createDirectory("Sessoes")
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun vaultDir(context: Context): DocumentFile? {
        val uri = savedUri(context) ?: return null
        val root = DocumentFile.fromTreeUri(context, uri) ?: return null
        return if (root.name == FOLDER_NAME) root
        else root.findFile(FOLDER_NAME)?.takeIf { it.isDirectory }
    }

    fun isReady(context: Context): Boolean = vaultDir(context) != null

    /** Texto da nota Memoria.md, para entrar no contexto do agente. */
    fun memoryText(context: Context): String {
        val vault = vaultDir(context) ?: return ""
        val file = vault.findFile("Memoria.md") ?: return ""
        return try {
            context.contentResolver.openInputStream(file.uri)
                ?.bufferedReader()?.use { it.readText() }?.takeLast(4000) ?: ""
        } catch (e: Exception) { "" }
    }

    /** Acrescenta um fato à Memoria.md, sem repetir. */
    fun remember(context: Context, fact: String): Boolean = runCatching {
        val file = vaultDir(context)!!.findFile("Memoria.md")!!
        val old = context.contentResolver.openInputStream(file.uri)!!.bufferedReader().use { it.readText() }
        val line = "- " + fact.replace("\n", " ").take(300)
        if (line !in old) context.contentResolver.openOutputStream(file.uri, "wt")!!.use {
            it.write((old.trimEnd() + "\n" + line + "\n").toByteArray())
        }
        true
    }.getOrDefault(false)

    /** Salva/atualiza a nota Markdown de uma sessão. */
    fun saveSession(context: Context, agentName: String, session: Session) {
        val vault = vaultDir(context) ?: return
        try {
            val dir = vault.findFile("Sessoes")?.takeIf { it.isDirectory }
                ?: vault.createDirectory("Sessoes") ?: return
            val safeTitle = session.title.replace(Regex("[\\\\/:*?\"<>|]"), "-").take(60)
            val name = "$safeTitle-${session.id}.md"
            val content = buildString {
                appendLine("# ${session.title}")
                appendLine()
                appendLine("Agente: [[$agentName]]")
                appendLine()
                session.messages.forEach { msg ->
                    appendLine(if (msg.role == "user") "**Você:**" else "**Guerreiro:**")
                    appendLine(msg.text)
                    appendLine()
                }
            }
            val existing = dir.findFile(name)
            val target = existing ?: dir.createFile("text/markdown", name) ?: return
            context.contentResolver.openOutputStream(target.uri, "wt")?.use {
                it.write(content.toByteArray())
            }
        } catch (e: Exception) {
            // Memória é complementar: nunca quebra a conversa.
        }
    }

    private fun writeIfAbsent(context: Context, dir: DocumentFile, name: String, content: String) {
        if (dir.findFile(name) != null) return
        val file = dir.createFile("text/markdown", name) ?: return
        context.contentResolver.openOutputStream(file.uri, "wt")?.use {
            it.write(content.toByteArray())
        }
    }
}
