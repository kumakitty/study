package com.huawei.xiaoyistudy.data.repository

import android.content.Context
import com.huawei.xiaoyistudy.BuildConfig
import com.huawei.xiaoyistudy.config.ApiConfig
import com.huawei.xiaoyistudy.ocr.OcrEngine
import com.huawei.xiaoyistudy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import java.util.concurrent.TimeUnit

class PhotoQaRepository(
    private val deepSeekApiUrl: String = BuildConfig.DEEPSEEK_API_URL,
    private val deepSeekApiKey: String = BuildConfig.DEEPSEEK_API_KEY,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(ApiConfig.CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(ApiConfig.READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(ApiConfig.WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()
) {
    private companion object {
        const val TAG = "PhotoQaRepository"
    }

    /**
     * Run PaddleOCR locally on [imageUri].
     * Falls back to the cloud OCR endpoint when the local engine is not ready.
     */
    fun recognizeWithPaddle(context: Context, imageUri: String): Flow<String> = flow {
        val text = runCatching {
            OcrEngine.recognizeUri(context, imageUri)
        }.getOrElse { localErr ->
            Logger.w(TAG, "Local OCR failed (${localErr.message}), trying cloud fallback")
            recognizeViaCloud(imageUri)
        }
        emit(text)
    }.flowOn(Dispatchers.IO)

    /** Cloud OCR fallback (original implementation). */
    private fun recognizeViaCloud(imageUri: String): String {
        // This path is only reached when the native engine is unavailable.
        // Return a placeholder so the UI doesn't stall; replace with a real
        // cloud OCR call if you have one available.
        throw IllegalStateException("Local OCR unavailable and no cloud OCR configured. imageUri=$imageUri")
    }

    fun streamSolve(questionText: String): Flow<String> = flow {
        try {
            if (deepSeekApiKey.isBlank()) {
                throw IllegalStateException("Missing DeepSeek API key. Set DEEPSEEK_API_KEY in local.properties.")
            }
            // 正确构造 messages 字段
            val messages = org.json.JSONArray().apply {
                put(org.json.JSONObject().apply {
                    put("role", "user")
                    put("content", questionText)
                })
            }
            val payload = org.json.JSONObject()
                .put("model", "deepseek-chat")
                .put("stream", true)
                .put("messages", messages)
                .toString()

            val request = Request.Builder()
                .url(deepSeekApiUrl)
                .addHeader("Authorization", "Bearer $deepSeekApiKey")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("DeepSeek request failed: ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Empty DeepSeek response")
                val reader = BufferedReader(body.charStream())
                // DeepSeek SSE/流式解析
                parseDeepSeekStream(reader) { delta -> emit(delta) }
            }
        } catch (streamErr: Throwable) {
            Logger.w(TAG, "DeepSeek stream failed (${streamErr.message})")
            emit("[DeepSeek 解析失败] ${streamErr.message}")
        }
    }.flowOn(Dispatchers.IO)
    /**
     * 解析 DeepSeek 流式输出（SSE 或 chunked）。
     * 按照 DeepSeek 的实际返回格式调整解析逻辑。
     */
    private suspend fun parseDeepSeekStream(reader: BufferedReader, emitDelta: suspend (String) -> Unit) {
        while (true) {
            val line = reader.readLine() ?: break
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload == "[DONE]") break
            if (payload.isBlank()) continue
            val json = JSONObject(payload)
            // DeepSeek 通常返回 choices[0].delta.content
            val delta = try {
                val choices = json.optJSONArray("choices")
                if (choices != null && choices.length() > 0) {
                    val deltaObj = choices.getJSONObject(0).optJSONObject("delta")
                    deltaObj?.optString("content") ?: ""
                } else ""
            } catch (_: Exception) { "" }
            if (delta.isNotEmpty()) emitDelta(delta)
        }
    }

    private suspend fun parseSse(reader: BufferedReader, emitDelta: suspend (String) -> Unit) {
        while (true) {
            val line = reader.readLine() ?: break
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload == "[DONE]") break
            if (payload.isBlank()) continue
            val json = JSONObject(payload)
            val delta = when {
                json.has("delta")   -> json.optString("delta")
                json.has("content") -> json.optString("content")
                json.has("answer")  -> json.optString("answer")
                else -> ""
            }
            if (delta.isNotEmpty()) emitDelta(delta)
        }
    }
}

