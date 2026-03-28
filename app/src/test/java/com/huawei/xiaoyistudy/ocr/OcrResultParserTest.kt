package com.huawei.xiaoyistudy.ocr

import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for [OcrResultParser].
 *
 * These run on the JVM (no device / Robolectric needed) because the parser
 * contains only pure Kotlin string-manipulation logic.
 */
class OcrResultParserTest {

    // ── helpers ───────────────────────────────────────────────────────────────

    /** Simulate a single OCR block line exactly as Predictor.drawResults() produces it. */
    private fun recLine(text: String, conf: Float, cls: String = "0", clsConf: Float = 0.99f) =
        " Rec: $text,$conf Cls: $cls,$clsConf"

    // ── parseBlocks ───────────────────────────────────────────────────────────

    @Test
    fun `parseBlocks - single block with all fields`() {
        val raw = """
            1: Det: (10,20) (110,20) (110,50) (10,50)
             Rec: 求解方程,0.92 Cls: 0,0.99
        """.trimIndent()

        val blocks = OcrResultParser.parseBlocks(raw)
        assertEquals(1, blocks.size)
        assertEquals("求解方程", blocks[0].text)
        assertEquals(0.92f, blocks[0].confidence, 0.001f)
    }

    @Test
    fun `parseBlocks - multiple blocks are all returned`() {
        val raw = listOf(
            "1: Det: (0,0)",
            recLine("第一行", 0.90f),
            "2: Det: (0,60)",
            recLine("第二行", 0.85f),
            "3: Det: (0,120)",
            recLine("第三行", 0.78f)
        ).joinToString("\n")

        val blocks = OcrResultParser.parseBlocks(raw)
        assertEquals(3, blocks.size)
        assertEquals("第一行", blocks[0].text)
        assertEquals("第二行", blocks[1].text)
        assertEquals("第三行", blocks[2].text)
    }

    @Test
    fun `parseBlocks - empty outputResult returns empty list`() {
        val blocks = OcrResultParser.parseBlocks("")
        assertTrue(blocks.isEmpty())
    }

    @Test
    fun `parseBlocks - no Rec lines returns empty list`() {
        val raw = "1: Det: (10,10) (100,10) (100,40) (10,40)"
        val blocks = OcrResultParser.parseBlocks(raw)
        assertTrue(blocks.isEmpty())
    }

    @Test
    fun `parseBlocks - minConfidence filters out low-confidence blocks`() {
        val raw = listOf(
            "1: Det:",
            recLine("高置信度", 0.90f),
            "2: Det:",
            recLine("低置信度", 0.25f)
        ).joinToString("\n")

        val blocks = OcrResultParser.parseBlocks(raw, minConfidence = 0.3f)
        assertEquals(1, blocks.size)
        assertEquals("高置信度", blocks[0].text)
    }

    @Test
    fun `parseBlocks - block without Cls suffix is still parsed`() {
        // Some PaddleOCR builds omit Cls when cls model is disabled
        val raw = " Rec: 数学题,0.88"
        val blocks = OcrResultParser.parseBlocks(raw)
        assertEquals(1, blocks.size)
        assertEquals("数学题", blocks[0].text)
        assertEquals(0.88f, blocks[0].confidence, 0.001f)
    }

    @Test
    fun `parseBlocks - text containing commas keeps full text`() {
        // e.g. "f(x,y),0.80 Cls: 0,0.99" → text should be "f(x,y)"
        val raw = " Rec: f(x,y),0.80 Cls: 0,0.99"
        val blocks = OcrResultParser.parseBlocks(raw)
        assertEquals(1, blocks.size)
        assertEquals("f(x,y)", blocks[0].text)
    }

    @Test
    fun `parseBlocks - blank Rec content is ignored`() {
        val raw = " Rec: ,0.75 Cls: 0,0.99"
        val blocks = OcrResultParser.parseBlocks(raw)
        assertTrue("Empty text block should be discarded", blocks.isEmpty())
    }

    @Test
    fun `parseBlocks - confidence is 0 when not parseable`() {
        val raw = " Rec: 数字abc"    // no confidence token
        val blocks = OcrResultParser.parseBlocks(raw)
        // text == "数字abc", confidence == 0
        assertEquals(1, blocks.size)
        assertEquals(0f, blocks[0].confidence, 0f)
    }

    // ── toPlainText ───────────────────────────────────────────────────────────

    @Test
    fun `toPlainText - joins multiple blocks with newline`() {
        val raw = listOf(
            "1: Det:",
            recLine("第一题", 0.90f),
            "2: Det:",
            recLine("第二题", 0.85f)
        ).joinToString("\n")

        val text = OcrResultParser.toPlainText(raw)
        assertEquals("第一题\n第二题", text)
    }

    @Test
    fun `toPlainText - empty input returns empty string`() {
        assertEquals("", OcrResultParser.toPlainText(""))
    }

    @Test
    fun `toPlainText - respects minConfidence`() {
        val raw = listOf(
            "1: Det:",
            recLine("可信文字", 0.91f),
            "2: Det:",
            recLine("噪音字符", 0.15f)
        ).joinToString("\n")

        val text = OcrResultParser.toPlainText(raw, minConfidence = 0.3f)
        assertEquals("可信文字", text)
    }

    // ── averageConfidence ─────────────────────────────────────────────────────

    @Test
    fun `averageConfidence - returns 0 for empty result`() {
        assertEquals(0f, OcrResultParser.averageConfidence(""), 0f)
    }

    @Test
    fun `averageConfidence - computes mean across blocks`() {
        val raw = listOf(
            "1: Det:",
            recLine("第一", 0.80f),
            "2: Det:",
            recLine("第二", 0.60f)
        ).joinToString("\n")

        val avg = OcrResultParser.averageConfidence(raw)
        assertEquals(0.70f, avg, 0.001f)
    }
}

