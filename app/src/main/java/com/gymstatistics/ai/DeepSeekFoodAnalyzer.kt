package com.gymstatistics.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.gymstatistics.data.AppJson
import com.gymstatistics.data.DEFAULT_AI_ENDPOINT
import com.gymstatistics.data.DEFAULT_AI_MODEL
import com.gymstatistics.data.FoodAnalysisItem
import com.gymstatistics.data.FoodAnalysisRecord
import com.gymstatistics.data.applyExifOrientation
import com.gymstatistics.data.deriveModelsEndpoint
import com.gymstatistics.data.isAnthropicEndpoint
import com.gymstatistics.data.normalizeAiModel
import com.gymstatistics.data.normalizeChatCompletionsEndpoint
import com.gymstatistics.data.readExifOrientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.Instant
import java.util.UUID
import javax.net.ssl.SSLException

private const val MAX_ERROR_DETAIL_LENGTH = 160

internal fun extractApiErrorMessage(responseBody: String): String? {
    val trimmed = responseBody.trim()
    if (trimmed.isEmpty()) return null
    val parsed = runCatching { AppJson.json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
    if (parsed != null) {
        val nested = (parsed["error"] as? JsonObject)?.get("message") as? JsonPrimitive
        val directError = parsed["error"] as? JsonPrimitive
        val topMessage = parsed["message"] as? JsonPrimitive
        val detail = nested?.contentOrNull
            ?: directError?.contentOrNull
            ?: topMessage?.contentOrNull
        if (!detail.isNullOrBlank()) {
            return detail.trim().replace(Regex("\\s+"), " ").take(MAX_ERROR_DETAIL_LENGTH)
        }
    }
    if (trimmed.startsWith("<")) return null
    return trimmed.replace(Regex("\\s+"), " ").take(MAX_ERROR_DETAIL_LENGTH)
}

internal fun formatHttpErrorMessage(statusCode: Int, responseBody: String): String {
    val summary = when (statusCode) {
        401 -> "API Key 无效或已过期（HTTP 401）"
        402 -> "API 账户余额不足（HTTP 402）"
        403 -> "无权访问该模型或接口（HTTP 403）"
        404 -> "接口地址或模型名称不存在（HTTP 404）"
        429 -> "请求过于频繁或触发限流，请稍后再试（HTTP 429）"
        in 500..599 -> "AI 服务端暂时异常，请稍后重试（HTTP $statusCode）"
        else -> "AI 请求失败（HTTP $statusCode）"
    }
    val detail = extractApiErrorMessage(responseBody)
    return if (detail.isNullOrBlank()) summary else "$summary：$detail"
}

internal fun formatNetworkErrorMessage(error: Throwable): String = when (error) {
    is SocketTimeoutException -> "请求超时，请检查网络或稍后重试"
    is UnknownHostException -> "无法连接 AI 服务器，请检查网络或接口地址"
    is SSLException -> "安全连接（HTTPS）失败，请检查接口地址与网络环境"
    else -> error.message?.takeIf(String::isNotBlank) ?: "食物分析失败"
}

private const val ANTHROPIC_API_VERSION = "2023-06-01"

internal fun buildAnalyzeRequestBody(
    model: String,
    dataUri: String,
    isAnthropic: Boolean,
): String {
    if (isAnthropic) {
        val header = dataUri.substringBefore(";base64,", "data:image/jpeg")
        val mediaType = header.removePrefix("data:").ifBlank { "image/jpeg" }
        val base64Data = dataUri.substringAfter(";base64,", dataUri)
        val request = buildJsonObject {
            put("model", model)
            put("max_tokens", 2048)
            put("temperature", 0.1)
            put("system", FoodAnalysisPrompt.system)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "image")
                            put("source", buildJsonObject {
                                put("type", "base64")
                                put("media_type", mediaType)
                                put("data", base64Data)
                            })
                        })
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", "请分析这张食品图片，严格按照系统要求返回 JSON。")
                        })
                    })
                })
            })
        }
        return request.toString()
    }

    val request = buildJsonObject {
        put("model", model)
        put("temperature", 0.1)
        put("response_format", buildJsonObject { put("type", "json_object") })
        put("messages", buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", FoodAnalysisPrompt.system)
            })
            add(buildJsonObject {
                put("role", "user")
                put("content", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "text")
                        put("text", "请分析这张食品图片，严格按照系统要求返回 JSON。")
                    })
                    add(buildJsonObject {
                        put("type", "image_url")
                        put("image_url", buildJsonObject { put("url", dataUri) })
                    })
                })
            })
        })
    }
    return request.toString()
}

