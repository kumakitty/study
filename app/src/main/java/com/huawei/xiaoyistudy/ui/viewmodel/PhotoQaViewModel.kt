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

class PhotoQaViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PhotoQaRepository()
    private val appContext  get() = getApplication<Application>()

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

                // ── Step 1: Local PaddleOCR ──────────────────────────────────
                repository.recognizeWithPaddle(appContext, imageUri).collect { text ->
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
                        isStreaming    = false,
                        error = error.message ?: ErrorMessages.UNKNOWN_ERROR
                    )
                }
            }
        }
    }
}

data class PhotoQaUiState(
    val isRecognizing: Boolean = false,
    val isStreaming:   Boolean = false,
    val ocrText:       String  = "",
    val answer:        String  = "",
    val isCompleted:   Boolean = false,
    val error:         String? = null
)

