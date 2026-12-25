package com.imate.recite.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.imate.recite.core.data.local.*
import com.imate.recite.core.domain.*
import com.imate.recite.core.data.repository.SaveQuestionResult
import com.imate.recite.core.data.remote.ApiException
import com.imate.recite.feature.review.DuplicateDecision
import com.imate.recite.feature.review.DuplicateReview
import com.imate.recite.feature.settings.RestorePreview
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File

data class QuestionFilter(val category: String? = null, val status: QuestionStatus? = null, val keyword: String = "", val limit: Int = 100,
    val kind: BankKind = BankKind.GENERAL_CATEGORY)

sealed interface ConnectionTest {
    data object Idle : ConnectionTest
    data object Running : ConnectionTest
    data object Passed : ConnectionTest
    data class Failed(val description: String) : ConnectionTest
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MainViewModel(app: Application, private val savedState: SavedStateHandle) : AndroidViewModel(app) {
    private val services = (app as IMateApplication).container
    private val sharing = SharingStarted.WhileSubscribed(5000)
    private val library = services.library
    val categories = library.categories.stateIn(viewModelScope, sharing, emptyList())
    val stats = library.stats.stateIn(viewModelScope, sharing, emptyList())
    val projects = library.projects.stateIn(viewModelScope, sharing, emptyList())
    val projectStats = library.projectStats.stateIn(viewModelScope, sharing, emptyList())
    val preferences = services.settings.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, Preferences())
    val filter = MutableStateFlow(QuestionFilter(savedState["filterBank"], savedState.get<String>("filterStatus")?.let(QuestionStatus::valueOf),
        savedState.get<String>("filterKeyword") ?: "", savedState.get<Int>("filterLimit") ?: 100,
        savedState.get<String>("filterKind")?.let(BankKind::valueOf) ?: BankKind.GENERAL_CATEGORY))
    val questions = filter.flatMapLatest { value -> flow {
        emit(emptyList()); delay(150)
        emitAll(library.questions(value.category, value.status, value.keyword, value.limit, value.kind))
    } }
        .stateIn(viewModelScope, sharing, emptyList())
    val selectedQuestion = MutableStateFlow<String?>(savedState["questionId"])
    val question = selectedQuestion.flatMapLatest { if (it == null) flowOf(null) else library.question(it) }.stateIn(viewModelScope, sharing, null)
    val questionSources = MutableStateFlow<List<QuestionSource>>(emptyList())
    val round = services.study.round.stateIn(viewModelScope, sharing, null)
    val current = round.flatMapLatest { session -> session?.currentId?.let(library::question) ?: flowOf(null) }.stateIn(viewModelScope, sharing, null)
    val jobs = services.importer.jobs.stateIn(viewModelScope, sharing, emptyList())
    val documents = services.importer.documents.stateIn(viewModelScope, sharing, emptyList())
    val selectedJob = MutableStateFlow<String?>(savedState["jobId"])
    val chunks = selectedJob.flatMapLatest { if (it == null) flowOf(emptyList()) else services.importer.chunks(it) }.stateIn(viewModelScope, sharing, emptyList())
    val drafts = selectedJob.flatMapLatest { if (it == null) flowOf(emptyList()) else services.review.drafts(it) }.stateIn(viewModelScope, sharing, emptyList())
    val duplicateReview = drafts.mapLatest { services.review.duplicateReview(it) }.stateIn(viewModelScope, sharing, DuplicateReview())
    val usage = services.importer.usage.stateIn(viewModelScope, sharing, emptyList())
    val keyPresent = MutableStateFlow(services.secrets.configured())
    private val connectionTest = MutableStateFlow<ConnectionTest>(ConnectionTest.Idle)
    val apiConnectionTest = connectionTest.asStateFlow()
    val message = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    val importing = MutableStateFlow(false)
    val quote = MutableStateFlow<Double?>(null)
    val backupFiles = MutableStateFlow<List<File>>(emptyList())
    val restorePreview = MutableStateFlow<RestorePreview?>(null)
    val duplicateCandidates = MutableStateFlow<List<Question>>(emptyList())
    var importTask: Job? = null
    private var duplicateSearch: Job? = null

