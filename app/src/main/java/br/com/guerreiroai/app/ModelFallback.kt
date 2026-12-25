package br.com.guerreiroai.app

import android.content.Context

/** Erro estruturado do provedor: a decisão de trocar usa o código, nunca o texto. */
class ProviderException(
    val httpCode: Int?,
    val kind: Kind,
    val retryAfterSeconds: Long? = null,
    message: String
) : Exception(message) {
    enum class Kind { HTTP, NETWORK, TIMEOUT, EMPTY, INVALID }
}

enum class FallbackAction { RETRY_SAME, SWITCH, STOP }

/**
 * Troca automática de modelo no estilo Hermes/OpenCode:
 * cadeia ordenada e curada de modelos de chat, erro pelo código HTTP,
 * modelo que falhou fica de molho (cooldown) e é pulado nas próximas.
 */
object ModelFallback {
    const val MAX_MODELS_PER_MESSAGE = 4

    /** Orçamento de tempo das tentativas de modelo numa etapa (ms). */
    const val STEP_BUDGET_MS = 90_000L
    /** Teto de uma tentativa: modelo de chat que não respondeu em 35s travou. */
    const val ATTEMPT_TIMEOUT_MS = 35_000L

    /** Quanto a próxima tentativa pode esperar, dado o já gasto na etapa. 0 = acabou. */
    fun attemptTimeoutMs(elapsedMs: Long): Long =
        minOf(ATTEMPT_TIMEOUT_MS, STEP_BUDGET_MS - elapsedMs).coerceAtLeast(0L)

    /** Cadeia curada por provedor: só modelos de CHAT, grátis/free-tier primeiro. */
    private val chains = mapOf(
        "openrouter" to listOf("openrouter/free"),
        "gemini" to listOf("gemini-flash-latest"),
        "groq" to listOf("openai/gpt-oss-20b", "llama-3.3-70b-versatile", "llama-3.1-8b-instant"),
        "nvidia" to listOf("google/gemma-3-12b-it", "meta/llama-3.1-8b-instruct"),
        "sambanova" to listOf("gpt-oss-120b", "Meta-Llama-3.3-70B-Instruct"),
        "cohere" to listOf("command-a-03-2025", "command-r7b-12-2024"),
        "cerebras" to listOf("gpt-oss-120b", "llama-3.3-70b"),
        "mistral" to listOf("mistral-small-latest", "open-mistral-nemo"),
        "hf" to listOf("openai/gpt-oss-20b"),
        "zai" to listOf("glm-4.5-flash")
    )

    private val nonChat = listOf(
        "tts", "image", "audio", "embedding", "embed", "live", "imagen", "veo",
        "whisper", "moderation", "rerank", "speech", "vision-encoder"
    )

    /** Modelo de chat de verdade: fora voz/imagem/embedding e preview instável. */
    fun isChatModel(modelId: String): Boolean {
        val id = modelId.lowercase()
        if (nonChat.any { id.contains(it) }) return false
        if (id.contains("preview") || id.contains("-exp")) return false
        return true
    }

    /**
     * Cadeia do provedor: curada primeiro; no OpenRouter entram também os
     * marcados `:free` da lista conhecida (filtrados para chat), sem varrer tudo.
     */
    /**
     * Cadeia VALIDADA contra a lista real de modelos da chave do usuário:
     * nome que não está na lista nunca é tentado (era a causa dos 404 em
     * sequência). Sem lista conhecida, só o principal curado. Compara
     * ignorando o prefixo models/ do Gemini e devolve o nome exato da lista.
     */
    /** Gemini automático: só flash/lite da lista da chave, nunca "pro"
     *  (pesado e com limite menor no grátis); lite vem antes de flash. */
    fun isGeminiAutoModel(modelId: String): Boolean {
        val id = modelId.removePrefix("models/").lowercase()
        if (!isChatModel(id)) return false
        if (Regex("(^|[-_/])pro([-_/]|$)").containsMatchIn(id)) return false
        return id.contains("flash") || id.contains("lite")
    }

    private fun geminiAutoOrder(models: List<String>): List<String> =
        models.filter { isGeminiAutoModel(it) }
            .distinctBy { it.removePrefix("models/").lowercase() }
            .sortedWith(compareBy(
                { if (it.contains("lite", true)) 0 else 1 },
                { if (it.contains("latest", true)) 0 else 1 }
            ))

