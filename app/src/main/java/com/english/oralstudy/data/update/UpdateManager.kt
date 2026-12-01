package com.english.oralstudy.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class UpdateInfo(
    val version: String,
    val notes: String,
    val assetName: String,
    val assetUrl: String,
    val sizeBytes: Long,
    val sha256: String?
)

private data class ReleaseDto(
    @SerializedName("tag_name") val tag_name: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("body") val body: String?,
    @SerializedName("draft") val draft: Boolean?,
    @SerializedName("prerelease") val prerelease: Boolean?,
    @SerializedName("assets") val assets: List<AssetDto>?
)

private data class AssetDto(
    @SerializedName("name") val name: String?,
    @SerializedName("size") val size: Long?,
    @SerializedName("browser_download_url") val browser_download_url: String?,
    @SerializedName("digest") val digest: String?
)

object UpdateManager {

    private const val RELEASE_API =
        "https://api.github.com/repos/zhu-deep/talkapk/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    /** 返回可升级版本；已是最新返回 null。网络或响应异常直接抛出，由界面提示 */
    suspend fun check(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "TalkRole-Android")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val release = gson.fromJson(
                response.body?.string() ?: throw IOException("Empty release response"),
                ReleaseDto::class.java
            )
            if (release.draft == true || release.prerelease == true) return@withContext null

            val latest = release.tag_name?.trim()?.removePrefix("v")
                ?: release.name?.trim()?.removePrefix("v")
                ?: return@withContext null
            if (compareVersion(latest, currentVersion) <= 0) return@withContext null

            val asset = release.assets
                ?.firstOrNull { it.name?.endsWith(".apk", ignoreCase = true) == true }
                ?: return@withContext null
            val url = asset.browser_download_url
                ?.takeIf { it.startsWith("https://") }
                ?: return@withContext null
            UpdateInfo(
                version = latest,
                notes = release.body?.trim().orEmpty(),
                assetName = asset.name ?: "TalkRole-$latest.apk",
                assetUrl = url,
                sizeBytes = asset.size ?: 0L,
                sha256 = asset.digest
                    ?.removePrefix("sha256:")
                    ?.lowercase()
                    ?.takeIf { it.length == 64 }
            )
        }
    }

    /** 下载到应用缓存；sha256 存在时校验，失败抛错并删除半成品 */
    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (downloaded: Long, total: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val temp = File(dir, "${info.assetName}.part")
        val target = File(dir, info.assetName)
        if (temp.exists()) temp.delete()

        val request = Request.Builder()
            .url(info.assetUrl)
            .header("User-Agent", "TalkRole-Android")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("Empty APK response")
            val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes
            body.byteStream().use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                }
            }
        }

        val expected = info.sha256
        if (expected != null && sha256Of(temp) != expected) {
            temp.delete()
            throw IOException("APK checksum mismatch")
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.delete()
            throw IOException("Cannot store downloaded APK")
        }
        target
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** 支持 1.0-2026-12-01 与 1.0.0_20261129；同日再版时日期相同则视为不更新 */
    internal fun compareVersion(a: String, b: String): Int {
        val majorA = majorMinor(a)
        val majorB = majorMinor(b)
        if (majorA != majorB) return majorA.compareTo(majorB)
        val dateA = dateOf(a)
        val dateB = dateOf(b)
        return when {
            dateA == null && dateB == null -> 0
            dateA == null -> -1
            dateB == null -> 1
            else -> dateA.compareTo(dateB)
        }
    }

    private fun majorMinor(version: String): Int {
        val parts = version.removePrefix("v")
            .split('.', '-', '_')
            .mapNotNull { it.toIntOrNull() }
        val major = parts.getOrNull(0) ?: 0
        val minor = parts.getOrNull(1) ?: 0
        return major * 1000 + minor
    }

    private fun dateOf(version: String): Int? {
        val dashed = Regex("""(\d{4})-(\d{2})-(\d{2})""").find(version)
        if (dashed != null) {
            return dashed.groupValues.drop(1).joinToString("").toIntOrNull()
        }
        val compact = Regex("""(?<!\d)(\d{4})(\d{2})(\d{2})(?!\d)""").find(version)
        return compact?.groupValues?.drop(1)?.joinToString("")?.toIntOrNull()
    }
}
