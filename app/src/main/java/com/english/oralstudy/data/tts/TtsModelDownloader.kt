package com.english.oralstudy.data.tts

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.util.bi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Kokoro TTS 模型下载器
 * 逐文件下载到 APP 私有存储（filesDir 下，目录见 Constants.KOKORO_MODEL_DIR）
 * 特性：默认仅 Wi-Fi 下载（设置里可放开流量）、Range 断点续传、
 * 进度与速度按实际下载字节计算、国内镜像优先官方源备用
 */
class TtsModelDownloader(private val context: Context) {

    companion object {
        private const val TAG = "TtsModelDownloader"

        // 规则6：网络请求协程互斥，防止重复并发下载
        private val downloadMutex = Mutex()

        /**
         * 删除旧版本模型目录（换模型版本后旧文件不再被任何代码引用，留着只占上百 MB 空间）。
         * 只动 models/ 下以 kokoro 开头的目录，且跳过当前版本目录
         */
        fun deleteLegacyModelDirs(context: Context) {
            val currentName = File(Constants.KOKORO_MODEL_DIR).name
            val modelsRoot = File(context.filesDir, Constants.MODELS_DIR)
            modelsRoot.listFiles()?.forEach { dir ->
                if (dir.isDirectory && dir.name.startsWith("kokoro") && dir.name != currentName) {
                    if (dir.deleteRecursively()) {
                        Log.i(TAG, "已删除旧版本模型目录：${dir.name}")
                    }
                }
            }
        }
    }

    /** 下载状态回调：(已下载字节, 总字节, 当前文件名, 当前速度 字节/秒) */
    var onProgress: ((Long, Long, String, Long) -> Unit)? = null

    /** 下载失败回调：(错误信息) */
    var onError: ((String) -> Unit)? = null

    /** 下载完成回调 */
    var onComplete: (() -> Unit)? = null

    @Volatile
    private var isDownloading = false

    @Volatile
    private var isCancelled = false