    fun validatedChain(provider: Provider, known: List<String>): List<String> {
        if (known.isEmpty()) return chain(provider, known).take(1)
        if (provider.id == "gemini") {
            return geminiAutoOrder(known).take(MAX_MODELS_PER_MESSAGE)
                .ifEmpty { chain(provider, known).take(1) }
        }
        fun norm(id: String) = id.removePrefix("models/").lowercase()
        val byNorm = known.associateBy { norm(it) }
        val wanted = chain(provider, known) +
            known.filter {
                // "mini" como palavra, não substring: "gemini" contém "mini"
                // e isso deixava modelo pro entrar na cadeia.
                isChatModel(it) && (it.contains("flash", true) || it.contains("lite", true) ||
                    Regex("(^|[-_/])mini([-_/]|$)").containsMatchIn(it.lowercase()) ||
                    Providers.isFree(it))
            }
        return wanted.mapNotNull { byNorm[norm(it)] }
            .filter { isChatModel(it) }
            .distinct()
            .take(MAX_MODELS_PER_MESSAGE)
            .ifEmpty { chain(provider, known).take(1) }
    }

    /** Identidade normalizada: "gemini-flash-latest" e
     *  "models/gemini-flash-latest" são o mesmo modelo (cooldown e
     *  tentativas não podem tratar como dois). */
    fun modelKey(providerId: String, model: String): String =
        providerId + ":" + model.removePrefix("models/").lowercase()

    /** Mensagem final quando o limite (429) esgota os modelos. */
    fun accountLimitMessage(providerName: String): String =
        "Limite da sua conta no provedor $providerName atingido (429). " +
            "Trocar de modelo no mesmo provedor não resolve: adicione a chave de " +
            "outro provedor grátis em Configurações ou tente novamente mais tarde."

    fun chain(provider: Provider, known: List<String>): List<String> {
        val curated = chains[provider.id] ?: listOf(provider.model)
        val extra = when (provider.id) {
            "openrouter" -> known.filter { Providers.isFree(it) && isChatModel(it) }.take(3)
            // Gemini: os nomes válidos vêm da lista da própria chave
            // (com prefixo models/), nunca de nome chutado no código.
            "gemini" -> geminiAutoOrder(known).take(3)
            else -> emptyList()
        }
        val all = (curated + extra).filter { isChatModel(it) }
            .distinctBy { it.removePrefix("models/").lowercase() }
        return if (provider.id == "gemini" && extra.isNotEmpty()) geminiAutoOrder(all) else all
    }

    /**
     * Política por código (estilo Hermes):
     * 429/401/403/404/410/402 troca na hora; 5xx/timeout/rede/vazio tenta
     * 1x o mesmo e troca na 2ª falha; 400 troca de modelo (não repete o pedido
     * no mesmo); resto para e mostra o erro.
     */
    fun decide(error: ProviderException, alreadyRetriedSame: Boolean): FallbackAction {
        val code = error.httpCode
        return when {
            code in listOf(429, 401, 403, 404, 410, 402, 400) -> FallbackAction.SWITCH
            code != null && code in 500..599 ->
                if (alreadyRetriedSame) FallbackAction.SWITCH else FallbackAction.RETRY_SAME
            // Timeout já esperou o teto inteiro: repetir o mesmo dobra a espera.
            error.kind == ProviderException.Kind.TIMEOUT -> FallbackAction.SWITCH
            error.kind != ProviderException.Kind.HTTP ->
                if (alreadyRetriedSame) FallbackAction.SWITCH else FallbackAction.RETRY_SAME
            else -> FallbackAction.STOP
        }
    }

    /** Tempo de molho por tipo de falha. 404/410 sai de rotação por 30 dias. */
    fun cooldownMillis(error: ProviderException): Long = when (error.httpCode) {
        404, 410 -> 30L * 24 * 60 * 60 * 1000
        429 -> (error.retryAfterSeconds?.times(1000) ?: 5 * 60_000L).coerceIn(10_000L, 60 * 60_000L)
        401, 403, 402 -> 10 * 60_000L
        400 -> 60_000L
        else -> 60_000L
    }

    private fun prefs(c: Context) = c.getSharedPreferences("guerreiro_cooldown", Context.MODE_PRIVATE)
    private fun key(providerId: String, model: String) = modelKey(providerId, model)

    fun markCooldown(c: Context, providerId: String, model: String, error: ProviderException) {
        prefs(c).edit()
            .putLong(key(providerId, model), System.currentTimeMillis() + cooldownMillis(error))
            .apply()
    }

    fun inCooldown(c: Context, providerId: String, model: String, now: Long = System.currentTimeMillis()): Boolean =
        prefs(c).getLong(key(providerId, model), 0L) > now

    fun clearCooldown(c: Context, providerId: String, model: String) {
        prefs(c).edit().remove(key(providerId, model)).apply()
    }
}
