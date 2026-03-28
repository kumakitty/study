package com.huawei.xiaoyistudy.ocr

import android.content.Context
import android.graphics.Bitmap
import com.baidu.paddle.lite.demo.ocr.OcrResultModel

// Data class for question rectangle
// You may want to adjust the fields as needed for your UI
// Here, we use a bounding box and confidence

data class QuestionRect(
    val bounds: List<android.graphics.Point>,
    val confidence: Float
)

class QuestionDetector(private val context: Context) {
    // Ensure OCR engine is initialized before use
    suspend fun detect(bitmap: Bitmap): List<QuestionRect> {
        // Initialize OCR engine if needed
        OcrEngine.init(context)
        // Run detection using the underlying predictor
        val predictor = OcrEngine.getPredictor() ?: return emptyList()
        predictor.setInputImage(bitmap)
        val ok = predictor.runModel(1, 1, 1)
        if (!ok) return emptyList()
        // Use Predictor public API to avoid direct native/protected access.
        val results = predictor.getLastResults()
        return results.mapNotNull { ocrResult: OcrResultModel ->
            // Map OcrResultModel to QuestionRect
            val bounds = ocrResult.getPoints()
            val confidence = ocrResult.getConfidence()
            if (confidence > 0.7f) QuestionRect(bounds, confidence) else null
        }
    }

}

