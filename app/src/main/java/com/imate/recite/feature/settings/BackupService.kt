package com.imate.recite.feature.settings

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.imate.recite.core.data.local.*
import com.imate.recite.core.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import java.io.File
import java.time.Instant
import java.util.UUID

@Serializable data class Counts(val categories: Int, val questions: Int, val sources: Int)
@Serializable data class BackupCategory(val id: String, val name: String, val sortOrder: Int, val kind: BankKind = BankKind.GENERAL_CATEGORY)
@Serializable data class BackupQuestion(val id: String, val categoryId: String, val title: String, val answer: String?,
    val status: QuestionStatus, val isFavorite: Boolean, val isFuzzy: Boolean, val createdAt: Long, val updatedAt: Long,
    val firstSeenAt: Long?, val masteredAt: Long?, val lastSeenAt: Long?)
@Serializable data class BackupLocator(val label: String? = null, val pageStart: Int? = null, val pageEnd: Int? = null,
    val paragraphStart: Int? = null, val paragraphEnd: Int? = null) {
    fun display(): String = label ?: when {
        pageStart != null -> "第 $pageStart–${pageEnd ?: pageStart} 页"
        paragraphStart != null -> "第 $paragraphStart–${paragraphEnd ?: paragraphStart} 段"
        else -> "位置未核验"
    }
    companion object {
        fun fromLabel(label: String): BackupLocator {
            val pages = Regex("第 (\\d+) 页").findAll(label).map { it.groupValues[1].toInt() }.toList()
            val paragraphs = Regex("第 (\\d+) 段").findAll(label).map { it.groupValues[1].toInt() }.toList()
            return BackupLocator(label, pages.firstOrNull(), pages.lastOrNull(), paragraphs.firstOrNull(), paragraphs.lastOrNull())
        }
    }
}
@Serializable data class BackupSource(val id: String, val questionId: String, val sourceName: String, val sourceHash: String,
    val locator: BackupLocator, val rawExcerpt: String, val anchorVerified: Boolean)
@Serializable data class DisplayPreferences(val theme: ThemeMode, val answerFontScale: Float, val studyMode: StudyMode)
@Serializable data class BackupDto(val format: String, val formatVersion: Int, val exportedAt: String, val counts: Counts,
    val categories: List<BackupCategory>, val questions: List<BackupQuestion>, val sources: List<BackupSource>, val preferences: DisplayPreferences)
data class RestorePreview(val counts: Counts, val exportedAt: String, val hash: String, val stagedFile: File,
    val formatVersion: Int, val generalCategories: Int, val generalQuestions: Int, val projects: Int, val projectQuestions: Int)

