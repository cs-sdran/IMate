package com.imate.recite.feature.review

import androidx.room.withTransaction
import com.imate.recite.core.data.local.*
import com.imate.recite.core.domain.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.Serializable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Serializable enum class DuplicateAction { KEEP, SKIP, MERGE_SOURCE, UPDATE }
@Serializable data class DuplicateDecision(val action: DuplicateAction, val targetId: String? = null)
data class CommitSummary(val added: Int, val updated: Int, val skipped: Int, val deduplicated: Int = 0)
data class DuplicateReview(val exactIds: Set<String> = emptySet(), val similarIds: Set<String> = emptySet())

class ReviewRepository(private val db: AppDatabase) {
    private val dao = db.imports()
    private val library = db.library()
    fun drafts(id: String) = dao.observeDrafts(id)
    private suspend fun editable(id: String): ImportJob {
        val job = requireNotNull(dao.job(id))
        require(job.state in listOf("REVIEW", "PARTIAL", "PAUSED", "PAUSED_BUDGET", "INTERRUPTED", "WAITING_NETWORK")) { "请先暂停解析或等待解析结束" }
        library.requireImportTarget(job)
        return job
    }
    private suspend fun bump(job: ImportJob) = dao.updateJob(job.copy(reviewRevision = job.reviewRevision + 1, updatedAt = now()))

    private suspend fun scopeQuestions(job: ImportJob): List<Question> {
        val project = library.requireImportTarget(job)
        return if (project != null) library.questions(BankKind.PROJECT.name, project.id) else library.questions(BankKind.GENERAL_CATEGORY.name)
    }

    private suspend fun scopedQuestion(job: ImportJob, id: String): Question {
        val question = requireNotNull(library.question(id)) { "目标题目不存在" }
        val project = library.requireImportTarget(job)
        if (project == null) library.requireBank(question.categoryId, BankKind.GENERAL_CATEGORY)
        else require(question.categoryId == project.id) { "目标题目不属于当前项目" }
        return question
    }

    suspend fun duplicates(jobId: String, title: String): List<Question> = withContext(Dispatchers.Default) {
        scopeQuestions(requireNotNull(dao.job(jobId))).filter { DuplicateDetector.similarity(title, it.title) >= 0.75 }.take(20)
    }
    suspend fun duplicateReview(drafts: List<ParseDraft>): DuplicateReview = withContext(Dispatchers.Default) {
        if (drafts.isEmpty()) return@withContext DuplicateReview()
        val job = dao.job(drafts.first().jobId) ?: return@withContext DuplicateReview()
        if (job.state in listOf("CONFIRMED", "CANCELLED")) return@withContext DuplicateReview()
        val questions = scopeQuestions(job)
        val existingTitles = questions.map { DuplicateDetector.exactKey(it.title) }.toSet()
        val draftCounts = drafts.groupingBy { DuplicateDetector.exactKey(it.title) }.eachCount()
        val exact = drafts.filter { draft ->
            val title = DuplicateDetector.exactKey(draft.title)
            title.isNotBlank() && (title in existingTitles || (draftCounts[title] ?: 0) > 1)
        }.map { it.id }.toSet()
        val localIds = drafts.filter(DraftQuality::local).map { it.id }.toSet()
        val similar = drafts.filter { draft ->
            draft.id !in exact && (questions.any { DuplicateDetector.similarity(draft.title, it.title) >= 0.75 } ||
                drafts.any { other -> other.id != draft.id && !(draft.id in localIds && other.id in localIds) && DuplicateDetector.similarity(other.title, draft.title) >= 0.75 })
        }.map { it.id }.toSet()
        DuplicateReview(exact, similar)
    }

    suspend fun decide(jobId: String, id: String, decision: DuplicateDecision) = db.withTransaction {
        val job = editable(jobId); val draft = requireNotNull(dao.draft(id)); require(draft.jobId == jobId && draft.lifecycle == "ACTIVE")
        if (decision.action in listOf(DuplicateAction.MERGE_SOURCE, DuplicateAction.UPDATE)) scopedQuestion(job, requireNotNull(decision.targetId))
        dao.updateDraft(draft.copy(duplicateDecisionJson = Json.encodeToString(DuplicateDecision.serializer(), decision), revision = draft.revision + 1)); bump(job)
    }

