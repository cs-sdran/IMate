package com.imate.recite.feature.study

import androidx.room.withTransaction
import com.imate.recite.core.data.local.*
import com.imate.recite.core.domain.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

class StudyRepository(private val db: AppDatabase) {
    private val dao = db.library()
    private val mutex = Mutex()
    private val sessionJson = Json { encodeDefaults = true }
    val round = dao.observeSession().map { it?.let { saved -> sessionJson.decodeFromString<StudyRound>(saved.stateJson) } }

    private suspend fun read(): StudyRound? = dao.session()?.let { sessionJson.decodeFromString<StudyRound>(it.stateJson) }
    private suspend fun store(round: StudyRound, markPresented: Boolean = true) {
        val time = now()
        if (markPresented) round.currentId?.let { id ->
            val item = requireNotNull(dao.question(id))
            if (item.status == QuestionStatus.NOT_STARTED.name) {
                dao.updateQuestion(item.copy(status = QuestionStatus.LEARNING.name, firstSeenAt = time, lastSeenAt = time, updatedAt = time))
            } else if (item.status == QuestionStatus.LEARNING.name) dao.updateQuestion(item.copy(lastSeenAt = time))
        }
        dao.putSession(StudySession(stateJson = sessionJson.encodeToString(StudyRound.serializer(), if (markPresented) present(round) else round)))
    }

    suspend fun start(category: String?, mode: StudyMode, kind: BankKind = BankKind.GENERAL_CATEGORY) = mutex.withLock {
        db.withTransaction {
            if (kind == BankKind.PROJECT) dao.requireBank(requireNotNull(category) { "请选择项目仓库" }, kind)
            else category?.let { dao.requireBank(it, kind) }
            store(StudyQueueFactory.create(dao.eligible(category, kind.name).map { it.id }, category, mode, kind = kind))
        }
    }

    private suspend fun validUndo(round: StudyRound): Boolean {
        val undo = round.undo ?: return false
        val question = dao.question(undo.questionId) ?: return false
        return dao.category(question.categoryId)?.kind == round.bankKind.name && question.status == QuestionStatus.MASTERED.name && question.masteredAt == undo.masteredAt &&
            (round.categoryId == null || round.categoryId == question.categoryId)
    }

    private suspend fun reconciled(round: StudyRound): StudyRound = StudyQueueReducer.reconcile(round,
        dao.eligible(round.categoryId, round.bankKind.name).map { it.id }.toSet(), validUndo(round))

    suspend fun reconcile(markPresented: Boolean = false) = mutex.withLock { db.withTransaction { read()?.let { store(reconciled(it), markPresented) } } }

    suspend fun apply(sessionId: String, action: StudyAction) = mutex.withLock {
        db.withTransaction {
            val old = read()?.takeIf { it.id == sessionId } ?: return@withTransaction
            val round = reconciled(old)
            val result = StudyQueueReducer.reduce(round, action)
            if (result != round) {
                when (action) {
                    is StudyAction.Master -> {
                        val item = requireNotNull(dao.question(action.currentId))
                        check(item.status == QuestionStatus.LEARNING.name)
                        dao.updateQuestion(item.copy(status = QuestionStatus.MASTERED.name, masteredAt = action.time, updatedAt = action.time))
                    }
                    is StudyAction.Undo -> {
                        val item = requireNotNull(dao.question(action.questionId))
                        dao.updateQuestion(item.copy(status = QuestionStatus.LEARNING.name, masteredAt = null, updatedAt = now()))
                    }
                    else -> Unit
                }
            }
            store(result)
        }
    }
}
