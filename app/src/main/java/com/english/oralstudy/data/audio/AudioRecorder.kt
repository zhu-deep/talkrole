package com.english.oralstudy.data.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.english.oralstudy.Constants
import com.english.oralstudy.util.bi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * 录音器
 * 使用 AudioRecord 采集 PCM 16bit/16kHz 单声道
 * 支持按住录音，最长 30 秒
 */
class AudioRecorder(private val context: Context) {

    companion object {
        private const val TAG = "AudioRecorder"
    }

    private var audioRecord: AudioRecord? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var recordingJob: Job? = null
    private var isRecording = false
    private var startTime = 0L

    // 波形数据回调
    var onAmplitudeUpdate: ((Int) -> Unit)? = null

    // 录音完成回调
    var onRecordingComplete: ((File) -> Unit)? = null

    // 录音错误回调
    var onRecordingError: ((String) -> Unit)? = null

    /**
     * 检查录音权限
     */
    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * 开始录音
     */
    fun startRecording() {
        if (!hasPermission()) {
            onRecordingError?.invoke(bi("录音权限未授予", "Recording permission not granted"))
            return
        }

        if (isRecording) {
            Log.w(TAG, "Already recording")
            return
        }

        try {
            // 1. 暂停 TTS 播放
            // 注意：TTS 暂停由 ViewModel 层处理

            // 2. 释放 TTS 音频焦点
            abandonAudioFocus()

            // 3. 请求录音音频焦点
            if (!requestAudioFocus()) {
                onRecordingError?.invoke(bi("无法获取音频焦点", "Cannot get audio focus"))
                return
            }

            // 4. 初始化 AudioRecord
            val bufferSize = AudioRecord.getMinBufferSize(
                Constants.RECORDING_SAMPLE_RATE,
                android.media.AudioFormat.CHANNEL_IN_MONO,
                android.media.AudioFormat.ENCODING_PCM_16BIT
            )

            if (bufferSize == AudioRecord.ERROR || bufferSize == AudioRecord.ERROR_BAD_VALUE) {
                abandonAudioFocus()
                onRecordingError?.invoke(bi("无法初始化录音缓冲区", "Cannot init recording buffer"))
                return
            }

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                Constants.RECORDING_SAMPLE_RATE,
                android.media.AudioFormat.CHANNEL_IN_MONO,
                android.media.AudioFormat.ENCODING_PCM_16BIT,
                bufferSize * 2 // 双倍缓冲区
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                abandonAudioFocus()
                onRecordingError?.invoke(bi("AudioRecord 初始化失败", "AudioRecord init failed"))
                return
            }

            // 5. 创建录音文件
            val cacheDir = File(context.cacheDir, Constants.AUDIO_CACHE_DIR)
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }

            val outputFile = File(cacheDir, "recording_${System.currentTimeMillis()}.pcm")

            // 6. 开始录音
            audioRecord?.startRecording()
            isRecording = true
            startTime = System.currentTimeMillis()

            Log.i(TAG, "Recording started")

            // 7. 启动录音协程
            recordingJob = CoroutineScope(Dispatchers.IO).launch {
                recordToFile(outputFile)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording", e)
            abandonAudioFocus()
            onRecordingError?.invoke(bi("录音启动失败：${e.message}", "Recording failed to start: ${e.message}"))
            stopRecording()
        }
    }

    /**
     * 停止录音
     */
    fun stopRecording() {
        if (!isRecording) {
            return
        }

        isRecording = false
        recordingJob?.cancel()
        releaseAudio()

        val duration = (System.currentTimeMillis() - startTime) / 1000
        Log.i(TAG, "Recording stopped, duration: ${duration}s")
    }

    /** 停止并释放 AudioRecord（幂等）：正常停止、到时长上限、读失败都必须走到这里 */
    private fun releaseAudio() {
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to release recorder", e)
        }
        audioRecord = null
        abandonAudioFocus()
    }

    /**
     * 获取录音时长（秒）
     */
    fun getRecordingDuration(): Long {
        return if (isRecording) {
            (System.currentTimeMillis() - startTime) / 1000
        } else {
            0
        }
    }

    /**
     * 是否正在录音
     */
    fun isRecording(): Boolean = isRecording

    /**
     * 录音到文件
     */
    private suspend fun recordToFile(outputFile: File) {
        FileOutputStream(outputFile).use { fos ->
            val buffer = ByteArray(4096)
            var totalBytes = 0

            while (isRecording) {
                // 检查是否超过最长时长
                val duration = (System.currentTimeMillis() - startTime) / 1000
                if (duration >= Constants.MAX_RECORDING_DURATION_SECONDS) {
                    Log.i(TAG, "Max recording duration reached")
                    isRecording = false
                    break
                }

                val bytesRead = audioRecord?.read(buffer, 0, buffer.size) ?: -1

                if (bytesRead > 0) {
                    fos.write(buffer, 0, bytesRead)
                    totalBytes += bytesRead

                    // 计算振幅（用于波形显示）
                    val amplitude = calculateAmplitude(buffer, bytesRead)
                    onAmplitudeUpdate?.invoke(amplitude)
                } else if (bytesRead < 0) {
                    Log.e(TAG, "Error reading audio data: $bytesRead")
                    break
                }
            }

            // 到时长上限时循环自己退出，麦克风必须在这里释放，
            // 否则 stopRecording 因 isRecording=false 直接返回，硬件会一直被占着
            releaseAudio()
            Log.i(TAG, "Recording saved: ${outputFile.absolutePath}, size: $totalBytes bytes")
            onRecordingComplete?.invoke(outputFile)
        }
    }

    /**
     * 计算振幅
     */
    private fun calculateAmplitude(buffer: ByteArray, bytesRead: Int): Int {
        if (bytesRead < 2) return 0

        var maxAmplitude = 0
        var i = 0
        while (i < bytesRead - 1) {
            // 16bit PCM，两个字节一个采样点
            val sample = (buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xFF)
            val amplitude = Math.abs(sample)
            if (amplitude > maxAmplitude) {
                maxAmplitude = amplitude
            }
            i += 2
        }

        return maxAmplitude
    }

    /**
     * 请求音频焦点
     */
    private fun requestAudioFocus(): Boolean {
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener { }
                    .build()

                audioFocusRequest = request
                val result = audioManager?.requestAudioFocus(request)
                result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                val result = audioManager?.requestAudioFocus(
                    { },
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
                result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request audio focus", e)
            false
        }
    }

    /**
     * 释放音频焦点
     */
    private fun abandonAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { request ->
                    audioManager?.abandonAudioFocusRequest(request)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager?.abandonAudioFocus { }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to abandon audio focus", e)
        }
    }

    /**
     * 释放资源
     */
    fun release() {
        stopRecording()
        audioManager = null
        audioFocusRequest = null
    }
}
