package com.english.oralstudy.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.english.oralstudy.Constants
import com.english.oralstudy.data.local.dao.ChunkDao
import com.english.oralstudy.data.local.dao.ConversationDao
import com.english.oralstudy.data.local.dao.DocumentDao
import com.english.oralstudy.data.local.dao.LessonDao
import com.english.oralstudy.data.local.dao.MessageDao
import com.english.oralstudy.data.local.dao.UsageRecordDao
import com.english.oralstudy.data.local.entity.Chunk
import com.english.oralstudy.data.local.entity.Conversation
import com.english.oralstudy.data.local.entity.Document
import com.english.oralstudy.data.local.entity.Lesson
import com.english.oralstudy.data.local.entity.Message
import com.english.oralstudy.data.local.entity.UsageRecord

/**
 * Room 数据库 - 单例模式
 * 包含所有实体表和 DAO
 */
@Database(
    entities = [
        Document::class,
        Lesson::class,
        Chunk::class,
        Conversation::class,
        Message::class,
        UsageRecord::class
    ],
    version = Constants.DATABASE_VERSION,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun documentDao(): DocumentDao
    abstract fun lessonDao(): LessonDao
    abstract fun chunkDao(): ChunkDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun usageRecordDao(): UsageRecordDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * v3→v4：documents 加 language（文档库按语言分组）、conversations 加 language（练习统计按语言分开算）。
         * 这里必须写真实迁移：库里已有的课文和对话是用户自己导进来的，
         * 只靠 fallbackToDestructiveMigration 会在升级那一刻全部清空。
         */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE documents ADD COLUMN language TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE conversations ADD COLUMN language TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * v4→v5：
         * - lessons 增加 parentId/depth，保存自适应推断出的标题树；
         * - conversations 增加 documentId/selectedLessonIds/progressIndex，供会话恢复课本与练习范围。
         * 旧课文/会话全部保留，启动后的结构版本迁移会异步重解析并补齐 parentId。
         */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lessons ADD COLUMN parentId INTEGER")
                db.execSQL("ALTER TABLE lessons ADD COLUMN depth INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE conversations ADD COLUMN documentId INTEGER")
                db.execSQL("ALTER TABLE conversations ADD COLUMN selectedLessonIds TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE conversations ADD COLUMN progressIndex INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN practiceTurn INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    Constants.DATABASE_NAME
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
