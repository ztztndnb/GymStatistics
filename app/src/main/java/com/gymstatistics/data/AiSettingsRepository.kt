package com.gymstatistics.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal const val DEFAULT_AI_ENDPOINT = "https://api.deepseek.com/chat/completions"
internal const val DEFAULT_AI_MODEL = "deepseek-flash"

internal data class AiProviderPreset(
    val id: String,
    val label: String,
    val endpoint: String,
    val defaultModel: String,
)

internal val AI_PROVIDER_PRESETS: List<AiProviderPreset> = listOf(
    AiProviderPreset(
        id = "deepseek",
        label = "DeepSeek",
        endpoint = DEFAULT_AI_ENDPOINT,
        defaultModel = DEFAULT_AI_MODEL,
    ),
    AiProviderPreset(
        id = "openai",
        label = "OpenAI",
        endpoint = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o-mini",
    ),
    AiProviderPreset(
        id = "claude",
        label = "Claude",
        endpoint = "https://api.anthropic.com/v1/messages",
        defaultModel = "claude-sonnet-4-5",
    ),
    AiProviderPreset(
        id = "gemini",
        label = "Gemini",
        endpoint = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
        defaultModel = "gemini-2.5-flash",
    ),
    AiProviderPreset(
        id = "grok",
        label = "Grok",
        endpoint = "https://api.x.ai/v1/chat/completions",
        defaultModel = "grok-2-vision-1212",
    ),
    AiProviderPreset(
        id = "glm",
        label = "GLM",
        endpoint = "https://open.bigmodel.cn/api/paas/v4/chat/completions",
        defaultModel = "glm-4v-flash",
    ),
    AiProviderPreset(
        id = "qwen",
        label = "Qwen",
        endpoint = "https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions",
        defaultModel = "qwen-vl-max",
    ),
)

