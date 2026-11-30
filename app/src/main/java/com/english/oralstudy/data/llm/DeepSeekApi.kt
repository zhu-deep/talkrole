package com.english.oralstudy.data.llm

import retrofit2.http.Body
import retrofit2.http.POST

/**
 * DeepSeek API 接口
 */
interface DeepSeekApi {

    @POST("chat/completions")
    suspend fun chatCompletion(
        @Body request: LlmRequest
    ): LlmResponse
}
