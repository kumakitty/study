package com.huawei.xiaoyistudy.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.huawei.xiaoyistudy.ocr.AliyunOcrService
import com.huawei.xiaoyistudy.ocr.OcrWordBox
import com.huawei.xiaoyistudy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val MAX_GESTURE_ADJUST_PX = 120f
private const val MAX_STEP_ADJUST_PX = 180f
private const val CORNER_HIT_RADIUS_PX = 54f
private const val EDGE_HIT_SIDE_EXCLUSION_PX = 20f
private const val EDGE_HIT_VERTICAL_TOLERANCE_PX = 36f
private const val MIN_SELECTION_WIDTH_PX = 120f
private const val MIN_SELECTION_HEIGHT_PX = 120f
private const val OCR_SUGGEST_PADDING_RATIO = 0.10f
private const val OCR_MAX_SINGLE_BOX_AREA_RATIO = 0.22f
private const val OCR_MAX_UNION_AREA_RATIO = 0.65f

private enum class DragTarget {
    NONE,
    NEW,
    MOVE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP_EDGE,
    BOTTOM_EDGE
}

private fun clampGestureDelta(rawDelta: Float): Float =
    rawDelta.coerceIn(-MAX_GESTURE_ADJUST_PX, MAX_GESTURE_ADJUST_PX)

private fun clampStepDelta(rawDelta: Float): Float =
    rawDelta.coerceIn(-MAX_STEP_ADJUST_PX, MAX_STEP_ADJUST_PX)

// Prevent IllegalArgumentException when dynamic bounds temporarily invert (min > max).
private fun safeCoerceIn(value: Float, minValue: Float, maxValue: Float): Float {
    return if (maxValue < minValue) minValue else value.coerceIn(minValue, maxValue)
}

private data class DisplayRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

private fun mapImageRectToDisplay(
    box: OcrWordBox,
    displayW: Float,
    displayH: Float,
    imageW: Int,
    imageH: Int
): DisplayRect {
    val scale = min(displayW / imageW, displayH / imageH)
    val offsetX = (displayW - imageW * scale) / 2f
    val offsetY = (displayH - imageH * scale) / 2f
    return DisplayRect(
        left = offsetX + box.left * scale,
        top = offsetY + box.top * scale,
        right = offsetX + box.right * scale,
        bottom = offsetY + box.bottom * scale
    )
}

private fun percentile(values: List<Int>, ratio: Float): Int {
    if (values.isEmpty()) return 0
    val sorted = values.sorted()
    val idx = ((sorted.lastIndex) * ratio).toInt().coerceIn(0, sorted.lastIndex)
    return sorted[idx]
}

/**
 * Build a robust OCR suggestion box from word blocks.
 * - Drops huge single outlier boxes (page-level noise)
 * - Trims edge outliers via quantile bounds
 * - Adds only slight padding so final frame is a little larger than text
 */
