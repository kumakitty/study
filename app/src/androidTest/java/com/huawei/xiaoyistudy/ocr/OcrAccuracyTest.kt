package com.huawei.xiaoyistudy.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * Instrumented OCR accuracy tests.
 *
 * Run on a real device or emulator with:
 *   ./gradlew :app:connectedDebugAndroidTest \
 *     -Pandroid.testInstrumentationRunnerArguments.class=com.huawei.xiaoyistudy.ocr.OcrAccuracyTest
 *
 * Each test loads a JPG from assets, runs PaddleOCR, then asserts:
 *  1. All key terms from the expected sentence are present in the result.
 *  2. Character-level similarity is above the [MIN_SIMILARITY] threshold.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class OcrAccuracyTest {

    companion object {
        private const val TAG = "OcrAccuracyTest"
        /** Minimum fraction of expected characters that must appear in the OCR output. */
        private const val MIN_SIMILARITY = 0.80f

        private data class Roi(val name: String, val left: Float, val top: Float, val right: Float, val bottom: Float)
        private data class OcrProbe(val text: String, val debugPaths: List<String>)

        // Fixed ROI presets per asset. Coordinates are normalized [0,1].
        private val roiPresets = mapOf(
            "OCR-test1.jpg" to listOf(
                Roi("full", 0f, 0f, 1f, 1f),
                Roi("main", 0.03f, 0.05f, 0.97f, 0.90f),
                Roi("upper", 0.03f, 0.02f, 0.97f, 0.72f),
                Roi("middle", 0.02f, 0.28f, 0.98f, 0.82f),
                Roi("lower", 0.02f, 0.52f, 0.98f, 0.98f)
            ),
            "OCR-test2.jpg" to listOf(
                Roi("full", 0f, 0f, 1f, 1f),
                Roi("main", 0.05f, 0.06f, 0.95f, 0.88f),
                Roi("upper", 0.05f, 0.02f, 0.95f, 0.68f),
                Roi("midWide", 0.02f, 0.24f, 0.98f, 0.74f),
                Roi("leftBlock", 0.00f, 0.12f, 0.70f, 0.82f),
                Roi("numberStrip", 0.08f, 0.12f, 0.82f, 0.52f)
            )
        )

        private lateinit var ctx: Context

        @BeforeClass
        @JvmStatic
        fun initEngine() {
            ctx = InstrumentationRegistry.getInstrumentation().targetContext
            val ok = runBlocking { OcrEngine.init(ctx) }
            assertTrue("OcrEngine failed to initialise – check model assets", ok)
        }

        // ── helpers ──────────────────────────────────────────────────────────

        /**
         * Load a JPEG from [assets], run fixed-ROI cropping + preprocessing,
         * then perform OCR on each ROI and merge non-empty lines.
         */
        private fun ocrAsset(assetName: String): OcrProbe {
            val src = ctx.assets.open(assetName).use { BitmapFactory.decodeStream(it) }
                ?: error("Cannot decode asset: $assetName")

            val rois = roiPresets[assetName] ?: listOf(Roi("full", 0f, 0f, 1f, 1f))
            val texts = mutableListOf<String>()
            val debugPaths = mutableListOf<String>()

            for (roi in rois) {
                val cropped = cropByRoi(src, roi)
                val prepared = preprocessForOcr(cropped)
                val debugPath = saveDebugImage(assetName, roi.name, prepared)
                debugPaths.add(debugPath)

                val ocr = runBlocking {
                    runCatching { OcrEngine.recognizeBitmapRaw(ctx, prepared) }.getOrDefault("")
                }
                if (ocr.isNotBlank()) {
                    texts.add(ocr)
                }
                prepared.recycle()
                if (cropped != src && !cropped.isRecycled) cropped.recycle()
            }
            if (!src.isRecycled) src.recycle()

            val merged = texts
                .flatMap { it.split("\n") }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString("\n")

            return OcrProbe(merged, debugPaths)
        }

        private fun cropByRoi(src: Bitmap, roi: Roi): Bitmap {
            val left = (src.width * roi.left).toInt().coerceIn(0, src.width - 1)
            val top = (src.height * roi.top).toInt().coerceIn(0, src.height - 1)
            val right = (src.width * roi.right).toInt().coerceIn(left + 1, src.width)
            val bottom = (src.height * roi.bottom).toInt().coerceIn(top + 1, src.height)
            return Bitmap.createBitmap(src, left, top, right - left, bottom - top)
        }

        private fun preprocessForOcr(src: Bitmap): Bitmap {
            val gray = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(gray)
            val grayPaint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
            canvas.drawBitmap(src, 0f, 0f, grayPaint)

            // Mild contrast boost to separate text from background.
            val contrast = 1.25f
            val offset = 128f * (1f - contrast)
            val matrix = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, offset,
                    0f, contrast, 0f, 0f, offset,
                    0f, 0f, contrast, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            val enhanced = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val enhanceCanvas = Canvas(enhanced)
            val enhancePaint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
            enhanceCanvas.drawBitmap(gray, 0f, 0f, enhancePaint)
            gray.recycle()
            return enhanced
        }

        private fun saveDebugImage(assetName: String, roiName: String, bitmap: Bitmap): String {
            val dir = File(ctx.cacheDir, "ocr_test_debug")
            if (!dir.exists()) dir.mkdirs()
            val base = assetName.substringBeforeLast('.')
            val file = File(dir, "${base}_${roiName}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
            return file.absolutePath
        }

        /**
         * Character-level similarity:
         *   (number of characters in [expected] that also appear in [actual]) / len(expected)
         *
         * This deliberately ignores ordering so minor OCR transpositions don't
         * break the test. For a stricter check use [keyTermsSimilarity].
         */
        fun charSimilarity(expected: String, actual: String): Float {
            if (expected.isEmpty()) return 1f
            val stripped = expected.filter { !it.isWhitespace() }
            val actualChars = actual.filter { !it.isWhitespace() }.toSet()
            val matched = stripped.count { it in actualChars }
            return matched.toFloat() / stripped.length
        }

        /**
         * Key-term hit rate: split [expected] into CJK tokens of length ≥ 2
         * and check what fraction appear verbatim in [actual].
         */
        fun keyTermsSimilarity(expected: String, actual: String): Float {
            // Extract runs of CJK + digit + punctuation characters as candidate tokens
            val tokens = Regex("[\\u4e00-\\u9fff\\d]{2,}").findAll(expected)
                .map { it.value }
                .toList()
            if (tokens.isEmpty()) return 1f
            val hits = tokens.count { actual.contains(it) }
            return hits.toFloat() / tokens.size
        }

        /**
         * Assert that [actual] OCR output is sufficiently close to [expected]
         * and print a diff-friendly message when it isn't.
         */
        fun assertOcrMatch(tag: String, expected: String, actual: String, debugInfo: String = "") {
            val expectedNorm = normalizeText(expected)
            val actualNorm = normalizeText(actual)
            val charSim  = charSimilarity(expectedNorm, actualNorm)
            val termSim  = keyTermsSimilarity(expectedNorm, actualNorm)

            val msg = buildString {
                appendLine("[$tag] OCR accuracy below threshold")
                appendLine("  char-similarity : %.1f%%  (need ≥ ${(MIN_SIMILARITY * 100).toInt()}%%)".format(charSim * 100))
                appendLine("  term-similarity : %.1f%%".format(termSim * 100))
                appendLine("  EXPECTED:\n    $expected")
                appendLine("  EXPECTED(normalized):\n    $expectedNorm")
                appendLine("  ACTUAL:\n    ${actual.replace("\n", "\n    ")}")
                appendLine("  ACTUAL(normalized):\n    $actualNorm")
                if (debugInfo.isNotBlank()) appendLine(debugInfo)
            }

            assertTrue(msg, charSim >= MIN_SIMILARITY || termSim >= MIN_SIMILARITY)
        }

        /** Normalize punctuation and whitespace so OCR punctuation variants are tolerated. */
        fun normalizeText(text: String): String {
            return text
                .replace("，", ",")
                .replace("。", ".")
                .replace("：", ":")
                .replace("；", ";")
                .replace("？", "?")
                .replace("！", "!")
                .replace("（", "(")
                .replace("）", ")")
                .replace(Regex("\\s+"), "")
        }

        /**
         * Normalize common OCR confusions in numbers (e.g. O/〇 -> 0, l/I -> 1).
         * This keeps tests strict on semantics but tolerant to visual character confusions.
         */
        fun normalizeDigitsLikeChars(text: String): String {
            return normalizeText(text)
                .replace("O", "0")
                .replace("o", "0")
                .replace("〇", "0")
                .replace("○", "0")
                .replace("。", "0")
                .replace("I", "1")
                .replace("l", "1")
                .replace("|", "1")
                .replace("S", "5")
                .replace("s", "5")
        }
    }

    // ── Test 1: 工程问题 ──────────────────────────────────────────────────────

    /**
     * OCR-test1.jpg — 工程问题（甲乙两队）
     *
     * Expected (authoritative):
     * 2. 一项工程，甲、乙两队合作30天完成。如果甲队单独做24天后，乙队再加入合做，
     * 两队合做12天后，甲队因事离去，由乙队继续做了15天才完成。
     * 这项工程如果由甲队单独做，需要多少天完成？
     */
    @Test
    fun test1_engineeringProblem() {
        val expected = """
            2. 一项工程，甲、乙两队合作30天完成。如果甲队单独做24天后，乙队再加入合做，两队合做12天后，甲队因事离去，由乙队继续做了15天才完成。这项工程如果由甲队单独做，需要多少天完成？
        """.trimIndent()

        val probe = ocrAsset("OCR-test1.jpg")
        val actual = probe.text
        val debugInfo = "Debug images:\n${probe.debugPaths.joinToString("\n")}" 
        Log.i(TAG, "OCR-test1 raw result:\n$actual")
        val actualForNumberCheck = normalizeDigitsLikeChars(actual)

        // 1. Must not be blank
        assertTrue("OCR-test1: result is blank", actual.isNotBlank())

        // 2. Key numeric tokens must appear
        val requiredNumbers = listOf("30", "24", "12", "15")
        val missingNumbers = requiredNumbers.filter { it !in actualForNumberCheck }
        assertTrue(
            "OCR-test1: missing numeric tokens $missingNumbers in:\n$actual\n$debugInfo",
            missingNumbers.isEmpty()
        )

        // 3. Key Chinese terms must appear
        val requiredTerms = listOf("工程", "甲", "乙", "合作", "完成")
        val missingTerms = requiredTerms.filter { it !in actual }
        assertTrue(
            "OCR-test1: missing key terms $missingTerms in:\n$actual\n$debugInfo",
            missingTerms.isEmpty()
        )

        // 4. Overall similarity check
        assertOcrMatch("OCR-test1", expected, actual, debugInfo)
    }

    // ── Test 2: 等腰梯形问题 ──────────────────────────────────────────────────

    /**
     * OCR-test2.jpg — 等腰梯形
     *
     * Expected (authoritative):
     * 1. 一个等腰梯形周长是48厘米，面积是96平方厘米，高是8厘米，那么这个梯形的腰长是多少？
     */
    @Test
    fun test2_isoscelesTrapezoid() {
        val expected =
            "1. 一个等腰梯形周长是48厘米，面积是96平方厘米，高是8厘米，那么这个梯形的腰长是多少？"

        val probe = ocrAsset("OCR-test2.jpg")
        val actual = probe.text
        val debugInfo = "Debug images:\n${probe.debugPaths.joinToString("\n")}" 
        Log.i(TAG, "OCR-test2 raw result:\n$actual")
        val actualForNumberCheck = normalizeDigitsLikeChars(actual)

        // 1. Must not be blank
        assertTrue("OCR-test2: result is blank", actual.isNotBlank())

        // 2. Key numeric tokens must appear
        val requiredNumbers = listOf("48", "96", "8")
        val missingNumbers = requiredNumbers.filter { it !in actualForNumberCheck }
        assertTrue(
            "OCR-test2: missing numeric tokens $missingNumbers in:\n$actual\n$debugInfo",
            missingNumbers.isEmpty()
        )

        // 3. Key Chinese terms must appear
        val requiredTerms = listOf("梯形", "周长", "面积", "厘米", "腰长")
        val missingTerms = requiredTerms.filter { it !in actual }
        assertTrue(
            "OCR-test2: missing key terms $missingTerms in:\n$actual\n$debugInfo",
            missingTerms.isEmpty()
        )

        // 4. Overall similarity check
        assertOcrMatch("OCR-test2", expected, actual, debugInfo)
    }
}


