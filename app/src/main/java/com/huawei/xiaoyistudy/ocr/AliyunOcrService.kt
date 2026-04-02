package com.huawei.xiaoyistudy.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.net.toUri
import com.aliyun.ocr_api20210707.Client
import com.aliyun.ocr_api20210707.models.RecognizeEduPaperOcrRequest
import com.aliyun.teaopenapi.models.Config
import com.huawei.xiaoyistudy.BuildConfig
import com.huawei.xiaoyistudy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/** A single OCR word/block box in image pixel coordinates. */
data class OcrWordBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val text: String = ""
)

data class AliyunOcrParsedResult(
    val content: String,
    val wordBoxes: List<OcrWordBox>
)

/**
 * Aliyun OCR wrapper for RecognizeEduPaperOcr.
 */
class AliyunOcrService(
    private val accessKeyId: String = BuildConfig.ALIYUN_ACCESS_KEY_ID,
    private val accessKeySecret: String = BuildConfig.ALIYUN_ACCESS_KEY_SECRET,
    private val endpoint: String = BuildConfig.ALIYUN_OCR_ENDPOINT
) {
    private companion object {
        const val TAG = "AliyunOcrService"
    }

    private val client: Client by lazy {
        val config = Config()
            .setAccessKeyId(accessKeyId)
            .setAccessKeySecret(accessKeySecret)
            .setEndpoint(endpoint)
        Client(config)
    }

    suspend fun recognizeUri(
        context: Context,
        imageUri: String,
        imageType: String = "photo",
        subject: String? = null
    ): String = withContext(Dispatchers.IO) {
        recognizeUriWithLayout(context, imageUri, imageType, subject).content
    }

    suspend fun recognizeUriWithLayout(
        context: Context,
        imageUri: String,
        imageType: String = "photo",
        subject: String? = null
    ): AliyunOcrParsedResult = withContext(Dispatchers.IO) {
        validateConfig()
        val imageBytes = loadImageBytes(context, imageUri)
        recognizeFromImageBytesWithLayout(imageBytes, imageType, subject)
    }

    private fun validateConfig() {
        if (accessKeyId.isBlank() || accessKeySecret.isBlank()) {
            throw IllegalStateException(
                "Missing Aliyun OCR credentials. Set ALIYUN_ACCESS_KEY_ID and ALIYUN_ACCESS_KEY_SECRET in local.properties."
            )
        }
    }

    private fun loadImageBytes(context: Context, imageUri: String): ByteArray {
        val uri = imageUri.toUri()
        val bitmap = when (uri.scheme) {
            "content" -> context.contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream)
            "file" -> BitmapFactory.decodeFile(uri.path)
            else -> BitmapFactory.decodeFile(imageUri)
        } ?: throw IllegalStateException("Cannot load image: $imageUri")

        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
        return stream.toByteArray()
    }

    private fun recognizeFromImageBytes(
        imageBytes: ByteArray,
        imageType: String,
        subject: String?
    ): String {
        if (imageBytes.isEmpty()) {
            throw IllegalStateException("Aliyun OCR image payload is empty")
        }

        val request = RecognizeEduPaperOcrRequest()
            .setBody(ByteArrayInputStream(imageBytes))
            .setImageType(imageType)
        if (!subject.isNullOrBlank()) {
            request.setSubject(subject)
        }

        val response = client.recognizeEduPaperOcr(request)
        val body = response.body
            ?: throw IllegalStateException("Aliyun OCR response body is null")

        val content = parseDataContent(body.data)
            .ifBlank {
                val bodyMap = body.toMap()
                findFirstNonBlankText(bodyMap["Data"]) 
            }

        if (content.isBlank()) {
            Logger.w(TAG, "Aliyun OCR response parsed but no content text found")
            throw IllegalStateException("Aliyun OCR returned empty content")
        }
        Logger.i(TAG, "Aliyun OCR recognized ${content.length} characters")
        return content
    }

    private fun findFirstNonBlankText(node: Any?): String {
        return when (node) {
            is Map<*, *> -> {
                val preferredKeys = listOf("content", "text", "value")
                for (key in preferredKeys) {
                    val value = node[key]
                    if (value is String && value.isNotBlank()) {
                        return value
                    }
                }
                for (value in node.values) {
                    val found = findFirstNonBlankText(value)
                    if (found.isNotBlank()) {
                        return found
                    }
                }
                ""
            }

            is List<*> -> {
                for (item in node) {
                    val found = findFirstNonBlankText(item)
                    if (found.isNotBlank()) {
                        return found
                    }
                }
                ""
            }

            is String -> if (node.isNotBlank()) node else ""
            else -> ""
        }
    }

    private fun parseDataContent(data: String?): String {
        if (data.isNullOrBlank()) return ""
        return runCatching {
            val json = JSONObject(data)
            val direct = json.optString("content")
            if (direct.isNotBlank()) {
                direct
            } else {
                findFromJsonObject(json)
            }
        }.getOrElse { data }
    }

    private fun findFromJsonObject(json: JSONObject): String {
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = json.opt(key)
            when (value) {
                is String -> if (value.isNotBlank()) return value
                is JSONObject -> {
                    val nested = findFromJsonObject(value)
                    if (nested.isNotBlank()) return nested
                }
                is JSONArray -> {
                    val nested = findFromJsonArray(value)
                    if (nested.isNotBlank()) return nested
                }
            }
        }
        return ""
    }

    private fun findFromJsonArray(array: JSONArray): String {
        for (index in 0 until array.length()) {
            val value = array.opt(index)
            when (value) {
                is String -> if (value.isNotBlank()) return value
                is JSONObject -> {
                    val nested = findFromJsonObject(value)
                    if (nested.isNotBlank()) return nested
                }
                is JSONArray -> {
                    val nested = findFromJsonArray(value)
                    if (nested.isNotBlank()) return nested
                }
            }
        }
        return ""
    }

    private fun recognizeFromImageBytesWithLayout(
        imageBytes: ByteArray,
        imageType: String,
        subject: String?
    ): AliyunOcrParsedResult {
        if (imageBytes.isEmpty()) {
            throw IllegalStateException("Aliyun OCR image payload is empty")
        }

        val request = RecognizeEduPaperOcrRequest()
            .setBody(ByteArrayInputStream(imageBytes))
            .setImageType(imageType)
        if (!subject.isNullOrBlank()) {
            request.setSubject(subject)
        }

        val response = client.recognizeEduPaperOcr(request)
        val body = response.body
            ?: throw IllegalStateException("Aliyun OCR response body is null")

        val data = body.data
        val content = parseDataContent(data)
            .ifBlank {
                val bodyMap = body.toMap()
                findFirstNonBlankText(bodyMap["Data"])
            }

        if (content.isBlank()) {
            Logger.w(TAG, "Aliyun OCR response parsed but no content text found")
            throw IllegalStateException("Aliyun OCR returned empty content")
        }

        val wordBoxes = parsePrismWordsInfo(data)
        Logger.i(TAG, "Aliyun OCR recognized ${content.length} chars, boxes=${wordBoxes.size}")
        return AliyunOcrParsedResult(content = content, wordBoxes = wordBoxes)
    }

    private fun parsePrismWordsInfo(data: String?): List<OcrWordBox> {
        if (data.isNullOrBlank()) return emptyList()
        return runCatching {
            val json = JSONObject(data)
            val words = json.optJSONArray("prism_wordsInfo") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until words.length()) {
                    val obj = words.optJSONObject(i) ?: continue
                    parseWordBox(obj)?.let { add(it) }
                }
            }
        }.getOrElse {
            emptyList()
        }
    }

    private fun parseWordBox(obj: JSONObject): OcrWordBox? {
        val text = obj.optString("word", obj.optString("text", ""))

        // 1) Preferred: polygon points in "pos" (array of points)
        val pos = obj.optJSONArray("pos")
        if (pos != null && pos.length() > 0) {
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = Float.MIN_VALUE
            var maxY = Float.MIN_VALUE

            for (i in 0 until pos.length()) {
                val p = pos.optJSONObject(i)
                if (p != null) {
                    val x = readNumber(p, "x") ?: continue
                    val y = readNumber(p, "y") ?: continue
                    minX = min(minX, x)
                    minY = min(minY, y)
                    maxX = max(maxX, x)
                    maxY = max(maxY, y)
                }
            }

            if (minX.isFinite() && minY.isFinite() && maxX > minX && maxY > minY) {
                return OcrWordBox(
                    left = minX.toInt(),
                    top = minY.toInt(),
                    right = maxX.toInt(),
                    bottom = maxY.toInt(),
                    text = text
                )
            }
        }

        // 2) Fallback: rect-like fields
        val left = readNumber(obj, "left") ?: readNumber(obj, "x")
        val top = readNumber(obj, "top") ?: readNumber(obj, "y")
        val right = readNumber(obj, "right")
        val bottom = readNumber(obj, "bottom")
        val width = readNumber(obj, "width") ?: readNumber(obj, "w")
        val height = readNumber(obj, "height") ?: readNumber(obj, "h")

        val rectLeft = left
        val rectTop = top
        val rectRight = when {
            right != null -> right
            left != null && width != null -> left + width
            else -> null
        }
        val rectBottom = when {
            bottom != null -> bottom
            top != null && height != null -> top + height
            else -> null
        }

        if (rectLeft != null && rectTop != null && rectRight != null && rectBottom != null &&
            rectRight > rectLeft && rectBottom > rectTop
        ) {
            return OcrWordBox(
                left = rectLeft.toInt(),
                top = rectTop.toInt(),
                right = rectRight.toInt(),
                bottom = rectBottom.toInt(),
                text = text
            )
        }

        return null
    }

    private fun readNumber(obj: JSONObject, key: String): Float? {
        if (!obj.has(key)) return null
        val raw = obj.opt(key) ?: return null
        return when (raw) {
            is Number -> raw.toFloat()
            is String -> raw.toFloatOrNull()
            else -> null
        }
    }
}