private fun buildSuggestedBox(
    boxes: List<OcrWordBox>,
    imageW: Int,
    imageH: Int
): OcrWordBox? {
    if (boxes.isEmpty() || imageW <= 0 || imageH <= 0) return null

    val imageArea = imageW.toFloat() * imageH.toFloat()
    val filtered = boxes.filter { b ->
        val w = (b.right - b.left).coerceAtLeast(1)
        val h = (b.bottom - b.top).coerceAtLeast(1)
        val areaRatio = (w.toFloat() * h.toFloat()) / imageArea
        w > 2 && h > 2 && areaRatio <= OCR_MAX_SINGLE_BOX_AREA_RATIO
    }.ifEmpty { boxes }

    val qLeft = percentile(filtered.map { it.left }, 0.05f)
    val qTop = percentile(filtered.map { it.top }, 0.05f)
    val qRight = percentile(filtered.map { it.right }, 0.95f)
    val qBottom = percentile(filtered.map { it.bottom }, 0.95f)

    val unionL = filtered.minOf { it.left }
    val unionT = filtered.minOf { it.top }
    val unionR = filtered.maxOf { it.right }
    val unionB = filtered.maxOf { it.bottom }

    var l = min(qLeft, qRight)
    var t = min(qTop, qBottom)
    var r = max(qLeft, qRight)
    var b = max(qTop, qBottom)

    // If trimmed bounds become too small/unreasonable, fallback to union.
    if (r - l < 10 || b - t < 10) {
        l = unionL
        t = unionT
        r = unionR
        b = unionB
    }

    val unionAreaRatio = ((r - l).toFloat() * (b - t).toFloat()) / imageArea
    if (unionAreaRatio > OCR_MAX_UNION_AREA_RATIO) {
        // Safety fallback for pathological OCR output.
        l = unionL
        t = unionT
        r = unionR
        b = unionB
    }

    val padX = ((r - l) * OCR_SUGGEST_PADDING_RATIO).toInt().coerceAtLeast(4)
    val padY = ((b - t) * OCR_SUGGEST_PADDING_RATIO).toInt().coerceAtLeast(4)

    return OcrWordBox(
        left = (l - padX).coerceAtLeast(0),
        top = (t - padY).coerceAtLeast(0),
        right = (r + padX).coerceAtMost(imageW),
        bottom = (b + padY).coerceAtMost(imageH)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropSelectionScreen(
    @Suppress("UNUSED_PARAMETER") mode: String,
    imageUri: String,
    onCropConfirmed: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aliyunOcrService = remember { AliyunOcrService() }

    // Selection stored as 4 independent edges (null = no selection yet)
    var selLeft   by remember { mutableStateOf<Float?>(null) }
    var selTop    by remember { mutableStateOf<Float?>(null) }
    var selRight  by remember { mutableStateOf<Float?>(null) }
    var selBottom by remember { mutableStateOf<Float?>(null) }

    var displaySize by remember { mutableStateOf(IntSize.Zero) }
    var imgWidth    by remember { mutableIntStateOf(0) }
    var imgHeight   by remember { mutableIntStateOf(0) }
    var isCropping  by remember { mutableStateOf(false) }
    var defaultSelectionInitialized by remember { mutableStateOf(false) }
    var ocrWordBoxes by remember { mutableStateOf<List<OcrWordBox>>(emptyList()) }
    // Gate default-selection init on this flag to avoid race with first composition.
    var ocrLayoutReady by remember(imageUri) { mutableStateOf(false) }

    val hasSelection = selLeft != null && selTop != null && selRight != null && selBottom != null

    // Load original image dimensions in the background
    LaunchedEffect(imageUri) {
        withContext(Dispatchers.IO) {
            try {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(imageUri.toUri())?.use { s ->
                    BitmapFactory.decodeStream(s, null, opts)
                }
                imgWidth  = opts.outWidth
                imgHeight = opts.outHeight
            } catch (e: Exception) {
                Logger.e("CropSelection", "Failed to read image dimensions", e)
            }
        }
    }

    // Fetch Aliyun OCR layout once and keep prism_wordsInfo boxes for default selection + hint overlay.
    LaunchedEffect(imageUri) {
        ocrLayoutReady = false
        val boxes = withContext(Dispatchers.IO) {
            runCatching {
                aliyunOcrService.recognizeUriWithLayout(context, imageUri).wordBoxes
            }.onFailure {
                Logger.w("CropSelection", "Aliyun layout OCR unavailable: ${it.message}")
            }.getOrDefault(emptyList())
        }
        ocrWordBoxes = boxes
        ocrLayoutReady = true
    }

    // Seed initial rectangle once: prefer prism_wordsInfo union bounds, fallback to centered default.
    // IMPORTANT: wait until OCR layout fetch attempt completes, otherwise we may initialize too early
    // with centered fallback and never apply OCR suggestions.
    LaunchedEffect(
        displaySize,
        imgWidth,
        imgHeight,
        ocrWordBoxes,
        ocrLayoutReady,
        defaultSelectionInitialized
    ) {
        if (defaultSelectionInitialized) return@LaunchedEffect
        if (!ocrLayoutReady) return@LaunchedEffect
        val w = displaySize.width.toFloat()
        val h = displaySize.height.toFloat()
        if (w <= 0f || h <= 0f) return@LaunchedEffect

        val suggested = buildSuggestedBox(ocrWordBoxes, imgWidth, imgHeight)

        if (suggested != null) {
            val mapped = mapImageRectToDisplay(suggested, w, h, imgWidth, imgHeight)
            selLeft = mapped.left.coerceAtLeast(0f)
            selTop = mapped.top.coerceAtLeast(0f)
            selRight = mapped.right.coerceAtMost(w)
            selBottom = mapped.bottom.coerceAtMost(h)
        } else {
            val marginX = w * 0.08f
            val rectW = (w - marginX * 2f).coerceAtLeast(MIN_SELECTION_WIDTH_PX)
            val rectH = (h * 0.38f).coerceAtLeast(MIN_SELECTION_HEIGHT_PX)
            val left = ((w - rectW) / 2f).coerceAtLeast(0f)
            val top = ((h - rectH) / 2f).coerceAtLeast(0f)

            selLeft = left
            selTop = top
            selRight = (left + rectW).coerceAtMost(w)
            selBottom = (top + rectH).coerceAtMost(h)
        }
        defaultSelectionInitialized = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("手动圈选题目区域") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Hint banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1565C0))
                    .padding(vertical = 10.dp, horizontal = 16.dp)
            ) {
                Text(
                    text = if (!ocrLayoutReady) {
                        "🔎 正在读取 OCR 文字块位置..."
                    } else if (ocrWordBoxes.isNotEmpty()) {
                        "✏️ 已按 OCR 自动圈选，可拖动微调"
                    } else {
                        "✏️ 拖动框内可平移；拖动四角和上下边可微调尺寸"
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Image + interactive overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black)
                    .onSizeChanged { size ->
                        if (size.width > 0 && size.height > 0 && displaySize != size) {
                            displaySize = size
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            // ── 1. Wait for finger down ──────────────────────
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position

                            // ── 2. Decide what we are dragging ──────────────
                            val sl = selLeft
                            val st = selTop
                            val sr = selRight
                            val sb = selBottom

                            val hasRect = sl != null && st != null && sr != null && sb != null
                            val target: DragTarget = if (hasRect) {
                                val l = min(sl, sr)
                                val t = min(st, sb)
                                val r = max(sl, sr)
                                val b = max(st, sb)

                                fun hitCorner(cx: Float, cy: Float): Boolean {
                                    val dx = downPos.x - cx
                                    val dy = downPos.y - cy
                                    return dx * dx + dy * dy <= CORNER_HIT_RADIUS_PX * CORNER_HIT_RADIUS_PX
                                }

                                val onTopEdge =
                                    downPos.x in (l + EDGE_HIT_SIDE_EXCLUSION_PX)..(r - EDGE_HIT_SIDE_EXCLUSION_PX) &&
                                        abs(downPos.y - t) <= EDGE_HIT_VERTICAL_TOLERANCE_PX
                                val onBottomEdge =
                                    downPos.x in (l + EDGE_HIT_SIDE_EXCLUSION_PX)..(r - EDGE_HIT_SIDE_EXCLUSION_PX) &&
                                        abs(downPos.y - b) <= EDGE_HIT_VERTICAL_TOLERANCE_PX

                                when {
                                    hitCorner(l, t) -> DragTarget.TOP_LEFT
                                    hitCorner(r, t) -> DragTarget.TOP_RIGHT
                                    hitCorner(l, b) -> DragTarget.BOTTOM_LEFT
                                    hitCorner(r, b) -> DragTarget.BOTTOM_RIGHT
                                    onTopEdge -> DragTarget.TOP_EDGE
                                    onBottomEdge -> DragTarget.BOTTOM_EDGE
                                    downPos.x in l..r && downPos.y in t..b -> DragTarget.MOVE
                                    else -> DragTarget.NONE
                                }
                            } else {
                                DragTarget.NEW
                            }

                            if (target == DragTarget.NONE) return@awaitEachGesture

                            // If creating a new selection, seed all 4 edges from touch point
                            if (target == DragTarget.NEW) {
                                selLeft = downPos.x
                                selTop = downPos.y
                                selRight = downPos.x
                                selBottom = downPos.y
                            }

                            // Start rectangle snapshot to enforce "fine-tune only" gestures.
                            val startL = min(selLeft ?: downPos.x, selRight ?: downPos.x)
                            val startR = max(selLeft ?: downPos.x, selRight ?: downPos.x)
                            val startT = min(selTop ?: downPos.y, selBottom ?: downPos.y)
                            val startB = max(selTop ?: downPos.y, selBottom ?: downPos.y)

                            // ── 3. Track subsequent move events ─────────────
                            var dragging = true
                            while (dragging) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    dragging = false
                                } else {
                                    val rawPos = change.position
                                    val pos = Offset(
                                        x = (downPos.x + clampGestureDelta(rawPos.x - downPos.x))
                                            .let { safeCoerceIn(it, 0f, displaySize.width.toFloat()) },
                                        y = (downPos.y + clampGestureDelta(rawPos.y - downPos.y))
                                            .let { safeCoerceIn(it, 0f, displaySize.height.toFloat()) }
                                    )

                                    when (target) {
                                        DragTarget.NEW -> {
                                            selRight = pos.x
                                            selBottom = pos.y
                                        }
                                        DragTarget.MOVE -> {
                                            // Move only: preserve size and clamp inside displayed image bounds.
                                            val width = (startR - startL).coerceAtLeast(1f)
                                            val height = (startB - startT).coerceAtLeast(1f)
                                            val dx = clampGestureDelta(rawPos.x - downPos.x)
                                            val dy = clampGestureDelta(rawPos.y - downPos.y)
                                            val nextLeft = safeCoerceIn(startL + dx, 0f, displaySize.width.toFloat() - width)
                                            val nextTop = safeCoerceIn(startT + dy, 0f, displaySize.height.toFloat() - height)
                                            selLeft = nextLeft
                                            selTop = nextTop
                                            selRight = nextLeft + width
                                            selBottom = nextTop + height
                                        }
                                        DragTarget.TOP_LEFT -> {
                                            val dx = clampStepDelta(rawPos.x - downPos.x)
                                            val dy = clampStepDelta(rawPos.y - downPos.y)
                                            selLeft = safeCoerceIn(startL + dx, 0f, startR - MIN_SELECTION_WIDTH_PX)
                                            selTop = safeCoerceIn(startT + dy, 0f, startB - MIN_SELECTION_HEIGHT_PX)
                                            selRight = startR
                                            selBottom = startB
                                        }
                                        DragTarget.TOP_RIGHT -> {
                                            val dx = clampStepDelta(rawPos.x - downPos.x)
                                            val dy = clampStepDelta(rawPos.y - downPos.y)
                                            selLeft = startL
                                            selTop = safeCoerceIn(startT + dy, 0f, startB - MIN_SELECTION_HEIGHT_PX)
                                            selRight = safeCoerceIn(
                                                startR + dx,
                                                startL + MIN_SELECTION_WIDTH_PX,
                                                displaySize.width.toFloat()
                                            )
                                            selBottom = startB
                                        }
                                        DragTarget.BOTTOM_LEFT -> {
                                            val dx = clampStepDelta(rawPos.x - downPos.x)
                                            val dy = clampStepDelta(rawPos.y - downPos.y)
                                            selLeft = safeCoerceIn(startL + dx, 0f, startR - MIN_SELECTION_WIDTH_PX)
                                            selTop = startT
                                            selRight = startR
                                            selBottom = safeCoerceIn(
                                                startB + dy,
                                                startT + MIN_SELECTION_HEIGHT_PX,
                                                displaySize.height.toFloat()
                                            )
                                        }
                                        DragTarget.BOTTOM_RIGHT -> {
                                            val dx = clampStepDelta(rawPos.x - downPos.x)
                                            val dy = clampStepDelta(rawPos.y - downPos.y)
                                            selLeft = startL
                                            selTop = startT
                                            selRight = safeCoerceIn(
                                                startR + dx,
                                                startL + MIN_SELECTION_WIDTH_PX,
                                                displaySize.width.toFloat()
                                            )
                                            selBottom = safeCoerceIn(
                                                startB + dy,
                                                startT + MIN_SELECTION_HEIGHT_PX,
                                                displaySize.height.toFloat()
                                            )
                                        }
                                        DragTarget.TOP_EDGE -> {
                                            val dy = clampStepDelta(rawPos.y - downPos.y)
                                            selTop = safeCoerceIn(startT + dy, 0f, startB - MIN_SELECTION_HEIGHT_PX)
                                            selLeft = startL
                                            selRight = startR
                                            selBottom = startB
                                        }
                                        DragTarget.BOTTOM_EDGE -> {
                                            val dy = clampStepDelta(rawPos.y - downPos.y)
                                            selTop = startT
                                            selLeft = startL
                                            selRight = startR
                                            selBottom = safeCoerceIn(
                                                startB + dy,
                                                startT + MIN_SELECTION_HEIGHT_PX,
                                                displaySize.height.toFloat()
                                            )
                                        }
                                        else -> Unit
                                    }
                                    change.consume()
                                }
                            }
                        }
                    }
            ) {
                // Full-image background
                AsyncImage(
                    model = imageUri,
                    contentDescription = "拍摄的照片",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                // OCR word-block hints from prism_wordsInfo (green boxes).
                if (ocrWordBoxes.isNotEmpty() && displaySize.width > 0 && displaySize.height > 0 && imgWidth > 0 && imgHeight > 0) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val dW = displaySize.width.toFloat()
                        val dH = displaySize.height.toFloat()
                        ocrWordBoxes.forEach { box ->
                            val dr = mapImageRectToDisplay(box, dW, dH, imgWidth, imgHeight)
                            drawRect(
                                color = Color(0x804CAF50),
                                topLeft = Offset(dr.left, dr.top),
                                size = Size((dr.right - dr.left).coerceAtLeast(1f), (dr.bottom - dr.top).coerceAtLeast(1f)),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }
                }

                // Selection overlay (no BlendMode tricks — crash-safe 4-rect dim)
                if (hasSelection) {
                    val l = min(selLeft!!, selRight!!)
                    val t = min(selTop!!, selBottom!!)
                    val r = max(selLeft!!, selRight!!)
                    val b = max(selTop!!, selBottom!!)

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val selW = r - l
                        val selH = b - t
                        val dim  = Color.Black.copy(alpha = 0.48f)

                        // Four dim rectangles surrounding the clear selection window
                        drawRect(dim, Offset(0f, 0f),  Size(size.width, t))            // top
                        drawRect(dim, Offset(0f, b),   Size(size.width, size.height - b)) // bottom
                        drawRect(dim, Offset(0f, t),   Size(l, selH))                  // left
                        drawRect(dim, Offset(r, t),    Size(size.width - r, selH))     // right

                        // Dashed selection border
                        drawRect(
                            color = Color(0xFF2196F3),
                            topLeft = Offset(l, t),
                            size = Size(selW, selH),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 14f), 0f)
                            )
                        )

                        // Corner handles and top/bottom edge handles for manual fine tuning.
                        val hc = Color(0xFF2196F3)
                        val hs = 12.dp.toPx()
                        drawRect(hc, Offset(l - hs / 2f, t - hs / 2f), Size(hs, hs))
                        drawRect(hc, Offset(r - hs / 2f, t - hs / 2f), Size(hs, hs))
                        drawRect(hc, Offset(l - hs / 2f, b - hs / 2f), Size(hs, hs))
                        drawRect(hc, Offset(r - hs / 2f, b - hs / 2f), Size(hs, hs))

                        val edgeW = 48.dp.toPx()
                        val edgeH = 6.dp.toPx()
                        val edgeX = l + (selW - edgeW) / 2f
                        drawRoundRect(
                            color = hc,
                            topLeft = Offset(edgeX, t - edgeH / 2f),
                            size = Size(edgeW, edgeH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(edgeH / 2f, edgeH / 2f)
                        )
                        drawRoundRect(
                            color = hc,
                            topLeft = Offset(edgeX, b - edgeH / 2f),
                            size = Size(edgeW, edgeH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(edgeH / 2f, edgeH / 2f)
                        )
                    }
                }

                // "Drag to select" placeholder when nothing is drawn yet
                if (!hasSelection) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(Color(0xAA000000), RoundedCornerShape(10.dp))
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "👆 按住并拖动来框选题目（后续仅支持微调）",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            // Action buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val w = displaySize.width.toFloat()
                        val h = displaySize.height.toFloat()
                        if (w <= 0f || h <= 0f) {
                            selLeft = null
                            selTop = null
                            selRight = null
                            selBottom = null
                        } else if (ocrWordBoxes.isNotEmpty() && imgWidth > 0 && imgHeight > 0) {
                            val suggested = buildSuggestedBox(ocrWordBoxes, imgWidth, imgHeight)
                            val mapped = suggested?.let {
                                mapImageRectToDisplay(it, w, h, imgWidth, imgHeight)
                            }
                            if (mapped != null) {
                                selLeft = mapped.left.coerceAtLeast(0f)
                                selTop = mapped.top.coerceAtLeast(0f)
                                selRight = mapped.right.coerceAtMost(w)
                                selBottom = mapped.bottom.coerceAtMost(h)
                            } else {
                                val marginX = w * 0.08f
                                val rectW = (w - marginX * 2f).coerceAtLeast(MIN_SELECTION_WIDTH_PX)
                                val rectH = (h * 0.38f).coerceAtLeast(MIN_SELECTION_HEIGHT_PX)
                                val left = ((w - rectW) / 2f).coerceAtLeast(0f)
                                val top = ((h - rectH) / 2f).coerceAtLeast(0f)
                                selLeft = left
                                selTop = top
                                selRight = (left + rectW).coerceAtMost(w)
                                selBottom = (top + rectH).coerceAtMost(h)
                            }
                        } else {
                            val marginX = w * 0.08f
                            val rectW = (w - marginX * 2f).coerceAtLeast(MIN_SELECTION_WIDTH_PX)
                            val rectH = (h * 0.38f).coerceAtLeast(MIN_SELECTION_HEIGHT_PX)
                            val left = ((w - rectW) / 2f).coerceAtLeast(0f)
                            val top = ((h - rectH) / 2f).coerceAtLeast(0f)
                            selLeft = left
                            selTop = top
                            selRight = (left + rectW).coerceAtMost(w)
                            selBottom = (top + rectH).coerceAtMost(h)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled  = hasSelection && !isCropping
                ) { Text("重新选择") }

                Button(
                    onClick = {
                        val l  = selLeft  ?: return@Button
                        val t  = selTop   ?: return@Button
                        val r  = selRight  ?: return@Button
                        val b  = selBottom ?: return@Button
                        val dW = displaySize.width.toFloat()
                        val dH = displaySize.height.toFloat()
                        if (dW <= 0f || dH <= 0f) return@Button

                        isCropping = true
                        scope.launch(Dispatchers.IO) {
                            val croppedUri = cropManualSelection(
                                context  = context,
                                imageUri = imageUri,
                                selLeft  = min(l, r), selTop    = min(t, b),
                                selRight = max(l, r), selBottom = max(t, b),
                                displayW = dW, displayH = dH,
                                imgW = imgWidth, imgH = imgHeight
                            )
                            withContext(Dispatchers.Main) {
                                isCropping = false
                                onCropConfirmed(croppedUri)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled  = hasSelection && !isCropping
                ) {
                    if (isCropping) {
                        CircularProgressIndicator(
                            modifier    = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color       = Color.White
                        )
                    } else {
                        Text("确认识别")
                    }
                }
            }
        }
    }
}

