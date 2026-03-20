package com.huawei.xiaoyistudy.data.repository

import com.huawei.xiaoyistudy.data.local.AppDatabase
import com.huawei.xiaoyistudy.data.local.ConversationMessage
import kotlinx.coroutines.flow.Flow

class KnowledgeQARepository(database: AppDatabase) {
    private val conversationDao = database.conversationDao()

    fun getAllMessages(): Flow<List<ConversationMessage>> = conversationDao.getAllMessages()

    suspend fun insertMessage(message: ConversationMessage) {
        conversationDao.insertMessage(message)
    }

    suspend fun clearHistory() {
        conversationDao.clearHistory()
    }
}

