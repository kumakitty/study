package com.huawei.xiaoyistudy.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [MistakeBookItem::class, ConversationMessage::class, HistoryItem::class], version = 5, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun mistakeBookDao(): MistakeBookDao
    abstract fun conversationDao(): ConversationDao
    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "xiaoyi_study_database"
                )
                .addMigrations(*getAllMigrations())
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
