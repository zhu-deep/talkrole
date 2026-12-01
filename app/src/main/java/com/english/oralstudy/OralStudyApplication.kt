package com.english.oralstudy

import android.app.Application
import com.english.oralstudy.data.audio.AudioCacheCleaner
import com.english.oralstudy.data.local.db.AppDatabase
import com.english.oralstudy.data.processor.DocumentProcessor
import com.english.oralstudy.data.security.SecureKeyStore
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.tts.TtsManager
import com.english.oralstudy.data.tts.TtsModelDownloader
import com.english.oralstudy.util.CrashHandler
import com.english.oralstudy.util.LogUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 应用入口，负责全局初始化
 */
class OralStudyApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // 日志必须最先就绪，否则后续任何初始化失败都无迹可查
        LogUtils.init(this)
        CrashHandler.install()

        // SecureKeyStore.init 必须早于任何读密钥的调用（TtsManager、各 Provider、设置页）
        AppSettings.init(this)
        SecureKeyStore.init(this)
        TtsManager.init(this)

        // 换 Kokoro 模型版本（v1.1 → v1.0 经典英文音色）后清旧模型并重新引导下载
        migrateKokoroModelVersion()

        // 结构识别规则升级后，自动重解析已导入的文档（修复标题漏识别等）
        migrateDocumentStructure()

        // 排句规则升级后，旧书签的句子序号含义已变，清零并提示一次
        migratePracticeSchedule()

        // 文档库分语言之前导入的文档没有 language 标记，异步补上，否则两边列表都看不见它们
        backfillLanguageTags()

        // 规则11：启动时异步检查朗读音频缓存，超 50MB LRU 清理到 40MB
        AudioCacheCleaner.cleanOnStartup(this)
        // 自建日志只保留最近 LOG_RETENTION_DAYS 天，异步执行不影响启动速度
        LogUtils.cleanupExpired(this)

        LogUtils.i("App", "启动完成，日志目录=${LogUtils.logDirOf(this).absolutePath}")
    }

    /**
     * 模型版本迁移（每个版本只做一次）：
     * 1) 删掉旧版本模型目录，腾出上百 MB 空间
     * 2) 新模型还没下载过时重新显示下载引导页；
     *    本机已有当前版本模型（如开发机 adb 预置）则不打扰用户
     */
    private fun migrateKokoroModelVersion() {
        if (AppSettings.kokoroModelVersion == Constants.KOKORO_MODEL_VERSION) return

        TtsModelDownloader.deleteLegacyModelDirs(this)
        AppSettings.kokoroModelVersion = Constants.KOKORO_MODEL_VERSION
        if (!TtsManager.isModelReady()) {
            AppSettings.ttsSetupDone = false
        }
        LogUtils.i("App", "Kokoro 模型已切到 ${Constants.KOKORO_MODEL_VERSION}")
    }

    /**
     * 补 language 标记（异步，不挡启动）：
     * documents.language / conversations.language 是 v4 才加的列，老数据全是空串。
     * 顺序不能反——会话要顺着 lessonId 找课文才知道自己属于哪种语言，
     * 得先把课文标好，再标会话，剩下找不到课文的老自由对话记成英语
     */
    private fun backfillLanguageTags() {
        val db = AppDatabase.getInstance(this)
        val processor = DocumentProcessor(this, db.documentDao(), db.lessonDao(), db.chunkDao())
        CoroutineScope(Dispatchers.IO).launch {
            processor.backfillLanguages()
            // 老会话只有 lessonId，先补出所属课文，历史切换才能恢复课本与范围
            db.conversationDao().backfillDocumentFromLesson()
            db.conversationDao().backfillLanguageFromDocument()
            db.conversationDao().markUntaggedAsEnglish()
        }
    }

    /**
     * 文档结构识别版本迁移（每个版本只做一次）：
     * 识别规则改动后 STRUCTURE_VERSION 递增，这里异步把已导入文档全部重新解析，
     * 用户无需手动删除重导，旧的"漏识别/带(unit)后缀"等问题随之修复
     */
    private fun migrateDocumentStructure() {
        if (AppSettings.structureVersion >= Constants.STRUCTURE_VERSION) return

        val db = AppDatabase.getInstance(this)
        val processor = DocumentProcessor(this, db.documentDao(), db.lessonDao(), db.chunkDao())
        CoroutineScope(Dispatchers.IO).launch {
            val reparsed = processor.reparseAllDocuments()
            AppSettings.structureVersion = Constants.STRUCTURE_VERSION
            if (reparsed > 0) {
                // 重解析后课/句的位置全变，旧进度会指向错误内容：统一清零并提示一次
                db.conversationDao().resetAllProgress()
                AppSettings.progressResetNotice = true
            }
            LogUtils.i("App", "结构识别升级到 v${Constants.STRUCTURE_VERSION}，重解析 $reparsed 篇文档")
        }
    }

    /**
     * 排句规则版本迁移（每个版本只做一次）：
     * 切句/标题过滤改动后，同样的序号指向的句子已经不同，旧书签会错位。
     * 不清课文、不重解析，只把书签清零并提示一次，用户从第一句重新开始
     */
    private fun migratePracticeSchedule() {
        if (AppSettings.practiceScheduleVersion >= Constants.PRACTICE_SCHEDULE_VERSION) return

        val db = AppDatabase.getInstance(this)
        CoroutineScope(Dispatchers.IO).launch {
            // 本次只改英文排句，中文书签保持不动
            if (db.conversationDao().countWithEnglishProgress() > 0) {
                db.conversationDao().resetProgressForEnglish()
                AppSettings.progressResetNotice = true
            }
            AppSettings.practiceScheduleVersion = Constants.PRACTICE_SCHEDULE_VERSION
            LogUtils.i("App", "英文排句规则升级到 v${Constants.PRACTICE_SCHEDULE_VERSION}，英文旧书签已清零")
        }
    }
}
