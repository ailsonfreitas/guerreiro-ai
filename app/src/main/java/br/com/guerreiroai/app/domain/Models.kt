package br.com.guerreiroai.app.domain

enum class CardKind { SEARCH, TERMINAL, MEMORY, THOUGHT, TOOL }
enum class ItemRole { USER, ASSISTANT, CARD, SYSTEM }

data class ChatItem(
    val id: String,
    val role: ItemRole,
    val text: String = "",
    val kind: CardKind? = null,
    val running: Boolean = false,
    val detail: String = "",
) {
    val cardLabel: String get() = when (kind) {
        CardKind.SEARCH -> if (running) "Pesquisando 🔍" else "Pesquisado 🔍"
        CardKind.TERMINAL -> "Terminal ⏣"
        CardKind.MEMORY -> "Memória 🧠"
        CardKind.THOUGHT -> "Pensamento"
        else -> "Ação"
    }
}

data class ModelInfo(val id: String, val provider: String = "", val name: String = id) {
    val label: String get() = if (provider.isBlank()) name else "$provider • $name"
}

data class SessionInfo(val id: String, val title: String = "Nova sessão", val updatedAt: Long = System.currentTimeMillis())

fun kindForTool(tool: String): CardKind {
    val t = tool.lowercase()
    return when {
        listOf("web", "search", "fetch", "browse", "navegar", "pesquis").any { it in t } -> CardKind.SEARCH
        listOf("bash", "shell", "terminal", "exec", "command").any { it in t } -> CardKind.TERMINAL
        listOf("memory", "memoria", "lembrar", "remember").any { it in t } -> CardKind.MEMORY
        listOf("think", "reason", "pensamento").any { it in t } -> CardKind.THOUGHT
        else -> CardKind.TOOL
    }
}

fun statusFor(kind: CardKind?): String = when (kind) {
    CardKind.SEARCH -> "Pesquisando 🔍..."
    CardKind.TERMINAL -> "Terminal ⏣..."
    CardKind.MEMORY -> "Memória 🧠..."
    else -> "Pensando..."
}
