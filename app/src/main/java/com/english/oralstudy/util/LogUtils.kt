package com.english.oralstudy.util

import android.content.Context
import com.english.oralstudy.Constants
import java.io.File
import java.io.FileWriter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

/**
 * 应用自建日志（规则：日志不得包含 API Key 与文档正文）
 *
 * 为什么不用 logcat：MIUI 上第三方应用日志被系统屏蔽，出问题抓不到；
 * 且 logcat 可被其他应用读取。这里写入应用私有目录，仅本机可见。
 *
 * - 按天一个文件：filesDir/logs/yyyy-MM-dd.log
 * - 格式化与写入都在同一个单线程执行器上完成，不阻塞主线程
 *   （时间格式化用 java.time 的 DateTimeFormatter，本身线程安全）
 * - 写入前统一脱敏 + 截断，超长内容只记长度
 * - 启动时异步删除超过保留天数的旧文件
 */
object LogUtils {

    private const val TAG = "LogUtils"

    private val dayFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US)

    /** 形如 sk-xxxx / brz_xxxx 的密钥串，整体替换（两家前缀分隔符不同，都要覆盖） */
    private val keyPattern = Regex("""\b(?:sk|brz)[-_][A-Za-z0-9_.\-]{4,}""")

    /** Authorization: Bearer xxxx 形式的请求头 */
    private val bearerPattern =
        Regex("""(?i)(authorization|bearer|x-api-key|xi-api-key)\s*[:=]\s*\S+""")

    /** JSON 形式的 "api_key":"xxx" */
    private val jsonKeyPattern = Regex("""(?i)"(api[_-]?key|token|secret)"\s*:\s*"[^"]*"""")

    private var appContext: Context? = null

    private val executor by lazy {
        Executors.newSingleThreadExecutor(object : ThreadFactory {
            override fun newThread(r: Runnable): Thread =
                Thread(r, "app-log").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
        })
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        logDirOf(context).mkdirs()
    }

    fun d(tag: String, msg: String) = write("D", tag, msg, null)

    fun i(tag: String, msg: String) = write("I", tag, msg, null)

    fun w(tag: String, msg: String, tr: Throwable? = null) = write("W", tag, msg, tr)

    fun e(tag: String, msg: String, tr: Throwable? = null) = write("E", tag, msg, tr)

    /**
     * 崩溃兜底专用：崩溃进程随时会被系统杀掉，异步队列可能来不及执行，
     * 因此这里同步写完再返回
     */
    fun writeImmediate(tag: String, msg: String, tr: Throwable?) {
        appendSync(formatLine("F", tag, msg, tr))
    }

    /**
     * 写入完整崩溃堆栈（同步）。堆栈本身不含密钥，但仍走一次脱敏，
     * 因为异常 message 里可能带着请求 URL 或 Key 片段
     */
    fun writeCrash(threadName: String, tr: Throwable) {
        val writer = java.io.StringWriter()
        tr.printStackTrace(java.io.PrintWriter(writer))
        val msg = "线程 $threadName 未捕获异常：\n${writer}"
        appendSync(formatLine("F", "CRASH", msg, null, Constants.LOG_CRASH_MAX_CHARS))
    }

    /** 异步清理过期日志，启动时调用一次 */
    fun cleanupExpired(context: Context) {
        val dir = logDirOf(context)
        executor.execute {
            try {
                val cutoff = LocalDate.now().minusDays(Constants.LOG_RETENTION_DAYS.toLong())
                dir.listFiles()?.forEach { file ->
                    // 按文件名日期判断，比 lastModified 可靠（复制/恢复会改时间戳）
                    val day = runCatching {
                        LocalDate.parse(file.name.removeSuffix(".log"), dayFormat)
                    }.getOrNull()
                    if (day != null && day.isBefore(cutoff)) file.delete()
                }
            } catch (e: Exception) {
                android.util.Log.w(TAG, "cleanup expired logs failed", e)
            }
        }
    }

    fun logDirOf(context: Context): File =
        File(context.filesDir, Constants.LOG_DIR_NAME)

    private fun write(level: String, tag: String, msg: String, tr: Throwable?) {
        executor.execute { appendSync(formatLine(level, tag, msg, tr)) }
    }

    private fun formatLine(
        level: String,
        tag: String,
        msg: String,
        tr: Throwable?,
        maxChars: Int = Constants.LOG_MESSAGE_MAX_CHARS
    ): String {
        val zoned = Instant.now().atZone(ZoneId.systemDefault())
        val safe = truncate(redact(msg), maxChars)
        val builder = StringBuilder()
            .append(zoned.format(dayFormat))
            .append(' ')
            .append(zoned.format(timeFormat))
            .append(' ')
            .append(level)
            .append('/')
            .append(tag)
            .append(": ")
            .append(safe)
        if (tr != null) {
            builder.append(" | ")
                .append(tr.javaClass.simpleName)
                .append(": ")
                .append(truncate(redact(tr.message ?: ""), maxChars / 2))
        }
        return builder.append('\n').toString()
    }

    private fun appendSync(line: String) {
        val dir = appContext?.let { logDirOf(it) } ?: return
        try {
            if (!dir.exists()) dir.mkdirs()
            val today = LocalDate.now().format(dayFormat)
            FileWriter(File(dir, "$today.log"), true).use { it.write(line) }
        } catch (_: Exception) {
            // 日志本身失败不能再抛，否则会把业务流程带崩
        }
    }

    /** 密钥、Token 一律替换；文档正文等超长内容只保留长度信息 */
    private fun redact(text: String): String = text
        .let { keyPattern.replace(it) { m -> "${m.value.take(3)}****" } }
        .let {
            bearerPattern.replace(it) { m ->
                "${m.value.takeWhile { c -> c != ':' && c != '=' }}=****"
            }
        }
        .let { jsonKeyPattern.replace(it, """"$1":"****"""") }

    private fun truncate(text: String, max: Int): String =
        if (text.length <= max) text
        else "${text.take(max)}…(共 ${text.length} 字符，已截断)"
}
