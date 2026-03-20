package com.huawei.xiaoyistudy.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "mistake_book",
    indices = [
        Index("subject"),
        Index("timestamp", orders = [Index.Order.DESC])
    ]
)
data class MistakeBookItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String, // Math, Chinese, English, Physics, Chemistry, Others
    val questionImage: String,
    val questionText: String = "",
    val solution: String,
    val timestamp: Long = System.currentTimeMillis()
)