internal fun isAnthropicEndpoint(endpoint: String): Boolean {
    val uri = runCatching { URI(endpoint.trim()) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    val path = (uri.rawPath ?: "").trimEnd('/').lowercase()
    return host == "api.anthropic.com" || path.endsWith("/messages")
}

internal fun findAiProviderPreset(endpoint: String): AiProviderPreset? {
    val normalized = runCatching { normalizeChatCompletionsEndpoint(endpoint) }.getOrNull() ?: return null
    val targetUri = runCatching { URI(normalized) }.getOrNull() ?: return null
    val targetHost = targetUri.host?.lowercase() ?: return null
    val targetPath = (targetUri.rawPath ?: "").trimEnd('/').lowercase()
    return AI_PROVIDER_PRESETS.firstOrNull { preset ->
        val presetUri = runCatching { URI(preset.endpoint) }.getOrNull() ?: return@firstOrNull false
        presetUri.host?.equals(targetHost, ignoreCase = true) == true &&
            (presetUri.rawPath ?: "").trimEnd('/').equals(targetPath, ignoreCase = true)
    }
}

internal fun normalizeChatCompletionsEndpoint(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return DEFAULT_AI_ENDPOINT
    val uri = runCatching { URI(trimmed) }.getOrNull()
        ?: throw IllegalArgumentException("接口地址格式无效")
    if (!uri.scheme.equals("https", ignoreCase = true)) {
        throw IllegalArgumentException("接口地址必须以 https:// 开头")
    }
    val host = uri.host?.takeIf(String::isNotBlank)
        ?: throw IllegalArgumentException("接口地址格式无效")
    val rawPath = (uri.rawPath ?: "").trimEnd('/')
    val isAnthropicHost = host.equals("api.anthropic.com", ignoreCase = true)
    val normalizedPath = when {
        rawPath.endsWith("/messages") -> rawPath
        isAnthropicHost && rawPath.isEmpty() -> "/v1/messages"
        isAnthropicHost && !rawPath.endsWith("/chat/completions") -> "$rawPath/messages"
        rawPath.isEmpty() -> "/chat/completions"
        rawPath.endsWith("/chat/completions") -> rawPath
        else -> "$rawPath/chat/completions"
    }
    val portPart = if (uri.port != -1) ":${uri.port}" else ""
    val queryPart = uri.rawQuery?.takeIf(String::isNotBlank)?.let { "?$it" }.orEmpty()
    return "https://$host$portPart$normalizedPath$queryPart"
}

internal fun deriveModelsEndpoint(raw: String): String {
    val trimmed = raw.trim()
    val target = if (trimmed.isEmpty()) DEFAULT_AI_ENDPOINT else trimmed
    val uri = runCatching { URI(target) }.getOrNull()
        ?: throw IllegalArgumentException("接口地址格式无效")
    if (!uri.scheme.equals("https", ignoreCase = true)) {
        throw IllegalArgumentException("接口地址必须以 https:// 开头")
    }
    val host = uri.host?.takeIf(String::isNotBlank)
        ?: throw IllegalArgumentException("接口地址格式无效")
    val rawPath = (uri.rawPath ?: "").trimEnd('/')
    val isAnthropicHost = host.equals("api.anthropic.com", ignoreCase = true)
    val modelsPath = when {
        rawPath.endsWith("/models") -> rawPath
        rawPath.endsWith("/chat/completions") -> rawPath.removeSuffix("/chat/completions") + "/models"
        rawPath.endsWith("/messages") -> rawPath.removeSuffix("/messages") + "/models"
        isAnthropicHost && rawPath.isEmpty() -> "/v1/models"
        rawPath.isEmpty() -> "/models"
        else -> "$rawPath/models"
    }
    val portPart = if (uri.port != -1) ":${uri.port}" else ""
    val queryPart = uri.rawQuery?.takeIf(String::isNotBlank)?.let { "?$it" }.orEmpty()
    return "https://$host$portPart$modelsPath$queryPart"
}

internal fun normalizeAiModel(raw: String): String =
    raw.trim().ifEmpty { DEFAULT_AI_MODEL }

class AiSettingsRepository(context: Context) {

    companion object {
        private const val PREFS = "ai_settings"
        private const val KEY_ALIAS = "gymstatistics_deepseek_key"
        private const val CIPHERTEXT = "api_key_ciphertext"
        private const val IV = "api_key_iv"
        private const val ENDPOINT = "api_endpoint"
        private const val MODEL = "api_model"
    }

    private val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getApiKey(): String? {
        val ciphertext = preferences.getString(CIPHERTEXT, null) ?: return null
        val iv = preferences.getString(IV, null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, decode(iv)))
            String(cipher.doFinal(decode(ciphertext)), StandardCharsets.UTF_8)
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun setApiKey(value: String) {
        if (value.isBlank()) {
            clearApiKey()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        preferences.edit()
            .putString(CIPHERTEXT, encode(cipher.doFinal(value.trim().toByteArray(StandardCharsets.UTF_8))))
            .putString(IV, encode(cipher.iv))
            .apply()
    }

    fun clearApiKey() {
        preferences.edit().remove(CIPHERTEXT).remove(IV).apply()
    }

    fun getEndpoint(): String {
        val stored = preferences.getString(ENDPOINT, null).orEmpty()
        return runCatching { normalizeChatCompletionsEndpoint(stored) }.getOrDefault(DEFAULT_AI_ENDPOINT)
    }

    fun setEndpoint(value: String): String {
        val normalized = normalizeChatCompletionsEndpoint(value)
        preferences.edit().putString(ENDPOINT, normalized).apply()
        return normalized
    }

    fun getModel(): String = normalizeAiModel(preferences.getString(MODEL, null).orEmpty())

    fun setModel(value: String): String {
        val normalized = normalizeAiModel(value)
        preferences.edit().putString(MODEL, normalized).apply()
        return normalized
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decode(value: String): ByteArray = Base64.decode(value, Base64.NO_WRAP)
}
