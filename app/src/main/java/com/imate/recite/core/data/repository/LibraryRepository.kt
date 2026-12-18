package com.imate.recite.core.data.repository

import androidx.room.withTransaction
import com.imate.recite.core.data.local.*
import com.imate.recite.core.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

enum class SaveQuestionResult { SAVED, DEDUPLICATED }

class LibraryRepository(private val db: AppDatabase) {
    private val dao = db.library()
    val categories = dao.observeCategories()
    val stats = dao.observeStats()
    val projects = dao.observeCategories(BankKind.PROJECT.name)
    val projectStats = dao.observeStats(BankKind.PROJECT.name)
    fun questions(category: String?, status: QuestionStatus?, keyword: String, limit: Int = 100, kind: BankKind = BankKind.GENERAL_CATEGORY): Flow<List<Question>> {
        val escaped = keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return dao.observeQuestions(category, status?.name, "%$escaped%", limit, 0, kind.name)
    }
    fun question(id: String) = dao.observeQuestion(id)
    suspend fun sources(id: String) = dao.sources(id)

    suspend fun initialize() = db.withTransaction {
        if (dao.category(OTHER_ID) == null) {
            val defaults = listOf("Java", "JVM", "并发", "MySQL", "Redis", "计算机网络", "操作系统", "数据结构与算法", "Spring", "消息队列", "系统设计", "其他")
            defaults.forEachIndexed { index, name ->
                if (dao.categories(BankKind.GENERAL_CATEGORY.name).none { it.normalizedName == normalizeName(name) }) {
                    dao.insertCategory(Category(id = if (name == "其他") OTHER_ID else newId(), name = name, sortOrder = index))
                }
            }
        }
    }

    suspend fun saveCategory(name: String, id: String? = null) = db.withTransaction {
        require(name.isNotBlank() && name.trim().length <= 100) { "分类名称须为 1–100 字" }
        require(id != OTHER_ID) { "不能重命名默认分类" }
        val categories = dao.categories(BankKind.GENERAL_CATEGORY.name)
        require(categories.none { it.id != id && it.normalizedName == normalizeName(name) }) { "分类名称重复" }
        if (id == null) dao.insertCategory(Category(name = name.trim(), sortOrder = (categories.maxOfOrNull { it.sortOrder } ?: 0) + 1))
        else dao.updateCategory(dao.requireBank(id, BankKind.GENERAL_CATEGORY).copy(name = name.trim(), normalizedName = normalizeName(name), updatedAt = now()))
    }

    suspend fun mergeCategory(source: String, target: String = OTHER_ID) = db.withTransaction {
        require(source != OTHER_ID && source != target) { "请选择普通分类和不同的目标分类" }
        dao.requireBank(source, BankKind.GENERAL_CATEGORY)
        dao.requireBank(target, BankKind.GENERAL_CATEGORY)
        dao.moveCategory(source, target, now())
        dao.deleteCategory(source)
    }

    suspend fun saveProject(name: String, id: String? = null): String = db.withTransaction {
        val trimmed = name.trim()
        require(trimmed.isNotBlank() && trimmed.length <= 50 && name.none { it.isISOControl() }) { "项目名称须为 1–50 字且无控制字符" }
        val projects = dao.categories(BankKind.PROJECT.name)
        require(projects.none { it.id != id && it.normalizedName == normalizeName(trimmed) }) { "项目仓库名称重复，请选择已有仓库" }
        if (id == null) {
            val project = Category(name = trimmed, sortOrder = (projects.maxOfOrNull { it.sortOrder } ?: 0) + 1, kind = BankKind.PROJECT.name)
            dao.insertCategory(project); project.id
        } else {
            dao.updateCategory(dao.requireBank(id, BankKind.PROJECT).copy(name = trimmed, normalizedName = normalizeName(trimmed), updatedAt = now())); id
        }
    }

