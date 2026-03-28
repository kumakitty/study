package com.huawei.xiaoyistudy.data.remote

import com.huawei.xiaoyistudy.config.ApiConfig
import com.huawei.xiaoyistudy.util.Logger
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

interface ApiService {
    @POST("ai/solve")
    suspend fun solveProblem(@Body request: SolveRequest): SolveResponse

    companion object {
        private var instance: ApiService? = null

        fun getInstance(): ApiService {
            return instance ?: synchronized(this) {
                val service = create()
                instance = service
                service
            }
        }

        private fun create(): ApiService {
            val logger = HttpLoggingInterceptor { message ->
                Logger.d("OkHttp", message)
            }.apply {
                level = if (ApiConfig.ENABLE_HTTP_LOGGING) {
                    HttpLoggingInterceptor.Level.BODY
                } else {
                    HttpLoggingInterceptor.Level.NONE
                }
            }

            val client = OkHttpClient.Builder()
                .addInterceptor(logger)
                .connectTimeout(ApiConfig.CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(ApiConfig.READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .writeTimeout(ApiConfig.WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(true)
                .build()

            val moshi = Moshi.Builder()
                .add(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(ApiConfig.BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(ApiService::class.java)
        }
    }
}

data class SolveRequest(val imageBase64: String, val prompt: String)
data class SolveResponse(val answer: String, val explanation: String)
