package com.huawei.xiaoyistudy.data.repository

import com.huawei.xiaoyistudy.data.local.AppDatabase
import com.huawei.xiaoyistudy.data.local.HistoryItem
import kotlinx.coroutines.flow.Flow

class HistoryRepository(database: AppDatabase) {
    private val historyDao = database.historyDao()

    fun getAllHistory(): Flow<List<HistoryItem>> = historyDao.getAllHistory()

    suspend fun insertHistory(item: HistoryItem) {
        historyDao.insertHistory(item)
    }

    suspend fun deleteHistory(item: HistoryItem) {
        historyDao.deleteHistory(item)
    }

    suspend fun clearHistory() {
        historyDao.clearHistory()
    }
}

