package com.english.oralstudy.data.tts

import com.english.oralstudy.Constants
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * MiniMax 同步语音合成接口（百炼托管）
 * 路径用常量拼接（规则4：接口地址集中在 Constants.kt）
 */
interface MiniMaxApi {

    @POST(Constants.MINIMAX_TTS_PATH)
    suspend fun synthesize(
        @Body request: MiniMaxRequest
    ): MiniMaxResponse
}