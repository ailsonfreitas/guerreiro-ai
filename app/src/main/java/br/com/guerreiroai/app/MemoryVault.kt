package br.com.guerreiroai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * Memória permanente numa pasta escolhida pelo usuário (ex.: Documentos),
 * em Markdown, para abrir no Obsidian como um cofre ("cérebro").
 * As funções devolvem Boolean (false = não conseguiu) em vez de falhar
 * em silêncio; quem chama decide se avisa o usuário.
 */
object MemoryVault {
    private const val PREFS = "guerreiro_memory"
    private const val KEY_URI = "vault_uri"
    const val FOLDER_NAME = "Guerreiro AI - Memoria"

    private val DEFAULT_MEMORY = """
        # Memoria

        Escreva aqui o que o Guerreiro deve lembrar em todas as conversas.
        Ele lê esta nota antes de responder.

        - Meu nome é Ailson.
    """.trimIndent()

    fun savedUri(context: Context): Uri? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_URI, null)?.let { Uri.parse(it) }

    /**
     * Valida a pasta e cria a estrutura inicial; só grava o novo endereço
     * depois que tudo deu certo, para uma troca inválida não apagar o
     * endereço que funcionava. Devolve false se não conseguiu.
     */
    fun setup(context: Context, treeUri: Uri): Boolean {
        return try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return false
            if (!root.exists() || !root.isDirectory || !root.canWrite()) return false
            val vault = if (root.name == FOLDER_NAME) root
            else root.findFile(FOLDER_NAME)?.takeIf { it.isDirectory }
                ?: root.createDirectory(FOLDER_NAME) ?: return false
            if (!vault.canWrite()) return false
            val created = writeIfAbsent(context, vault, "Inicio.md", """
                # Guerreiro AI — Cérebro

                Esta é a memória permanente do seu agente. Abra esta pasta no Obsidian
                para ver as notas e as ligações entre elas.

                - [[Memoria]] — o que o agente deve lembrar sempre
                - [[Agentes]] — agentes criados
                - As conversas ficam na pasta `Sessoes`
            """.trimIndent()) &&
                writeIfAbsent(context, vault, "Memoria.md", DEFAULT_MEMORY) &&
                writeIfAbsent(context, vault, "Agentes.md", "# Agentes\n\n- [[Agente Principal]]\n") &&
                (vault.findFile("Sessoes")?.isDirectory == true ||
                    vault.createDirectory("Sessoes") != null)
            if (!created) return false
            // Tudo certo: agora sim troca o endereço salvo e solta o antigo.
            val old = savedUri(context)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_URI, treeUri.toString()).apply()
            if (old != null && old != treeUri) runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    old,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun vaultDir(context: Context): DocumentFile? = runCatching {
        val uri = savedUri(context) ?: return null
        val root = DocumentFile.fromTreeUri(context, uri) ?: return null
        val vault = if (root.name == FOLDER_NAME) root
        else root.findFile(FOLDER_NAME)?.takeIf { it.isDirectory }
        vault?.takeIf { it.exists() && it.isDirectory }
    }.getOrNull()

    fun isReady(context: Context): Boolean = vaultDir(context) != null

    /**
     * Texto da nota Memoria.md, para entrar no contexto do agente.
     * Se a nota foi apagada, recria com o conteúdo inicial.
     */
    fun memoryText(context: Context): String {
        val vault = vaultDir(context) ?: return ""
        val file = vault.findFile("Memoria.md") ?: run {
            if (!writeIfAbsent(context, vault, "Memoria.md", DEFAULT_MEMORY)) return ""
            vault.findFile("Memoria.md") ?: return ""
        }
        return try {
            context.contentResolver.openInputStream(file.uri)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.takeLast(4000) ?: ""
        } catch (e: Exception) { "" }
    }

    /** Acrescenta um fato à Memoria.md, sem repetir. Recria a nota se sumiu. */
    fun remember(context: Context, fact: String): Boolean = runCatching {
        val clean = fact.trim()
        if (clean.isEmpty()) return false
        val vault = vaultDir(context) ?: return false
        val file = vault.findFile("Memoria.md")
            ?: vault.createFile("text/markdown", "Memoria.md") ?: return false
        val old = context.contentResolver.openInputStream(file.uri)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        val line = "- " + clean.replace("\n", " ").take(300)
        if (line !in old) {
            val stream = context.contentResolver.openOutputStream(file.uri, "wt")
                ?: return false
            stream.use {
                it.write((old.trimEnd() + "\n" + line + "\n").toByteArray(Charsets.UTF_8))
            }
        }
        true
    }.getOrDefault(false)

    private fun sessionFileName(session: Session): String {
        val safeTitle = session.title.replace(Regex("[\\\\/:*?\"<>|]"), "-")
            .replace("\n", " ").take(60)
        return "$safeTitle-${session.id}.md"
    }

    private fun sessionsDir(context: Context, create: Boolean): DocumentFile? {
        val vault = vaultDir(context) ?: return null
        return vault.findFile("Sessoes")?.takeIf { it.isDirectory }
            ?: if (create) vault.createDirectory("Sessoes") else null
    }

    /**
     * Salva/atualiza a nota Markdown de uma sessão e garante o agente no
     * índice Agentes.md. Devolve false se não conseguiu salvar a nota.
     */
    fun saveSession(context: Context, agentName: String, session: Session): Boolean {
        return try {
            val dir = sessionsDir(context, create = true) ?: return false
            val name = sessionFileName(session)
            val content = buildString {
                appendLine("# ${session.title.replace("\n", " ")}")
                appendLine()
                appendLine("Agente: [[${agentName.replace("\n", " ")}]]")
                appendLine()
                session.messages.forEach { msg ->
                    appendLine(if (msg.role == "user") "**Você:**" else "**Guerreiro:**")
                    appendLine(msg.text)
                    appendLine()
                }
            }
            val target = dir.findFile(name)
                ?: dir.createFile("text/markdown", name) ?: return false
            val stream = context.contentResolver.openOutputStream(target.uri, "wt")
                ?: return false
            stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
            updateAgentsIndex(context, agentName) // melhor esforço, não invalida a nota
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Apaga a nota Markdown da sessão (pelo nome atual ou, se o título mudou
     * desde o salvamento, pelo id no fim do nome). O nome do arquivo não
     * inclui o agente; [agentName] fica na assinatura para uso futuro.
     * Devolve true se a nota não existe mais; false se não há cofre ou a
     * exclusão falhou.
     */
    fun deleteSessionNote(context: Context, agentName: String, session: Session): Boolean {
        return try {
            if (vaultDir(context) == null) return false
            val dir = sessionsDir(context, create = false) ?: return true
            val file = dir.findFile(sessionFileName(session))
                ?: dir.listFiles().firstOrNull {
                    it.name?.endsWith("-${session.id}.md") == true
                }
                ?: return true // já não existia
            file.delete()
        } catch (e: Exception) {
            false
        }
    }

    /** Garante "- [[nome]]" no índice Agentes.md (cria o índice se sumiu). */
    fun updateAgentsIndex(context: Context, agentName: String): Boolean = runCatching {
        val name = agentName.replace("\n", " ").trim()
        if (name.isEmpty()) return false
        val vault = vaultDir(context) ?: return false
        val file = vault.findFile("Agentes.md")
            ?: vault.createFile("text/markdown", "Agentes.md") ?: return false
        val old = context.contentResolver.openInputStream(file.uri)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        val line = "- [[$name]]"
        if (line in old) return true
        val base = if (old.isBlank()) "# Agentes\n" else old.trimEnd() + "\n"
        val stream = context.contentResolver.openOutputStream(file.uri, "wt")
            ?: return false
        stream.use { it.write((base + line + "\n").toByteArray(Charsets.UTF_8)) }
        true
    }.getOrDefault(false)

    /** Cria a nota se não existir. Devolve false se não conseguiu criar/gravar. */
    private fun writeIfAbsent(
        context: Context, dir: DocumentFile, name: String, content: String
    ): Boolean {
        if (dir.findFile(name) != null) return true
        val file = dir.createFile("text/markdown", name) ?: return false
        val stream = context.contentResolver.openOutputStream(file.uri, "wt")
            ?: return false
        return try {
            stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
            true
        } catch (e: Exception) {
            false
        }
    }
}
