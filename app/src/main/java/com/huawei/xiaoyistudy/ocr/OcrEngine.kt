package com.huawei.xiaoyistudy.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.core.net.toUri
import com.baidu.paddle.lite.demo.ocr.Predictor
import com.baidu.paddle.lite.demo.ocr.XiaoyiOcrPredictor
import com.huawei.xiaoyistudy.config.AppConfig
import com.huawei.xiaoyistudy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Singleton wrapper around XiaoyiOcrPredictor.
 *
 * Usage:
 *   val text = OcrEngine.recognizeUri(context, imageUri)
 *
 * Pre-requisites (downloaded by Gradle `downloadOcrDeps` task):
 *   - app/src/main/assets/models/ch_PP-OCRv2/  (det_db.nb, rec_crnn.nb, cls.nb)
 *   - app/src/main/assets/labels/ppocr_keys_v1.txt
 *   - libNative.so (built by CMake from app/src/main/cpp/)
 */
object OcrEngine {
    private const val TAG = "OcrEngine"

    private const val MODEL_PATH  = "models/ch_PP-OCRv2"
    private const val MODEL_PATH_FALLBACK = "models"
    private const val LABEL_PATH  = "labels/ppocr_keys_v1.txt"
    private const val CPU_THREADS = 4
    private const val CPU_MODE    = "LITE_POWER_HIGH"
    private const val DET_LONG_SIZE = 960
    // Increased score threshold from 0.1 to 0.3 for better character confidence filtering
    private const val SCORE_THRESHOLD = 0.3f

    @Volatile private var predictor: XiaoyiOcrPredictor? = null
    @Volatile private var initError: String? = null

    /** Must be called once (e.g., in Application.onCreate or lazily before first use). */
    suspend fun init(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (predictor?.isLoaded == true) return@withContext true
        try {
            val hasLabel = runCatching {
                context.assets.open(LABEL_PATH).close(); true
            }.getOrDefault(false)
            if (!hasLabel) {
                throw IllegalStateException("Missing OCR label asset: $LABEL_PATH")
            }

            // Choose an existing model folder first; calling native init with a wrong
            // folder can abort the process before Java gets a chance to handle errors.
            val modelPath = when {
                hasModelAssets(context, MODEL_PATH) -> MODEL_PATH
                hasModelAssets(context, MODEL_PATH_FALLBACK) -> MODEL_PATH_FALLBACK
                else -> throw IllegalStateException(
                    "Missing OCR model assets under $MODEL_PATH or $MODEL_PATH_FALLBACK"
                )
            }
            val preparedModelDir = prepareModelDir(context, modelPath)

            val p = XiaoyiOcrPredictor()
            val ok = p.init(
                context.applicationContext,
                preparedModelDir,
                LABEL_PATH,
                0,             // useOpencl = 0
                CPU_THREADS,
                CPU_MODE,
                DET_LONG_SIZE,
                SCORE_THRESHOLD
            )
            if (ok) {
                predictor = p
                initError = null
                Logger.i(TAG, "PaddleOCR initialized successfully")
            } else {
                initError = "PaddleOCR init returned false – check model assets"
                Logger.e(TAG, initError!!)
            }
            ok
        } catch (e: Throwable) {
            initError = e.message ?: "Unknown init error"
            Logger.e(TAG, "PaddleOCR init failed", if (e is Exception) e else RuntimeException(e))
            false
        }
    }

    /**
     * Recognize text in an already-decoded [bitmap].
     * Useful for testing where the image is loaded from assets directly.
     */
    suspend fun recognizeBitmap(context: Context, bitmap: Bitmap): String =
        withContext(Dispatchers.IO) {
            if (predictor?.isLoaded != true) init(context)
            val p = predictor ?: throw IllegalStateException(
                "PaddleOCR not initialized: ${initError ?: "unknown"}"
            )
            val ready = ensureRgb8888(scaleBitmap(bitmap))
            val text = p.recognizeText(ready)
            if (text.isBlank()) throw IllegalStateException("OCR returned empty result")
            text
        }