/**
 * Maps the user's selection (display coordinates) → image pixel coordinates,
 * crops the bitmap, pre-processes it for OCR, and returns a file:// URI.
 */
private fun cropManualSelection(
    context: android.content.Context,
    imageUri: String,
    selLeft: Float, selTop: Float,
    selRight: Float, selBottom: Float,
    displayW: Float, displayH: Float,
    imgW: Int, imgH: Int
): String {
    return try {
        val originalBitmap: Bitmap =
            context.contentResolver.openInputStream(imageUri.toUri())?.use { s ->
                BitmapFactory.decodeStream(s)
            } ?: return imageUri

        val actualW = if (imgW > 0) imgW else originalBitmap.width
        val actualH = if (imgH > 0) imgH else originalBitmap.height

        // Reproduce ContentScale.Fit maths to account for letterbox bars
        val fitScale  = min(displayW / actualW, displayH / actualH)
        val offsetX   = (displayW - actualW * fitScale) / 2f
        val offsetY   = (displayH - actualH * fitScale) / 2f

        val maxLeft = (actualW - 1).coerceAtLeast(0)
        val maxTop = (actualH - 1).coerceAtLeast(0)
        val pixLeft = ((selLeft - offsetX) / fitScale).toInt().coerceIn(0, maxLeft)
        val pixTop = ((selTop - offsetY) / fitScale).toInt().coerceIn(0, maxTop)
        val pixRight = ((selRight - offsetX) / fitScale).toInt().coerceIn(pixLeft + 1, actualW)
        val pixBottom = ((selBottom - offsetY) / fitScale).toInt().coerceIn(pixTop + 1, actualH)

        val cropW = (pixRight - pixLeft).coerceAtLeast(1)
        val cropH = (pixBottom - pixTop).coerceAtLeast(1)

        var cropped = Bitmap.createBitmap(originalBitmap, pixLeft, pixTop, cropW, cropH)
        originalBitmap.recycle()

        cropped = preprocessImageForOCR(cropped)

        val out = File(context.cacheDir, "manual_crop_${System.currentTimeMillis()}.jpg")
        out.outputStream().use { s -> cropped.compress(Bitmap.CompressFormat.JPEG, 98, s) }
        cropped.recycle()

        out.toUri().toString()
    } catch (e: Exception) {
        Logger.e("CropSelection", "Crop failed, using original", e)
        imageUri
    }
}
