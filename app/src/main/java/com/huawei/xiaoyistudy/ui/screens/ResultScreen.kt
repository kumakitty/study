package com.huawei.xiaoyistudy.ui.screens

import android.view.MotionEvent
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huawei.xiaoyistudy.ui.theme.PrimaryBlue
import com.huawei.xiaoyistudy.ui.viewmodel.PhotoQaViewModel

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
        return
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
    val snackbarHostState = remember { SnackbarHostState() }
    var followUpQuestion by remember { mutableStateOf("") }

    LaunchedEffect(imageUri, historyResult) {
        if (!isHistoryMode) {
            qaViewModel.analyzeImage(imageUri, onResultAnalyzed)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("拍题答疑") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        content = { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
            ) {
                item {
                    // 原图标题
                    Text("原图", fontWeight = FontWeight.Bold, color = PrimaryBlue, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                }
                
                item {
                    // 原图展示 - 进一步缩小尺寸
                    if (imageUri.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2.8f)
                        ) {
                            androidx.compose.foundation.Image(
                                painter = coil.compose.rememberAsyncImagePainter(model = imageUri),
                                contentDescription = "原图",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                item {
                    // OCR 识别结果
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF5F7FF),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("识别结果", fontWeight = FontWeight.Bold, color = PrimaryBlue, fontSize = 12.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = when {
                                    isHistoryMode -> historyTitle.ifBlank { "历史记录" }
                                    state.isRecognizing -> "正在识别题目，请稍候..."
                                    state.ocrText.isBlank() -> "暂无识别内容"
                                    else -> state.ocrText
                                },
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                item {
                    // AI解析流式输出 - 使用 WebView + MathJax 渲染 LaTeX
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            val sectionTitle = "解析结果"
                            Text(sectionTitle, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))

                            val displayContent = when {
                                isHistoryMode -> historyResult
                                state.answer.isNotBlank() -> state.answer
                                else -> ""
                            }

                            if (displayContent.isNotBlank()) {
                                // 使用 WebView 渲染含 LaTeX 的内容（通过 MathJax）
                                AndroidView(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(420.dp),
                                    factory = { context ->
                                        WebView(context).apply {
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                            isVerticalScrollBarEnabled = true
                                            isHorizontalScrollBarEnabled = false
                                            overScrollMode = WebView.OVER_SCROLL_IF_CONTENT_SCROLLS
                                            webViewClient = WebViewClient()

                                            // Let WebView consume vertical gestures so long content can scroll inside the box.
                                            setOnTouchListener { v, event ->
                                                when (event.actionMasked) {
                                                    MotionEvent.ACTION_DOWN,
                                                    MotionEvent.ACTION_MOVE -> v.parent?.requestDisallowInterceptTouchEvent(true)
                                                    MotionEvent.ACTION_UP -> {
                                                        v.parent?.requestDisallowInterceptTouchEvent(false)
                                                        v.performClick()
                                                    }
                                                    MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
                                                }
                                                false
                                            }

                                            loadDataWithBaseURL(
                                                "https://cdn.jsdelivr.net/",
                                                buildMathJaxShellHtml(),
                                                "text/html",
                                                "utf-8",
                                                null
                                            )
                                        }
                                    },
                                    update = { webView ->
                                        val renderedContent = preprocessMathMarkdown(displayContent)
                                        if (webView.tag != renderedContent) {
                                            webView.tag = renderedContent
                                            webView.evaluateJavascript(buildMathJaxRenderScript(renderedContent), null)
                                        }
                                    }
                                )
                            } else if (state.isStreaming) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("正在流式生成讲解...")
                                }
                            } else {
                                Text("等待开始...", color = Color.Gray)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                item {
                    // AI追问输入框
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("AI追问", fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                TextField(
                                    value = followUpQuestion,
                                    onValueChange = { followUpQuestion = it },
                                    placeholder = { Text("输入进一步的问题...") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp, max = 100.dp),
                                    singleLine = false,
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color(0xFFF5F7FF),
                                        unfocusedContainerColor = Color(0xFFF5F7FF),
                                        focusedIndicatorColor = PrimaryBlue,
                                        unfocusedIndicatorColor = Color.LightGray
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        if (followUpQuestion.isNotBlank()) {
                                            // TODO: 后续集成大模型追问接口
                                            followUpQuestion = ""
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 40.dp),
                                    enabled = followUpQuestion.isNotBlank()
                                ) {
                                    Text("发送")
                                }
                            }
                        }
                    }
                }

                // 错误提示和重试按钮
                if (!isHistoryMode && !state.error.isNullOrBlank()) {
                    item {
                        val rawError = state.error.orEmpty()
                        val userMessage = if (
                            rawError.contains("PaddleOCR", ignoreCase = true) ||
                            rawError.contains("libNative", ignoreCase = true)
                        ) {
                            "OCR引擎初始化失败，请先执行 downloadOcrDeps 并重新安装应用"
                        } else {
                            rawError
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = userMessage, color = Color.Red)
                        if (userMessage != rawError) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = rawError, color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { qaViewModel.analyzeImage(imageUri, onResultAnalyzed) }) {
                            Text("重试")
                        }
                    }
                }
            }
        }
    )
}