    init {
        viewModelScope.launch { filter.collect { value ->
            savedState["filterBank"] = value.category; savedState["filterStatus"] = value.status?.name
            savedState["filterKeyword"] = value.keyword; savedState["filterLimit"] = value.limit; savedState["filterKind"] = value.kind.name
        } }
        execute { library.initialize(); services.importer.recover(); services.study.reconcile(); services.backups.automatic(); refreshBackups()
            selectedQuestion.value?.let { questionSources.value = library.sources(it) }
            selectedJob.value?.let { selectJob(it) }
        }
    }

    private fun execute(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message.value = e.message?.take(200) ?: "操作失败，请重试" }
            finally { busy.value = false }
        }
    }
    fun saveCategory(name: String, id: String? = null, done: () -> Unit = {}) = execute { library.saveCategory(name, id); done() }
    fun mergeCategory(source: String, target: String, done: () -> Unit = {}) = execute { library.mergeCategory(source, target); services.study.reconcile(); done() }
    fun saveProject(name: String, id: String? = null, done: (String) -> Unit = {}) = execute { done(library.saveProject(name, id)) }
    fun deleteProject(id: String, done: () -> Unit = {}) = execute { library.deleteProject(id, true); services.study.reconcile(); done() }
    fun selectQuestion(id: String?) {
        selectedQuestion.value = id; savedState["questionId"] = id; questionSources.value = emptyList()
        if (id != null) viewModelScope.launch { val sources = library.sources(id); if (selectedQuestion.value == id) questionSources.value = sources }
    }
    fun saveQuestion(id: String?, category: String, title: String, answer: String?, favorite: Boolean, fuzzy: Boolean, done: () -> Unit) = execute {
        val scope = filter.value
        val target = if (scope.kind == BankKind.PROJECT) requireNotNull(scope.category) else category
        val result = library.saveQuestion(id, target, title, answer, favorite, fuzzy, scope.kind)
        if (result == SaveQuestionResult.DEDUPLICATED) message.value = "重复题已保留一条"
        services.study.reconcile(); done()
    }
    fun bulk(ids: Set<String>, category: String? = null, reset: Boolean = false, delete: Boolean = false, done: () -> Unit = {}) = execute {
        val scope = filter.value
        library.bulk(ids, category, reset, delete, scope.kind, scope.category); services.study.reconcile(); done()
    }
    fun start(category: String?, mode: StudyMode, kind: BankKind = BankKind.GENERAL_CATEGORY, done: () -> Unit) = execute { services.study.start(category, mode, kind); done() }
    fun resumeStudy(done: () -> Unit) = execute { services.study.reconcile(markPresented = true); done() }
    fun studyAction(id: String, action: StudyAction) = execute { services.study.apply(id, action) }
    fun savePreferences(value: Preferences) = execute {
        val modelChanged = value.model.trim() != preferences.value.model
        services.settings.save(value)
        if (modelChanged) connectionTest.value = ConnectionTest.Idle
        message.value = "设置已保存"
    }
    fun saveSecret(value: String) = execute {
        withContext(Dispatchers.IO) { services.secrets.save(value) }
        keyPresent.value = true
        connectionTest.value = ConnectionTest.Idle
        message.value = "Key 已加密保存"
    }
    fun clearSecret() = execute {
        withContext(Dispatchers.IO) { services.secrets.clear() }
        keyPresent.value = false
        connectionTest.value = ConnectionTest.Idle
    }
    fun testSecret() = execute {
        connectionTest.value = ConnectionTest.Running
        try {
            services.importer.testConnection()
            connectionTest.value = ConnectionTest.Passed
        } catch (e: CancellationException) {
            connectionTest.value = ConnectionTest.Idle
            throw e
        } catch (e: Exception) {
            connectionTest.value = ConnectionTest.Failed(
                (e as? ApiException)?.message ?: "请检查网络和已保存的 API 设置后重试。"
            )
        }
    }

    fun selectJob(id: String?) {
        selectedJob.value = id; savedState["jobId"] = id; quote.value = null; duplicateCandidates.value = emptyList()
        if (id != null) viewModelScope.launch { runCatching { services.importer.quote(id) }.onSuccess { if (selectedJob.value == id) quote.value = it } }
    }
    private fun importOperation(block: suspend () -> Unit) {
        if (importTask?.isActive == true || busy.value) return
        importing.value = true
        importTask = viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message.value = e.message?.take(200) ?: "导入失败" }
            finally { importing.value = false; selectJob(selectedJob.value) }
        }
    }
    fun stage(uri: Uri, mode: ImportMode = ImportMode.GENERAL, targetBankId: String? = null) = importOperation {
        val previousJobId = services.importer.jobs.first().firstOrNull()?.id
        try {
            selectJob(services.importer.stage(uri, mode, targetBankId))
            message.value = "本地提取完成，请检查导入结果"
        } catch (e: Exception) {
            withContext(NonCancellable) {
                services.importer.jobs.first().firstOrNull()?.id?.takeIf { it != previousJobId }?.let(::selectJob)
            }
            throw e
        }
    }
    fun repairLocal(id: String) = importOperation { val count = services.importer.repairLocal(id); message.value = "本地重新整理 $count 道编号问答，未新增 API 调用" }
    fun parse(id: String, only: String? = null) = importOperation { services.importer.run(id, only) }
    fun pause() { importTask?.cancel() }
    fun cancel(id: String) = execute { importTask?.cancelAndJoin(); services.importer.cancel(id); message.value = "导入已取消" }
    fun splitChunk(id: String, chunk: String) = execute { services.importer.splitChunk(id, chunk); selectJob(id) }
    fun removeDocument(id: String) = execute { services.importer.removeDocument(id); message.value = "已删除暂存文件，正式题库来源摘录仍可查看" }
    fun clearCache() = execute { services.importer.clearCache(); message.value = "已清理独立解析缓存" }
    fun decideDuplicate(jobId: String, draftId: String, decision: DuplicateDecision) = execute { services.review.decide(jobId, draftId, decision); message.value = "重复处理决定已保存" }
    fun acceptReplacement(jobId: String, draftId: String, done: () -> Unit) = execute { services.review.acceptReplacement(jobId, draftId); done() }
    fun findDuplicates(jobId: String, title: String) {
        duplicateSearch?.cancel(); duplicateCandidates.value = emptyList()
        duplicateSearch = viewModelScope.launch { try { duplicateCandidates.value = services.review.duplicates(jobId, title) } catch (e: CancellationException) { throw e } catch (_: Exception) { duplicateCandidates.value = emptyList() } }
    }
    fun editDraft(job: String, id: String?, category: String?, title: String, answer: String?, done: () -> Unit) = execute {
        services.review.edit(job, id, category, title, answer); done()
    }
    fun deleteDraft(job: String, id: String) = execute { services.review.delete(job, id) }
    fun mergeDrafts(job: String, ids: Set<String>, title: String, answer: String?, done: () -> Unit) = execute { services.review.merge(job, ids, title, answer); done() }
    fun splitDraft(job: String, id: String, firstTitle: String, firstAnswer: String?, secondTitle: String, secondAnswer: String?, done: () -> Unit) = execute {
        services.review.split(job, id, firstTitle, firstAnswer, secondTitle, secondAnswer); done()
    }
    fun confirm(job: ImportJob, decisions: Map<String, DuplicateDecision>, done: () -> Unit) = execute {
        val result = services.review.confirm(job.id, job.reviewRevision, decisions, true)
        try { services.backups.automatic(true); refreshBackups(); message.value = "新增 ${result.added}，自动去重 ${result.deduplicated}，更新 ${result.updated}，跳过 ${result.skipped}，备份成功" }
        catch (e: Exception) { message.value = "已入库，但自动备份失败，请手动导出" }
        done()
    }
    fun refreshBackups() { backupFiles.value = services.backups.history() }
    fun createBackup() = execute { services.backups.automatic(true); refreshBackups(); message.value = "已创建本地备份" }
    fun export(uri: Uri) = execute { val count = services.backups.export(uri); refreshBackups(); message.value = "已导出 $count 字节" }
    fun preview(uri: Uri) = execute { restorePreview.value = services.backups.preview(uri) }
    fun previewLocal(file: File) = execute { restorePreview.value = services.backups.previewLocal(file) }
    fun discardPreview() { restorePreview.value?.stagedFile?.delete(); restorePreview.value = null }
    fun restore(display: Boolean) = execute {
        require(!importing.value) { "请先暂停导入" }
        services.backups.restore(requireNotNull(restorePreview.value), display); restorePreview.value = null
        refreshBackups(); selectJob(null); message.value = "题库已恢复"
    }
}
