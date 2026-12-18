package com.imate.recite.core.data.repository

import androidx.room.withTransaction
import com.imate.recite.core.data.local.*
import com.imate.recite.core.domain.*
import kotlinx.coroutines.flow.Flow

class LibraryRepository(private val db: AppDatabase) {
    private val dao = db.library()
    val categories = dao.observeCategories()
    val stats = dao.observeStats()
    fun questions(category: String?, status: QuestionStatus?, keyword: String, limit: Int = 100): Flow<List<Question>> {
        val escaped = keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return dao.observeQuestions(category, status?.name, "%$escaped%", limit, 0)
    }
    fun question(id: String) = dao.observeQuestion(id)
    suspend fun sources(id: String) = dao.sources(id)

    suspend fun initialize() = db.withTransaction {
        if (dao.category(OTHER_ID) == null) {
            val defaults = listOf("Java", "JVM", "并发", "MySQL", "Redis", "计算机网络", "操作系统", "数据结构与算法", "Spring", "消息队列", "系统设计", "其他")
            defaults.forEachIndexed { index, name ->
                if (dao.categories().none { it.normalizedName == normalizeName(name) }) {
                    dao.insertCategory(Category(id = if (name == "其他") OTHER_ID else newId(), name = name, sortOrder = index))
                }
            }
        }
    }

    suspend fun saveCategory(name: String, id: String? = null) = db.withTransaction {
        require(name.isNotBlank() && name.trim().length <= 100) { "分类名称须为 1–100 字" }
        require(id != OTHER_ID) { "不能重命名默认分类" }
        require(dao.categories().none { it.id != id && it.normalizedName == normalizeName(name) }) { "分类名称重复" }
        if (id == null) dao.insertCategory(Category(name = name.trim(), sortOrder = (dao.categories().maxOfOrNull { it.sortOrder } ?: 0) + 1))
        else dao.updateCategory(requireNotNull(dao.category(id)).copy(name = name.trim(), normalizedName = normalizeName(name), updatedAt = now()))
    }

    suspend fun mergeCategory(source: String, target: String = OTHER_ID) = db.withTransaction {
        require(source != OTHER_ID && source != target) { "请选择普通分类和不同的目标分类" }
        require(dao.category(target) != null) { "目标分类不存在" }
        dao.moveCategory(source, target, now())
        dao.deleteCategory(source)
    }

    suspend fun saveQuestion(id: String?, categoryId: String, title: String, answer: String?, favorite: Boolean, fuzzy: Boolean) = db.withTransaction {
        require(title.isNotBlank() && title.length <= 20_000) { "题目须为 1–20000 字" }
        require((answer?.length ?: 0) <= 200_000) { "答案过长" }
        val template = Question(categoryId = categoryId, title = title.trim(), answer = answer?.takeIf { it.isNotBlank() }, isFavorite = favorite, isFuzzy = fuzzy)
        if (id == null) dao.insertQuestion(template) else {
            val old = requireNotNull(dao.question(id)) { "题目已删除" }
            dao.updateQuestion(old.copy(categoryId = categoryId, title = template.title, answer = template.answer,
                isFavorite = favorite, isFuzzy = fuzzy, normalizedTitleHash = template.normalizedTitleHash, updatedAt = now()))
        }
    }

    suspend fun bulk(ids: Set<String>, categoryId: String? = null, reset: Boolean = false, delete: Boolean = false) = db.withTransaction {
        ids.forEach { id ->
            val question = requireNotNull(dao.question(id)) { "部分题目已被删除，请重新选择" }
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
