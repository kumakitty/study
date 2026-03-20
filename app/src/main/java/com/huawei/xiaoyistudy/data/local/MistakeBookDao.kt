package com.huawei.xiaoyistudy.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MistakeBookDao {
    @Query("SELECT * FROM mistake_book ORDER BY timestamp DESC")
    fun getAllMistakes(): Flow<List<MistakeBookItem>>

    @Query("SELECT * FROM mistake_book WHERE subject = :subject ORDER BY timestamp DESC")
    fun getMistakesByCategory(subject: String): Flow<List<MistakeBookItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMistake(item: MistakeBookItem)

    @Delete
    suspend fun deleteMistake(item: MistakeBookItem)

    @Update
    suspend fun updateMistake(item: MistakeBookItem)

    @Query("SELECT * FROM mistake_book WHERE id = :id LIMIT 1")
    suspend fun getMistakeById(id: Long): MistakeBookItem?
}
