package com.huawei.xiaoyistudy.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huawei.xiaoyistudy.ui.theme.PrimaryBlue
import com.huawei.xiaoyistudy.ui.theme.PrimaryGreen
import com.huawei.xiaoyistudy.ui.viewmodel.MistakeBookViewModel
import com.huawei.xiaoyistudy.ui.viewmodel.PhotoQaViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    mode: String,
    imageUri: String = "",
    historyTitle: String = "",
    historyResult: String = "",
    onBack: () -> Unit,
    mistakeViewModel: MistakeBookViewModel = viewModel(),
    qaViewModel: PhotoQaViewModel = viewModel(),
    onResultAnalyzed: (String, String) -> Unit = { _, _ -> }
) {
    if (mode == "Q&A") {
        QaResultScreen(
            imageUri = imageUri,
            historyTitle = historyTitle,
            historyResult = historyResult,
            onBack = onBack,
            mistakeViewModel = mistakeViewModel,
            qaViewModel = qaViewModel,
            onResultAnalyzed = onResultAnalyzed
        )
        return
    }

    CorrectionResultScreen(
        mode = mode,
        onBack = onBack,
        mistakeViewModel = mistakeViewModel,
        onResultAnalyzed = onResultAnalyzed
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QaResultScreen(
    imageUri: String,
    historyTitle: String,
    historyResult: String,
    onBack: () -> Unit,
    mistakeViewModel: MistakeBookViewModel,
    qaViewModel: PhotoQaViewModel,
    onResultAnalyzed: (String, String) -> Unit
) {
    val state by qaViewModel.uiState.collectAsState()
    val isHistoryMode = historyResult.isNotBlank()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    LaunchedEffect(imageUri, historyResult) {
        if (!isHistoryMode) {
            qaViewModel.analyzeImage(imageUri, onResultAnalyzed)
        }
    }

    LaunchedEffect(state.answer.length, state.ocrText.length, historyResult.length) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("AI 互动讲解") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(16.dp)
        ) {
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

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("AI解题", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    when {
                        isHistoryMode -> {
                            Text(historyResult)
                        }
                        state.isStreaming && state.answer.isBlank() -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("正在流式生成讲解...")
                            }
                        }
                        state.answer.isNotBlank() -> {
                            Text(state.answer)
                        }
                        else -> {
                            Text("等待开始...", color = Color.Gray)
                        }
                    }
                }
            }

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

            if (!isHistoryMode && state.isCompleted && state.answer.isNotBlank()) {
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SuggestionButton(
                        modifier = Modifier.weight(1f),
                        text = "举一反三",
                        icon = Icons.Rounded.AutoAwesome,
                        color = PrimaryBlue,
                        onClick = {
                            mistakeViewModel.addMistake(
                                subject = "数学",
                                questionText = state.ocrText,
                                solution = state.answer
                            )
                            scope.launch {
                                snackbarHostState.showSnackbar("已生成扩展练习并加入错题本")
                            }
                        }
                    )
                    SuggestionButton(
                        modifier = Modifier.weight(1f),
                        text = "加入错题本",
                        icon = Icons.Rounded.BookmarkAdd,
                        color = Color(0xFFFF6D00),
                        onClick = {
                            mistakeViewModel.addMistake(
                                subject = "数学",
                                questionText = state.ocrText,
                                solution = state.answer
                            )
                            scope.launch {
                                snackbarHostState.showSnackbar("已成功加入错题本")
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CorrectionResultScreen(
    mode: String,
    onBack: () -> Unit,
    mistakeViewModel: MistakeBookViewModel,
    onResultAnalyzed: (String, String) -> Unit
) {
    var isLoading by remember { mutableStateOf(true) }
    var currentStep by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val steps = listOf(
        "批改中... 扫描书写工整度：极佳。",
        "正在核对计算步骤... 第3题计算过程有误。",
        "正在生成纠错建议... 建议复习一元二次方程根的判别式。",
        "【批改完成】得分：92分。请查看详细标注。"
    )

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1500)
        isLoading = false
        for (i in 0 until steps.size) {
            currentStep = i
            kotlinx.coroutines.delay(800)
        }
        // Record to history
        onResultAnalyzed(steps.first(), steps.last())
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(if (mode == "Q&A") "AI 互动讲解" else "作业批改结果") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { /* Share */ }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(
                        color = PrimaryGreen,
                        strokeWidth = 6.dp,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        "AI 老师正在阅读题目...",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.Gray
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                // Interactive Steps
                steps.forEachIndexed { index, step ->
                    AnimatedVisibility(
                        visible = index <= currentStep,
                        enter = fadeIn() + expandVertically()
                    ) {
                        StepItem(
                            text = step,
                            isLast = index == steps.size - 1,
                            isAi = true,
                            color = PrimaryGreen
                        )
                    }
                }

                if (currentStep == steps.size - 1) {
                    Spacer(modifier = Modifier.height(32.dp))
                    
                    Text(
                        text = "下一步建议",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SuggestionButton(
                            modifier = Modifier.weight(1f),
                            text = "举一反三",
                            icon = Icons.Rounded.AutoAwesome,
                            color = PrimaryGreen,
                            onClick = { 
                                mistakeViewModel.addMistake(
                                    subject = "物理",
                                    questionText = "相似题：已知物体质量为 2kg，受力为 10N，求其加速度。",
                                    solution = "根据 F=ma, a = F/m = 10/2 = 5m/s²。"
                                )
                                scope.launch {
                                    snackbarHostState.showSnackbar("已生成相似练习题并加入错题本")
                                }
                            }
                        )
                        SuggestionButton(
                            modifier = Modifier.weight(1f),
                            text = "加入错题本",
                            icon = Icons.Rounded.BookmarkAdd,
                            color = Color(0xFFFF6D00),
                            onClick = { 
                                mistakeViewModel.addMistake(
                                    subject = "数学",
                                    questionText = steps.first(),
                                    solution = steps.last()
                                )
                                scope.launch {
                                    snackbarHostState.showSnackbar("已成功加入错题本")
                                }
                            }
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(24.dp))
                    
                    Button(
                        onClick = { /* Start Chat */ },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryGreen
                        ),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Icon(Icons.Rounded.Chat, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("不懂就问 (连麦互动)")
                    }
                }
            }
        }
    }
}

@Composable
fun StepItem(text: String, isLast: Boolean, isAi: Boolean, color: Color) {
    Row(
        modifier = Modifier
            .padding(vertical = 8.dp)
            .fillMaxWidth(),
        horizontalArrangement = if (isAi) Arrangement.Start else Arrangement.End
    ) {
        if (isAi) {
            Surface(
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
                color = if (isLast) color.copy(alpha = 0.15f) else Color(0xFFF0F2F5),
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                Text(
                    text = text,
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        lineHeight = 24.sp,
                        fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                        color = if (isLast) color else Color.Unspecified
                    )
                )
            }
        }
    }
}

@Composable
fun SuggestionButton(
    modifier: Modifier = Modifier,
    text: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

