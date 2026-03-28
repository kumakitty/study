package com.huawei.xiaoyistudy.ocr

/**
 * Pure-math helper that maps an on-screen selection frame into pixel crop
 * coordinates on the captured image.
 *
 * All methods are free of Android framework types so they can be exercised
 * in plain JVM unit tests without Robolectric or a device.
 */
object CropCalculator {

    data class CropRegion(
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int
    )

    /**
     * @param frameLeft   Left edge of selection box in screen pixels.
     * @param frameTop    Top edge of selection box in screen pixels.
     * @param frameRight  Right edge of selection box in screen pixels.
     * @param frameBottom Bottom edge of selection box in screen pixels.
     * @param previewW    Width of the camera preview surface in screen pixels.
     * @param previewH    Height of the camera preview surface in screen pixels.
     * @param imageW      Width of the captured image in image pixels.
     * @param imageH      Height of the captured image in image pixels.
     * @param padH        Fractional horizontal padding added to each side (e.g. 0.1 = 10 %).
     * @param padV        Fractional vertical padding added to each side (e.g. 0.15 = 15 %).
     */
    fun calculate(
        frameLeft: Float,
        frameTop: Float,
        frameRight: Float,
        frameBottom: Float,
        previewW: Int,
        previewH: Int,
        imageW: Int,
        imageH: Int,
        padH: Float = 0.10f,
        padV: Float = 0.15f
    ): CropRegion {
        require(previewW > 0 && previewH > 0) { "Preview dimensions must be positive" }
        require(imageW > 0 && imageH > 0) { "Image dimensions must be positive" }

        val fw = frameRight - frameLeft
        val fh = frameBottom - frameTop

        val paddedLeft   = frameLeft   - fw * padH
        val paddedTop    = frameTop    - fh * padV
        val paddedRight  = frameRight  + fw * padH
        val paddedBottom = frameBottom + fh * padV

        val scaleX = imageW.toFloat() / previewW
        val scaleY = imageH.toFloat() / previewH

        val cropLeft  = (paddedLeft   * scaleX).toInt().coerceIn(0, imageW - 1)
        val cropTop   = (paddedTop    * scaleY).toInt().coerceIn(0, imageH - 1)
        val cropRight = (paddedRight  * scaleX).toInt().coerceIn(0, imageW)
        val cropBot   = (paddedBottom * scaleY).toInt().coerceIn(0, imageH)

        val cropWidth  = (cropRight - cropLeft).coerceIn(1, imageW - cropLeft)
        val cropHeight = (cropBot   - cropTop ).coerceIn(1, imageH - cropTop)

        return CropRegion(cropLeft, cropTop, cropWidth, cropHeight)
    }
}