    /**
     * Recognize text from [bitmap] without downscaling.
     * Intended for instrumentation tests where source images may be very wide.
     */
    suspend fun recognizeBitmapRaw(context: Context, bitmap: Bitmap): String =
        withContext(Dispatchers.IO) {
            if (predictor?.isLoaded != true) init(context)
            val p = predictor ?: throw IllegalStateException(
                "PaddleOCR not initialized: ${initError ?: "unknown"}"
            )
            val ready = ensureRgb8888(bitmap)
            val text = p.recognizeText(ready)
            if (text.isBlank()) throw IllegalStateException("OCR returned empty result")
            text
        }

    /** Recognize text in [imageUri]. Initializes the engine if needed. */
    suspend fun recognizeUri(context: Context, imageUri: String): String =
        withContext(Dispatchers.IO) {
            // Lazy init
            if (predictor?.isLoaded != true) {
                init(context)
            }
            val p = predictor ?: throw IllegalStateException(
                "PaddleOCR not initialized: ${initError ?: "unknown"}"
            )
            val bitmap = loadBitmap(context, imageUri)
                ?: throw IllegalStateException("Cannot load image: $imageUri")
            val text = p.recognizeText(bitmap)

            if (AppConfig.ENABLE_QUESTION_DETECTOR_HOOK) {
                runCatching {
                    val questionRects = QuestionDetector(context.applicationContext).detect(bitmap)
                    Logger.i(TAG, "QuestionDetector found ${questionRects.size} boxes")
                }.onFailure { hookErr ->
                    Logger.w(TAG, "QuestionDetector hook failed (${hookErr.message})")
                }
            }

            if (text.isBlank()) throw IllegalStateException("OCR returned empty result")
            text
        }

    /** Release native memory. Call from Application.onTerminate or when no longer needed. */
    fun release() {
        predictor?.releaseModel()
        predictor = null
    }

    /** Expose predictor as base type for advanced consumers that need structured OCR boxes. */
    fun getPredictor(): Predictor? = predictor

    // ── helpers ──────────────────────────────────────────────────────────────

    private fun loadBitmap(context: Context, uriString: String): Bitmap? {
        val uri = uriString.toUri()
        val raw = when (uri.scheme) {
            "content" -> context.contentResolver.openInputStream(uri)
                ?.use(BitmapFactory::decodeStream)
            "file"    -> BitmapFactory.decodeFile(uri.path)
            else      -> BitmapFactory.decodeFile(uriString)
        } ?: return null

        return ensureRgb8888(scaleBitmap(raw))
    }

    private fun scaleBitmap(src: Bitmap): Bitmap {
        val maxW = AppConfig.MAX_IMAGE_WIDTH
        val maxH = AppConfig.MAX_IMAGE_HEIGHT
        if (src.width <= maxW && src.height <= maxH) return src
        val ratioW = maxW.toFloat() / src.width
        val ratioH = maxH.toFloat() / src.height
        val ratio  = minOf(ratioW, ratioH)
        val matrix = Matrix().apply { postScale(ratio, ratio) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun ensureRgb8888(bmp: Bitmap): Bitmap {
        if (bmp.config == Bitmap.Config.ARGB_8888) return bmp
        return bmp.copy(Bitmap.Config.ARGB_8888, true)
    }

    private fun hasModelAssets(context: Context, basePath: String): Boolean {
        return runCatching {
            context.assets.open("$basePath/det_db.nb").close()
            context.assets.open("$basePath/rec_crnn.nb").close()
            context.assets.open("$basePath/cls.nb").close()
            true
        }.getOrDefault(false)
    }

    private fun prepareModelDir(context: Context, basePath: String): String {
        val targetDir = File(context.cacheDir, "paddle_ocr_models")
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        val modelFiles = listOf("det_db.nb", "rec_crnn.nb", "cls.nb")
        for (name in modelFiles) {
            val target = File(targetDir, name)
            context.assets.open("$basePath/$name").use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            if (!target.exists() || target.length() == 0L) {
                throw IllegalStateException("Failed to prepare model file: ${target.absolutePath}")
            }
        }
        return targetDir.absolutePath
    }
}