    suspend fun acceptReplacement(jobId: String, id: String) = db.withTransaction {
        val job = editable(jobId); val draft = requireNotNull(dao.draft(id)); require(draft.jobId == jobId && draft.lifecycle == "ACTIVE")
        val replacement = Json.decodeFromString<DraftReplacement>(requireNotNull(draft.replacementJson))
        dao.updateDraft(draft.copy(categorySuggestion = if (job.importMode == ImportMode.PROJECT.name) null else requireNotNull(replacement.category), title = replacement.title, answer = replacement.answer,
            confidence = replacement.confidence, warningsJson = replacement.warningsJson, anchorsJson = replacement.anchorsJson,
            edited = true, replacementJson = null, duplicateDecisionJson = null, revision = draft.revision + 1)); bump(job)
    }

    suspend fun edit(jobId: String, id: String?, category: String?, title: String, answer: String?) = db.withTransaction {
        val job = editable(jobId)
        val suggestion = if (job.importMode == ImportMode.PROJECT.name) null else requireNotNull(category).trim().also { require(it.isNotBlank() && it.length <= 100) { "分类无效" } }
        require(title.isNotBlank() && title.length <= 20_000 && (answer?.length ?: 0) <= 200_000) { "题目无效或文本超限" }
        if (id == null) dao.insertDraft(ParseDraft(jobId = jobId, chunkId = null, categorySuggestion = suggestion,
            title = title.trim(), answer = answer?.takeIf { it.isNotBlank() }, confidence = null, warningsJson = "[\"MANUAL\"]", anchorsJson = "[]", edited = true))
        else {
            val draft = requireNotNull(dao.draft(id)); require(draft.jobId == jobId && draft.lifecycle == "ACTIVE")
            dao.updateDraft(draft.copy(categorySuggestion = suggestion, title = title.trim(), answer = answer?.takeIf { it.isNotBlank() }, edited = true,
                duplicateDecisionJson = draft.duplicateDecisionJson.takeIf { draft.title == title.trim() }, revision = draft.revision + 1))
        }
        bump(job)
    }

    suspend fun delete(jobId: String, id: String) = db.withTransaction {
        val job = editable(jobId); val draft = requireNotNull(dao.draft(id)); require(draft.jobId == jobId && draft.lifecycle == "ACTIVE")
        dao.updateDraft(draft.copy(lifecycle = "DELETED", edited = true, revision = draft.revision + 1)); bump(job)
    }

    suspend fun merge(jobId: String, ids: Set<String>, title: String, answer: String?) = db.withTransaction {
        val job = editable(jobId); require(ids.size >= 2 && title.isNotBlank())
        val entries = dao.drafts(jobId).filter { it.id in ids && it.lifecycle == "ACTIVE" }; require(entries.size == ids.size)
        val sources = entries.flatMap { Json.decodeFromString<List<ResolvedSource>>(it.anchorsJson) }.distinct()
        val first = entries.first()
        dao.updateDraft(first.copy(title = title, answer = answer, anchorsJson = Json.encodeToString(ListSerializer(ResolvedSource.serializer()), sources), edited = true, duplicateDecisionJson = null, revision = first.revision + 1))
        entries.drop(1).forEach { dao.updateDraft(it.copy(lifecycle = "MERGED", edited = true, revision = it.revision + 1)) }
        bump(job)
    }

    suspend fun split(jobId: String, id: String, firstTitle: String, firstAnswer: String?, secondTitle: String, secondAnswer: String?) = db.withTransaction {
        val job = editable(jobId); require(firstTitle.isNotBlank() && secondTitle.isNotBlank())
        val old = requireNotNull(dao.draft(id)); require(old.jobId == jobId && old.lifecycle == "ACTIVE")
        val sources = Json.decodeFromString<List<ResolvedSource>>(old.anchorsJson).map { it.copy(verified = false) }
        val anchors = Json.encodeToString(ListSerializer(ResolvedSource.serializer()), sources)
        dao.updateDraft(old.copy(title = firstTitle, answer = firstAnswer, anchorsJson = anchors, edited = true, duplicateDecisionJson = null, revision = old.revision + 1))
        dao.insertDraft(old.copy(id = newId(), title = secondTitle, answer = secondAnswer, anchorsJson = anchors, edited = true, duplicateDecisionJson = null, replacementJson = null, revision = 0)); bump(job)
    }

