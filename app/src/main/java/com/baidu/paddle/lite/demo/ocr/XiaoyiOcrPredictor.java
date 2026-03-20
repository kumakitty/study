package com.baidu.paddle.lite.demo.ocr;

import android.graphics.Bitmap;

/**
 * Extends Predictor to expose a clean text-only recognition result
 * suitable for passing to the cloud LLM.
 */
public class XiaoyiOcrPredictor extends Predictor {

    /**
     * Run OCR on the given bitmap and return recognized text (one line per
     * detected text block, no coordinate or confidence noise).
     */
    public String recognizeText(Bitmap bitmap) {
        if (!isLoaded()) return "";
        setInputImage(bitmap);
        if (!runModel(1, 1, 1)) return "";

        // outputResult format (per block):
        //   "<n>: Det: (x,y) ...\n Rec: label,confidence Cls: ..."
        // We only want the label part before the confidence value.
        StringBuilder sb = new StringBuilder();
        for (String line : outputResult.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("Rec:")) {
                // "Rec: 文字,0.95 Cls: 0,0.99"  ->  "文字"
                String content = trimmed.substring(4).trim();
                if (content.contains(" Cls: ")) {
                    content = content.substring(0, content.lastIndexOf(" Cls: ")).trim();
                }
                // Remove trailing confidence value ",0.xx"
                int lastComma = content.lastIndexOf(',');
                if (lastComma > 0) {
                    content = content.substring(0, lastComma).trim();
                }
                if (!content.isEmpty()) {
                    sb.append(content).append("\n");
                }
            }
        }
        return sb.toString().trim();
    }
}

