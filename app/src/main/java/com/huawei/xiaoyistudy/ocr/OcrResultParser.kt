package com.huawei.xiaoyistudy.ocr

/**
 * Parses the raw `outputResult` string produced by [Predictor] after a successful
 * [Predictor.runModel] call.
 *
 * Raw format (one *block* repeats N times):
 * ```
 * <n>: Det: (x1,y1) (x2,y2) ...
 *  Rec: 识别文字,confidence Cls: clsLabel,clsConfidence
 * ```
 *
 * All methods are pure functions (no Android deps) so they can be exercised in
 * plain JVM unit tests without Robolectric or a device.
 */
object OcrResultParser {

    data class OcrBlock(
        val text: String,
        val confidence: Float
    )

    /**
     * Extract all recognized text blocks from [outputResult].
     * Only blocks whose confidence meets [minConfidence] are included.
     */
    fun parseBlocks(outputResult: String, minConfidence: Float = 0f): List<OcrBlock> {
        val blocks = mutableListOf<OcrBlock>()
        for (line in outputResult.split("\n")) {
            val trimmed = line.trim()
            if (!trimmed.startsWith("Rec:")) continue

            // "Rec: 文字,0.95 Cls: 0,0.99"
            var content = trimmed.removePrefix("Rec:").trim()

            // Strip " Cls: ..." suffix
            val clsIndex = content.lastIndexOf(" Cls: ")
            if (clsIndex >= 0) content = content.substring(0, clsIndex).trim()

            // The last ",<float>" is the confidence value
            val lastComma = content.lastIndexOf(',')
            val confidence: Float
            val text: String
            if (lastComma >= 0) {
                val confStr = content.substring(lastComma + 1).trim()
                confidence = confStr.toFloatOrNull() ?: 0f
                text = content.substring(0, lastComma).trim()
            } else {
                confidence = 0f
                text = content
            }

            if (text.isNotEmpty() && confidence >= minConfidence) {
                blocks.add(OcrBlock(text, confidence))
            }
        }
        return blocks
    }

    /**
     * Return a single clean text string (newline-separated blocks) suitable for
     * passing to the LLM, matching the original [XiaoyiOcrPredictor.recognizeText] behaviour.
     */
    fun toPlainText(outputResult: String, minConfidence: Float = 0f): String =
        parseBlocks(outputResult, minConfidence)
            .joinToString("\n") { it.text }

    /**
     * Convenience: average confidence of all recognized blocks.
     * Returns 0.0 if there are no recognized blocks.
     */
    fun averageConfidence(outputResult: String): Float {
        val blocks = parseBlocks(outputResult)
        if (blocks.isEmpty()) return 0f
        return blocks.map { it.confidence }.average().toFloat()
    }
}


