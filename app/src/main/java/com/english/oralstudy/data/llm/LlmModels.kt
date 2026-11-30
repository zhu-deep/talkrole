package com.english.oralstudy.data.llm

import com.google.gson.annotations.SerializedName

/**
 * LLM 请求模型
 */
data class LlmRequest(
    @SerializedName("messages") val messages: List<LlmMessage>,
    @SerializedName("model") val model: String,
    @SerializedName("temperature") val temperature: Double = 0.7,
    @SerializedName("max_tokens") val maxTokens: Int = 1024
)

/**
 * LLM 消息模型
 */
data class LlmMessage(
    @SerializedName("role") val role: String, // "system", "user", "assistant"
    @SerializedName("content") val content: String
)

/**
 * LLM 响应模型
 * 所有字段使用 @SerializedName 注解（Retrofit 响应数据类规范）
 */
data class LlmResponse(
    @SerializedName("id") val id: String,
    @SerializedName("model") val model: String,
    @SerializedName("choices") val choices: List<LlmChoice>,
    @SerializedName("usage") val usage: LlmUsage?
)

/**
 * LLM 响应选项
 */
data class LlmChoice(
    @SerializedName("index") val index: Int,
    @SerializedName("message") val message: LlmMessage,
    @SerializedName("finish_reason") val finishReason: String?
)

/**
 * LLM Token 使用统计
 * 字段路径可配置，适配不同 API 响应格式
 * DeepSeek 按缓存命中/未命中分开计价；老接口或其它服务商不返回这两个字段时按 0 处理
 */
data class LlmUsage(
    @SerializedName("prompt_tokens") val promptTokens: Int,
    @SerializedName("completion_tokens") val completionTokens: Int,
    @SerializedName("total_tokens") val totalTokens: Int,
    @SerializedName("prompt_cache_hit_tokens") val promptCacheHitTokens: Int = 0,
    @SerializedName("prompt_cache_miss_tokens") val promptCacheMissTokens: Int = 0
)
