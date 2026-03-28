package com.huawei.xiaoyistudy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huawei.xiaoyistudy.ui.theme.PrimaryBlue
import com.huawei.xiaoyistudy.ui.viewmodel.PhotoQaViewModel
import kotlinx.coroutines.delay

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

//     CorrectionResultScreen(
//         mode = mode,
//         onBack = onBack,
//         mistakeViewModel = mistakeViewModel,
//         onResultAnalyzed = onResultAnalyzed
//     )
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
    val answerScrollState = rememberScrollState()
    var followUpQuestion by remember { mutableStateOf("") }

    LaunchedEffect(imageUri, historyResult) {
        if (!isHistoryMode) {
            qaViewModel.analyzeImage(imageUri, onResultAnalyzed)
        }
    }

    // Debounced answer scroll - only scroll when streaming completes or after a delay
    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted && state.answer.isNotBlank()) {
            delay(100) // Small delay to allow layout to stabilize
            try {
                answerScrollState.animateScrollTo(answerScrollState.maxValue)
            } catch (_: Exception) {
                // Silently ignore scroll errors if layout hasn't finalized
            }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
            ) {
                // 原图展示
                if (imageUri.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.5f)
                    ) {
                        androidx.compose.foundation.Image(
                            painter = coil.compose.rememberAsyncImagePainter(model = imageUri),
                            contentDescription = "原图",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // OCR 识别结果
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF5F7FF),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("PaddleOCR识别结果", fontWeight = FontWeight.Bold, color = PrimaryBlue)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                isHistoryMode -> historyTitle.ifBlank { "历史记录" }
                                state.isRecognizing -> "正在识别题目，请稍候..."
                                state.ocrText.isBlank() -> "暂无识别内容"
                                else -> state.ocrText
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // AI解析流式输出 - 完整显示且可滚动
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        val sectionTitle = if (!isHistoryMode && state.isCompleted && state.answer.isNotBlank()) {
                            "生成总结"
                        } else {
                            "解析中"
                        }
                        Text(sectionTitle, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))

                        // 完整内容可滚动展示
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(answerScrollState)
                                .heightIn(min = 120.dp, max = 500.dp)
                        ) {
                            when {
                                isHistoryMode -> {
                                    DisplayFormattedSummary(formatSummaryOutput(historyResult))
                                }
                                state.isStreaming && state.answer.isBlank() -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("正在流式生成讲解...")
                                    }
                                }
                                state.answer.isNotBlank() -> {
                                    val display = if (state.isCompleted) {
                                        formatSummaryOutput(state.answer)
                                    } else {
                                        state.answer
                                    }
                                    if (state.isCompleted) {
                                        DisplayFormattedSummary(display)
                                    } else {
                                        Text(display, fontSize = 14.sp, lineHeight = 22.sp)
                                    }
                                }
                                else -> {
                                    Text("等待开始...", color = Color.Gray)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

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

                // 错误提示和重试按钮
                if (!isHistoryMode && !state.error.isNullOrBlank()) {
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
    )
}

@Composable
private fun DisplayFormattedSummary(text: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val sections = text.split("\n\n")
        for ((idx, section) in sections.withIndex()) {
            if (section.isBlank()) continue

            val lines = section.lines()
            val headerLine = lines.firstOrNull() ?: continue
            val bodyLines = lines.drop(1)

            // Determine icon and color based on header
            val (icon, headerColor) = when {
                headerLine.contains("答案") -> "✓" to Color(0xFF4CAF50)
                headerLine.contains("整体思路") -> "💡" to Color(0xFF2196F3)
                headerLine.contains("解题步骤") -> "📋" to Color(0xFFFF9800)
                else -> "•" to Color(0xFF666666)
            }

            // Header row with icon and styled text
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = headerColor.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(4.dp)
                    )
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    icon,
                    fontSize = 16.sp,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    headerLine,
                    fontWeight = FontWeight.Bold,
                    color = headerColor,
                    fontSize = 14.sp
                )
            }

            // Body content
            if (bodyLines.isNotEmpty()) {
                Text(
                    bodyLines.joinToString("\n"),
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .padding(horizontal = 4.dp)
                )
            }

            // Divider between sections
            if (idx < sections.size - 1) {
                HorizontalDivider(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    color = Color.LightGray,
                    thickness = 1.dp
                )
            }
        }
    }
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
        it.matches(Regex("^\\d+[.、].*")) || it.startsWith("第") && it.contains("步")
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
