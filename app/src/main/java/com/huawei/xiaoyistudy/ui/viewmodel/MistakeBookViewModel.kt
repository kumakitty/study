package com.huawei.xiaoyistudy.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.huawei.xiaoyistudy.data.local.AppDatabase
import com.huawei.xiaoyistudy.data.local.MistakeBookItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MistakeBookViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application).mistakeBookDao()
    
    val selectedCategory = MutableStateFlow("全部")
    
    @OptIn(ExperimentalCoroutinesApi::class)
    val mistakes: StateFlow<List<MistakeBookItem>> = selectedCategory.flatMapLatest { category ->
        if (category == "全部") {
            dao.getAllMistakes()
        } else {
            dao.getMistakesByCategory(category)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addMistake(subject: String, questionText: String, solution: String) {
        viewModelScope.launch {
            dao.insertMistake(
                MistakeBookItem(
                    subject = subject,
                    questionImage = "",
                    questionText = questionText,
                    solution = solution
                )
            )
        }
    }

    fun deleteMistake(item: MistakeBookItem) {
        viewModelScope.launch {
            dao.deleteMistake(item)
        }
    }
}
