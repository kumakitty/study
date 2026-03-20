package com.huawei.xiaoyistudy.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库版本 3 -> 4 的迁移
 * 为高频查询字段补充索引
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Clean up old custom index names if they exist.
        db.execSQL("DROP INDEX IF EXISTS idx_mistake_book_subject")
        db.execSQL("DROP INDEX IF EXISTS idx_mistake_book_timestamp")
        db.execSQL("DROP INDEX IF EXISTS idx_conversation_history_timestamp")
        db.execSQL("DROP INDEX IF EXISTS idx_learning_history_timestamp")

        // Create indices using Room default naming to satisfy schema validation.
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_mistake_book_subject ON mistake_book(subject)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_mistake_book_timestamp ON mistake_book(timestamp DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_conversation_history_timestamp ON conversation_history(timestamp DESC)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS index_learning_history_timestamp ON learning_history(timestamp DESC)"
        )
    }
}

/**
 * 数据库版本 4 -> 5 的迁移
 * 修复旧版本中自定义索引命名与 Room 默认命名不一致导致的校验失败。
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP INDEX IF EXISTS idx_mistake_book_subject")
        db.execSQL("DROP INDEX IF EXISTS idx_mistake_book_timestamp")
        db.execSQL("DROP INDEX IF EXISTS idx_conversation_history_timestamp")
        db.execSQL("DROP INDEX IF EXISTS idx_learning_history_timestamp")

        db.execSQL("DROP INDEX IF EXISTS index_mistake_book_subject")
        db.execSQL("DROP INDEX IF EXISTS index_mistake_book_timestamp")
        db.execSQL("DROP INDEX IF EXISTS index_conversation_history_timestamp")
        db.execSQL("DROP INDEX IF EXISTS index_learning_history_timestamp")

        db.execSQL("CREATE INDEX IF NOT EXISTS index_mistake_book_subject ON mistake_book(subject)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_mistake_book_timestamp ON mistake_book(timestamp DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_conversation_history_timestamp ON conversation_history(timestamp DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_learning_history_timestamp ON learning_history(timestamp DESC)")
    }
}

/**
 * 获取所有数据库迁移
 */
fun getAllMigrations(): Array<Migration> = arrayOf(
    MIGRATION_3_4,
    MIGRATION_4_5
)


