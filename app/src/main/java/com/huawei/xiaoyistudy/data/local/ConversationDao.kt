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
    suspend fun insertMessage(message: ConversationMessage)

    @Query("DELETE FROM conversation_history")
    suspend fun clearHistory()
}