    suspend fun deleteProject(id: String, explicitlyConfirmed: Boolean) = db.withTransaction {
        require(explicitlyConfirmed) { "请确认删除项目仓库及其中题目" }
        dao.requireBank(id, BankKind.PROJECT)
        require(db.imports().activeJobs().none { it.targetBankId == id }) { "请先完成或取消该项目的导入任务" }
        dao.deleteQuestionsInBank(id)
        dao.deleteCategory(id)
        dao.session()?.let { saved ->
            val round = Json.decodeFromString<StudyRound>(saved.stateJson)
            if (round.scopeType == StudyScopeType.PROJECT_BANK && round.categoryId == id) {
                val ended = round.copy(activeIds = emptyList(), cursor = 0, undo = null, state = RoundState.COMPLETED)
                dao.putSession(StudySession(stateJson = Json { encodeDefaults = true }.encodeToString(StudyRound.serializer(), ended)))
            }
        }
    }

    suspend fun saveQuestion(id: String?, categoryId: String, title: String, answer: String?, favorite: Boolean, fuzzy: Boolean, kind: BankKind = BankKind.GENERAL_CATEGORY): SaveQuestionResult = db.withTransaction {
        dao.requireBank(categoryId, kind)
        require(title.isNotBlank() && title.length <= 20_000) { "题目须为 1–20000 字" }
        require((answer?.length ?: 0) <= 200_000) { "答案过长" }
        val template = Question(categoryId = categoryId, title = title.trim(), answer = answer?.takeIf { it.isNotBlank() }, isFavorite = favorite, isFuzzy = fuzzy)
        val key = duplicateTitleKey(template.title)
        val duplicate = if (key.isBlank()) null else dao.questions(kind.name, categoryId.takeIf { kind == BankKind.PROJECT })
            .firstOrNull { it.id != id && duplicateTitleKey(it.title) == key }
        if (id == null) {
            if (duplicate != null) {
                if (duplicate.answer.isNullOrBlank() && !template.answer.isNullOrBlank()) dao.updateQuestion(duplicate.copy(answer = template.answer, updatedAt = now()))
                return@withTransaction SaveQuestionResult.DEDUPLICATED
            }
            dao.insertQuestion(template)
        } else {
            val old = requireNotNull(dao.question(id)) { "题目已删除" }
            dao.requireBank(old.categoryId, kind)
            require(kind != BankKind.PROJECT || old.categoryId == categoryId) { "项目题目不能跨仓库移动" }
            require(duplicate == null || duplicateTitleKey(old.title) == key) { "相同题目已存在，请编辑已有题目" }
            dao.updateQuestion(old.copy(categoryId = categoryId, title = template.title, answer = template.answer,
                isFavorite = favorite, isFuzzy = fuzzy, normalizedTitleHash = template.normalizedTitleHash, updatedAt = now()))
        }
        SaveQuestionResult.SAVED
    }

    suspend fun bulk(ids: Set<String>, categoryId: String? = null, reset: Boolean = false, delete: Boolean = false,
        kind: BankKind = BankKind.GENERAL_CATEGORY, bankId: String? = null) = db.withTransaction {
        if (kind == BankKind.PROJECT) { dao.requireBank(requireNotNull(bankId), kind); require(categoryId == null) { "项目题目不支持批量移动" } }
        else if (categoryId != null) dao.requireBank(categoryId, kind)
        ids.forEach { id ->
            val question = requireNotNull(dao.question(id)) { "部分题目已被删除，请重新选择" }
            dao.requireBank(question.categoryId, kind)
            require(kind != BankKind.PROJECT || question.categoryId == bankId) { "题目不属于当前项目" }
            if (delete) dao.deleteQuestion(id) else dao.updateQuestion(question.copy(
                categoryId = categoryId ?: question.categoryId,
                status = if (reset) QuestionStatus.NOT_STARTED.name else question.status,
                firstSeenAt = if (reset) null else question.firstSeenAt,
                lastSeenAt = if (reset) null else question.lastSeenAt,
                masteredAt = if (reset) null else question.masteredAt,
                updatedAt = now()))
        }
    }
}
