package br.com.guerreiroai.app

/**
 * Orçamento interno de contexto do Guerreiro AI: 20.000 tokens estimados,
 * independente do provedor/modelo. Contagem aproximada e conservadora
 * (1 token a cada 3 caracteres), pois cada modelo tokeniza de um jeito.
 */
object ContextManager {
    const val LIMIT = 20_000
    const val COMPACT_AT = 16_000
    const val KEEP_RECENT = 6

    fun estimate(text: String): Int = (text.length + 2) / 3

    fun estimateAll(texts: Iterable<String>): Int = texts.sumOf { estimate(it) }

    fun percent(tokens: Int): Int = (tokens * 100 / LIMIT).coerceIn(0, 100)

    /** Verde normal, amarelo perto do limite, vermelho compactação necessária. */
    fun level(tokens: Int): Int = when {
        tokens >= COMPACT_AT -> 2
        tokens >= LIMIT * 7 / 10 -> 1
        else -> 0
    }

    const val SUMMARY_PROMPT =
        "Resuma a conversa abaixo para o agente continuar exatamente de onde parou, sem perder nada importante. " +
            "Preserve: objetivo principal do usuário; instruções e decisões importantes; arquivos criados ou modificados; " +
            "tarefas concluídas e pendentes; erros encontrados e soluções tentadas; estado atual do trabalho. " +
            "Seja completo, mas conciso. Responda somente com o resumo, em português."
}
