package br.com.guerreiroai.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelFallbackTest {
    private fun http(code: Int) =
        ProviderException(code, ProviderException.Kind.HTTP, null, "erro $code")

    @Test
    fun `limite chave e modelo ausente trocam na hora`() {
        listOf(429, 401, 403, 404, 410, 402, 400).forEach {
            assertEquals(FallbackAction.SWITCH, ModelFallback.decide(http(it), false))
        }
    }

    @Test
    fun `sobrecarga tenta o mesmo uma vez e depois troca`() {
        assertEquals(FallbackAction.RETRY_SAME, ModelFallback.decide(http(503), false))
        assertEquals(FallbackAction.SWITCH, ModelFallback.decide(http(503), true))
        val timeout = ProviderException(null, ProviderException.Kind.TIMEOUT, null, "timeout")
        // Timeout já esperou o teto: troca na hora, nunca repete o mesmo.
        assertEquals(FallbackAction.SWITCH, ModelFallback.decide(timeout, false))
        val empty = ProviderException(200, ProviderException.Kind.EMPTY, null, "vazio")
        assertEquals(FallbackAction.RETRY_SAME, ModelFallback.decide(empty, false))
    }

    @Test
    fun `erro desconhecido para e mostra`() {
        assertEquals(FallbackAction.STOP, ModelFallback.decide(http(418), false))
    }

    @Test
    fun `cooldown respeita tipo e retry-after`() {
        assertTrue(ModelFallback.cooldownMillis(http(404)) > ModelFallback.cooldownMillis(http(429)))
        val comRetry = ProviderException(429, ProviderException.Kind.HTTP, 120, "limite")
        assertEquals(120_000L, ModelFallback.cooldownMillis(comRetry))
        assertEquals(5 * 60_000L, ModelFallback.cooldownMillis(http(429)))
    }

    @Test
    fun `filtro de chat exclui voz imagem e preview`() {
        assertTrue(ModelFallback.isChatModel("gemini-2.5-flash"))
        assertFalse(ModelFallback.isChatModel("models/gemini-2.5-flash-preview-tts"))
        assertFalse(ModelFallback.isChatModel("gemini-2.0-flash-preview-image-generation"))
        assertFalse(ModelFallback.isChatModel("text-embedding-004"))
        assertFalse(ModelFallback.isChatModel("gemini-live-2.5-flash"))
    }

    @Test
    fun `cadeia do gemini e curada e so chat`() {
        val gemini = Providers.all.first { it.id == "gemini" }
        val chain = ModelFallback.chain(gemini, listOf("gemini-2.5-flash-preview-tts", "outro-modelo"))
        assertEquals("gemini-flash-latest", chain.first())
        assertTrue(chain.all { ModelFallback.isChatModel(it) })
        assertFalse(chain.contains("outro-modelo"))
    }
}

class ValidatedChainTest {
    @org.junit.Test
    fun `cadeia validada so tenta modelo que existe na lista da chave`() {
        val gemini = Providers.all.first { it.id == "gemini" }
        val known = listOf(
            "models/gemini-flash-latest",
            "models/gemini-2.5-flash",
            "models/gemini-2.5-flash-preview-tts"
        )
        val chain = ModelFallback.validatedChain(gemini, known)
        org.junit.Assert.assertTrue(chain.isNotEmpty())
        org.junit.Assert.assertTrue(chain.all { it in known })
        org.junit.Assert.assertFalse(chain.any { it.contains("tts") })
    }

    @org.junit.Test
    fun `sem lista conhecida nao inventa modelo alem do principal`() {
        val gemini = Providers.all.first { it.id == "gemini" }
        org.junit.Assert.assertEquals(
            listOf("gemini-flash-latest"),
            ModelFallback.validatedChain(gemini, emptyList())
        )
    }

    @Test
    fun orcamentoDaEtapaLimitaTentativas() {
        assertEquals(35_000L, ModelFallback.attemptTimeoutMs(0L))
        assertEquals(35_000L, ModelFallback.attemptTimeoutMs(35_000L))
        assertEquals(20_000L, ModelFallback.attemptTimeoutMs(70_000L))
        assertEquals(0L, ModelFallback.attemptTimeoutMs(90_000L))
        assertEquals(0L, ModelFallback.attemptTimeoutMs(200_000L))
    }
}

class GeminiChainTest {
    private val gemini = Providers.all.first { it.id == "gemini" }

    @Test
    fun `gemini automatico nunca inclui pro e lite vem antes de flash`() {
        val known = listOf(
            "models/gemini-pro-latest",
            "models/gemini-2.5-pro",
            "models/gemini-flash-latest",
            "models/gemini-2.5-flash",
            "models/gemini-2.5-flash-lite",
            "models/gemini-flash-lite-latest"
        )
        val chain = ModelFallback.validatedChain(gemini, known)
        assertTrue(chain.none { it.contains("pro") })
        assertTrue(chain.all { it.contains("flash") || it.contains("lite") })
        assertTrue(chain.first().contains("lite"))
        assertTrue(chain.indexOfFirst { it.contains("lite") } <
            chain.indexOfFirst { it.contains("flash") && !it.contains("lite") })
    }

    @Test
    fun `alias com prefixo models e o mesmo modelo no cooldown`() {
        assertEquals(
            ModelFallback.modelKey("gemini", "gemini-flash-latest"),
            ModelFallback.modelKey("gemini", "models/gemini-flash-latest")
        )
    }

    @Test
    fun `mensagem de limite aponta conta e outro provedor`() {
        val msg = ModelFallback.accountLimitMessage("Google Gemini")
        assertTrue(msg.contains("conta"))
        assertTrue(msg.contains("outro provedor grátis"))
        assertTrue(msg.contains("Configurações"))
    }
}
