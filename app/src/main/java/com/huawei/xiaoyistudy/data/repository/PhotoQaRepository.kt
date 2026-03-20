package com.huawei.xiaoyistudy.data.repository

import android.content.Context
import com.huawei.xiaoyistudy.config.ApiConfig
import com.huawei.xiaoyistudy.data.remote.ApiService
import com.huawei.xiaoyistudy.data.remote.SolveRequest
import com.huawei.xiaoyistudy.ocr.OcrEngine
import com.huawei.xiaoyistudy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    private val apiService: ApiService = ApiService.getInstance(),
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
        val payload = JSONObject()
            .put("question", questionText)
            .put("mode", "Q&A")
            .toString()

        val request = Request.Builder()
            .url("${ApiConfig.BASE_URL}ai/solve/stream")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("stream request failed: ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Empty stream response")
                val reader = BufferedReader(body.charStream())
                parseSse(reader) { delta -> emit(delta) }
            }
        } catch (streamErr: Throwable) {
            Logger.w(TAG, "SSE stream failed (${streamErr.message}), trying non-stream fallback")
            val fallback = withContext(Dispatchers.IO) {
                apiService.solveProblem(SolveRequest(imageBase64 = "", prompt = questionText))
            }
            val text = listOf(fallback.answer, fallback.explanation)
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
            text.chunked(16).forEach { chunk ->
                emit(chunk)
                delay(24)
            }
        }
    }.flowOn(Dispatchers.IO)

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

