package com.huawei.xiaoyistudy.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.xiaoyistudy.data.local.AppDatabase
import com.huawei.xiaoyistudy.data.local.HistoryItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).historyDao()
    
    val historyItems: StateFlow<List<HistoryItem>> = dao.getAllHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addHistory(type: String, title: String, result: String) {
        viewModelScope.launch {
            dao.insertHistory(
                HistoryItem(
                    type = type,
                    title = title,
                    result = result
                )
            )
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            dao.clearHistory()
        }
    }
}
