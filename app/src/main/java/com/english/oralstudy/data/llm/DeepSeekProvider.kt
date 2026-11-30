package com.english.oralstudy.data.llm

import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.util.LogUtils
import com.english.oralstudy.util.NetworkClient
import com.english.oralstudy.util.bi
import com.english.oralstudy.util.toUserFriendlyMessage
import com.english.oralstudy.util.withNetworkRetry
import com.google.gson.GsonBuilder
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * DeepSeek LLM 提供者
 * Retrofit + OkHttp，网络协程用 Mutex + withLock 串行化
 *
 * 与上一版的差别（批1）：
 * - 去掉 HttpLoggingInterceptor(BODY)：它会把 Authorization 头和请求体原文打进 logcat
 * - Key 从 Keystore 解密读取，代码里不再有明文
 * - 网络类异常统一重试，异常信息换成中文可读，供上层直接弹窗
 */
class DeepSeekProvider : LlmProvider {

    companion object {
        private const val TAG = "DeepSeekProvider"
    }

    private val mutex = Mutex()
    private val api: DeepSeekApi

    init {
        val okHttpClient = NetworkClient.withTimeout(Constants.DEEPSEEK_TIMEOUT_MS)
            .newBuilder()
            // 付费请求禁止 OkHttp 底层自动重发（旧连接失效时可能重发 POST 导致重复计费）
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .addHeader("Authorization", "Bearer ${AppSettings.apiKey}")
                    .addHeader("Content-Type", "application/json")
                    .build()
                chain.proceed(request)
            }
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(Constants.DEEPSEEK_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()

        api = retrofit.create(DeepSeekApi::class.java)
    }

    override suspend fun chat(request: LlmRequest): LlmResponse = mutex.withLock {
        // Key 缺失属于本地可判定错误，不消耗网络重试
        if (AppSettings.apiKey.isBlank()) {
            throw IllegalStateException(
                bi(
                    "尚未配置 DeepSeek API Key，请在设置中填写",
                    "DeepSeek API key not set. Add it in Settings."
                )
            )
        }

        val userMessageCount = request.messages.count { it.role == "user" }
        withNetworkRetry(TAG) {
            try {
                // 只记长度和轮数，不记消息正文（课文内容不进日志）
                LogUtils.i(TAG, "请求 DeepSeek：本轮 ${userMessageCount} 条用户消息")

                val response = api.chatCompletion(request)

                response.usage?.let { usage ->
                    LogUtils.i(
                        TAG,
                        "token 用量 prompt=${usage.promptTokens} completion=${usage.completionTokens}"
                    )
                }
                LogUtils.i(TAG, "DeepSeek 返回正常：内容 ${response.choices.firstOrNull()?.message?.content?.length ?: 0} 字符")

                response
            } catch (e: Exception) {
                LogUtils.e(TAG, "DeepSeek 调用失败：${e.toUserFriendlyMessage()}", e)
                throw e
            }
        }
    }

    override fun getProviderName(): String = "DeepSeek"
}
