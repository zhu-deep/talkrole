package com.english.oralstudy.data.tts

import com.google.gson.annotations.SerializedName

/**
 * MiniMax 同步语音合成接口模型（阿里云百炼托管，官方文档已核实）
 *
 * 字段全部标 @SerializedName（Retrofit 数据类规范），Gson 靠注解映射，
 * 不依赖 Kotlin 参数名（R8 混淆后参数名会丢，只靠反射会静默解析成 null）
 *
 * 与 CosyVoice 的两点不同：
 * 1. 音频直接以 hex 编码放在 output.data.audio 里，不需要二次下载
 * 2. 业务错误在 output.base_resp.status_code（0=成功），平台级错误在顶层 code/message
 */

/** 请求体：{ "model": ..., "input": { text, voice_setting, audio_setting } } */
data class MiniMaxRequest(
    @SerializedName("model") val model: String,
    @SerializedName("input") val input: MiniMaxInput
)

data class MiniMaxInput(
    @SerializedName("text") val text: String,
    @SerializedName("voice_setting") val voiceSetting: MiniMaxVoiceSetting,
    @SerializedName("audio_setting") val audioSetting: MiniMaxAudioSetting,
    /** 官方：开启中文/英语文本规范化，数字与缩写按口语读法处理（默认 false） */
    @SerializedName("text_normalization") val textNormalization: Boolean = false
)

/**
 * 音色与演绎设置。
 * emotion 不传时模型按文本内容自动匹配情感（官方推荐用法）；
 * 需要指定时取值必须在 Constants.MINIMAX_EMOTIONS 白名单内
 */
data class MiniMaxVoiceSetting(
    @SerializedName("voice_id") val voiceId: String,
    @SerializedName("speed") val speed: Float,
    @SerializedName("vol") val vol: Float,
    @SerializedName("pitch") val pitch: Int,
    @SerializedName("language_boost") val languageBoost: String,
    @SerializedName("emotion") val emotion: String? = null
)

data class MiniMaxAudioSetting(
    @SerializedName("sample_rate") val sampleRate: Int,
    @SerializedName("bitrate") val bitrate: Int,
    @SerializedName("format") val format: String,
    @SerializedName("channel") val channel: Int
)

/** 响应体：除 request_id 外全部可空（出错时结构不完整） */
data class MiniMaxResponse(
    @SerializedName("request_id") val requestId: String?,
    @SerializedName("output") val output: MiniMaxOutput?,
    @SerializedName("usage") val usage: MiniMaxUsage?,
    @SerializedName("code") val code: String?,
    @SerializedName("message") val message: String?
)

data class MiniMaxOutput(
    @SerializedName("base_resp") val baseResp: MiniMaxBaseResp?,
    @SerializedName("data") val data: MiniMaxData?
)

/** status_code：0 成功 / 1004 鉴权失败 / 1002 限流 / 2013 参数异常 等（官方错误码表） */
data class MiniMaxBaseResp(
    @SerializedName("status_code") val statusCode: Int?,
    @SerializedName("status_msg") val statusMsg: String?
)

/** audio 为 hex 编码的 mp3 字节流；status=2 表示合成结束 */
data class MiniMaxData(
    @SerializedName("audio") val audio: String?,
    @SerializedName("status") val status: Int?
)

/** 计费口径：按输入字符数计费 */
data class MiniMaxUsage(
    @SerializedName("characters") val characters: Int?
)