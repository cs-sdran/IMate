package com.imate.recite

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.imate.recite.core.data.local.*
import com.imate.recite.core.data.repository.LibraryRepository
import com.imate.recite.core.domain.*
import com.imate.recite.feature.study.StudyRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProjectMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    @get:Rule val helper = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Test fun migratesExistingDataAndSessionWithoutChangingIdentity() = runBlocking {
        val name = "imate-v1-migration-test.db"
        val context = instrumentation.targetContext
        val secondQuestion = newId(); val masteredQuestion = newId(); val doc = newId(); val job = newId(); val draft = newId(); val source = newId()
        val session = """{"id":"legacy","categoryId":"$OTHER_ID","mode":"ORDERED","originalIds":["$masteredQuestion","$secondQuestion"],"activeIds":["$secondQuestion"],"cursor":0,"visitedIds":["$masteredQuestion","$secondQuestion"],"masteredIds":["$masteredQuestion"],"undo":{"questionId":"$masteredQuestion","masteredAt":20}}"""
        helper.createDatabase(name, 1).use { old ->
            old.execSQL("INSERT INTO Category VALUES(?,?,?,?,?,?)", arrayOf(OTHER_ID,"其他","其他",0,1L,1L))
            old.execSQL("INSERT INTO Question(id,categoryId,title,answer,status,isFavorite,isFuzzy,normalizedTitleHash,createdAt,updatedAt,firstSeenAt,masteredAt,lastSeenAt) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)", arrayOf(masteredQuestion,OTHER_ID,"旧题","原答案","MASTERED",1,1,titleHash("旧题"),1L,2L,3L,20L,20L))
            old.execSQL("INSERT INTO Question(id,categoryId,title,answer,status,isFavorite,isFuzzy,normalizedTitleHash,createdAt,updatedAt,firstSeenAt,masteredAt,lastSeenAt) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)", arrayOf(secondQuestion,OTHER_ID,"待背题","待背答案","LEARNING",0,0,titleHash("待背题"),1L,2L,3L,null,4L))
            old.execSQL("INSERT INTO DocumentSource VALUES(?,?,?,?,?,?,?,?)", arrayOf(doc,"旧资料.pdf","a".repeat(64),"application/pdf",1L,null,1L,null))
            old.execSQL("INSERT INTO QuestionSource VALUES(?,?,?,?,?,?,?,?,?)", arrayOf(source,masteredQuestion,doc,"旧资料.pdf","a".repeat(64),"第1页","旧题",1,1L))
            old.execSQL("INSERT INTO ImportJob VALUES(?,?,?,?,?,?,?,?,?,?,?)", arrayOf(job,doc,"","REVIEW",0,null,"",0L,1L,1L,null))
            old.execSQL("INSERT INTO ParseDraft VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", arrayOf(draft,job,null,"其他","旧草稿",null,null,"[]","[]","ACTIVE",0,0L,null,null,null))
            old.execSQL("INSERT INTO StudySession VALUES(1,?)", arrayOf(session))
        }
        helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2).close()
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(MIGRATION_1_2).build()
        try {
            val library = db.library()
            val question = library.question(masteredQuestion)!!
            assertEquals("原答案", question.answer); assertEquals("MASTERED", question.status); assertTrue(question.isFavorite && question.isFuzzy)
            assertEquals(source, library.sources(masteredQuestion).single().id)
            assertEquals(BankKind.GENERAL_CATEGORY.name, library.category(OTHER_ID)!!.kind)
            assertEquals(ImportMode.GENERAL.name, db.imports().job(job)!!.importMode); assertNull(db.imports().job(job)!!.targetBankId)
            assertEquals("其他", db.imports().draft(draft)!!.categorySuggestion)
            assertEquals(session, library.session()!!.stateJson)
            val repository = StudyRepository(db); repository.reconcile()
            val round = repository.round.first()!!
            assertEquals(StudyScopeType.GENERAL_CATEGORY, round.scopeType); assertEquals(secondQuestion, round.currentId)
            assertEquals(listOf(masteredQuestion, secondQuestion), round.originalIds)
            assertEquals(masteredQuestion, round.undo?.questionId)
            val project = LibraryRepository(db).saveProject("其他")
            assertNotEquals(OTHER_ID, project); assertEquals(BankKind.PROJECT.name, library.category(project)!!.kind)
        } finally { db.close(); context.deleteDatabase(name) }
    }
}
