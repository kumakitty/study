package com.huawei.xiaoyistudy.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.xiaoyistudy.data.local.AppDatabase
import com.huawei.xiaoyistudy.data.local.ConversationMessage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

class KnowledgeQAViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).conversationDao()
    
    val messages: StateFlow<List<ConversationMessage>> = dao.getAllMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun sendMessage(content: String) {
        if (content.isBlank()) return
        
        viewModelScope.launch {
            // Save user message
            dao.insertMessage(ConversationMessage(content = content, isFromUser = true))
            
            // Simulate AI thinking
            delay(1000)
            
            // Generate simulated AI response
            val aiResponse = generateAiResponse(content)
            dao.insertMessage(ConversationMessage(content = aiResponse, isFromUser = false))
        }
    }

    private fun generateAiResponse(query: String): String {
        return when {
            query.contains("光合作用") || query.contains("photosynthesis") -> 
                "光合作用（Photosynthesis）是植物、藻类和某些细菌利用光能将水和二氧化碳转化为葡萄糖并释放氧气的过程。它是地球上生物生存的基础。"
            query.contains("一元二次方程") || query.contains("quadratic equation") -> 
                "解一元二次方程 ax² + bx + c = 0 的通用公式是 x = [-b ± √(b² - 4ac)] / 2a。其中 b² - 4ac 称为判别式。"
            query.contains("你好") || query.contains("hello") -> 
                "你好！我是你的AI学习助手。你可以问我任何学科相关的知识点。"
            else -> "这是一个非常好的问题！关于'$query'，简单来说..." + 
                    "（这里是AI生成的详细解释）。如果你需要更深入的了解，可以告诉我你想听哪个方面的细节。"
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            dao.clearHistory()
        }
    }
}