internal fun extractAssistantContent(responseText: String, isAnthropic: Boolean): String {
    val root = AppJson.json.parseToJsonElement(responseText).jsonObject
    val raw = if (isAnthropic) {
        root.getValue("content").jsonArray
            .mapNotNull { part ->
                val obj = part as? JsonObject ?: return@mapNotNull null
                (obj["text"] as? JsonPrimitive)?.contentOrNull
            }
            .joinToString("\n")
    } else {
        val message = root.getValue("choices").jsonArray.first()
            .jsonObject.getValue("message").jsonObject
        when (val contentEl = message.getValue("content")) {
            is JsonPrimitive -> contentEl.content
            is JsonArray -> contentEl.mapNotNull { part ->
                val obj = part as? JsonObject ?: return@mapNotNull null
                (obj["text"] as? JsonPrimitive)?.contentOrNull
            }.joinToString("\n")
            else -> throw IllegalArgumentException("Unsupported content format")
        }
    }
    val cleaned = raw
        .trim()
        .removePrefix("```json")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
    if (cleaned.startsWith("{") && cleaned.endsWith("}")) return cleaned
    val start = cleaned.indexOf('{')
    val end = cleaned.lastIndexOf('}')
    return if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
}

internal fun parseModelListResponse(responseBody: String): List<String> {
    val root = AppJson.json.parseToJsonElement(responseBody).jsonObject
    val array = (root["data"] as? JsonArray) ?: (root["models"] as? JsonArray)
        ?: throw IOException("接口返回格式不支持模型列表解析")
    return array.mapNotNull { element ->
        val obj = element as? JsonObject ?: return@mapNotNull null
        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["name"] as? JsonPrimitive)?.contentOrNull
            ?: return@mapNotNull null
        id.trim().removePrefix("models/").takeIf(String::isNotBlank)
    }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
}

class DeepSeekFoodAnalyzer(private val context: Context) {

    companion object {
        const val MODEL = "deepseek-flash"
        const val DEFAULT_ENDPOINT = DEFAULT_AI_ENDPOINT
        private const val MAX_IMAGE_SIDE = 1600
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 90_000
        private const val MODELS_READ_TIMEOUT_MS = 20_000
    }

