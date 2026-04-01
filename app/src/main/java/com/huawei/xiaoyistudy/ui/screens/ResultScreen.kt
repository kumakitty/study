package com.huawei.xiaoyistudy.ui.screens
import android.annotation.SuppressLint
import android.view.MotionEvent
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.rememberAsyncImagePainter
import com.huawei.xiaoyistudy.ui.theme.PrimaryBlue
import com.huawei.xiaoyistudy.ui.viewmodel.FollowUpEntry
import com.huawei.xiaoyistudy.ui.viewmodel.PhotoQaViewModel
import org.json.JSONObject
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    mode: String,
    imageUri: String = "",
    historyTitle: String = "",
    historyResult: String = "",
    onBack: () -> Unit,
    qaViewModel: PhotoQaViewModel = viewModel(),
    onResultAnalyzed: (String, String) -> Unit = { _, _ -> }
) {
    if (mode == "Q&A") {
        QaResultScreen(
            imageUri = imageUri,
            historyTitle = historyTitle,
            historyResult = historyResult,
            onBack = onBack,
            qaViewModel = qaViewModel,
            onResultAnalyzed = onResultAnalyzed
        )
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QaResultScreen(
    imageUri: String,
    historyTitle: String,
    historyResult: String,
    onBack: () -> Unit,
    qaViewModel: PhotoQaViewModel,
    onResultAnalyzed: (String, String) -> Unit
) {
    val state by qaViewModel.uiState.collectAsState()
    val isHistoryMode = historyResult.isNotBlank()
    var followUpQuestion by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    var showFullImage by remember { mutableStateOf(false) }

    LaunchedEffect(imageUri, historyResult) {
        if (!isHistoryMode) {
            qaViewModel.analyzeImage(imageUri, onResultAnalyzed)
        }
    }
    // 智能滚动逻辑：
    // 1. 初次解析流式输出时（没有追问），滚动到 MainAnswerCard 顶部使其可见
    // 2. 有追问时，滚动到最新的追问条目
    LaunchedEffect(state.answer.length, state.followUps.size) {
        if (state.followUps.isNotEmpty()) {
            // 优先滚动到最后一个追问（包括正在流式输入的部分）
            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount - 1)
        } else if (state.answer.isNotBlank() && state.isStreaming) {
            // 初次解析正在流式输出，保持 MainAnswerCard 在顶部可见
            listState.animateScrollToItem(0)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("拍题答疑", fontWeight = FontWeight.SemiBold) },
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
            CompactInfoCard(
                imageUri = imageUri,
                ocrText = when {
                    isHistoryMode           -> historyTitle.ifBlank { "历史记录" }
                    state.isRecognizing     -> "正在识别题目..."
                    state.ocrText.isBlank() -> "暂无识别内容"
                    else                    -> state.ocrText
                },
                onImageClick = { if (imageUri.isNotBlank()) showFullImage = true },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                // 底部留足够的空间以避免被 FollowUpInputBar 遮挡
                // FollowUpInputBar 约 60-70dp，再加安全边距
                contentPadding = PaddingValues(bottom = 90.dp)
            ) {
                item {
                    val displayContent = when {
                        isHistoryMode             -> historyResult
                        state.answer.isNotBlank() -> state.answer
                        else                      -> ""
                    }
                    MainAnswerCard(
                        content = displayContent,
                        isStreaming = state.isStreaming && state.followUps.isEmpty(),
                        isRecognizing = state.isRecognizing
                    )
                }
                items(state.followUps, key = { it.id }) { entry ->
                    FollowUpExchange(entry = entry)
                }
                if (!isHistoryMode && !state.error.isNullOrBlank()) {
                    item {
                        ErrorCard(
                            error = state.error.orEmpty(),
                            onRetry = { qaViewModel.analyzeImage(imageUri, onResultAnalyzed) }
                        )
                    }
                }
            }
            FollowUpInputBar(
                value = followUpQuestion,
                onValueChange = { followUpQuestion = it },
                onSend = {
                    val q = followUpQuestion.trim()
                    if (q.isNotBlank() && !state.isStreaming) {
                        qaViewModel.sendFollowUp(q)
                        followUpQuestion = ""
                    }
                },
                isEnabled = !state.isStreaming &&
                        (state.isCompleted || isHistoryMode || state.answer.isNotBlank())
            )
        }
    }

    // 全屏图片查看器
    if (showFullImage) {
        FullScreenImageViewer(
            imageUri = imageUri,
            onDismiss = { showFullImage = false }
        )
    }
}
@Composable
private fun CompactInfoCard(imageUri: String, ocrText: String, modifier: Modifier = Modifier, onImageClick: () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF0F4FF),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (imageUri.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .width(72.dp)
                        .height(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFE0E0E0))
                        .clickable(onClick = onImageClick)
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(imageUri),
                        contentDescription = "原图",
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("识别结果", fontWeight = FontWeight.Bold, color = PrimaryBlue, fontSize = 11.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = ocrText, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 5, color = Color(0xFF444444))
            }
        }
    }
}
@Composable
private fun MainAnswerCard(content: String, isStreaming: Boolean, isRecognizing: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("解析结果", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (isStreaming || isRecognizing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = PrimaryBlue)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            when {
                isRecognizing         -> Text("正在识别题目...", color = Color.Gray, fontSize = 13.sp)
                content.isNotBlank()  -> {
                    // 固定高度 WebView（400dp），内容超出可在框内滚动
                    // 小提示：框较大，内容会自动显示最新部分
                    MathJaxWebView(
                        content = content,
                        modifier = Modifier.fillMaxWidth(),
                        isFixedHeight = true,
                        fixedHeightDp = 400
                    )
                    if (isStreaming) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "↓ 内容框可滚动，最新内容自动显示",
                            color = Color(0xFF999999),
                            fontSize = 10.sp,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
                isStreaming           -> Text("正在生成解析...", color = Color.Gray, fontSize = 13.sp)
                else                  -> Text("等待开始...", color = Color(0xFFAAAAAA), fontSize = 13.sp)
            }
        }
    }
}
@Composable
private fun FollowUpExchange(entry: FollowUpEntry) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Surface(
                shape = RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp),
                color = PrimaryBlue,
                modifier = Modifier.widthIn(max = 280.dp)
            ) {
                Text(
                    text = entry.question,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp),
            color = Color.White,
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                when {
                    entry.answer.isNotBlank() -> {
                        MathJaxWebView(
                            content = entry.answer,
                            modifier = Modifier.fillMaxWidth(),
                            isFixedHeight = false
                        )
                    }
                    entry.isStreaming -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = PrimaryBlue)
                            Text("正在生成回答...", fontSize = 13.sp, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun FollowUpInputBar(value: String, onValueChange: (String) -> Unit, onSend: () -> Unit, isEnabled: Boolean) {
    Surface(modifier = Modifier.fillMaxWidth(), shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text("追问AI...", fontSize = 14.sp, color = Color(0xFFAAAAAA)) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp, max = 120.dp),
                singleLine = false,
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                enabled = isEnabled,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryBlue,
                    unfocusedBorderColor = Color(0xFFDDDDDD),
                    disabledBorderColor = Color(0xFFEEEEEE)
                )
            )
            FilledIconButton(
                onClick = onSend,
                enabled = value.isNotBlank() && isEnabled,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = PrimaryBlue, disabledContainerColor = Color(0xFFCCCCCC))
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}
@Composable
private fun ErrorCard(error: String, onRetry: () -> Unit) {
    val userMessage = if (error.contains("PaddleOCR", ignoreCase = true) || error.contains("libNative", ignoreCase = true))
        "OCR引擎初始化失败，请重新安装应用" else error
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Color(0xFFFFEBEE)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = userMessage, color = Color(0xFFB71C1C), fontSize = 13.sp)
            if (userMessage != error) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = error, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onRetry) { Text("重试") }
        }
    }
}
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun MathJaxWebView(
    content: String,
    modifier: Modifier = Modifier,
    isFixedHeight: Boolean = false,
    fixedHeightDp: Int = 400
) {
    // 仅在动态高度模式使用 JS Bridge
    val heightDp = remember { mutableStateOf(200) }
    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    AndroidView(
        modifier = if (isFixedHeight) {
            modifier.height(fixedHeightDp.dp)
        } else {
            modifier.height(heightDp.value.dp)
        },
        factory = { context ->
            WebView(context).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = false
                    saveFormData = false
                    mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                }

                if (isFixedHeight) {
                    // 固定高度：内部滚动，无 JS Bridge（消除崩溃风险）
                    isVerticalScrollBarEnabled = true
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS
                } else {
                    // 动态高度：不内部滚动，使用 JS Bridge
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = WebView.OVER_SCROLL_NEVER
                    
                    // 仅在动态高度模式添加 JS Bridge
                    @SuppressLint("JavascriptInterface")
                    val heightCallback = object {
                        @android.webkit.JavascriptInterface
                        fun onContentHeight(px: Int) {
                            try {
                                val density = context.resources.displayMetrics.density
                                val dp = (px / density).toInt() + 24
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    if (dp > heightDp.value) heightDp.value = dp
                                }
                            } catch (e: Exception) {
                                // 忽略异常
                            }
                        }
                    }
                    addJavascriptInterface(heightCallback, "AndroidBridge")
                }

                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (view == null) return
                        val pending = view.tag as? String
                        if (!pending.isNullOrBlank()) {
                            try {
                                view.evaluateJavascript(buildMathJaxRenderScript(pending), null)
                            } catch (e: Exception) {
                                // 忽略
                            }
                        }
                    }
                }

                setOnTouchListener { v, event ->
                    try {
                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                                v.parent?.requestDisallowInterceptTouchEvent(true)
                            MotionEvent.ACTION_UP -> {
                                v.parent?.requestDisallowInterceptTouchEvent(false)
                                v.performClick()
                            }
                            MotionEvent.ACTION_CANCEL ->
                                v.parent?.requestDisallowInterceptTouchEvent(false)
                        }
                    } catch (e: Exception) {
                        // 忽略
                    }
                    false
                }

                loadUrl("file:///android_asset/mathjax_template.html")
                webViewRef.value = this
            }
        },
        update = { webView ->
            val processed = preprocessMathMarkdown(content)
            if (webView.tag != processed) {
                webView.tag = processed
                try {
                    webView.evaluateJavascript(buildMathJaxRenderScript(processed), null)
                } catch (e: Exception) {
                    // 忽略
                }
            }
        }
    )
}
private fun buildMathJaxRenderScript(content: String): String =
    "window.renderMathContent(${JSONObject.quote(content)});"