object BackupCodec {
    const val FORMAT = "android-recite-backup"
    val json = Json { prettyPrint = true; ignoreUnknownKeys = false; encodeDefaults = true }
    fun validate(bytes: ByteArray): BackupDto {
        require(bytes.size <= 50 * 1024 * 1024) { "备份超过 50 MB" }
        val backup = try { json.decodeFromString<BackupDto>(bytes.toString(Charsets.UTF_8)) } catch (_: Exception) { error("备份 JSON 格式或版本不受支持") }
        require(backup.format == FORMAT && backup.formatVersion in 1..2) { "备份格式或版本不受支持" }
        if (backup.formatVersion == 2) {
            val root = json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as JsonObject
            require((root["categories"] as JsonArray).all { (it as JsonObject).containsKey("kind") }) { "v2 备份缺少题库类型" }
        } else require(backup.categories.all { it.kind == BankKind.GENERAL_CATEGORY }) { "v1 备份仅支持通用分类" }
        require(backup.counts == Counts(backup.categories.size, backup.questions.size, backup.sources.size)) { "备份数量校验失败" }
        require(backup.categories.size <= 10_000 && backup.questions.size <= 100_000 && backup.sources.size <= 500_000) { "备份记录数量超限" }
        Instant.parse(backup.exportedAt)
        fun ids(values: List<String>) {
            require(values.toSet().size == values.size && values.all { runCatching { UUID.fromString(it).toString() == it.lowercase() }.getOrDefault(false) }) { "备份 ID 无效或重复" }
        }
        ids(backup.categories.map { it.id }); ids(backup.questions.map { it.id }); ids(backup.sources.map { it.id })
        val names = backup.categories.map { it.kind to normalizeName(it.name) }
        require(names.size == names.toSet().size && backup.categories.all { it.name.isNotBlank() &&
            (if (it.kind == BankKind.PROJECT) it.name.length <= 50 && it.name.none { c -> c.isISOControl() } else it.name.length <= 100) }) { "题库名称无效或同类型重复" }
        require(backup.categories.any { it.id == OTHER_ID && it.kind == BankKind.GENERAL_CATEGORY && normalizeName(it.name) == "其他" }) { "缺少默认分类" }
        val categoryIds = backup.categories.map { it.id }.toSet(); val questionIds = backup.questions.map { it.id }.toSet()
        require(backup.questions.all { it.categoryId in categoryIds && it.title.isNotBlank() && it.title.length <= 20_000 && (it.answer?.length ?: 0) <= 200_000 &&
            (it.status != QuestionStatus.MASTERED || it.masteredAt != null) }) { "题目信息无效" }
        require(backup.sources.all { it.questionId in questionIds && it.sourceHash.matches(Regex("[a-fA-F0-9]{64}")) && it.rawExcerpt.length <= 200_000 &&
            it.locator.display().length <= 1000 && listOfNotNull(it.locator.pageStart, it.locator.pageEnd, it.locator.paragraphStart, it.locator.paragraphEnd).all { value -> value > 0 } &&
            (it.locator.pageEnd == null || it.locator.pageStart != null && it.locator.pageEnd >= it.locator.pageStart) &&
            (it.locator.paragraphEnd == null || it.locator.paragraphStart != null && it.locator.paragraphEnd >= it.locator.paragraphStart) }) { "来源信息无效" }
        require(backup.preferences.answerFontScale in 0.8f..1.6f) { "字体设置无效" }
        return backup
    }
}

class BackupService(private val context: Context, private val db: AppDatabase, private val settings: SettingsRepository) {
    private val directory = File(context.filesDir, "backups").apply { mkdirs() }
    private val lock = Mutex()
    private suspend fun snapshot(): BackupDto {
        val pref = settings.preferences.first()
        return db.withTransaction {
            val dao = db.library()
            val categories = dao.categories().map { BackupCategory(it.id, it.name, it.sortOrder, BankKind.valueOf(it.kind)) }
            val questions = dao.questions().map { BackupQuestion(it.id, it.categoryId, it.title, it.answer, QuestionStatus.valueOf(it.status), it.isFavorite, it.isFuzzy, it.createdAt, it.updatedAt, it.firstSeenAt, it.masteredAt, it.lastSeenAt) }
            val sources = dao.allSources().map { BackupSource(it.id, it.questionId, it.sourceNameSnapshot, it.sourceHash, BackupLocator.fromLabel(it.locator), it.rawExcerpt, it.anchorVerified) }
            BackupDto(BackupCodec.FORMAT, 2, Instant.now().toString(), Counts(categories.size, questions.size, sources.size), categories, questions, sources, DisplayPreferences(pref.theme, pref.answerFontScale, pref.studyMode))
        }
    }
    private suspend fun makeBackup(): File {
        val temp = File.createTempFile("backup-", ".tmp", directory)
        try {
            temp.writeText(BackupCodec.json.encodeToString(BackupDto.serializer(), snapshot()))
            BackupCodec.validate(temp.readBytes())
            val target = File(directory, "backup-${now()}-${newId().take(8)}.json")
            check(temp.renameTo(target)) { "写入备份失败" }
            history().drop(7).forEach { it.delete() }
            return target
        } finally { temp.delete() }
    }
    fun history(): List<File> = directory.listFiles { file -> file.extension == "json" }?.sortedByDescending { it.lastModified() }.orEmpty()

