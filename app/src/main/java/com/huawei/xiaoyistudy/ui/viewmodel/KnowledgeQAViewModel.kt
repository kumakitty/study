package com.huawei.xiaoyistudy.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.xiaoyistudy.data.local.AppDatabase
import com.huawei.xiaoyistudy.data.local.ConversationMessage
import com.huawei.xiaoyistudy.data.repository.PhotoQaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class KnowledgeQAViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).conversationDao()
    private val deepSeekRepository = PhotoQaRepository()
    private val _streamingAssistantIds = MutableStateFlow<Set<Long>>(emptySet())
    val streamingAssistantIds: StateFlow<Set<Long>> = _streamingAssistantIds
    
    val messages: StateFlow<List<ConversationMessage>> = dao.getAllMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun sendMessage(content: String) {
        val trimmed = content.trim()
        if (trimmed.isBlank()) return
        
        viewModelScope.launch {
            // 1) 先保存用户输入
            dao.insertMessage(ConversationMessage(content = trimmed, isFromUser = true))

            // 2) 先插入一条 AI 占位消息，后续流式增量写回这条记录
            val aiMessageId = dao.insertMessage(
                ConversationMessage(content = "解析中...", isFromUser = false)
            )
            _streamingAssistantIds.update { it + aiMessageId }

            // 3) 调用 DeepSeek 流式接口，边收边更新 UI 对应消息
            val answerBuilder = StringBuilder()
            var lastWriteAt = 0L
            try {
                deepSeekRepository.streamSolve(trimmed).collect { delta ->
                    if (delta.isBlank()) return@collect
                    answerBuilder.append(delta)

                    // Throttle Room writes during streaming to reduce UI/recompose pressure.
                    val now = System.currentTimeMillis()
                    if (now - lastWriteAt >= 120L) {
                        lastWriteAt = now
                        dao.updateMessageContent(aiMessageId, answerBuilder.toString())
                    }
                }
            } finally {
                _streamingAssistantIds.update { it - aiMessageId }
            }

            // 4) 兜底：流式无有效内容时写入友好提示
            if (answerBuilder.isEmpty()) {
                dao.updateMessageContent(aiMessageId, "抱歉，我暂时没有生成有效回答，请稍后再试。")
            } else {
                // Final pass after stream completion for cleaner markdown-like display.
                val finalized = finalizeAssistantContent(answerBuilder.toString())
                dao.updateMessageContent(aiMessageId, finalized)
            }
        }
    }


    fun clearHistory() {
        viewModelScope.launch {
            dao.clearHistory()
            _streamingAssistantIds.value = emptySet()
        }
    }

    private fun finalizeAssistantContent(raw: String): String {
        var text = raw.replace("\r\n", "\n").replace("\r", "\n")
        text = text
            .replace("```math", "```")
            .replace("```latex", "```")
            .replace("```", "")
            .replace("**", "")
            .replace("__", "")
            .replace(Regex("""^\s{0,3}#{1,6}\s*""", RegexOption.MULTILINE), "")
        text = Regex("""\$\$([\s\S]*?)\$\$""").replace(text) { mr ->
            " ${mr.groupValues[1].trim()} "
        }
        text = Regex("""\$([^$\n]+?)\$""").replace(text) { mr ->
            mr.groupValues[1].trim()
        }
        return text
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
            .ifBlank { "抱歉，我暂时没有生成有效回答，请稍后再试。" }
    }
}
