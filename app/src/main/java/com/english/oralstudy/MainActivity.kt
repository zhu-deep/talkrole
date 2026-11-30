package com.english.oralstudy

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.ui.screens.ChatScreen
import com.english.oralstudy.ui.theme.AppBackground
import com.english.oralstudy.ui.theme.OralStudyTheme
import java.util.Locale

/**
 * 应用主入口 Activity
 */
class MainActivity : ComponentActivity() {

    /** 界面语言在 Activity 创建前套用系统 Locale，资源和日期格式随设置切换 */
    override fun attachBaseContext(newBase: Context) {
        val tag = if (AppSettings.uiLanguage == AppSettings.LANG_EN) "en" else "zh-CN"
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // 外观设置改动即刻生效：system 跟随系统，light/dark 强制
            val themeMode by AppSettings.themeModeFlow.collectAsState()
            val darkTheme = when (themeMode) {
                AppSettings.THEME_LIGHT -> false
                AppSettings.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            OralStudyTheme(darkTheme = darkTheme) {
                // 点阵与光晕垫在 Scaffold 之下（Scaffold 容器已透明），
                // 页面内容直接铺在装饰背景上，和设计稿一致
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    AppBackground()
                    ChatScreen()
                }
            }
        }
    }
}
