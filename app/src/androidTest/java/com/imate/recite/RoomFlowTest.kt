package com.imate.recite

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.imate.recite.core.data.local.*
import com.imate.recite.core.data.repository.LibraryRepository
import com.imate.recite.core.domain.*
import com.imate.recite.feature.review.ReviewRepository
import com.imate.recite.feature.review.ResolvedSource
import com.imate.recite.feature.study.StudyRepository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomFlowTest {
    @Test fun persistedStudyAndCategoryTransfer() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java).build()
        try {
            val library = LibraryRepository(db); val study = StudyRepository(db)
            library.initialize(); val java = db.library().categories().first { it.name == "Java" }
            library.saveQuestion(null, java.id, "A %_", "答案", false, false)
            library.saveQuestion(null, java.id, "B", null, false, false)
            assertEquals(1, library.questions(java.id, null, "%_").first().size)
            study.start(java.id, StudyMode.ORDERED)
            val round = study.round.first()!!; val current = round.currentId!!
            assertEquals(QuestionStatus.LEARNING.name, db.library().question(current)!!.status)
            study.apply(round.id, StudyAction.Master(current, 55L)); study.apply(round.id, StudyAction.Master(current, 56L))
            assertEquals(QuestionStatus.MASTERED.name, db.library().question(current)!!.status)
            study.apply(round.id, StudyAction.Undo(current, 55L)); assertEquals(QuestionStatus.LEARNING.name, db.library().question(current)!!.status)
            library.mergeCategory(java.id, OTHER_ID); assertEquals(2, db.library().questions().count { it.categoryId == OTHER_ID })
        } finally { db.close() }
    }

    @Test fun importKeepsOneExactQuestionAndPreservesLearningProgress() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java).build()
        try {
            val library = LibraryRepository(db); library.initialize()
            val dao = db.library(); val imports = db.imports(); val review = ReviewRepository(db)
            val existing = Question(categoryId = OTHER_ID, title = "什么是 JVM？", answer = "原答案", status = QuestionStatus.MASTERED.name,
                isFavorite = true, isFuzzy = true, firstSeenAt = 10, masteredAt = 20, lastSeenAt = 20)
            dao.insertQuestion(existing)
            val doc = DocumentSource(originalName = "test.pdf", fileHash = "a".repeat(64), mimeType = "application/pdf", byteSize = 1, privateFilePath = null)
            imports.insertDocument(doc)
            val job = ImportJob(documentId = doc.id, state = "REVIEW")
            imports.insertJob(job)
            fun draft(title: String, answer: String?, index: Int, category: String = "其他"): ParseDraft {
                val evidence = ResolvedSource("P$index-S1", "P$index-S1", "第 $index 页", title, true)
                return ParseDraft(jobId = job.id, chunkId = null, categorySuggestion = category, title = title,
                    answer = answer, confidence = 0.9, warningsJson = "[]",
                    anchorsJson = Json.encodeToString(ListSerializer(ResolvedSource.serializer()), listOf(evidence)))
            }
            val first = draft("1. 什么是 JVM?", "新答案", 1, "重复分类")
            val second = draft("3. 什么是 TCP？", null, 2)
            val third = draft("什么是 TCP?", "传输控制协议", 3)
            val similar1 = draft("Java 17 中 HashMap 如何扩容以及为什么", "答案 17", 4)
            val similar2 = draft("Java 21 中 HashMap 如何扩容以及为什么", "答案 21", 5)
            listOf(first, second, third, similar1, similar2).forEach { imports.insertDraft(it) }

            val summary = review.confirm(job.id, job.reviewRevision, emptyMap(), true)
            assertEquals(3, summary.added)
            assertEquals(2, summary.deduplicated)
            assertEquals(existing, dao.question(existing.id))
            assertEquals(1, dao.sources(existing.id).size)
            val tcp = dao.exactDuplicates(titleHash("什么是 TCP？")).single()
            assertEquals("传输控制协议", tcp.answer)
            assertEquals(2, dao.sources(tcp.id).size)
            assertEquals(4, dao.questions().size)
            assertFalse(dao.categories().any { it.name == "重复分类" })
            assertEquals(0, review.confirm(job.id, job.reviewRevision, emptyMap(), true).added)
            assertEquals(4, dao.questions().size)
        } finally { db.close() }
    }
}