private fun preprocessMathMarkdown(content: String): String {
    var text = content.replace("\r\n", "\n").replace("\r", "\n")
    text = Regex("""\$\$([\s\S]*?)\$\$""").replace(text) { mr ->
        val inner = mr.groupValues[1].trim()
        if (inner.isBlank()) "" else "\\[$inner\\]"
    }
    text = Regex("""\$([^\$\n]+?)\$""").replace(text) { mr ->
        val inner = mr.groupValues[1].trim()
        if (inner.isBlank()) "" else "\\($inner\\)"
    }
    val output = mutableListOf<String>()
    var inBlock = false
    val buffer = mutableListOf<String>()
    for (line in text.lines()) {
        val trimmed = line.trim()
        when {
            !inBlock && trimmed == "\\[" -> { inBlock = true; buffer.clear() }
            inBlock && trimmed == "\\]" -> {
                val formula = buffer.joinToString(" ").trim()
                if (formula.isNotBlank()) output.add("\\[$formula\\]")
                buffer.clear(); inBlock = false
            }
            inBlock -> { if (trimmed.isNotBlank()) buffer.add(trimmed) }
            else -> output.add(line)
        }
    }
    if (inBlock && buffer.isNotEmpty()) output.add("\\[${buffer.joinToString(" ")}\\]")
    return output.joinToString("\n")
}

// ── 全屏图片查看器 ──────────────────────────────────────────────────────
@Composable
private fun FullScreenImageViewer(
    imageUri: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.95f))
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 顶部：关闭按钮
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "查看题目",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "关闭",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                
                // 中部：完整图片（可滚动）
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(imageUri),
                        contentDescription = "完整题目图片",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
    }
}

