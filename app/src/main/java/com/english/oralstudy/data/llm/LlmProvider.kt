package com.english.oralstudy.data.llm

/**
 * LLM 提供者抽象接口（当前实现：DeepSeekProvider）
 */
interface LlmProvider {

    /**
     * 发送聊天请求
     * @param request LLM 请求
     * @return LLM 响应
     */
    suspend fun chat(request: LlmRequest): LlmResponse

    /**
     * 获取提供者名称
     */
    fun getProviderName(): String
}