    suspend fun confirm(jobId: String, expectedRevision: Long, decisions: Map<String, DuplicateDecision>, acknowledgeWarnings: Boolean): CommitSummary = db.withTransaction {
        val job = requireNotNull(dao.job(jobId))
        if (job.state == "CONFIRMED") return@withTransaction CommitSummary(0, 0, 0)
        editable(jobId)
        val project = library.requireImportTarget(job)
        require(job.reviewRevision == expectedRevision) { "草稿已更新，请重新检查" }
        require(acknowledgeWarnings) { "请确认缺答案、未验证来源和覆盖情况" }
        val document = requireNotNull(dao.document(job.documentId))
        val active = dao.drafts(jobId).filter { it.lifecycle == "ACTIVE" }
        require(active.isNotEmpty()) { "没有可确认题目" }
        var added = 0; var updated = 0; var skipped = 0; var deduplicated = 0
        val categories = library.categories(BankKind.GENERAL_CATEGORY.name).toMutableList()
        // Calculate the more conservative duplicate key from saved titles, including titles created by older versions.
        val knownQuestions = scopeQuestions(job).associate { it.id to (DuplicateDetector.exactKey(it.title) to it) }.toMutableMap()
        // Within one task, the complete copy wins before any shorter or unanswered duplicate is inserted.
        for (draft in DraftQuality.bestFirst(active)) {
            require(draft.title.isNotBlank() && if (project == null) !draft.categorySuggestion.isNullOrBlank() else draft.categorySuggestion == null) { "草稿分类与导入模式不一致" }
            val decision = draft.duplicateDecisionJson?.let { Json.decodeFromString<DuplicateDecision>(it) } ?: decisions[draft.id] ?: DuplicateDecision(DuplicateAction.KEEP)
            if (decision.action == DuplicateAction.SKIP) {
                dao.updateDraft(draft.copy(lifecycle = "SKIPPED")); skipped++; continue
            }
            val key = DuplicateDetector.exactKey(draft.title)
            val existing = if (decision.action == DuplicateAction.KEEP && key.isNotBlank()) {
                knownQuestions.values.asSequence().filter { it.first == key }.map { it.second }
                    .minWithOrNull(compareBy<Question> { it.createdAt }.thenBy { it.id })
            } else null
            val question = when (decision.action) {
                DuplicateAction.KEEP -> if (existing != null) {
                    deduplicated++
                    // Keep the existing question's identity, category and learning progress.
                    // A later copy may supply an answer only when the retained question has none.
                    if (existing.answer.isNullOrBlank() && !draft.answer.isNullOrBlank()) {
                        existing.copy(answer = draft.answer, updatedAt = now()).also { library.updateQuestion(it) }
                    } else existing
                } else {
                    val category = project ?: run {
                        val suggestion = requireNotNull(draft.categorySuggestion)
                        categories.find { it.normalizedName == normalizeName(suggestion) }
                            ?: Category(name = suggestion.trim(), sortOrder = categories.size).also {
                                library.insertCategory(it); categories += it
                            }
                    }
                    Question(categoryId = category.id, title = draft.title, answer = draft.answer).also { library.insertQuestion(it); added++ }
                }
                DuplicateAction.MERGE_SOURCE -> scopedQuestion(job, requireNotNull(decision.targetId)).also { updated++ }
                DuplicateAction.UPDATE -> scopedQuestion(job, requireNotNull(decision.targetId)).let {
                    val value = it.copy(title = draft.title, answer = draft.answer, normalizedTitleHash = titleHash(draft.title), updatedAt = now()); library.updateQuestion(value); updated++; value
                }
                DuplicateAction.SKIP -> error("已跳过")
            }
            // Subsequent drafts match both retained questions and questions inserted earlier in this transaction.
            knownQuestions[question.id] = DuplicateDetector.exactKey(question.title) to question
            Json.decodeFromString<List<ResolvedSource>>(draft.anchorsJson).forEach { evidence ->
                val entry = QuestionSource(questionId = question.id, documentId = document.id, sourceNameSnapshot = document.originalName,
                    sourceHash = document.fileHash, locator = evidence.locator, rawExcerpt = evidence.rawExcerpt, anchorVerified = evidence.verified)
                if (library.sources(question.id).none { it.sourceHash == entry.sourceHash && it.locator == entry.locator && it.rawExcerpt == entry.rawExcerpt }) library.insertSource(entry)
            }
            dao.updateDraft(draft.copy(lifecycle = "COMMITTED", committedQuestionId = question.id))
        }
        dao.updateJob(job.copy(state = "CONFIRMED", committedAt = now(), reviewRevision = job.reviewRevision + 1))
        CommitSummary(added, updated, skipped, deduplicated)
    }
}
