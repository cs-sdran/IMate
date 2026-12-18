package com.imate.recite

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.imate.recite.core.data.local.AppDatabase
import com.imate.recite.core.data.repository.LibraryRepository
import com.imate.recite.core.domain.*
import com.imate.recite.feature.study.StudyRepository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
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
}
