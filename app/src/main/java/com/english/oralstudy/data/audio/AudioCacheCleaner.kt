package com.english.oralstudy.data.audio

import android.content.Context
import android.util.Log
import com.english.oralstudy.Constants
import com.english.oralstudy.data.tts.CloudAudioCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * 朗读音频缓存 LRU 清理器（规则11）
 * APP 启动时异步检查缓存目录：超过 50MB 按最后访问时间从旧到新删除，直到 40MB 以下
 * 只清理朗读音频缓存（filesDir/tts_audio），模型文件（filesDir/models）不参与清理
 * 播放前不做检查
 */
object AudioCacheCleaner {

    private const val TAG = "AudioCacheCleaner"

    /**
     * 启动时异步清理（不阻塞应用启动）
     */
    fun cleanOnStartup(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cacheDir = CloudAudioCache.dir(appContext)
                if (!cacheDir.exists()) return@launch

                val files = cacheDir.listFiles()?.filter { it.isFile } ?: return@launch
                var totalBytes = files.sumOf { it.length() }

                if (totalBytes <= Constants.AUDIO_CACHE_MAX_BYTES) {
                    return@launch
                }

                Log.i(TAG, "Audio cache $totalBytes bytes exceeds limit, LRU cleaning")

                // LRU：按最后修改时间从旧到新删除，直到不超过 40MB
                val sorted = files.sortedBy { it.lastModified() }
                for (file in sorted) {
                    if (totalBytes <= Constants.AUDIO_CACHE_TRIM_BYTES) break
                    val size = file.length()
                    if (file.delete()) {
                        totalBytes -= size
                    }
                }

                Log.i(TAG, "Audio cache cleaned, now $totalBytes bytes")
            } catch (e: Exception) {
                Log.w(TAG, "Audio cache clean failed", e)
            }
        }
    }
}
