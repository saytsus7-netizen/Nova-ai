package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiDirectClient"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PLACEHOLDER_KEY = "MY_GEMINI_API_KEY"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

sealed interface GeminiPart {
    data class Text(val text: String) : GeminiPart
    data class InlineData(val mimeType: String, val base64: String) : GeminiPart
}

data class ModelAttempt(
    val modelName: String,
    val thinkingLevel: String?,
    val timeoutMs: Long
)

class GeminiApiException(
    message: String,
    val isRetryable: Boolean = false,
    val isThinkingConfigError: Boolean = false,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

class GeminiDirectClient {

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun requireApiKey(): String {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        if (key.isBlank() || key == PLACEHOLDER_KEY) {
            throw GeminiApiException(
                "Gemini API key is missing. Add GEMINI_API_KEY in the Secrets panel in AI Studio (or .env) and rebuild the APK."
            )
        }
        return key
    }

    suspend fun streamTextWithFallback(
        models: List<ModelAttempt>,
        systemPrompt: String,
        parts: List<GeminiPart>,
        maxOutputTokens: Int = 4096,
        onPartialText: ((String) -> Unit)? = null
    ): String {
        val apiKey = requireApiKey()
        return runModelChain(models) { attempt, includeThinking ->
            val bodyJson = buildRequestJson(
                systemPrompt = systemPrompt,
                parts = parts,
                maxOutputTokens = maxOutputTokens,
                thinkingLevel = if (includeThinking) attempt.thinkingLevel else null
            )
            withTimeout(attempt.timeoutMs) {
                executeStreamRequest(apiKey, attempt.modelName, bodyJson, onPartialText)
            }
        }
    }

    suspend fun generateJsonWithFallback(
        models: List<ModelAttempt>,
        systemPrompt: String,
        parts: List<GeminiPart>,
        responseSchema: JSONObject,
        maxOutputTokens: Int = 4096
    ): String {
        val apiKey = requireApiKey()
        return runModelChain(models) { attempt, includeThinking ->
            val bodyJson = buildRequestJson(
                systemPrompt = systemPrompt,
                parts = parts,
                maxOutputTokens = maxOutputTokens,
                thinkingLevel = if (includeThinking) attempt.thinkingLevel else null,
                responseMimeType = "application/json",
                responseSchema = responseSchema
            )
            withTimeout(attempt.timeoutMs) {
                executeGenerateContentText(apiKey, attempt.modelName, bodyJson)
            }
        }
    }

    suspend fun generateImageWithFallback(
        models: List<String>,
        parts: List<GeminiPart>,
        timeoutMs: Long = 60_000L
    ): Bitmap {
        val apiKey = requireApiKey()
        val attempts = models.map { ModelAttempt(it, thinkingLevel = null, timeoutMs = timeoutMs) }
        return runModelChain(attempts) { attempt, _ ->
            val bodyJson = buildRequestJson(
                systemPrompt = null,
                parts = parts,
                maxOutputTokens = null,
                thinkingLevel = null,
                responseModalities = listOf("TEXT", "IMAGE")
            )
            withTimeout(attempt.timeoutMs) {
                executeGenerateContentImage(apiKey, attempt.modelName, bodyJson)
            }
        }
    }

    private suspend fun <T> runModelChain(
        models: List<ModelAttempt>,
        block: suspend (ModelAttempt, Boolean) -> T
    ): T {
        var lastError: Exception? = null
        for ((index, attempt) in models.withIndex()) {
            try {
                return try {
                    block(attempt, true)
                } catch (e: GeminiApiException) {
                    if (e.isThinkingConfigError && attempt.thinkingLevel != null) {
                        Log.w(TAG, "Model ${attempt.modelName} rejected thinkingLevel; retrying without it")
                        block(attempt, false)
                    } else {
                        throw e
                    }
                }
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                if (index < models.lastIndex) {
                    Log.w(TAG, "Model ${attempt.modelName} timed out; trying fallback", e)
                    lastError = e
                    continue
                }
                throw GeminiApiException("The request timed out. Please try again.", cause = e)
            } catch (e: GeminiApiException) {
                if (!e.isRetryable || index == models.lastIndex) {
                    throw e
                }
                Log.w(TAG, "Model ${attempt.modelName} failed (${e.message}); trying fallback")
                lastError = e
            } catch (e: IOException) {
                if (index < models.lastIndex) {
                    Log.w(TAG, "Network/IO issue on ${attempt.modelName}; trying fallback", e)
                    lastError = e
                    continue
                }
                throw GeminiApiException(
                    "Could not reach Gemini. Please check your internet connection and try again.",
                    cause = e
                )
            }
        }
        throw lastError ?: GeminiApiException("Gemini request failed. Please try again.")
    }

    private fun buildRequestJson(
        systemPrompt: String?,
        parts: List<GeminiPart>,
        maxOutputTokens: Int?,
        thinkingLevel: String?,
        responseMimeType: String? = null,
        responseSchema: JSONObject? = null,
        responseModalities: List<String>? = null
    ): JSONObject {
        val root = JSONObject()
        if (!systemPrompt.isNullOrBlank()) {
            root.put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemPrompt))
                )
            )
        }

        val partsArr = JSONArray()
        parts.forEach { part ->
            when (part) {
                is GeminiPart.Text -> partsArr.put(JSONObject().put("text", part.text))
                is GeminiPart.InlineData -> partsArr.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", part.mimeType)
                            .put("data", part.base64)
                    )
                )
            }
        }
        root.put(
            "contents",
            JSONArray().put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", partsArr)
            )
        )

        val genCfg = JSONObject()
        if (maxOutputTokens != null) {
            genCfg.put("maxOutputTokens", maxOutputTokens)
        }
        if (!thinkingLevel.isNullOrBlank()) {
            genCfg.put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
        }
        if (!responseMimeType.isNullOrBlank()) {
            genCfg.put("responseMimeType", responseMimeType)
        }
        if (responseSchema != null) {
            genCfg.put("responseSchema", responseSchema)
        }
        if (!responseModalities.isNullOrEmpty()) {
            genCfg.put("responseModalities", JSONArray(responseModalities))
        }
        if (genCfg.length() > 0) {
            root.put("generationConfig", genCfg)
        }
        return root
    }

    private suspend fun executeStreamRequest(
        apiKey: String,
        model: String,
        bodyJson: JSONObject,
        onPartialText: ((String) -> Unit)?
    ): String = withContext(Dispatchers.IO) {
        val url = "$GEMINI_BASE_URL/$model:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        val job = currentCoroutineContext()[Job]
        val cancelHandle = job?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string().orEmpty()
                    throw mapHttpError(response.code, model, errorBody)
                }
                val source = response.body?.source()
                    ?: throw GeminiApiException("Empty stream from Gemini.", isRetryable = true)

                val fullText = StringBuilder()
                val eventData = StringBuilder()
                var lastBlockOrFinish: String? = null

                while (!source.exhausted()) {
                    coroutineContext.ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (line.isBlank()) {
                        if (eventData.isNotEmpty()) {
                            lastBlockOrFinish = processSsePayload(
                                eventData.toString(),
                                fullText,
                                onPartialText
                            ) ?: lastBlockOrFinish
                            eventData.clear()
                        }
                    } else if (line.startsWith("data:")) {
                        val payload = line.removePrefix("data:").trim()
                        if (payload == "[DONE]" || payload.isEmpty()) continue
                        if (eventData.isNotEmpty()) eventData.append('\n')
                        eventData.append(payload)
                        // Gemini typically emits a complete JSON object per data line.
                        val parsedEarly = tryParseJsonObject(eventData.toString())
                        if (parsedEarly != null) {
                            lastBlockOrFinish = extractChunkText(
                                parsedEarly,
                                fullText,
                                onPartialText
                            ) ?: lastBlockOrFinish
                            eventData.clear()
                        }
                    }
                }
                if (eventData.isNotEmpty()) {
                    lastBlockOrFinish = processSsePayload(
                        eventData.toString(),
                        fullText,
                        onPartialText
                    ) ?: lastBlockOrFinish
                }

                val finalStr = fullText.toString().trim()
                if (finalStr.isBlank()) {
                    val reasonNote = lastBlockOrFinish?.let { " ($it)" }.orEmpty()
                    throw GeminiApiException(
                        "Gemini returned an empty response$reasonNote. Please try again.",
                        isRetryable = lastBlockOrFinish == null
                    )
                }
                finalStr
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    private suspend fun executeGenerateContentText(
        apiKey: String,
        model: String,
        bodyJson: JSONObject
    ): String = withContext(Dispatchers.IO) {
        val json = executeGenerateContentRaw(apiKey, model, bodyJson)
        val out = StringBuilder()
        val reason = extractChunkText(json, out, null)
        val result = out.toString().trim()
        if (result.isBlank()) {
            val reasonNote = reason?.let { " ($it)" }.orEmpty()
            throw GeminiApiException("Gemini returned an empty response$reasonNote.")
        }
        result
    }

    private suspend fun executeGenerateContentImage(
        apiKey: String,
        model: String,
        bodyJson: JSONObject
    ): Bitmap = withContext(Dispatchers.IO) {
        val json = executeGenerateContentRaw(apiKey, model, bodyJson)
        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val block = json.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            val detail = if (block.isNotBlank()) " ($block)" else ""
            throw GeminiApiException("Image generation returned no image$detail.")
        }
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: throw GeminiApiException("Image generation returned no image parts.")

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data") ?: continue
            val b64 = inline.optString("data", "")
            if (b64.isNotBlank()) {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bitmap != null) return@withContext bitmap
            }
        }
        val finishReason = candidates.optJSONObject(0)?.optString("finishReason").orEmpty()
        val suffix = if (finishReason.isNotBlank() && finishReason != "STOP") " ($finishReason)" else ""
        throw GeminiApiException("The image model returned no image$suffix.")
    }

    private suspend fun executeGenerateContentRaw(
        apiKey: String,
        model: String,
        bodyJson: JSONObject
    ): JSONObject {
        val url = "$GEMINI_BASE_URL/$model:generateContent"
        val request = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        val job = currentCoroutineContext()[Job]
        val cancelHandle = job?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw mapHttpError(response.code, model, raw)
                }
                return tryParseJsonObject(raw)
                    ?: throw GeminiApiException("Invalid response format from Gemini.")
            }
        } finally {
            cancelHandle?.dispose()
        }
    }

    private fun processSsePayload(
        payload: String,
        out: StringBuilder,
        onPartialText: ((String) -> Unit)?
    ): String? {
        val json = tryParseJsonObject(payload) ?: return null
        return extractChunkText(json, out, onPartialText)
    }

    private fun extractChunkText(
        json: JSONObject,
        out: StringBuilder,
        onPartialText: ((String) -> Unit)?
    ): String? {
        val blockReason = json.optJSONObject("promptFeedback")?.optString("blockReason")
            ?.takeIf { it.isNotBlank() }
        if (blockReason != null) {
            return "Blocked: $blockReason"
        }

        val candidates = json.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val cand = candidates.optJSONObject(0) ?: return null
        val parts = cand.optJSONObject("content")?.optJSONArray("parts")
        if (parts != null) {
            var appended = false
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val delta = part.optString("text", "")
                if (delta.isNotEmpty()) {
                    out.append(delta)
                    appended = true
                }
            }
            if (appended) {
                onPartialText?.invoke(out.toString())
            }
        }

        val finishReason = cand.optString("finishReason", "")
        return if (finishReason.isNotBlank() && finishReason != "STOP" && finishReason != "MAX_TOKENS") {
            finishReason
        } else {
            null
        }
    }

    private fun tryParseJsonObject(raw: String): JSONObject? = try {
        if (raw.isBlank()) null else JSONObject(raw)
    } catch (_: Exception) {
        null
    }

    private fun mapHttpError(code: Int, model: String, body: String): GeminiApiException {
        val errObj = tryParseJsonObject(body)?.optJSONObject("error")
        val msg = errObj?.optString("message").orEmpty().ifBlank { body.take(240) }
        val status = errObj?.optString("status").orEmpty()
        val low = "$msg $status".lowercase()

        if (code == 400 && ("thinking" in low || "thinkinglevel" in low)) {
            return GeminiApiException(msg, isRetryable = false, isThinkingConfigError = true)
        }

        if ("api key" in low || "api_key" in low || code == 401) {
            return GeminiApiException(
                "Your Gemini API key is invalid or unauthorized. Update GEMINI_API_KEY in AI Studio Secrets and rebuild the APK.",
                isRetryable = false
            )
        }

        if (code == 403) {
            return GeminiApiException(
                "Your Gemini API key does not have access to \"$model\": $msg",
                isRetryable = false
            )
        }

        if (code == 404 || "not found" in low || "not supported" in low) {
            return GeminiApiException(
                "Model \"$model\" is not available for your API key: $msg",
                isRetryable = true
            )
        }

        if (code == 429 || "quota" in low || "rate" in low || "resource_exhausted" in low) {
            val isHardQuotaZero = "limit: 0" in low || "billing" in low
            return GeminiApiException(
                if (isHardQuotaZero) {
                    "\"$model\" requires billing enabled on your Gemini API project ($msg)."
                } else {
                    "Gemini rate limit or quota exceeded. Wait a moment and try again."
                },
                isRetryable = true
            )
        }

        if (code >= 500 || "overloaded" in low || "unavailable" in low) {
            return GeminiApiException(
                "Gemini is temporarily busy ($code). Please try again.",
                isRetryable = true
            )
        }

        return GeminiApiException(
            if (msg.isNotBlank()) "Gemini error ($code): $msg" else "Gemini request failed ($code).",
            isRetryable = false
        )
    }

    companion object {
        fun bitmapToInlinePart(bitmap: Bitmap, maxDim: Int = 1024): GeminiPart.InlineData {
            val width = bitmap.width
            val height = bitmap.height
            val scaled = if (width <= maxDim && height <= maxDim) {
                bitmap
            } else {
                val scale = maxDim.toFloat() / maxOf(width, height).toFloat()
                Bitmap.createScaledBitmap(
                    bitmap,
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
            val stream = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, stream)
            val encoded = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
            return GeminiPart.InlineData(mimeType = "image/jpeg", base64 = encoded)
        }

        fun wavToInlinePart(wavBytes: ByteArray): GeminiPart.InlineData {
            val encoded = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
            return GeminiPart.InlineData(mimeType = "audio/wav", base64 = encoded)
        }
    }
}