private fun formatSummaryOutput(raw: String): String {
    val lines = raw
        .lines()
        .map { it.trim() }
        .filter { it.isNotBlank() }
    if (lines.isEmpty()) return ""

    val answerLine = lines.firstOrNull {
        it.contains("答案") || it.contains("结果") || it.contains("因此") || it.contains("所以")
    } ?: lines.first()

    val stepLines = lines.filter {
        it.matches(Regex("^\\d+[.、].*")) ||
            it.matches(Regex("^第[0-9一二三四五六七八九十百千万两]+步.*")) ||
            it.matches(Regex("^步骤[0-9一二三四五六七八九十百千万两]+.*"))
    }

    val ideaLines = lines.filter { it != answerLine && it !in stepLines }
    val ideaText = if (ideaLines.isNotEmpty()) {
        ideaLines.take(2).joinToString("\n")
    } else {
        raw.replace("\n", "").take(80)
    }

    val normalizedSteps = if (stepLines.isNotEmpty()) {
        stepLines
    } else {
        raw
            .replace("\n", "")
            .split("。", "；")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(3)
            .mapIndexed { index, s -> "${index + 1}. $s" }
    }

    return buildString {
        appendLine("答案：")
        appendLine(answerLine)
        appendLine()
        appendLine("整体思路：")
        appendLine(ideaText)
        appendLine()
        appendLine("解题步骤：")
        if (normalizedSteps.isEmpty()) {
            append("1. 根据题意列出已知条件并建立关系。")
        } else {
            append(normalizedSteps.joinToString("\n"))
        }
    }.trim()
}

