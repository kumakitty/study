package com.baidu.paddle.lite.demo.ocr;

import android.graphics.Bitmap;
import android.graphics.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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

        List<OcrResultModel> results = new ArrayList<>(getLastResults());
        // Keep reading order stable: top-to-bottom, then left-to-right.
        Collections.sort(results, (a, b) -> {
            float ay = topY(a);
            float by = topY(b);
            if (Math.abs(ay - by) > 20f) {
                return Float.compare(ay, by);
            }
            return Float.compare(leftX(a), leftX(b));
        });

        StringBuilder sb = new StringBuilder();
        for (OcrResultModel item : results) {
            String label = item.getLabel();
            if (label == null || label.trim().isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append("\n");
            }
            sb.append(label.trim());
        }
        return sb.toString();
    }

    private float topY(OcrResultModel item) {
        List<Point> points = item.getPoints();
        if (points == null || points.isEmpty()) return Float.MAX_VALUE;
        int y = Integer.MAX_VALUE;
        for (Point p : points) {
            if (p != null) y = Math.min(y, p.y);
        }
        return y == Integer.MAX_VALUE ? Float.MAX_VALUE : y;
    }

    private float leftX(OcrResultModel item) {
        List<Point> points = item.getPoints();
        if (points == null || points.isEmpty()) return Float.MAX_VALUE;
        int x = Integer.MAX_VALUE;
        for (Point p : points) {
            if (p != null) x = Math.min(x, p.x);
        }
        return x == Integer.MAX_VALUE ? Float.MAX_VALUE : x;
    }
}

