package com.english.oralstudy.data.tts

import com.english.oralstudy.Constants
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * CosyVoice 非实时语音合成接口
 * 路径用常量拼接（规则4：接口地址集中在 Constants.kt）
 */
interface CosyVoiceApi {

    @POST(Constants.COSYVOICE_TTS_PATH)
    suspend fun synthesize(
        @Body request: CosyVoiceRequest
    ): CosyVoiceResponse
}
