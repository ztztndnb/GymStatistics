package com.gymstatistics.ai

import com.gymstatistics.data.AI_PROVIDER_PRESETS
import com.gymstatistics.data.AppJson
import com.gymstatistics.data.DEFAULT_AI_ENDPOINT
import com.gymstatistics.data.DEFAULT_AI_MODEL
import com.gymstatistics.data.deriveModelsEndpoint
import com.gymstatistics.data.findAiProviderPreset
import com.gymstatistics.data.isAnthropicEndpoint
import com.gymstatistics.data.normalizeAiModel
import com.gymstatistics.data.normalizeChatCompletionsEndpoint
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class DeepSeekFoodAnalyzerTest {

    @Test
    fun exposesAllSevenRequestedProviderPresets() {
        val ids = AI_PROVIDER_PRESETS.map { it.id }.toSet()
        assertEquals(setOf("openai", "claude", "gemini", "grok", "glm", "deepseek", "qwen"), ids)
        AI_PROVIDER_PRESETS.forEach { preset ->
            assertEquals(preset.endpoint, normalizeChatCompletionsEndpoint(preset.endpoint))
            assertEquals(preset.id, findAiProviderPreset(preset.endpoint)?.id)
            assertTrue(deriveModelsEndpoint(preset.endpoint).endsWith("/models"))
        }
    }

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
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            normalizeChatCompletionsEndpoint("https://api.anthropic.com"),
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            normalizeChatCompletionsEndpoint("https://api.anthropic.com/v1"),
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            normalizeChatCompletionsEndpoint("https://api.anthropic.com/v1/messages"),
        )
    }

    @Test
    fun derivesModelsEndpointForAllPresetAndBaseFormats() {
        assertEquals("https://api.deepseek.com/models", deriveModelsEndpoint(""))
        assertEquals("https://api.openai.com/v1/models", deriveModelsEndpoint("https://api.openai.com/v1/chat/completions"))
        assertEquals("https://api.openai.com/v1/models", deriveModelsEndpoint("https://api.openai.com/v1"))
        assertEquals("https://api.anthropic.com/v1/models", deriveModelsEndpoint("https://api.anthropic.com/v1/messages"))
        assertEquals("https://api.anthropic.com/v1/models", deriveModelsEndpoint("https://api.anthropic.com"))
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/openai/models",
            deriveModelsEndpoint("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"),
        )
        assertEquals("https://api.x.ai/v1/models", deriveModelsEndpoint("https://api.x.ai/v1/chat/completions"))
        assertEquals(
            "https://open.bigmodel.cn/api/paas/v4/models",
            deriveModelsEndpoint("https://open.bigmodel.cn/api/paas/v4/chat/completions"),
        )
        assertEquals(
            "https://dashscope.aliyuncs.com/compatible-mode/v1/models",
            deriveModelsEndpoint("https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions"),
        )
        assertEquals("https://api.openai.com/v1/models", deriveModelsEndpoint("https://api.openai.com/v1/models"))
    }

    @Test
    fun detectsAnthropicEndpointsAccurately() {
        assertTrue(isAnthropicEndpoint("https://api.anthropic.com/v1/messages"))
        assertTrue(isAnthropicEndpoint("https://api.anthropic.com/v1/models"))
        assertTrue(isAnthropicEndpoint("https://proxy.example.com/v1/messages"))
        assertFalse(isAnthropicEndpoint("https://api.openai.com/v1/chat/completions"))
        assertFalse(isAnthropicEndpoint("https://api.deepseek.com/chat/completions"))
    }

    @Test
    fun parsesOpenAiAnthropicAndGeminiModelListResponses() {
        val openAiJson = """{"object":"list","data":[{"id":"gpt-4o"},{"id":"gpt-4o-mini"},{"id":"gpt-4o"}]}"""
        assertEquals(listOf("gpt-4o", "gpt-4o-mini"), parseModelListResponse(openAiJson))

        val geminiOpenAiCompat = """{"data":[{"id":"models/gemini-2.5-pro"},{"id":"models/gemini-2.5-flash"}]}"""
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), parseModelListResponse(geminiOpenAiCompat))

        val geminiNative = """{"models":[{"name":"models/gemini-2.0-flash"},{"name":"models/gemini-2.5-flash"}]}"""
        assertEquals(listOf("gemini-2.0-flash", "gemini-2.5-flash"), parseModelListResponse(geminiNative))

        assertThrows(IOException::class.java) {
            parseModelListResponse("""{"unexpected":[]}""")
        }
    }

    @Test
    fun buildsRequestAndExtractsContentForOpenAiAndAnthropic() {
        val dataUri = "data:image/jpeg;base64,QUJD"

        val openAiBody = AppJson.json.parseToJsonElement(
            buildAnalyzeRequestBody("gpt-4o-mini", dataUri, isAnthropic = false),
        ).jsonObject
        assertEquals("gpt-4o-mini", openAiBody["model"]?.jsonPrimitive?.content)
        assertEquals("json_object", openAiBody["response_format"]?.jsonObject?.get("type")?.jsonPrimitive?.content)

        val anthropicBody = AppJson.json.parseToJsonElement(
            buildAnalyzeRequestBody("claude-sonnet-4-5", dataUri, isAnthropic = true),
        ).jsonObject
        assertEquals("claude-sonnet-4-5", anthropicBody["model"]?.jsonPrimitive?.content)
        assertTrue(anthropicBody["system"]?.jsonPrimitive?.content.orEmpty().isNotBlank())
        val imageBlock = anthropicBody["messages"]!!.jsonArray.first()
            .jsonObject["content"]!!.jsonArray.first().jsonObject
        assertEquals("image", imageBlock["type"]?.jsonPrimitive?.content)
        assertEquals("QUJD", imageBlock["source"]?.jsonObject?.get("data")?.jsonPrimitive?.content)

        val anthropicResponse = """{"content":[{"type":"text","text":"```json\n{\"foodName\":\"鸡胸肉\"}\n```"}]}"""
        assertEquals("""{"foodName":"鸡胸肉"}""", extractAssistantContent(anthropicResponse, isAnthropic = true))

        val openAiResponse = """{"choices":[{"message":{"content":"{\"foodName\":\"鸡胸肉\"}"}}]}"""
        assertEquals("""{"foodName":"鸡胸肉"}""", extractAssistantContent(openAiResponse, isAnthropic = false))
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
        assertThrows(IllegalArgumentException::class.java) {
            deriveModelsEndpoint("http://api.openai.com/v1/chat/completions")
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
