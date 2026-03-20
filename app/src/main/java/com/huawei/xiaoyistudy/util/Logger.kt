package com.huawei.xiaoyistudy.util

import timber.log.Timber

/**
 * 统一的日志记录工具类
 */
object Logger {
    init {
        // 避免重复初始化日志树
        if (Timber.forest().isEmpty()) {
            Timber.plant(Timber.DebugTree())
        }
    }

    fun d(tag: String, message: String) = Timber.tag(tag).d(message)
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Timber.tag(tag).e(throwable, message)
        } else {
            Timber.tag(tag).e(message)
        }
    }
    fun w(tag: String, message: String) = Timber.tag(tag).w(message)
    fun i(tag: String, message: String) = Timber.tag(tag).i(message)

    fun logException(exception: Exception, tag: String = "XiaoyiStudy") {
        Timber.tag(tag).e(exception, "Exception occurred")
    }
}



