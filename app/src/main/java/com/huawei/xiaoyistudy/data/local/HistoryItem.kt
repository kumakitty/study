package com.huawei.xiaoyistudy.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "learning_history",
    indices = [Index("timestamp", orders = [Index.Order.DESC])]
)
data class HistoryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // "Q&A" or "Correction"
    val title: String,
    val result: String,
    val timestamp: Long = System.currentTimeMillis()
)
