package com.gymstatistics.ai

import com.gymstatistics.data.DEFAULT_AI_ENDPOINT
import com.gymstatistics.data.DEFAULT_AI_MODEL
import com.gymstatistics.data.normalizeAiModel
import com.gymstatistics.data.normalizeChatCompletionsEndpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class DeepSeekFoodAnalyzerTest {

    @Test
    fun normalizesDefaultBaseAndFullEndpoints() {
        assertEquals(DEFAULT_AI_ENDPOINT, normalizeChatCompletionsEndpoint(""))
        assertEquals(DEFAULT_AI_ENDPOINT, normalizeChatCompletionsEndpoint("   "))
        assertEquals(
            "https://api.deepseek.com/chat/completions",
            normalizeChatCompletionsEndpoint("https://api.deepseek.com"),
        )
        assertEquals(
            "https://api.deepseek.com/chat/completions",
            normalizeChatCompletionsEndpoint("https://api.deepseek.com/"),
        )
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            normalizeChatCompletionsEndpoint("https://openrouter.ai/api/v1/"),
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            normalizeChatCompletionsEndpoint("https://api.openai.com/v1/chat/completions"),
        )
    }

    @Test
    fun rejectsNonHttpsAndMalformedEndpoints() {
        assertThrows(IllegalArgumentException::class.java) {
            normalizeChatCompletionsEndpoint("http://api.deepseek.com/chat/completions")
        }
        assertThrows(IllegalArgumentException::class.java) {
            normalizeChatCompletionsEndpoint("not a url")
        }
        assertThrows(IllegalArgumentException::class.java) {
            normalizeChatCompletionsEndpoint("https:///chat/completions")
        }
    }

    @Test
    fun normalizesModelNameWithDefaultFallback() {
        assertEquals(DEFAULT_AI_MODEL, normalizeAiModel(""))
        assertEquals(DEFAULT_AI_MODEL, normalizeAiModel("   "))
        assertEquals("gpt-4o-mini", normalizeAiModel("  gpt-4o-mini  "))
    }

    @Test
    fun extractsApiErrorDetailsFromJsonAndPlainText() {
        assertEquals(
            "Invalid API key provided",
            extractApiErrorMessage("""{"error":{"message":"Invalid API key provided","type":"invalid_request_error"}}"""),
        )
        assertEquals(
            "Model not found",
            extractApiErrorMessage("""{"message":"Model not found"}"""),
        )
        assertEquals(
            "rate limit exceeded",
            extractApiErrorMessage("rate limit\n  exceeded"),
        )
        assertNull(extractApiErrorMessage("<html><body>502 Bad Gateway</body></html>"))
        assertNull(extractApiErrorMessage("   "))
    }

    @Test
    fun formatsActionableHttpAndNetworkErrorMessages() {
        val unauth = formatHttpErrorMessage(401, """{"error":{"message":"Incorrect API key"}}""")
        assertTrue(unauth.contains("401"))
        assertTrue(unauth.contains("Incorrect API key"))

        assertTrue(formatHttpErrorMessage(402, "").contains("余额不足"))
        assertTrue(formatHttpErrorMessage(404, "").contains("不存在"))
        assertTrue(formatHttpErrorMessage(429, "").contains("限流"))
        assertTrue(formatHttpErrorMessage(503, "").contains("服务端"))

        assertTrue(formatNetworkErrorMessage(SocketTimeoutException("timeout")).contains("超时"))
        assertTrue(formatNetworkErrorMessage(UnknownHostException("host")).contains("无法连接"))
        assertTrue(formatNetworkErrorMessage(SSLHandshakeException("ssl")).contains("HTTPS"))
    }
}
