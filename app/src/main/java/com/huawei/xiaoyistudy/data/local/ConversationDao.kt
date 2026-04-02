package com.huawei.xiaoyistudy.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversation_history ORDER BY timestamp ASC")
    fun getAllMessages(): Flow<List<ConversationMessage>>

    @Insert
    suspend fun insertMessage(message: ConversationMessage): Long

    @Query("UPDATE conversation_history SET content = :content, timestamp = :timestamp WHERE id = :id")
    suspend fun updateMessageContent(id: Long, content: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM conversation_history")
    suspend fun clearHistory()
}
