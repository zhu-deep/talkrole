package com.english.oralstudy.util

import com.english.oralstudy.data.settings.AppSettings

/**
 * 界面文案双语：中文原文 + 简明英文。
 * 设置里切换「界面语言」后重建 Activity，所有 bi() 调用随之换语言；
 * 不改变 AI 回复语言（那是顶部「英文 / 中英文混合」胶囊的事）。
 */
fun bi(zh: String, en: String): String =
    if (AppSettings.uiLanguage == AppSettings.LANG_EN) en else zh

/**
 * 下载速度显示：低于 1MB/s 改用 KB/s，
 * 否则小速度会显示成 0.0MB/s，看着像卡住了（其实还在传）
 */
fun formatSpeed(bytesPerSec: Long): String = when {
    bytesPerSec <= 0 -> bi("准备中", "Preparing")
    bytesPerSec >= 1_000_000 ->
        String.format(java.util.Locale.getDefault(), "%.1fMB/s", bytesPerSec / 1_000_000.0)
    else -> "${bytesPerSec / 1000}KB/s"
}