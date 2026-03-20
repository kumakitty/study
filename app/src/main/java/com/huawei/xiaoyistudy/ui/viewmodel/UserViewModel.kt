package com.huawei.xiaoyistudy.ui.viewmodel

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class UserViewModel : ViewModel() {
    private val _selectedGrade = MutableStateFlow("研究生")
    val selectedGrade: StateFlow<String> = _selectedGrade

    fun updateGrade(grade: String) {
        _selectedGrade.value = grade
    }
}
