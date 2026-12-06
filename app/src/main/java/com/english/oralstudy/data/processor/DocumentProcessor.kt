package com.english.oralstudy.data.processor

import android.content.Context
import android.net.Uri
import android.util.Log
import com.english.oralstudy.data.local.dao.ChunkDao
import com.english.oralstudy.data.local.dao.DocumentDao
import com.english.oralstudy.data.local.dao.LessonDao
import com.english.oralstudy.data.local.entity.Chunk
import com.english.oralstudy.data.local.entity.Document
import com.english.oralstudy.data.local.entity.Lesson
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.structure.DocumentStructureRecognizer
import com.english.oralstudy.util.TextChunker
import com.english.oralstudy.util.bi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * 文档处理器
 * 编排整个解析流水线：文件上传 → 解析 → 结构识别 → Room 写入
 */
class DocumentProcessor(
    private val context: Context,
    private val documentDao: DocumentDao,
    private val lessonDao: LessonDao,
    private val chunkDao: ChunkDao
) {

    companion object {
        private const val TAG = "DocumentProcessor"
        private const val UPLOADS_DIR = "uploads"

        /**
         * 删除上传缓存副本，供文档删除时调用。
         * 只认 uploads 目录下的文件，避免把 filePath 字段里的其它路径当缓存删掉
         */
        fun deleteCachedCopy(context: Context, filePath: String) {
            if (filePath.isBlank()) return
            val file = File(filePath)
            if (file.parentFile?.name == UPLOADS_DIR && file.delete()) {
                Log.i(TAG, "已删除上传缓存副本：${file.name}")
            }
        }

        /** 清空上传缓存目录（"清空所有数据"用） */
        fun clearUploadCache(context: Context) {
            File(context.cacheDir, UPLOADS_DIR).deleteRecursively()
        }

        /**
         * 按字节嗅探编码后再解码。
         * 手机上的 txt 常见 UTF-8 与 GBK 两种，记事本/微信另存还会带 BOM 或写成 UTF-16；
         * File.readText() 只按 UTF-8 硬解，GBK 文件会整篇乱码，所以必须先判编码
         */
        fun decodeText(bytes: ByteArray): String = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)

            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)

            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)

            isStrictUtf8(bytes) -> String(bytes, StandardCharsets.UTF_8)

            else -> String(bytes, Charset.forName("GBK"))
        }

        /** UTF-8 严格解码能否走通；走不通就说明这文件不是 UTF-8 */
        private fun isStrictUtf8(bytes: ByteArray): Boolean = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
            true
        } catch (e: CharacterCodingException) {
            false
        }
    }

    private val processMutex = Mutex()

    /**
     * 处理上传的文档
     * @return 文档 ID
     * @throws CancellationException 用户取消，此时文档记录与缓存副本都已清掉，不留孤儿行
     */
    suspend fun processDocument(
        uri: Uri,
        fileName: String,
        onProgress: (String, Int) -> Unit = { _, _ -> }
    ): Long = processMutex.withLock {
        withContext(Dispatchers.IO) {
            onProgress(bi("复制文件", "Copying file"), 5)
            persistLocalFile(copyFileToLocal(uri, fileName), fileName, onProgress)
        }
    }

    /**
     * 处理「粘贴文本」导入：内容先落成 uploads 目录里的 txt，再走与上传完全相同的解析流水线，
     * 保证粘贴和上传共用同一套结构识别与入库逻辑，不会出现两种解析行为
     */
    suspend fun processText(
        text: String,
        fileName: String,
        onProgress: (String, Int) -> Unit = { _, _ -> }
    ): Long = processMutex.withLock {
        withContext(Dispatchers.IO) {
            onProgress(bi("保存文本", "Saving text"), 5)
            val cacheDir = File(context.cacheDir, UPLOADS_DIR).apply { mkdirs() }
            val file = File(cacheDir, "${System.currentTimeMillis()}_${sanitizeFileName(fileName)}.txt")
            file.writeText(text)
            persistLocalFile(file, fileName, onProgress)
        }
    }

    /**
     * 导出用原文：优先读 uploads 里的原 txt；缓存被清掉时用已入库的课文标题+正文拼回
     */
    suspend fun originalText(document: Document): String? = withContext(Dispatchers.IO) {
        val fromFile = runCatching {
            val file = File(document.filePath)
            if (file.isFile) decodeText(file.readBytes()) else null
        }.getOrNull()
        if (!fromFile.isNullOrBlank()) return@withContext fromFile

        lessonDao.getByDocumentIdSync(document.id)
            .joinToString("\n\n") { lesson ->
                listOf(lesson.title, lesson.textContent)
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
            }
            .takeIf { it.isNotBlank() }
    }

    /**
     * 解析并入库一个已落在本地缓存的文件（上传与粘贴共用）
     * @throws CancellationException 用户取消：文档记录与缓存副本一起清掉，不留孤儿行
     */
    private suspend fun persistLocalFile(
        localFile: File,
        fileName: String,
        onProgress: (String, Int) -> Unit
    ): Long {
        var documentId = -1L
        try {
            // 1. 正文先读出来：文档归哪种练习语言要靠正文里的汉字占比判定，
            //    所以判定必须在插记录之前，顺序反了就得再补一次 UPDATE
            onProgress(bi("解析文件", "Parsing file"), 8)
            val content = decodeText(localFile.readBytes())
            if (content.isBlank()) {
                throw Exception(bi("文件内容为空", "File is empty"))
            }
            val language = DocumentLanguage.detect(content, AppSettings.practiceLanguage)

            // 2. 创建文档记录
            onProgress(bi("登记文档", "Registering"), 10)
            documentId = documentDao.insert(
                Document(
                    fileName = fileName,
                    filePath = localFile.absolutePath,
                    fileSize = localFile.length(),
                    fileType = fileName.substringAfterLast('.', "txt").lowercase(),
                    language = language
                )
            )
            Log.i(TAG, "Created document with ID: $documentId, language: $language")

            // 3. 识别文档结构
            onProgress(bi("识别结构", "Detecting structure"), 90)
            documentDao.updateParseStatus(documentId, "parsing", 90)
            val lessonStructures = DocumentStructureRecognizer.recognize(content, fileName)

            // 4. 批量写入 Room（事务）
            onProgress(bi("写入数据库", "Saving to database"), 95)
            documentDao.updateParseStatus(documentId, "parsing", 95)
            writeLessonsAndChunks(documentId, lessonStructures)

            // 5. 更新文档状态
            documentDao.updateParseStatus(documentId, "parsed", 100)
            onProgress(bi("完成", "Done"), 100)

            Log.i(TAG, "Document processed successfully: $fileName, ID: $documentId")
            return documentId
        } catch (e: CancellationException) {
            if (documentId != -1L) {
                chunkDao.deleteByDocumentId(documentId)
                lessonDao.deleteByDocumentId(documentId)
                documentDao.deleteById(documentId)
            }
            localFile.delete()
            Log.i(TAG, "解析已取消，文档记录与缓存副本已清理：id=$documentId")
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to process document", e)
            // 失败必须落库，否则文档永远停在 parsing，文档库里显示一条解析不完的假进度
            if (documentId != -1L) {
                documentDao.updateParseError(documentId, e.message ?: bi("解析失败", "Parse failed"))
            }
            throw e
        }
    }

    /**
     * 复制文件到本地缓存
     */
    private suspend fun copyFileToLocal(uri: Uri, fileName: String): File = withContext(Dispatchers.IO) {
        val cacheDir = File(context.cacheDir, UPLOADS_DIR)
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }

        // 时间戳前缀保证唯一：同名文件直接覆盖会让旧文档的缓存副本变成新内容
        val outputFile = File(cacheDir, "${System.currentTimeMillis()}_${sanitizeFileName(fileName)}")
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            FileOutputStream(outputFile).use { fos ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    fos.write(buffer, 0, bytesRead)
                }
            }
        } ?: throw Exception(
            bi(
                "无法读取文件，请确认文件还存在后重试",
                "Cannot read the file. Check it still exists and try again."
            )
        )

        outputFile
    }

    /** 粘贴来的标题可能带斜杠、引号等字符，统一换成下划线，否则文件建不出来 */
    private fun sanitizeFileName(fileName: String): String =
        fileName.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fa5]"), "_")

    /**
     * 批量写入 Lesson 和 Chunk（事务）
     */
    private suspend fun writeLessonsAndChunks(
        documentId: Long,
        lessonStructures: List<com.english.oralstudy.data.structure.LessonStructure>
    ) {
        try {
            // 批量插入 Lesson
            val lessons = lessonStructures.mapIndexed { index, structure ->
                Lesson(
                    documentId = documentId,
                    title = structure.title,
                    orderIndex = index,
                    level = structure.level,
                    depth = structure.depth,
                    startOffset = structure.startOffset,
                    endOffset = structure.endOffset,
                    textContent = structure.textContent
                )
            }

            val lessonIds = lessonDao.insertAll(lessons)
            linkParents(lessons, lessonIds, lessonStructures)

            // 批量插入 Chunk
            val allChunks = mutableListOf<Chunk>()
            for ((lessonIndex, structure) in lessonStructures.withIndex()) {
                val lessonId = lessonIds[lessonIndex]
                val chunks = TextChunker.chunk(structure.textContent, lessonId)
                allChunks.addAll(chunks)
            }

            chunkDao.insertAll(allChunks)

            Log.i(TAG, "Written ${lessons.size} lessons and ${allChunks.size} chunks")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write lessons and chunks", e)
            // 回滚：删除已写入的数据
            chunkDao.deleteByDocumentId(documentId)
            lessonDao.deleteByDocumentId(documentId)
            documentDao.updateParseError(documentId, e.message ?: bi("写入失败", "Save failed"))
            throw e
        }
    }

    /**
     * 批量插入拿到本地 ID 后，把解析出的 parentIndex 换成真实 parentId。
     * 父节点总在子节点之前，所以一次批量 update 即可，不需要递归插入。
     */
    private suspend fun linkParents(
        lessons: List<Lesson>,
        lessonIds: List<Long>,
        structures: List<com.english.oralstudy.data.structure.LessonStructure>
    ) {
        val linked = structures.mapIndexedNotNull { index, structure ->
            val parentIndex = structure.parentIndex ?: return@mapIndexedNotNull null
            if (index !in lessonIds.indices || parentIndex !in lessonIds.indices) {
                return@mapIndexedNotNull null
            }
            lessons[index].copy(
                id = lessonIds[index],
                parentId = lessonIds[parentIndex]
            )
        }
        if (linked.isNotEmpty()) lessonDao.updateAll(linked)
    }

    /**
     * 往已导入文档的末尾追加新文本（增量解析，不动已有课的 ID，练习进度/对话不受影响）。
     *
     * 规则：
     * - 新文本先接到原文 .txt 末尾，保证源文件完整、以后整篇重解析也对得上；
     * - 只解析新增的这段：带 Lesson/Unit/Chapter 标题的各自成新课，序号接在已有课后面；
     * - 第一个标题之前的"前言"（没带标题、就是接着上一课写的对话）并进最后一课并刷新其句块。
     *
     * @return 新增的课数（纯续写、没有新课标题时返回 0）
     */
    suspend fun appendText(documentId: Long, newText: String): Int {
        val document = documentDao.getById(documentId)
            ?: throw Exception(bi("文档不存在", "Document not found"))
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return 0

        val file = File(document.filePath)
        if (!file.isFile) {
            throw Exception(bi("原文缓存已丢失，无法追加", "Source file is missing, cannot append"))
        }

        // 1) 原文末尾追加（前后各补一个空行，避免和上一课最后一行粘成一行）
        file.appendText("\n" + trimmed + "\n")

        // 2) 只解析新增的这段
        val structures = DocumentStructureRecognizer.recognize(trimmed, document.fileName)
        val existing = lessonDao.getByDocumentIdSync(documentId)

        // 3) 增量入库
        val newLessonCount = if (structures.isEmpty()) {
            // 没有标题：整段都是上一课的延续，并进最后一课
            appendToLastLesson(existing, trimmed)
            0
        } else {
            // 有标题：第一个标题之前的"前言"并进最后一课，其余各自成新课
            val preamble = trimmed.substring(0, structures.first().startOffset).trim()
            if (preamble.isNotEmpty()) appendToLastLesson(existing, preamble)
            insertNewLessons(documentId, existing.size, structures)
        }

        // 4) 更新文件大小
        documentDao.update(document.copy(fileSize = file.length()))
        Log.i(TAG, "Appended to document $documentId: +$newLessonCount lessons")
        return newLessonCount
    }

    /**
     * 整篇替换文档正文：写缓存原文后重新解析。失败时尽量恢复旧原文和旧解析结果。
     * 返回更新后的 Document（filePath/fileSize 可能变化）。
     */
    suspend fun replaceText(documentId: Long, newText: String): Document =
        processMutex.withLock {
            withContext(Dispatchers.IO) {
                val document = documentDao.getById(documentId)
                    ?: throw Exception(bi("文档不存在", "Document not found"))
                val trimmed = newText.trim()
                if (trimmed.isEmpty()) {
                    throw Exception(bi("内容不能为空", "Content cannot be empty"))
                }
                val structures = DocumentStructureRecognizer.recognize(trimmed, document.fileName)
                if (structures.isEmpty()) {
                    throw Exception(bi("无法识别课文内容", "Could not recognize any lesson content"))
                }

                val oldText = originalText(document)
                val uploads = File(context.cacheDir, UPLOADS_DIR).apply { mkdirs() }
                val target = File(document.filePath).takeIf { it.parentFile?.name == UPLOADS_DIR }
                    ?: File(uploads, "${document.id}.txt")
                val temp = File(target.parentFile, "${target.name}.tmp")
                temp.writeText(trimmed, StandardCharsets.UTF_8)
                if (target.exists() && !target.delete()) {
                    temp.delete()
                    throw Exception(bi("无法写入原文缓存", "Cannot write source cache"))
                }
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }

                val updated = document.copy(
                    filePath = target.absolutePath,
                    fileSize = target.length()
                )
                val ok = try {
                    reparseDocument(updated)
                } catch (e: Exception) {
                    restoreSource(target, oldText)
                    runCatching { reparseDocument(updated) }
                    runCatching { documentDao.update(updated) }
                    throw e
                }
                if (!ok) {
                    restoreSource(target, oldText)
                    runCatching { reparseDocument(updated) }
                    runCatching { documentDao.update(updated) }
                    throw Exception(bi("重新解析失败，已恢复原内容", "Reparse failed; original content restored"))
                }
                documentDao.update(updated)
                updated
            }
        }

    private fun restoreSource(target: File, oldText: String?) {
        if (oldText == null) return
        runCatching {
            target.parentFile?.mkdirs()
            target.writeText(oldText, StandardCharsets.UTF_8)
        }
    }

    /** 把一段无标题文本并进文档最后一课，并重建该课句块 */
    private suspend fun appendToLastLesson(
        existing: List<com.english.oralstudy.data.local.entity.Lesson>,
        text: String
    ) {
        val last = existing.lastOrNull() ?: return
        val merged = (last.textContent + "\n" + text).trim()
        lessonDao.update(last.copy(textContent = merged))
        chunkDao.deleteByLessonId(last.id)
        chunkDao.insertAll(TextChunker.chunk(merged, last.id))
    }

    /** 把识别出的新课批量入库（序号从 baseOrder 往后接），返回新增课数 */
    private suspend fun insertNewLessons(
        documentId: Long,
        baseOrder: Int,
        structures: List<com.english.oralstudy.data.structure.LessonStructure>
    ): Int {
        val lessons = structures.mapIndexed { i, s ->
            com.english.oralstudy.data.local.entity.Lesson(
                documentId = documentId,
                title = s.title,
                orderIndex = baseOrder + i,
                level = s.level,
                depth = s.depth,
                startOffset = s.startOffset,
                endOffset = s.endOffset,
                textContent = s.textContent
            )
        }
        val lessonIds = lessonDao.insertAll(lessons)
        linkParents(lessons, lessonIds, structures)
        val chunks = mutableListOf<Chunk>()
        structures.forEachIndexed { i, s ->
            chunks.addAll(TextChunker.chunk(s.textContent, lessonIds[i]))
        }
        chunkDao.insertAll(chunks)
        return lessons.size
    }

    /**
     * 重新解析单个已导入文档：读缓存原文 → 重新识别结构 → 替换旧的 Lesson/Chunk。
     * 用于结构识别规则升级后，把旧解析结果刷新成新规则的结果。
     * @return 是否成功重解析（缓存文件已不存在或内容为空则返回 false，保留旧数据）
     */
    suspend fun reparseDocument(document: Document): Boolean {
        val file = File(document.filePath)
        if (!file.isFile) return false
        return try {
            val content = decodeText(file.readBytes())
            if (content.isBlank()) return false
            val structures = DocumentStructureRecognizer.recognize(content, document.fileName)
            chunkDao.deleteByDocumentId(document.id)
            lessonDao.deleteByDocumentId(document.id)
            writeLessonsAndChunks(document.id, structures)
            documentDao.updateParseStatus(document.id, "parsed", 100)
            Log.i(TAG, "Reparsed document ${document.id}: ${structures.size} lessons")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Reparse failed for document ${document.id}", e)
            false
        }
    }

    /** 重解析所有已解析成功的文档，返回成功数量 */
    suspend fun reparseAllDocuments(): Int {
        var count = 0
        for (doc in documentDao.getAllList()) {
            if (doc.parseStatus != "parsed") continue
            if (reparseDocument(doc)) count++
        }
        return count
    }

    /**
     * 给"文档库分语言"之前导入的存量文档补 language 标记，启动时跑一次。
     * 优先读缓存原文；原文副本已被清理就退回已入库的课文正文，
     * 两者都拿不到（解析失败的空文档）才按当前练习语言记账
     * @return 补标的文档数
     */
    suspend fun backfillLanguages(): Int {
        val pending = documentDao.getUntagged()
        for (doc in pending) {
            val text = runCatching { decodeText(File(doc.filePath).readBytes()) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: lessonDao.getByDocumentIdSync(doc.id).joinToString("\n") { it.textContent }
            val language = DocumentLanguage.detect(text, AppSettings.practiceLanguage)
            documentDao.updateLanguage(doc.id, language)
        }
        if (pending.isNotEmpty()) {
            Log.i(TAG, "已回填 ${pending.size} 篇文档的语言标记")
        }
        return pending.size
    }
}