    suspend fun analyze(
        uri: Uri,
        apiKey: String,
        endpoint: String = DEFAULT_ENDPOINT,
        model: String = MODEL,
    ): FoodAnalysisRecord = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "请先配置 API Key" }
        val targetEndpoint = normalizeChatCompletionsEndpoint(endpoint)
        val targetModel = normalizeAiModel(model)
        val anthropic = isAnthropicEndpoint(targetEndpoint)
        val dataUri = imageDataUri(uri)
        val requestBody = buildAnalyzeRequestBody(targetModel, dataUri, anthropic)

        val responseText = post(targetEndpoint, requestBody, apiKey, anthropic)
        val content = runCatching {
            extractAssistantContent(responseText, anthropic)
        }.getOrElse {
            throw IOException("模型返回格式异常，请确认该模型支持图片分析")
        }
        val result = runCatching {
            AppJson.json.decodeFromString(FoodAnalysisRecord.serializer(), content)
        }.getOrElse {
            throw IOException("模型返回内容无法解析为营养分析结果，请稍后重试或更换支持 JSON 输出的多模态模型")
        }.copy(id = UUID.randomUUID().toString(), createdAt = Instant.now().toString())
        validate(result)
        result
    }

    suspend fun fetchModels(
        apiKey: String,
        endpoint: String = DEFAULT_ENDPOINT,
    ): List<String> = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "请先输入或配置 API Key" }
        val modelsEndpoint = deriveModelsEndpoint(endpoint)
        val anthropic = isAnthropicEndpoint(endpoint) || isAnthropicEndpoint(modelsEndpoint)
        val responseText = get(modelsEndpoint, apiKey, anthropic)
        val models = runCatching { parseModelListResponse(responseText) }.getOrElse { error ->
            throw IOException(error.message ?: "无法解析模型列表响应", error)
        }
        if (models.isEmpty()) {
            throw IOException("未检测到可用模型，请检查接口地址或账号权限")
        }
        models
    }

    private fun applyAuthHeaders(connection: HttpURLConnection, apiKey: String, anthropic: Boolean) {
        if (anthropic) {
            connection.setRequestProperty("x-api-key", apiKey.trim())
            connection.setRequestProperty("anthropic-version", ANTHROPIC_API_VERSION)
        } else {
            connection.setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        }
        connection.setRequestProperty("Accept", "application/json")
    }

    private fun post(endpoint: String, body: String, apiKey: String, anthropic: Boolean): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            applyAuthHeaders(this, apiKey, anthropic)
            setRequestProperty("Content-Type", "application/json")
        }
        return try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (statusCode !in 200..299) {
                throw IOException(formatHttpErrorMessage(statusCode, response))
            }
            response
        } catch (e: IOException) {
            throw IOException(formatNetworkErrorMessage(e), e)
        } finally {
            connection.disconnect()
        }
    }

    private fun get(endpoint: String, apiKey: String, anthropic: Boolean): String {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = MODELS_READ_TIMEOUT_MS
            applyAuthHeaders(this, apiKey, anthropic)
        }
        return try {
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (statusCode !in 200..299) {
                throw IOException(formatHttpErrorMessage(statusCode, response))
            }
            response
        } catch (e: IOException) {
            throw IOException(formatNetworkErrorMessage(e), e)
        } finally {
            connection.disconnect()
        }
    }

    private fun imageDataUri(uri: Uri): String {
        val resolver = context.contentResolver
        val orientation = readExifOrientation(context, uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("无法读取图片")
        val sample = calculateSample(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("无法读取图片")
        val upright = applyExifOrientation(decoded, orientation)
        val scaled = scale(upright)
        val output = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, output)
        if (scaled !== upright) scaled.recycle()
        upright.recycle()
        return "data:image/jpeg;base64,${Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)}"
    }

    private fun calculateSample(width: Int, height: Int): Int {
        var sample = 1
        while (width / sample > MAX_IMAGE_SIDE * 2 || height / sample > MAX_IMAGE_SIDE * 2) sample *= 2
        return sample
    }

    private fun scale(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= MAX_IMAGE_SIDE) return bitmap
        val ratio = MAX_IMAGE_SIDE.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }

    private fun validate(result: FoodAnalysisRecord) {
        if (result.items.isEmpty()) throw IOException("模型没有返回可编辑的食物项目")
        result.items.forEach { item: FoodAnalysisItem ->
            if (item.name.isBlank()) throw IOException("模型返回了空的食物名称")
            if (item.weightG != null && item.weightG < 0) throw IOException("模型返回了无效重量")
            val nutrients = listOf(
                item.nutritionPer100g.energyKcal,
                item.nutritionPer100g.energyKj,
                item.nutritionPer100g.proteinG,
                item.nutritionPer100g.fatG,
                item.nutritionPer100g.carbohydrateG,
                item.nutritionPer100g.fiberG,
                item.nutritionPer100g.sugarsG,
                item.nutritionPer100g.sodiumMg,
                item.nutritionPer100g.cholesterolMg,
            )
            if (nutrients.any { it != null && (it < 0 || !it.isFinite()) }) {
                throw IOException("模型返回了无效营养数据")
            }
        }
    }
}
