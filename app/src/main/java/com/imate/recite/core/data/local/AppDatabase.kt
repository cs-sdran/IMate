package com.imate.recite.core.data.local

import androidx.room.*
import com.imate.recite.core.domain.BankKind
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM Category WHERE kind=:kind ORDER BY sortOrder,name") fun observeCategories(kind: String = BankKind.GENERAL_CATEGORY.name): Flow<List<Category>>
    @Query("SELECT * FROM Category WHERE (:kind IS NULL OR kind=:kind) ORDER BY sortOrder,name") suspend fun categories(kind: String? = null): List<Category>
    @Query("SELECT * FROM Category WHERE id = :id") suspend fun category(id: String): Category?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertCategory(category: Category)
    @Update suspend fun updateCategory(category: Category)
    @Query("DELETE FROM Category WHERE id = :id") suspend fun deleteCategory(id: String)
    @Query("SELECT c.id, c.name, c.sortOrder, COUNT(q.id) AS total, COUNT(CASE WHEN q.status='NOT_STARTED' THEN 1 END) AS notStarted, COUNT(CASE WHEN q.status='LEARNING' THEN 1 END) AS learning, COUNT(CASE WHEN q.status='MASTERED' THEN 1 END) AS mastered FROM Category c LEFT JOIN Question q ON c.id=q.categoryId WHERE c.kind=:kind GROUP BY c.id ORDER BY c.sortOrder,c.name")
    fun observeStats(kind: String = BankKind.GENERAL_CATEGORY.name): Flow<List<CategoryStats>>
    @Query("SELECT q.* FROM Question q JOIN Category c ON c.id=q.categoryId WHERE c.kind=:kind AND (:kind!='PROJECT' OR :category IS NOT NULL) AND (:category IS NULL OR q.categoryId=:category) AND (:status IS NULL OR q.status=:status) AND (q.title LIKE :keyword ESCAPE '\\' OR q.answer LIKE :keyword ESCAPE '\\') ORDER BY q.createdAt DESC,q.id LIMIT :limit OFFSET :offset")
    fun observeQuestions(category: String?, status: String?, keyword: String, limit: Int, offset: Int, kind: String = BankKind.GENERAL_CATEGORY.name): Flow<List<Question>>
    @Query("SELECT * FROM Question WHERE id=:id") suspend fun question(id: String): Question?
    @Query("SELECT * FROM Question WHERE id=:id") fun observeQuestion(id: String): Flow<Question?>
    @Query("SELECT q.* FROM Question q JOIN Category c ON c.id=q.categoryId WHERE (:kind IS NULL OR c.kind=:kind) AND (:kind IS NULL OR :kind!='PROJECT' OR :bankId IS NOT NULL) AND (:bankId IS NULL OR q.categoryId=:bankId) ORDER BY q.createdAt,q.id") suspend fun questions(kind: String? = null, bankId: String? = null): List<Question>
    @Query("SELECT q.* FROM Question q JOIN Category c ON c.id=q.categoryId WHERE q.status!='MASTERED' AND c.kind=:kind AND (:kind!='PROJECT' OR :category IS NOT NULL) AND (:category IS NULL OR q.categoryId=:category) ORDER BY c.sortOrder,q.createdAt,q.id") suspend fun eligible(category: String?, kind: String = BankKind.GENERAL_CATEGORY.name): List<Question>
    @Query("SELECT * FROM Question WHERE normalizedTitleHash=:hash") suspend fun exactDuplicates(hash: String): List<Question>
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertQuestion(question: Question)
    @Update suspend fun updateQuestion(question: Question)
    @Query("UPDATE Question SET categoryId=:target,updatedAt=:time WHERE categoryId=:source") suspend fun moveCategory(source: String, target: String, time: Long)
    @Query("DELETE FROM Question WHERE id=:id") suspend fun deleteQuestion(id: String)
    @Query("DELETE FROM Question WHERE categoryId=:id") suspend fun deleteQuestionsInBank(id: String)
    @Query("SELECT * FROM QuestionSource WHERE questionId=:id") suspend fun sources(id: String): List<QuestionSource>
    @Query("SELECT * FROM QuestionSource") suspend fun allSources(): List<QuestionSource>
    @Insert suspend fun insertSource(source: QuestionSource)
    @Query("DELETE FROM Question") suspend fun clearQuestions()
    @Query("DELETE FROM Category") suspend fun clearCategories()
    @Query("SELECT * FROM StudySession WHERE singleton=1") suspend fun session(): StudySession?
    @Query("SELECT * FROM StudySession WHERE singleton=1") fun observeSession(): Flow<StudySession?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSession(session: StudySession)
    @Query("DELETE FROM StudySession") suspend fun clearSession()
}

