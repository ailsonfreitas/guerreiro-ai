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

    /** Custo estimado de uma imagem anexada (visão costuma cobrar ~700–1.500 tokens). */
    const val IMAGE_TOKENS = 1_000

    fun estimate(text: String, imageCount: Int = 0): Int =
        (text.length + 2) / 3 + imageCount.coerceAtLeast(0) * IMAGE_TOKENS

    fun estimateAll(texts: Iterable<String>, imageCount: Int = 0): Int =
        texts.sumOf { estimate(it) } + imageCount.coerceAtLeast(0) * IMAGE_TOKENS

    /** Estima turnos contando a imagem anexada (sem contar o base64 como texto). */
    fun estimateTurns(turns: List<ChatTurn>): Int =
        turns.sumOf { estimate(it.content, if (it.imageDataUrl != null) 1 else 0) }

    /**
     * Percentual real do limite: pode passar de 100 (teto 999 só para não
     * estourar a tela), para a UI não fingir que travou em 100%.
     */
    fun percent(tokens: Int): Int =
        (tokens.coerceAtLeast(0).toLong() * 100 / LIMIT).toInt().coerceIn(0, 999)

    /** Verde normal, amarelo perto do limite, vermelho compactação necessária. */
    fun level(tokens: Int): Int = when {
        tokens >= COMPACT_AT -> 2
        tokens >= LIMIT * 7 / 10 -> 1
        else -> 0
    }

    /**
     * Precisa compactar? Sim perto do limite com histórico suficiente, e também
     * com poucas mensagens gigantes (tokens acima do limite já com
     * KEEP_RECENT+1 mensagens). Com KEEP_RECENT ou menos não há o que resumir
     * sem apagar o recente — aí o caminho é [trimToBudget], não compactação.
     */
    fun needsCompaction(tokens: Int, messageCount: Int): Boolean =
        tokens >= COMPACT_AT && messageCount > KEEP_RECENT &&
            (messageCount > KEEP_RECENT + 2 || tokens >= LIMIT)

    /**
     * Descarta os itens mais antigos até caber no orçamento, sempre mantendo os
     * [keepRecent] últimos (mesmo que eles sozinhos estourem o orçamento).
     */
    fun <T> trimToBudget(
        items: List<T>,
        budget: Int = LIMIT,
        keepRecent: Int = KEEP_RECENT,
        tokensOf: (T) -> Int
    ): List<T> {
        var total = items.sumOf(tokensOf)
        var start = 0
        while (items.size - start > keepRecent.coerceAtLeast(0) && total > budget) {
            total -= tokensOf(items[start])
            start++
        }
        return items.drop(start)
    }

    const val SUMMARY_PROMPT =
        "Resuma a conversa abaixo para o agente continuar exatamente de onde parou, sem perder nada importante. " +
            "Preserve: objetivo principal do usuário; instruções e decisões importantes; arquivos criados ou modificados; " +
            "tarefas concluídas e pendentes; erros encontrados e soluções tentadas; estado atual do trabalho. " +
            "Seja completo, mas conciso. Responda somente com o resumo, em português."
}
