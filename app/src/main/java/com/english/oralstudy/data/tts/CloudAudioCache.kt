package com.english.oralstudy.data.tts

import android.content.Context
import com.english.oralstudy.Constants
import com.english.oralstudy.util.bi
import java.io.File
import java.security.MessageDigest

/**
 * 云端朗读音频缓存（CosyVoice / MiniMax 共用）
 *
 * 为什么需要：云端按字符计费，学口语经常反复听同一句，
 * 不缓存的话每次点喇叭都重新合成、重新扣钱。
 * 缓存键 = 引擎 + 音色 + 文本 的 SHA-256。
 *
 * 语速不进键：两个云端引擎都固定按 1.0 倍速合成，语速在播放时用
 * MediaPlayer 变速实现。这样调语速只是换一种播放速度，不会把已付费的
 * 音频判成"新内容"再扣一遍钱（此前调一档语速 = 全部重听重收费）。
 *
 * 目录放 filesDir/tts_audio 而不是 cacheDir：cacheDir 系统随时可清，
 * 缓存被悄悄清掉后重听会静默重复扣费；空间由 AudioCacheCleaner 的
 * LRU 兜底（超 50MB 从最久没听的开始删，直到 40MB 以下）。
 * 命中时刷新 lastModified，常听的句子不会被优先清掉
 */
object CloudAudioCache {

    /** 音频存放目录（与 AudioCacheCleaner 共用同一个路径） */
    fun dir(context: Context): File =
        File(context.filesDir, Constants.TTS_AUDIO_CACHE_DIR)

    /** 生成缓存文件名（不含目录），同样参数必得同名；离线 Kokoro 的 PCM 用 extension="pcm" */
    fun fileName(engine: String, voice: String, text: String, extension: String = "mp3"): String {
        val raw = "$engine|$voice|$text"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "${engine}_$hex.$extension"
    }

    /** 命中返回文件并刷新访问时间；未命中返回 null */
    fun find(context: Context, fileName: String): File? {
        val file = File(dir(context), fileName)
        return if (file.isFile && file.length() > 0) {
            file.setLastModified(System.currentTimeMillis())
            file
        } else {
            null
        }
    }

    /** 未命中时创建目标文件（含目录），供合成结果写入 */
    fun create(context: Context, fileName: String): File {
        val cacheDir = dir(context)
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {
            throw IllegalStateException(
                bi(
                    "无法创建朗读缓存目录：${cacheDir.absolutePath}",
                    "Cannot create audio cache directory: ${cacheDir.absolutePath}"
                )
            )
        }
        return File(cacheDir, fileName)
    }
}