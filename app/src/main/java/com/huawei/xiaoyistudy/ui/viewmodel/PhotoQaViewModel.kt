package com.huawei.xiaoyistudy.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.xiaoyistudy.config.ErrorMessages
import com.huawei.xiaoyistudy.data.repository.PhotoQaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// 单条追问记录
data class FollowUpEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val question: String,
    val answer: String = "",
    val isStreaming: Boolean = false
)

class PhotoQaViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PhotoQaRepository()
    private val appContext get() = getApplication<Application>()

    private val _uiState = MutableStateFlow(PhotoQaUiState())
    val uiState: StateFlow<PhotoQaUiState> = _uiState.asStateFlow()

    fun analyzeImage(
        imageUri: String,
        onResultAnalyzed: (String, String) -> Unit = { _, _ -> }
    ) {
        if (imageUri.isBlank()) {
            _uiState.value = PhotoQaUiState(error = "未获取到图片，请重新拍照或从相册导入")
            return
        }

        viewModelScope.launch {
            _uiState.value = PhotoQaUiState(isRecognizing = true)
            runCatching {
                var ocrText = ""

                // ── Step 1: OCR (Aliyun primary, Paddle fallback) ────────────
                repository.recognizeText(appContext, imageUri).collect { text ->
                    ocrText = text
                    _uiState.update {
                        it.copy(isRecognizing = false, ocrText = text, isStreaming = true)
                    }
                }

                // ── Step 2: Cloud LLM streaming ──────────────────────────────
                repository.streamSolve(ocrText).collect { delta ->
                    _uiState.update { state ->
                        state.copy(answer = state.answer + delta)
                    }
                }

                _uiState.update { it.copy(isStreaming = false, isCompleted = true) }
                onResultAnalyzed(ocrText, _uiState.value.answer)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isRecognizing = false,
                        isStreaming = false,
                        error = error.message ?: ErrorMessages.UNKNOWN_ERROR
                    )
                }
            }
        }
    }

    /** 发送追问，基于已有的 OCR 文本和初次解析结果构造上下文 */
    fun sendFollowUp(question: String) {
        if (question.isBlank()) return

        val newEntry = FollowUpEntry(question = question, isStreaming = true)
        _uiState.update { it.copy(followUps = it.followUps + newEntry, isStreaming = true) }

        val prompt = buildFollowUpPrompt(question)

        viewModelScope.launch {
            runCatching {
                repository.streamSolve(prompt).collect { delta ->
                    _uiState.update { state ->
                        val updated = state.followUps.map { entry ->
                            if (entry.id == newEntry.id)
                                entry.copy(answer = entry.answer + delta)
                            else entry
                        }
                        state.copy(followUps = updated)
                    }
                }
                // 流式结束
                _uiState.update { state ->
                    val updated = state.followUps.map { entry ->
                        if (entry.id == newEntry.id) entry.copy(isStreaming = false)
                        else entry
                    }
                    state.copy(followUps = updated, isStreaming = false)
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    val updated = state.followUps.map { entry ->
                        if (entry.id == newEntry.id)
                            entry.copy(
                                answer = "发生错误：${error.message ?: ErrorMessages.UNKNOWN_ERROR}",
                                isStreaming = false
                            )
                        else entry
                    }
                    state.copy(followUps = updated, isStreaming = false)
                }
            }
        }
    }

    private fun buildFollowUpPrompt(question: String): String {
        val state = _uiState.value
        return buildString {
            if (state.ocrText.isNotBlank()) {
                appendLine("【原题】")
                appendLine(state.ocrText)
                appendLine()
            }
            if (state.answer.isNotBlank()) {
                appendLine("【初次解析】")
                appendLine(state.answer)
                appendLine()
            }
            if (state.followUps.size > 1) {
                appendLine("【历史追问】")
                state.followUps.dropLast(1).forEach { entry ->
                    appendLine("问：${entry.question}")
                    if (entry.answer.isNotBlank()) appendLine("答：${entry.answer}")
                }
                appendLine()
            }
            appendLine("【追问】")
            append(question)
        }
    }
}

data class PhotoQaUiState(
    val isRecognizing: Boolean = false,
    val isStreaming: Boolean = false,
    val ocrText: String = "",
    val answer: String = "",
    val followUps: List<FollowUpEntry> = emptyList(),
    val isCompleted: Boolean = false,
    val error: String? = null
)
