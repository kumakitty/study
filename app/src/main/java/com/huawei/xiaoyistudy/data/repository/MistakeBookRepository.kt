package com.huawei.xiaoyistudy.data.repository

import com.huawei.xiaoyistudy.data.local.AppDatabase
import com.huawei.xiaoyistudy.data.local.MistakeBookItem
import kotlinx.coroutines.flow.Flow

class MistakeBookRepository(database: AppDatabase) {
    private val mistakeBookDao = database.mistakeBookDao()

    fun getAllMistakes(): Flow<List<MistakeBookItem>> = mistakeBookDao.getAllMistakes()

    fun getMistakesByCategory(category: String): Flow<List<MistakeBookItem>> =
        mistakeBookDao.getMistakesByCategory(category)

    suspend fun addMistake(mistake: MistakeBookItem) {
        mistakeBookDao.insertMistake(mistake)
    }

    suspend fun deleteMistake(mistake: MistakeBookItem) {
        mistakeBookDao.deleteMistake(mistake)
    }

    suspend fun updateMistake(mistake: MistakeBookItem) {
        mistakeBookDao.updateMistake(mistake)
    }

    suspend fun getMistakeById(id: Long): MistakeBookItem? =
        mistakeBookDao.getMistakeById(id)
}


