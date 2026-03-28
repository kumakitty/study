package com.huawei.xiaoyistudy.ocr

import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for [CropCalculator].
 *
 * All tests run on the JVM with no Android dependencies.
 */
class CropCalculatorTest {

    // Typical phone setup: 1080×1920 preview, 4032×3024 image
    private val previewW = 1080
    private val previewH = 1920
    private val imageW   = 4032
    private val imageH   = 3024

    private val scaleX = imageW.toFloat() / previewW   // 3.733...
    private val scaleY = imageH.toFloat() / previewH   // 1.575...

    // ── basic centred frame ───────────────────────────────────────────────────

    @Test
    fun `calculate - frame centred in preview maps to proportional image region`() {
        // Frame centred at (540, 960), size 500×200 in screen pixels
        val result = CropCalculator.calculate(
            frameLeft   = 290f,
            frameTop    = 860f,
            frameRight  = 790f,
            frameBottom = 1060f,
            previewW    = previewW,
            previewH    = previewH,
            imageW      = imageW,
            imageH      = imageH,
            padH        = 0f,
            padV        = 0f
        )

        // Without padding, expect exact proportional mapping
        val expectedLeft   = (290f  * scaleX).toInt()
        val expectedTop    = (860f  * scaleY).toInt()
        val expectedRight  = (790f  * scaleX).toInt()
        val expectedBottom = (1060f * scaleY).toInt()

        assertEquals(expectedLeft,  result.left)
        assertEquals(expectedTop,   result.top)
        assertEquals(expectedRight  - expectedLeft,  result.width)
        assertEquals(expectedBottom - expectedTop, result.height)
    }

    @Test
    fun `calculate - default padding expands region`() {
        val noPad = CropCalculator.calculate(
            frameLeft = 290f, frameTop = 860f,
            frameRight = 790f, frameBottom = 1060f,
            previewW = previewW, previewH = previewH,
            imageW = imageW, imageH = imageH,
            padH = 0f, padV = 0f
        )
        val withPad = CropCalculator.calculate(
            frameLeft = 290f, frameTop = 860f,
            frameRight = 790f, frameBottom = 1060f,
            previewW = previewW, previewH = previewH,
            imageW = imageW, imageH = imageH
            // uses default padH=0.10, padV=0.15
        )

        assertTrue("Left should move left with padding",  withPad.left  < noPad.left)
        assertTrue("Top should move up with padding",     withPad.top   < noPad.top)
        assertTrue("Width should be wider with padding",  withPad.width > noPad.width)
        assertTrue("Height should be taller with padding", withPad.height > noPad.height)
    }

    // ── boundary clamping ─────────────────────────────────────────────────────

    @Test
    fun `calculate - frame at top-left corner clamps to image boundary`() {
        // Frame starts at (0,0) with padding it would go negative
        val result = CropCalculator.calculate(
            frameLeft = 0f, frameTop = 0f,
            frameRight = 200f, frameBottom = 100f,
            previewW = previewW, previewH = previewH,
            imageW = imageW, imageH = imageH
        )
        assertTrue("cropLeft must be >= 0",  result.left >= 0)
        assertTrue("cropTop must be >= 0",   result.top  >= 0)
        assertTrue("cropWidth must be >= 1", result.width  >= 1)
        assertTrue("cropHeight must be >= 1",result.height >= 1)
    }

    @Test
    fun `calculate - frame at bottom-right corner clamps to image boundary`() {
        val result = CropCalculator.calculate(
            frameLeft   = (previewW - 200).toFloat(),
            frameTop    = (previewH - 100).toFloat(),
            frameRight  = previewW.toFloat(),
            frameBottom = previewH.toFloat(),
            previewW = previewW, previewH = previewH,
            imageW = imageW, imageH = imageH
        )
        assertTrue("cropLeft + cropWidth must not exceed imageW",
            result.left + result.width <= imageW)
        assertTrue("cropTop + cropHeight must not exceed imageH",
            result.top + result.height <= imageH)
    }

    @Test
    fun `calculate - full-screen frame without padding covers whole image`() {
        val result = CropCalculator.calculate(
            frameLeft = 0f, frameTop = 0f,
            frameRight = previewW.toFloat(), frameBottom = previewH.toFloat(),
            previewW = previewW, previewH = previewH,
            imageW = imageW, imageH = imageH,
            padH = 0f, padV = 0f
        )
        assertEquals(0, result.left)
        assertEquals(0, result.top)
        assertEquals(imageW, result.width)
        assertEquals(imageH, result.height)
    }

    // ── scale invariance ──────────────────────────────────────────────────────

    @Test
    fun `calculate - 1x1 preview-to-image scale returns pixel-perfect region`() {
        // When preview and image are the same size, mapping should be identity
        val result = CropCalculator.calculate(
            frameLeft = 100f, frameTop = 200f,
            frameRight = 400f, frameBottom = 500f,
            previewW = 1000, previewH = 1000,
            imageW   = 1000, imageH   = 1000,
            padH = 0f, padV = 0f
        )
        assertEquals(100, result.left)
        assertEquals(200, result.top)
        assertEquals(300, result.width)
        assertEquals(300, result.height)
    }

    // ── error handling ────────────────────────────────────────────────────────

    @Test(expected = IllegalArgumentException::class)
    fun `calculate - zero previewW throws IllegalArgumentException`() {
        CropCalculator.calculate(
            frameLeft = 0f, frameTop = 0f,
            frameRight = 100f, frameBottom = 100f,
            previewW = 0, previewH = previewH,
            imageW = imageW, imageH = imageH
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `calculate - zero imageH throws IllegalArgumentException`() {
        CropCalculator.calculate(
            frameLeft = 0f, frameTop = 0f,
            frameRight = 100f, frameBottom = 100f,
            previewW = previewW, previewH = previewH,
            imageW = imageW, imageH = 0
        )
    }
}

