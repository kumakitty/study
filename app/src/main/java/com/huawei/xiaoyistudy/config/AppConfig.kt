package com.huawei.xiaoyistudy.config

/**
 * API配置常量
 */
object ApiConfig {
    // 基础URL - 应该根据构建类型进行配置
    const val BASE_URL = "https://api.xiaoyistudy.com/"
    
    // 网络超时设置（毫秒）
    const val CONNECT_TIMEOUT_MS = 30000L
    const val READ_TIMEOUT_MS = 30000L
    const val WRITE_TIMEOUT_MS = 30000L
    
    // 重试配置
    const val MAX_RETRIES = 3
    const val INITIAL_RETRY_DELAY_MS = 500L
    const val MAX_RETRY_DELAY_MS = 10000L
    const val RETRY_BACKOFF_MULTIPLIER = 2.0

    // Network debug logging switch for Retrofit/OkHttp.
    const val ENABLE_HTTP_LOGGING = true
}

/**
 * 应用配置常量
 */
object AppConfig {
    // 缓存配置
    const val CACHE_DURATION_MINUTES = 60
    const val MAX_IMAGE_WIDTH = 1080
    const val MAX_IMAGE_HEIGHT = 1920
    const val IMAGE_COMPRESSION_QUALITY = 85

    // OCR 扩展开关：默认关闭，避免影响主识别流程。
    const val ENABLE_QUESTION_DETECTOR_HOOK = false
    
    // 强制仅使用 Aliyun OCR，不允许 Paddle 回退
    // 设置为 true 时，OCR 失败不会回退到本地 Paddle，而是直接抛出异常
    // 这样可以避免本地识别误判的问题
    const val FORCE_ALIYUN_ONLY = true
    
    // 分页配置
    const val DEFAULT_PAGE_SIZE = 20
    const val PREFETCH_DISTANCE = 10
}

/**
 * 错误消息常量
 */
object ErrorMessages {
    const val NETWORK_ERROR = "网络连接失败，请检查网络设置"
    const val TIMEOUT_ERROR = "请求超时，请重试"
    const val SERVER_ERROR = "服务器错误，请稍后重试"
    const val UNKNOWN_ERROR = "发生未知错误，请联系客服"
    const val INVALID_INPUT = "输入内容无效"
}

