package com.english.oralstudy.util

import com.english.oralstudy.Constants
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * 全局共享 OkHttp 客户端
 *
 * 各 Provider 自建 OkHttpClient 会导致连接池、线程各自一份，且超时配置容易写歪。
 * 这里统一一份：超时取自 Constants，且不再挂 BODY 级日志拦截器
 * （那会把 Authorization 头和请求体原文打进 logcat，属于密钥泄露）。
 */
object NetworkClient {

    @Volatile
    private var defaultClient: OkHttpClient? = null

    fun get(): OkHttpClient = defaultClient ?: synchronized(this) {
        defaultClient ?: OkHttpClient.Builder()
            .connectTimeout(Constants.CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(Constants.READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(Constants.WRITE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
            .also { defaultClient = it }
    }

    /**
     * 需要不同超时的场景（如 LLM 长回复、模型下载）复制一份再改，
     * 复制会复用同一个连接池与线程池，成本很低
     */
    fun withTimeout(timeoutMs: Long): OkHttpClient =
        get().newBuilder()
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
}

/**
 * 网络重试（规则7：网络调用统一在协程里，配合各 Provider 的 Mutex 使用）
 *
 * 只对"请求确定没发出去"的异常重试：连不上服务器、DNS 解析失败。
 * 超时和其他 IO 中断一律不自动重试——合成/对话请求超时时服务端可能已完成并计费，
 * 自动重发会重复扣钱；这类失败交给用户手动点「重试」。
 * HTTP 业务错误（401 Key 无效、429 额度用完、5xx）同样不重试，
 * 且 retrofit2.HttpException 继承 IOException，必须先于 IOException 拦截掉。
 */
suspend fun <T> withNetworkRetry(
    tag: String,
    retries: Int = Constants.NETWORK_RETRY_TIMES,
    block: suspend () -> T
): T {
    var attempt = 0
    while (true) {
        try {
            return block()
        } catch (e: HttpException) {
            throw e
        } catch (e: IOException) {
            val safeToRetry = e is ConnectException || e is UnknownHostException
            attempt++
            if (!safeToRetry || attempt > retries) throw e
            LogUtils.w(tag, "网络异常，第 $attempt/$retries 次重试：${e.javaClass.simpleName}")
            delay(Constants.NETWORK_RETRY_DELAY_MS * attempt)
        }
    }
}

/**
 * 把异常翻译成用户看得懂的中文（规则：面向新人，不出现堆栈和英文术语）
 */
fun Throwable.toUserFriendlyMessage(): String = when (this) {
    is HttpException -> when (code()) {
        401, 403 -> bi(
            "API Key 无效或已过期，请在设置中重新填写",
            "Invalid or expired API key. Update it in Settings."
        )
        402 -> bi(
            "账户余额不足，请到服务商控制台充值后再试",
            "Insufficient balance. Top up in the provider console."
        )
        429 -> bi(
            "调用过于频繁或免费额度已用完，请稍后再试",
            "Too many requests or free quota used up. Try again later."
        )
        500, 502, 503, 504 -> bi(
            "服务商暂时不可用（${code()}），请稍后重试",
            "Service unavailable (${code()}). Please retry later."
        )
        else -> bi(
            "服务端返回错误（${code()}）：${message() ?: "未知"}",
            "Server error (${code()}): ${message() ?: "Unknown"}"
        )
    }

    is SocketTimeoutException -> bi(
        "连接服务器超时，请检查网络后重试",
        "Connection timed out. Check your network and retry."
    )
    is UnknownHostException -> bi(
        "无法解析服务器地址，请检查网络；若需代理请确认已开启",
        "Can't resolve the server address. Check the network and proxy settings."
    )
    is ConnectException -> bi(
        "连不上服务器，请检查网络是否可用",
        "Can't reach the server. Check your network."
    )
    is SSLException -> bi(
        "安全连接失败，通常是网络代理或证书问题",
        "Secure connection failed. Likely a proxy or certificate issue."
    )
    is IOException -> bi(
        "网络请求失败：${message ?: "连接中断"}",
        "Network request failed: ${message ?: "connection lost"}"
    )
    else -> message ?: bi(
        "发生未知错误（${javaClass.simpleName}）",
        "Unknown error (${javaClass.simpleName})"
    )
}
