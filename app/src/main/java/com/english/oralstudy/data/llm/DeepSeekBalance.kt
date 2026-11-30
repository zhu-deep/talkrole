package com.english.oralstudy.data.llm

import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * DeepSeek 账户余额查询（官方 GET /user/balance，Bearer API Key）
 * 只读接口，不产生计费；未配置 Key / 网络失败 / 解析失败都会抛异常，由调用方降级展示
 */
object DeepSeekBalance {

    data class Balance(val total: String, val currency: String)

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun query(): Balance = withContext(Dispatchers.IO) {
        val key = AppSettings.apiKey
        require(key.isNotBlank()) { "DeepSeek API key not set" }

        val request = Request.Builder()
            .url(Constants.DEEPSEEK_BASE_URL.trimEnd('/') + "/user/balance")
            .header("Authorization", "Bearer $key")
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("DeepSeek balance HTTP ${resp.code}")
            val body = resp.body?.string() ?: error("empty body")
            val infos = JSONObject(body).optJSONArray("balance_infos")
                ?: error("no balance_infos")
            if (infos.length() == 0) error("balance_infos empty")

            // 优先人民币，找不到就取第一条
            var chosen: JSONObject? = null
            for (i in 0 until infos.length()) {
                val o = infos.getJSONObject(i)
                if (o.optString("currency") == "CNY") { chosen = o; break }
            }
            val o = chosen ?: infos.getJSONObject(0)
            Balance(
                total = o.optString("total_balance", "0.00"),
                currency = o.optString("currency", "CNY")
            )
        }
    }
}