@Dao
interface ImportDao {
    @Insert suspend fun insertDocument(document: DocumentSource)
    @Query("SELECT * FROM DocumentSource WHERE id=:id") suspend fun document(id: String): DocumentSource?
    @Update suspend fun updateDocument(document: DocumentSource)
    @Query("SELECT * FROM DocumentSource") suspend fun documents(): List<DocumentSource>
    @Query("SELECT * FROM DocumentSource") fun observeDocuments(): Flow<List<DocumentSource>>
    @Query("DELETE FROM DocumentSource") suspend fun clearDocuments()
    @Insert suspend fun insertJob(job: ImportJob)
    @Update suspend fun updateJob(job: ImportJob)
    @Query("SELECT * FROM ImportJob WHERE id=:id") suspend fun job(id: String): ImportJob?
    @Query("SELECT * FROM ImportJob ORDER BY createdAt DESC") fun observeJobs(): Flow<List<ImportJob>>
    @Query("SELECT * FROM ImportJob WHERE state NOT IN ('CONFIRMED','CANCELLED') ORDER BY createdAt DESC") suspend fun activeJobs(): List<ImportJob>
    @Query("DELETE FROM ImportJob") suspend fun clearJobs()
    @Insert suspend fun insertChunk(chunk: ImportChunk)
    @Update suspend fun updateChunk(chunk: ImportChunk)
    @Query("SELECT * FROM ImportChunk WHERE jobId=:id ORDER BY ordinal") suspend fun chunks(id: String): List<ImportChunk>
    @Query("SELECT * FROM ImportChunk WHERE jobId=:id ORDER BY ordinal") fun observeChunks(id: String): Flow<List<ImportChunk>>
    @Query("DELETE FROM ImportChunk WHERE jobId=:id") suspend fun clearChunks(id: String)
    @Query("SELECT * FROM ParseCache WHERE cacheKey=:key") suspend fun cache(key: String): ParseCache?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCache(cache: ParseCache)
    @Query("DELETE FROM ParseCache") suspend fun clearCache()
    @Insert suspend fun insertDraft(draft: ParseDraft)
    @Update suspend fun updateDraft(draft: ParseDraft)
    @Query("SELECT * FROM ParseDraft WHERE jobId=:id") suspend fun drafts(id: String): List<ParseDraft>
    @Query("SELECT * FROM ParseDraft WHERE jobId=:id AND lifecycle='ACTIVE'") fun observeDrafts(id: String): Flow<List<ParseDraft>>
    @Query("SELECT * FROM ParseDraft WHERE id=:id") suspend fun draft(id: String): ParseDraft?
    @Insert suspend fun insertUsage(usage: ApiUsage)
    @Update suspend fun updateUsage(usage: ApiUsage)
    @Query("SELECT * FROM ApiUsage WHERE jobId=:id") suspend fun usage(id: String): List<ApiUsage>
    @Query("SELECT * FROM ApiUsage ORDER BY createdAt DESC") fun observeUsage(): Flow<List<ApiUsage>>
    @Query("UPDATE ApiUsage SET outcome='UNKNOWN' WHERE outcome='PENDING'") suspend fun interruptUsage()
}

@Database(entities = [Category::class, Question::class, QuestionSource::class, DocumentSource::class,
    StudySession::class, ImportJob::class, ImportChunk::class, ParseCache::class, ParseDraft::class, ApiUsage::class],
    version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
    abstract fun imports(): ImportDao
}