    suspend fun automatic(force: Boolean = false) = withContext(Dispatchers.IO) { lock.withLock {
        if (force || history().firstOrNull()?.let { now() - it.lastModified() >= 86_400_000 } != false) makeBackup()
    } }
    suspend fun export(uri: Uri): Long = withContext(Dispatchers.IO) { lock.withLock {
        val file = makeBackup()
        context.contentResolver.openOutputStream(uri, "wt")?.use { output -> file.inputStream().use { it.copyTo(output) } }
            ?: error("无法写入选择的位置")
    } }
    private fun createPreview(data: BackupDto, bytes: ByteArray, file: File): RestorePreview {
        val projectIds = data.categories.filter { it.kind == BankKind.PROJECT }.map { it.id }.toSet()
        val projectQuestions = data.questions.count { it.categoryId in projectIds }
        return RestorePreview(data.counts, data.exportedAt, sha256(bytes), file, data.formatVersion,
            data.categories.size - projectIds.size, data.questions.size - projectQuestions, projectIds.size, projectQuestions)
    }
    suspend fun preview(uri: Uri): RestorePreview = withContext(Dispatchers.IO) {
        val temp = File.createTempFile("restore-", ".tmp", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024); var total = 0L
                while (true) { val n = input.read(buffer); if (n < 0) break; total += n; require(total <= 50L * 1024 * 1024) { "备份超过 50 MB" }; output.write(buffer, 0, n) }
            } } ?: error("无法读取备份")
            val bytes = temp.readBytes(); val data = BackupCodec.validate(bytes)
            createPreview(data, bytes, temp)
        } catch (e: Throwable) { temp.delete(); throw e }
    }
    suspend fun previewLocal(file: File): RestorePreview = withContext(Dispatchers.IO) {
        require(file in history()) { "本地备份不存在" }
        val temp = File.createTempFile("restore-", ".tmp", context.cacheDir)
        try {
            require(file.length() <= 50L * 1024 * 1024)
            file.copyTo(temp, overwrite = true)
            val bytes = temp.readBytes(); val data = BackupCodec.validate(bytes)
            createPreview(data, bytes, temp)
        } catch (e: Throwable) { temp.delete(); throw e }
    }
    suspend fun restore(preview: RestorePreview, display: Boolean) = withContext(Dispatchers.IO) { lock.withLock {
        val bytes = preview.stagedFile.readBytes(); require(sha256(bytes) == preview.hash) { "备份预览已失效" }
        val backup = BackupCodec.validate(bytes)
        makeBackup()
        db.withTransaction {
            val dao = db.library(); val imports = db.imports()
            require(imports.activeJobs().none { it.state == "RUNNING" || it.state == "PREPARING" }) { "请先暂停导入" }
            dao.clearSession(); dao.clearQuestions(); dao.clearCategories(); imports.clearJobs(); imports.clearDocuments()
            backup.categories.forEach { dao.insertCategory(Category(id = it.id, name = it.name, sortOrder = it.sortOrder, kind = it.kind.name)) }
            backup.questions.forEach { dao.insertQuestion(Question(id = it.id, categoryId = it.categoryId, title = it.title, answer = it.answer, status = it.status.name,
                isFavorite = it.isFavorite, isFuzzy = it.isFuzzy, createdAt = it.createdAt, updatedAt = it.updatedAt, firstSeenAt = it.firstSeenAt, masteredAt = it.masteredAt, lastSeenAt = it.lastSeenAt)) }
            backup.sources.forEach { dao.insertSource(QuestionSource(id = it.id, questionId = it.questionId, documentId = null, sourceNameSnapshot = it.sourceName,
                sourceHash = it.sourceHash, locator = it.locator.display(), rawExcerpt = it.rawExcerpt, anchorVerified = it.anchorVerified)) }
        }
        File(context.filesDir, "documents").listFiles()?.filter { it.isFile }?.forEach { it.delete() }
        if (display) settings.save(settings.preferences.first().copy(theme = backup.preferences.theme, answerFontScale = backup.preferences.answerFontScale, studyMode = backup.preferences.studyMode))
        preview.stagedFile.delete()
    } }
}