    private val client = OkHttpClient.Builder()
        .connectTimeout(Constants.MODEL_DOWNLOAD_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(Constants.MODEL_DOWNLOAD_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    /** 模型保存目录（APP 私有存储） */
    val modelDir: File
        get() = File(context.filesDir, Constants.KOKORO_MODEL_DIR)

    /** 当前练习语言所需的文件清单（练中文比练英语多 dict/ 和 espeak-ng-data/ 两组词典） */
    private val modelFiles: List<Pair<String, Long>>
        get() = Constants.kokoroModelFiles(AppSettings.chinesePractice)

    /**
     * 模型是否已完整下载（所有文件存在且字节数与清单一致）
     */
    fun isModelReady(): Boolean {
        return modelFiles.all { (name, size) ->
            val file = File(modelDir, name)
            file.exists() && file.length() == size
        }
    }

    /**
     * 已下载字节数（完成的文件计全量，.part 临时文件计实际大小）
     */
    fun getDownloadedBytes(): Long {
        var downloaded = 0L
        modelFiles.forEach { (name, size) ->
            val file = File(modelDir, name)
            if (file.exists() && file.length() == size) {
                downloaded += size
            } else {
                val part = File(modelDir, "$name.part")
                if (part.exists()) {
                    downloaded += part.length().coerceAtMost(size)
                }
            }
        }
        return downloaded
    }

    /** 模型总字节数 */
    fun getTotalBytes(): Long = modelFiles.sumOf { it.second }

    /** 是否正在下载 */
    fun isDownloading(): Boolean = isDownloading

    // 速度用 1 秒滑动窗口算：每个 64KB 数据块都会回调一次，逐块计算会抖成 0，UI 也刷不过来
    private var speedWindowAt = 0L
    private var speedWindowBytes = 0L

    @Volatile
    private var currentSpeed = 0L

    /** 更新速度窗口，返回当前速度（字节/秒） */
    private fun updateSpeed(downloadedTotal: Long): Long {
        val now = SystemClock.elapsedRealtime()
        if (speedWindowAt == 0L) {
            speedWindowAt = now
            speedWindowBytes = downloadedTotal
            return currentSpeed
        }
        val elapsed = now - speedWindowAt
        if (elapsed >= 1000) {
            currentSpeed = (downloadedTotal - speedWindowBytes) * 1000 / elapsed
            speedWindowAt = now
            speedWindowBytes = downloadedTotal
        }
        return currentSpeed
    }

    /** 每轮下载开始重置速度，避免显示上一轮残留的假速度 */
    private fun resetSpeed() {
        speedWindowAt = 0L
        speedWindowBytes = 0L
        currentSpeed = 0L
    }

    /**
     * 开始下载（挂起函数，需在协程中调用）
     * 已完成的文件自动跳过；中断的文件从断点继续
     */
    suspend fun download() {
        downloadMutex.withLock {
            if (isDownloading) {
                Log.w(TAG, "Download already in progress")
                return
            }

            if (!isWifiConnected() && !AppSettings.allowMobileDataDownload) {
                onError?.invoke(
                    bi(
                        "当前不是 Wi-Fi 网络。请在 Wi-Fi 下下载，或在设置里打开「允许使用移动流量下载」",
                        "Not on Wi-Fi. Download over Wi-Fi, or turn on \"Allow mobile data download\" in Settings"
                    )
                )
                return
            }

            isDownloading = true
            isCancelled = false

            try {
                withContext(Dispatchers.IO) {
                    modelDir.mkdirs()
                    resetSpeed()

                    var downloadedTotal = getDownloadedBytes()
                    val totalBytes = getTotalBytes()
                    onProgress?.invoke(downloadedTotal, totalBytes, "", 0L)

                    for ((name, expectedSize) in modelFiles) {
                        if (isCancelled) break

                        val target = File(modelDir, name)
                        if (target.exists() && target.length() == expectedSize) {
                            continue // 已完整下载，跳过
                        }

                        downloadSingleFile(name, expectedSize) { delta ->
                            downloadedTotal += delta
                            val speed = updateSpeed(downloadedTotal)
                            onProgress?.invoke(
                                downloadedTotal.coerceAtMost(totalBytes),
                                totalBytes,
                                name,
                                speed
                            )
                        }
                    }

                    if (!isCancelled) {
                        if (isModelReady()) {
                            Log.i(TAG, "All model files downloaded")
                            onComplete?.invoke()
                        } else {
                            onError?.invoke(bi("模型文件校验失败，请重试", "Model file check failed. Please retry."))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Download failed", e)
                onError?.invoke(bi("下载失败：${e.message}", "Download failed: ${e.message}"))
            } finally {
                isDownloading = false
            }
        }
    }

    /**
     * 下载单个文件（Range 断点续传）
     * 先写 .part 临时文件，大小校验通过后重命名为正式文件
     * 国内镜像（hf-mirror.com）优先，失败才回退官方源（huggingface.co）：
     * 国内直连 huggingface.co 会被 DNS 污染、白等 30 秒超时，镜像优先后进度立刻开始走。
     * 换源时从 .part 已下载字节处继续续传，不重头下载
     */
    private fun downloadSingleFile(
        name: String,
        expectedSize: Long,
        onBytes: (Long) -> Unit
    ) {
        val baseUrls = listOf(
            Constants.KOKORO_MODEL_MIRROR_URL,
            Constants.KOKORO_MODEL_BASE_URL
        )

        var lastError: Exception? = null
        for (baseUrl in baseUrls) {
            if (isCancelled) return
            try {
                downloadFromSource(baseUrl, name, expectedSize, onBytes)
                return
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Download $name failed from $baseUrl: ${e.message}")
            }
        }
        throw lastError ?: java.io.IOException(bi("$name 下载失败", "$name download failed"))
    }

    /**
     * 从指定源下载单个文件（Range 断点续传 + 大小校验 + 重命名）
     */
    private fun downloadFromSource(
        baseUrl: String,
        name: String,
        expectedSize: Long,
        onBytes: (Long) -> Unit
    ) {
        val target = File(modelDir, name)
        val part = File(modelDir, "$name.part")
        // dict/、espeak-ng-data/ 是带子目录的清单项，父目录要先建出来，否则写 .part 直接报路径不存在
        target.parentFile?.mkdirs()

        // 断点位置：.part 文件已有字节数
        var startByte = if (part.exists()) part.length() else 0L
        if (startByte >= expectedSize) {
            // .part 已完整（或超大），直接校验改名
            if (startByte == expectedSize) {
                part.renameTo(target)
                return
            }
            part.delete()
            startByte = 0
        }

        val requestBuilder = Request.Builder()
            .url(baseUrl + name)
        if (startByte > 0) {
            requestBuilder.header("Range", "bytes=$startByte-")
            Log.i(TAG, "Resuming $name from byte $startByte")
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw java.io.IOException(
                    bi(
                        "HTTP ${response.code} 下载 $name 失败",
                        "Download failed for $name (HTTP ${response.code})"
                    )
                )
            }

            val body = response.body ?: throw java.io.IOException(
                bi("响应体为空：$name", "Empty response body: $name")
            )

            // 服务器不支持断点续传时（返回 200 而非 206），从头下载
            val appending = response.code == 206 && startByte > 0
            if (!appending && startByte > 0) {
                part.delete()
            }

            body.byteStream().use { input ->
                java.io.FileOutputStream(part, appending).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        if (isCancelled) return
                        output.write(buffer, 0, bytesRead)
                        onBytes(bytesRead.toLong())
                    }
                    output.flush()
                }
            }
        }

        // 完整性校验：字节数必须与清单一致
        val actualSize = part.length()
        if (actualSize != expectedSize) {
            part.delete()
            throw java.io.IOException(
                bi(
                    "$name 大小校验失败：期望 $expectedSize，实际 $actualSize",
                    "Size mismatch for $name: expected $expectedSize, got $actualSize"
                )
            )
        }
        if (!part.renameTo(target)) {
            throw java.io.IOException(bi("$name 重命名失败", "Failed to rename $name"))
        }
        Log.i(TAG, "Downloaded $name ($expectedSize bytes)")
    }

    /**
     * 取消下载（已下载的 .part 保留，下次断点续传）
     */
    fun cancel() {
        isCancelled = true
    }

    /**
     * 删除已下载的模型（含 .part 临时文件）
     */
    fun deleteModel() {
        if (isDownloading) {
            cancel()
        }
        // 清单里含 dict/ 等子目录，逐层删除才能真的清干净
        modelDir.deleteRecursively()
        Log.i(TAG, "Model files deleted")
    }

    /**
     * 是否连接 Wi-Fi。默认只允许 Wi-Fi 下载；
     * 用户在设置里打开「允许使用移动流量下载」后，这里的结果不再作为拦截条件
     */
    private fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}