private fun buildMathJaxShellHtml(): String {
    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <script>
                window.MathJax = {
                    tex: {
                        inlineMath: [['\\\\(', '\\\\)']],
                        displayMath: [['\\\\[', '\\\\]']],
                        processEscapes: true,
                        tags: 'none'
                    },
                    startup: { typeset: false },
                    options: {
                        skipHtmlTags: ['script', 'noscript', 'style', 'textarea', 'pre']
                    }
                };
            </script>
            <script src="https://cdn.jsdelivr.net/npm/marked/marked.min.js"></script>
            <script async src="https://cdn.jsdelivr.net/npm/mathjax@3/es5/tex-mml-chtml.js"></script>
            <style>
                body {
                    font-family: sans-serif;
                    font-size: 14px;
                    margin: 0;
                    padding: 0;
                    line-height: 1.6;
                    color: #222;
                    word-break: break-word;
                }
                #content { white-space: normal; }
                p, li, blockquote, h1, h2, h3, h4, h5, h6 { margin: 0 0 12px 0; }
                ul, ol { padding-left: 20px; margin: 0 0 12px 0; }
                blockquote { border-left: 4px solid #ddd; padding-left: 12px; color: #555; }
                hr { border: none; border-top: 1px solid #e0e0e0; margin: 16px 0; }
                code { background: #f5f5f5; padding: 2px 4px; border-radius: 4px; }
                .math-block { display: block; margin: 12px 0; overflow-x: auto; }
                .math-inline { display: inline; }
                .MathJax { max-width: 100%; overflow-x: auto; }
            </style>
        </head>
        <body>
            <div id="content"></div>
            <script>
                if (window.marked) {
                    marked.setOptions({ gfm: true, breaks: true });
                }

                window.renderMathContent = function(raw) {
                    // ── Step 1: save all LaTeX blocks as opaque placeholders ─────────
                    var mathStore = [];
                    var MARK_D   = '\u0002D';   // display math prefix
                    var MARK_I   = '\u0002I';   // inline math prefix
                    var MARK_END = '\u0003';    // placeholder suffix
                    var counter  = 0;

                    var text = raw;

                    // \[...\]  display math (may span multiple lines)
                    text = text.replace(/\\\[([\s\S]*?)\\\]/g, function(_, inner) {
                        var id = counter++;
                        mathStore[id] = { display: true, math: inner };
                        return MARK_D + id + MARK_END;
                    });

                    // \(...\)  inline math
                    text = text.replace(/\\\(([\s\S]*?)\\\)/g, function(_, inner) {
                        var id = counter++;
                        mathStore[id] = { display: false, math: inner };
                        return MARK_I + id + MARK_END;
                    });

                    // ── Step 2: parse Markdown safely (no LaTeX present) ─────────────
                    var html = (window.marked && typeof marked.parse === 'function')
                        ? marked.parse(text)
                        : text.replace(/\n/g, '<br>');

                    // ── Step 3: restore LaTeX delimiters ─────────────────────────────
                    html = html.replace(/\u0002D(\d+)\u0003/g, function(_, id) {
                        return '\\[' + mathStore[parseInt(id)].math + '\\]';
                    });
                    html = html.replace(/\u0002I(\d+)\u0003/g, function(_, id) {
                        return '\\(' + mathStore[parseInt(id)].math + '\\)';
                    });

                    // Unwrap <p> that contains only a display-math block
                    html = html.replace(/<p>(\s*\\\[[\s\S]*?\\\]\s*)<\/p>/g, function(_, inner) {
                        return '<div class="math-block">' + inner + '</div>';
                    });

                    // ── Step 4: inject HTML and typeset ───────────────────────────────
                    var node = document.getElementById('content');
                    node.innerHTML = html;

                    function typesetWhenReady() {
                        if (window.MathJax && MathJax.typesetPromise) {
                            MathJax.typesetClear([node]);
                            MathJax.typesetPromise([node]);
                        } else {
                            setTimeout(typesetWhenReady, 50);
                        }
                    }

                    typesetWhenReady();
                };
            </script>
        </body>
        </html>
    """.trimIndent()
}

private fun buildMathJaxRenderScript(content: String): String {
    val rawContentJs = JSONObject.quote(content)
    return "window.renderMathContent($rawContentJs);"
}

private fun preprocessMathMarkdown(content: String): String {
    // ① Normalize line endings
    var text = content
        .replace("\r\n", "\n")
        .replace("\r", "\n")

    // ② $$...$$ (possibly multiline) → \[...\]   (process before $...$ to avoid partial matches)
    text = Regex("\\$\\$([\\s\\S]*?)\\$\\$").replace(text) { mr ->
        val inner = mr.groupValues[1].trim()
        if (inner.isBlank()) "" else "\\[$inner\\]"
    }

    // ③ $...$ inline math (single line) → \(...\)
    text = Regex("\\$([^\$\\n]+?)\\$").replace(text) { mr ->
        val inner = mr.groupValues[1].trim()
        if (inner.isBlank()) "" else "\\($inner\\)"
    }

    // ④ Collapse standalone \[ / \] lines into single-line \[...\]
    //    (The JS regex already handles multiline \[...\], but collapsing here
    //     avoids edge-cases with blank lines inside the block.)
    val lines = text.lines()
    val output = mutableListOf<String>()
    var inBlock = false
    val buffer = mutableListOf<String>()

    for (line in lines) {
        val trimmed = line.trim()
        when {
            !inBlock && trimmed == "\\[" -> {
                inBlock = true
                buffer.clear()
            }
            inBlock && trimmed == "\\]" -> {
                val formula = buffer.joinToString(" ").trim()
                if (formula.isNotBlank()) output.add("\\[$formula\\]")
                buffer.clear()
                inBlock = false
            }
            inBlock -> { if (trimmed.isNotBlank()) buffer.add(trimmed) }
            else -> output.add(line)
        }
    }
    if (inBlock && buffer.isNotEmpty()) {
        output.add("\\[${buffer.joinToString(" ")}\\]")
    }

    return output.joinToString("\n")
}


