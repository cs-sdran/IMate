package com.imate.recite

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.imate.recite.core.data.local.*
import com.imate.recite.core.data.repository.LibraryRepository
import com.imate.recite.core.data.repository.SaveQuestionResult
import com.imate.recite.core.domain.*
import com.imate.recite.feature.review.*
import com.imate.recite.feature.settings.BackupService
import com.imate.recite.feature.settings.SettingsRepository
import com.imate.recite.feature.study.StudyRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProjectFlowTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test fun scopedImportsDuplicatesStudyAndDeletion() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(instrumentation.targetContext, AppDatabase::class.java).build()
        try {
            val library = LibraryRepository(db); val review = ReviewRepository(db); val study = StudyRepository(db)
            library.initialize()
            val dao = db.library(); val imports = db.imports()
            val redis = dao.categories(BankKind.GENERAL_CATEGORY.name).first { it.name == "Redis" }
            val a = library.saveProject("Redis")
            val b = library.saveProject("CodeMate")
            assertNotEquals(redis.id, a)
            assertTrue(runCatching { library.saveProject(" redis ") }.isFailure)
            assertTrue(runCatching { library.saveProject("   ") }.isFailure)
            assertTrue(runCatching { library.mergeCategory(redis.id, a) }.isFailure)
            assertTrue(runCatching { library.mergeCategory(a, redis.id) }.isFailure)
            val title = "项目如何保证缓存一致性？"
            library.saveQuestion(null, redis.id, title, "通用答案", false, false)
            val general = dao.questions(BankKind.GENERAL_CATEGORY.name).single()

            suspend fun projectJob(target: String, answer: String?): Pair<ImportJob, ParseDraft> {
                val document = DocumentSource(originalName = "project.pdf", fileHash = "a".repeat(64), mimeType = "application/pdf", byteSize = 1, privateFilePath = null)
                imports.insertDocument(document)
                val job = ImportJob(documentId = document.id, state = "REVIEW", importMode = ImportMode.PROJECT.name, targetBankId = target)
                imports.insertJob(job)
                val draft = ParseDraft(jobId = job.id, chunkId = null, categorySuggestion = null, title = title, answer = answer,
                    confidence = 0.9, warningsJson = "[]", anchorsJson = "[]")
                imports.insertDraft(draft)
                return job to draft
            }

            val (jobA, draftA) = projectJob(a, null)
            assertTrue(review.duplicates(jobA.id, title).isEmpty())
            review.edit(jobA.id, draftA.id, "不存在的知识分类", title, null)
            assertNull(imports.draft(draftA.id)!!.categorySuggestion)
            val currentA = imports.job(jobA.id)!!
            assertTrue(runCatching { review.confirm(jobA.id, currentA.reviewRevision, mapOf(draftA.id to DuplicateDecision(DuplicateAction.UPDATE, general.id)), true) }.isFailure)
            assertEquals(1, review.confirm(jobA.id, currentA.reviewRevision, emptyMap(), true).added)
            val questionA = dao.questions(BankKind.PROJECT.name, a).single()

            val (jobB, _) = projectJob(b, "项目 B 答案")
            assertEquals(1, review.confirm(jobB.id, jobB.reviewRevision, emptyMap(), true).added)
            val questionB = dao.questions(BankKind.PROJECT.name, b).single()
            assertNotEquals(questionA.id, questionB.id)
            assertEquals(general, dao.question(general.id))

            val (repeatA, _) = projectJob(a, "项目 A 答案")
            assertEquals(1, review.confirm(repeatA.id, repeatA.reviewRevision, emptyMap(), true).deduplicated)
            assertEquals(questionA.id, dao.questions(BankKind.PROJECT.name, a).single().id)
            assertEquals("项目 A 答案", dao.question(questionA.id)!!.answer)
            assertEquals(3, dao.questions().size)
            assertTrue(dao.categories(BankKind.GENERAL_CATEGORY.name).none { it.name == "不存在的知识分类" })
            assertEquals(SaveQuestionResult.DEDUPLICATED, library.saveQuestion(null, a, title, "不会覆盖", false, false, BankKind.PROJECT))
            assertEquals("项目 A 答案", dao.question(questionA.id)!!.answer)
            assertEquals(listOf(general.id), library.questions(null, null, "", kind = BankKind.GENERAL_CATEGORY).first().map { it.id })
            assertEquals(listOf(questionA.id), library.questions(a, null, "", kind = BankKind.PROJECT).first().map { it.id })

            study.start(a, StudyMode.ORDERED, BankKind.PROJECT)
            val roundA = study.round.first()!!
            assertEquals(listOf(questionA.id), roundA.originalIds)
            study.apply(roundA.id, StudyAction.Master(questionA.id, 99L))
            assertEquals(QuestionStatus.MASTERED.name, dao.question(questionA.id)!!.status)
            assertEquals(QuestionStatus.NOT_STARTED.name, dao.question(questionB.id)!!.status)
            study.start(b, StudyMode.ORDERED, BankKind.PROJECT)
            val roundB = study.round.first()!!
            library.saveProject("CodeMate v2", b); study.reconcile()
            assertEquals(roundB.originalIds, study.round.first()!!.originalIds)
            assertEquals(questionB.id, study.round.first()!!.currentId)

            val (activeB, _) = projectJob(b, "未确认")
            assertTrue(runCatching { library.deleteProject(b, true) }.isFailure)
            imports.updateJob(activeB.copy(state = "CANCELLED"))
            library.deleteProject(b, true); study.reconcile()
            assertNull(dao.category(b)); assertNull(dao.question(questionB.id))
            assertEquals(RoundState.COMPLETED, study.round.first()!!.state)
            assertNotNull(dao.question(general.id)); assertNotNull(dao.question(questionA.id))
        } finally { db.close() }
    }

    @Test fun v2BackupRestoresBothKindsAndLearningState() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(instrumentation.targetContext, AppDatabase::class.java).build()
        val storage = TestStorageContext(instrumentation.targetContext)
        try {
            val library = LibraryRepository(db); library.initialize()
            val project = library.saveProject("项目备份")
            val question = Question(categoryId = project, title = "项目题", answer = "答案", status = QuestionStatus.MASTERED.name,
                isFavorite = true, isFuzzy = true, firstSeenAt = 10, masteredAt = 20, lastSeenAt = 20)
            db.library().insertQuestion(question)
            library.saveQuestion(null, OTHER_ID, "通用题", "答案", false, false)
            val backup = BackupService(storage, db, SettingsRepository(instrumentation.targetContext))
            backup.automatic(true)
            val before = backup.history().first()
            val preview = backup.previewLocal(before)
            assertEquals(2, preview.formatVersion); assertEquals(1, preview.projects); assertEquals(1, preview.projectQuestions)
            library.deleteProject(project, true)
            backup.restore(preview, false)
            assertEquals(BankKind.PROJECT.name, db.library().category(project)!!.kind)
            assertEquals(question, db.library().question(question.id))
            assertEquals(1, db.library().questions(BankKind.GENERAL_CATEGORY.name).size)
        } finally { storage.close(); db.close() }
    }
}
