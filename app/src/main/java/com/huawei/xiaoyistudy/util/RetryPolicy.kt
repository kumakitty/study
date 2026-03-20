package com.huawei.xiaoyistudy.util

import kotlinx.coroutines.delay
import kotlin.math.pow

/**
 * 网络请求重试辅助类
 * 实现指数退避策略的自动重试
 */
object RetryPolicy {
    /**
     * 执行操作并根据条件进行重试
     *
     * @param maxRetries 最大重试次数
     * @param initialDelayMs 初始延迟时间（毫秒）
     * @param maxDelayMs 最大延迟时间（毫秒）
     * @param backoffMultiplier 退避倍数
     * @param shouldRetry 判断是否应该重试的条件
     * @param block 要执行的操作
     */
    suspend inline fun <T> withRetry(
        maxRetries: Int = 3,
        initialDelayMs: Long = 100,
        maxDelayMs: Long = 10000,
        backoffMultiplier: Double = 2.0,
        shouldRetry: (Exception) -> Boolean = { true },
        block: suspend () -> T
    ): T {
        var lastException: Exception? = null

        repeat(maxRetries + 1) { attempt ->
            try {
                return block()
            } catch (e: Exception) {
                lastException = e

                if (attempt < maxRetries && shouldRetry(e)) {
                    val delayMs = (initialDelayMs * backoffMultiplier.pow(attempt)).toLong()
                        .coerceAtMost(maxDelayMs)
                    Logger.w("RetryPolicy", "Retry attempt ${attempt + 1}/$maxRetries after ${delayMs}ms")
                    delay(delayMs)
                } else {
                    throw e
                }
            }
        }

        throw lastException ?: Exception("Unknown error in retry logic")
    }

    /**
     * 判断异常是否应该进行重试
     */
    fun isRetryable(exception: Exception): Boolean {
        return when (exception) {
            is java.net.SocketException,
            is java.net.SocketTimeoutException,
            is java.net.UnknownHostException,
            is java.io.InterruptedIOException -> true
            else -> false
        }
    }
}

