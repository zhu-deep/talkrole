package com.english.oralstudy.data.tts

import com.google.gson.annotations.SerializedName

/**
 * CosyVoice 非流式语音合成接口模型
 *
 * 字段全部标 @SerializedName（Retrofit 数据类规范），Gson 靠注解映射，
 * 不依赖 Kotlin 参数名（R8 混淆后参数名会丢，只靠反射会静默解析成 null）
 */

/** 请求体：{ "model": ..., "input": { ... } } */
data class CosyVoiceRequest(
    @SerializedName("model") val model: String,
    @SerializedName("input") val input: CosyVoiceInput
)

/**
 * 请求 input 段
 * 只带官方确认支持的字段；instruction / enable_ssml 对 loongabby_v3 无效，一律不发，
 * 免得服务端按"不支持参数"报错
 */
data class CosyVoiceInput(
    @SerializedName("text") val text: String,
    @SerializedName("voice") val voice: String,
    @SerializedName("format") val format: String,
    @SerializedName("sample_rate") val sampleRate: Int,
    @SerializedName("volume") val volume: Int,
    @SerializedName("rate") val rate: Float,
    @SerializedName("language_hints") val languageHints: List<String>
)

/**
 * 响应体
 * 正常返回：output.audio.url 指向一个 24 小时内有效的临时音频地址，需要再发一次 GET 下载；
 * 出错时 output 为空、顶层带 code/message，所以除 request_id 外全部可空
 */
data class CosyVoiceResponse(
    @SerializedName("request_id") val requestId: String?,
    @SerializedName("output") val output: CosyVoiceOutput?,
    @SerializedName("usage") val usage: CosyVoiceUsage?,
    @SerializedName("code") val code: String?,
    @SerializedName("message") val message: String?
)

data class CosyVoiceOutput(
    @SerializedName("audio") val audio: CosyVoiceAudio?,
    @SerializedName("finish_reason") val finishReason: String?
)

data class CosyVoiceAudio(
    @SerializedName("url") val url: String?,
    @SerializedName("format") val format: String?
)

/** 计费口径：按输入字符数计费，1 个汉字算 2 字符 */
data class CosyVoiceUsage(
    @SerializedName("characters") val characters: Int?
)
