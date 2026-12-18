package com.imate.recite.feature.importer

import android.net.Uri
import androidx.room.withTransaction
import com.imate.recite.core.data.local.*
import com.imate.recite.core.data.remote.*
import com.imate.recite.core.domain.*
import com.imate.recite.feature.review.*
import com.imate.recite.feature.settings.SettingsRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

class ImportCoordinator(private val db: AppDatabase, private val pipeline: DocumentPipeline,
    private val client: DeepSeekClient, private val settings: SettingsRepository) {
    private val dao = db.imports()
    private val lock = Mutex()
    val jobs = dao.observeJobs()
    val documents = dao.observeDocuments()
    val usage = dao.observeUsage()
    fun chunks(id: String) = dao.observeChunks(id)
    fun drafts(id: String) = dao.observeDrafts(id)

    suspend fun recover() = db.withTransaction {
        dao.interruptUsage()
        dao.activeJobs().filter { it.state in listOf("RUNNING", "PREPARING") }.forEach { job ->
            dao.chunks(job.id).filter { it.state == "RUNNING" }.forEach { dao.updateChunk(it.copy(state = "INTERRUPTED", lastError = "进程已终止，费用未知")) }
            dao.updateJob(job.copy(state = "INTERRUPTED", error = "请手动继续任务"))
        }
    }

    suspend fun stage(uri: Uri, mode: ImportMode = ImportMode.GENERAL, targetBankId: String? = null): String = withContext(Dispatchers.IO) { lock.withLock {
        check(dao.activeJobs().isEmpty()) { "请先完成或取消已有导入任务" }
        db.library().requireImportTarget(mode, targetBankId)
        val source = pipeline.stage(uri)
        val job = try {
            val prefs = settings.preferences.first()
            db.withTransaction {
                val target = db.library().requireImportTarget(mode, targetBankId)
                val candidates = if (mode == ImportMode.GENERAL) db.library().categories(BankKind.GENERAL_CATEGORY.name).map { it.name } else emptyList()
                val task = ImportJob(documentId = source.id, importMode = mode.name, targetBankId = target?.id,
                    targetBankNameSnapshot = target?.name, parseModel = prefs.model, categoryCandidatesJson = Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(String.serializer()), candidates),
                    configFingerprint = ImportParseProfile.fingerprint(mode, prefs.model, candidates))
                dao.insertDocument(source); dao.insertJob(task); task
            }
        } catch (e: Throwable) { File(pipeline.directory, source.privateFilePath!!).delete(); throw e }
        prepare(job)
        job.id
    } }

    private suspend fun prepare(job: ImportJob) {
        try {
            db.library().requireImportTarget(job)
            dao.updateJob(job.copy(state = "PREPARING", error = null))
            val source = requireNotNull(dao.document(job.documentId))
            val extracted = TextCleaner.clean(pipeline.extract(source))
            if (job.importMode == ImportMode.PROJECT.name) {
                NumberedQuestionParser.parse(extracted.lines)?.let { numbered ->
                    saveLocalQuestions(job, extracted, numbered); return
                }
            }
            val plans = ChunkPlanner.plan(extracted.lines)
            require(plans.isNotEmpty()) { "清理后无正文可解析" }
            val chunks = plans.mapIndexed { index, plan ->
                val file = File(pipeline.directory, "${job.id}-$index.json")
                file.writeText(Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(SourceLine.serializer()), plan.lines))
                ImportChunk(jobId = job.id, ordinal = index, primaryStart = plan.start, primaryEnd = plan.end,
                    overlapStart = plan.overlapStart, textRef = file.name)
            }
            db.withTransaction {
                dao.clearChunks(job.id)
                chunks.forEach { dao.insertChunk(it) }
                val fingerprint = job.parseModel?.let { model ->
                    ImportParseProfile.fingerprint(ImportMode.valueOf(job.importMode), model, job.categoryCandidatesJson?.let { Json.decodeFromString<List<String>>(it) } ?: emptyList())
                } ?: job.configFingerprint
                dao.updateJob(job.copy(state = "READY", configFingerprint = fingerprint, totalChunks = chunks.size, diagnostics = extracted.diagnostics.joinToString("\n"), error = null))
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { dao.updateJob(job.copy(state = "INTERRUPTED", error = "提取已暂停")) }; throw e
        } catch (e: Exception) { dao.updateJob(job.copy(state = "FAILED", error = e.message?.take(200) ?: "文档提取失败")); throw e }
    }

    /** Re-extract a numbered PDF locally, including a pending task previously parsed by the API. */
    suspend fun repairLocal(id: String): Int = withContext(Dispatchers.IO) { lock.withLock {
        val job = requireNotNull(dao.job(id))
        require(job.importMode == ImportMode.PROJECT.name && job.state !in setOf("RUNNING", "PREPARING", "CONFIRMED", "CANCELLED")) { "仅可重新整理未确认的项目导入任务" }
        db.library().requireImportTarget(job)
        val source = requireNotNull(dao.document(job.documentId))
        val extracted = TextCleaner.clean(pipeline.extract(source))
        val numbered = requireNotNull(NumberedQuestionParser.parse(extracted.lines)) { "原文结构无法可靠识别为连续编号问答，现有草稿已保留" }
        saveLocalQuestions(job, extracted, numbered)
        numbered.size
    } }

    private suspend fun saveLocalQuestions(job: ImportJob, extraction: Extraction, numbered: List<NumberedQuestion>) {
        val file = File(pipeline.directory, "${job.id}-structured-${newId()}.json")
        file.writeText(Json.encodeToString(ListSerializer(SourceLine.serializer()), extraction.lines))
        val chunk = ImportChunk(jobId = job.id, ordinal = 0, primaryStart = 0, primaryEnd = extraction.lines.size, overlapStart = 0,
            textRef = file.name, state = "SUCCESS")
        try {
            db.withTransaction {
                val current = requireNotNull(dao.job(job.id)); db.library().requireImportTarget(current)
                require(current.state !in setOf("CONFIRMED", "CANCELLED"))
                val previous = dao.drafts(job.id)
                val protected = previous.filter { it.edited || it.chunkId == null || it.lifecycle in setOf("DELETED", "MERGED") }
                val oldChunks = dao.chunks(job.id)
                dao.clearChunks(job.id)
                dao.insertChunk(chunk)
                previous.filter { it.lifecycle == "ACTIVE" && it !in protected }.forEach {
                    dao.updateDraft(it.copy(lifecycle = "SUPERSEDED"))
                }
                for (item in numbered) {
                    val first = item.lines.first(); val last = item.lines.last()
                    val evidence = ResolvedSource(first.anchor, last.anchor, "${first.location} — ${last.location}", item.lines.joinToString("\n") { it.raw }, true)
                    val anchors = Json.encodeToString(ListSerializer(ResolvedSource.serializer()), listOf(evidence))
                    val matching = protected.filter { old ->
                        NumberedQuestionParser.number(old.title) == item.number || DuplicateDetector.exactKey(old.title) == DuplicateDetector.exactKey(item.title) ||
                            Json.decodeFromString<List<ResolvedSource>>(old.anchorsJson).any { source ->
                                source.verified && source.startAnchor == first.anchor || NumberedQuestionParser.number(source.rawExcerpt.lineSequence().firstOrNull().orEmpty()) == item.number
                            }
                    }
                    if (matching.isEmpty()) dao.insertDraft(ParseDraft(jobId = job.id, chunkId = chunk.id, categorySuggestion = null,
                        title = item.title, answer = item.answer, confidence = null, warningsJson = "[\"LOCAL_STRUCTURED\"]", anchorsJson = anchors))
                    else matching.filter { it.lifecycle == "ACTIVE" }.forEach { old ->
                        val replacement = DraftReplacement(null, item.title, item.answer, null, "[\"LOCAL_STRUCTURED\"]", anchors)
                        dao.updateDraft(old.copy(replacementJson = Json.encodeToString(DraftReplacement.serializer(), replacement)))
                    }
                }
                dao.updateJob(current.copy(state = "REVIEW", totalChunks = 1, error = null, reviewRevision = current.reviewRevision + 1,
                    diagnostics = (extraction.diagnostics + "本地识别 ${numbered.size} 道完整编号问答，本次未调用 API；保留人工修改。${if (oldChunks.isNotEmpty()) "旧调用费用仍保留在用量记录中。" else ""}").joinToString("\n")))
            }
        } catch (e: Throwable) { file.delete(); throw e }
    }

    private fun lines(chunk: ImportChunk): List<SourceLine> = Json.decodeFromString(File(pipeline.directory, chunk.textRef).readText())
    private fun price(prefs: Preferences, input: Long, output: Long): Double = (input * prefs.priceInput + output * prefs.priceOutput) / 1_000_000
    suspend fun testConnection() = withContext(Dispatchers.IO) {
        val prefs = settings.preferences.first()
        client.requireKey()
        val attempt = ApiUsage(jobId = null, chunkId = null, model = prefs.model, estimatedCost = price(prefs, 1000, MAX_OUTPUT.toLong()),
            priceVersion = "配置/${prefs.priceInput}/${prefs.priceOutput}")
        dao.insertUsage(attempt)
        try {
            val result = client.parse(listOf(SourceLine("P1-S1", "示例", "什么是测试？这是一个虚构示例。")), listOf("其他"), prefs)
            finishUsage(attempt, result.usage, "SUCCESS", prefs)
        } catch (e: ApiException) { finishUsage(attempt, e.usage, if (e.usage != null) "FAILED" else "UNKNOWN", prefs); throw e }
        catch (e: CancellationException) { withContext(NonCancellable) { dao.updateUsage(attempt.copy(outcome = "UNKNOWN")) }; throw e }
    }
    suspend fun quote(id: String): Double = withContext(Dispatchers.IO) {
        val prefs = settings.preferences.first()
        dao.chunks(id).filter { it.state != "SUCCESS" }.sumOf { price(prefs, (lines(it).sumOf { item -> item.clean.length } + 1500).toLong(), MAX_OUTPUT.toLong()) }
    }

    suspend fun run(id: String, only: String? = null) = withContext(Dispatchers.IO) { lock.withLock {
        var job = requireNotNull(dao.job(id))
        require(job.state !in setOf("CONFIRMED", "CANCELLED")) { "任务已经结束" }
        if (dao.chunks(id).isEmpty()) { prepare(job); return@withLock }
        val mode = ImportMode.valueOf(job.importMode)
        db.library().requireImportTarget(job)
        val currentPrefs = settings.preferences.first()
        val prefs = currentPrefs.copy(model = job.parseModel ?: currentPrefs.model)
        val categories = if (mode == ImportMode.PROJECT) emptyList() else job.categoryCandidatesJson?.let { Json.decodeFromString<List<String>>(it) }
            ?: db.library().categories(BankKind.GENERAL_CATEGORY.name).map { it.name }
        val source = requireNotNull(dao.document(job.documentId))
        val newFingerprint = ImportParseProfile.fingerprint(mode, prefs.model, categories)
        val previousFingerprint = ImportParseProfile.fingerprint(mode, prefs.model, categories, previousPipeline = true)
        // Continue an existing saved plan with its original cache identity, and never re-run its successful blocks.
        val fingerprint = if (job.configFingerprint == previousFingerprint) previousFingerprint else newFingerprint
        // Legacy general tasks kept only a fingerprint. Verify the old configuration before resuming, and leave successful chunks intact.
        val legacyFingerprint = sha256("extract1-clean1-chunk1-$PROMPT_VERSION-schema1-${prefs.model}-none-0-$MAX_OUTPUT-${categories.joinToString()}".toByteArray())
        val legacy = job.parseModel == null && mode == ImportMode.GENERAL && job.configFingerprint == legacyFingerprint
        if (job.configFingerprint.isNotBlank() && job.configFingerprint != fingerprint && !legacy)
            error("原任务解析配置已变更，请恢复原配置或新建导入任务")
        job = job.copy(state = "RUNNING", configFingerprint = fingerprint, parseModel = prefs.model,
            categoryCandidatesJson = Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(String.serializer()), categories), error = null)
        dao.updateJob(job)
        try {
            for (chunk in dao.chunks(id).filter { it.state != "SUCCESS" && (only == null || it.id == only) }) {
                coroutineContext.ensureActive()
                val texts = lines(chunk)
                val key = ImportParseProfile.cacheKey(source.fileHash, fingerprint, texts)
                val cached = dao.cache(key)
                if (cached != null) {
                    saveResult(job.id, chunk.copy(cacheKey = key), networkJson.decodeFromString(cached.resultJson), texts)
                    continue
                }
                client.requireKey()
                var succeeded = false
                for (retry in 0..2) {
                    val reservation = price(prefs, (texts.sumOf { it.clean.length } + 1500).toLong(), MAX_OUTPUT.toLong())
                    if (dao.usage(id).sumOf { it.estimatedCost } + reservation > prefs.budget) {
                        dao.updateJob(requireNotNull(dao.job(id)).copy(state = "PAUSED_BUDGET", error = "预算不足，请在设置确认预算后继续")); return@withLock
                    }
                    val attempt = ApiUsage(jobId = id, chunkId = chunk.id, model = prefs.model, estimatedCost = reservation,
                        priceVersion = "配置/${prefs.priceInput}/${prefs.priceOutput}")
                    val running = requireNotNull(dao.chunks(id).find { it.id == chunk.id }).copy(state = "RUNNING", cacheKey = key,
                        attemptCount = chunk.attemptCount + retry + 1, lastError = null)
                    db.withTransaction { dao.insertUsage(attempt); dao.updateChunk(running) }
                    try {
                        val output = client.parse(texts, categories, prefs, mode)
                        db.withTransaction {
                            finishUsage(attempt, output.usage, "SUCCESS", prefs)
                            saveResult(id, running, output.result, texts)
                        }
                        succeeded = true; break
                    } catch (e: CancellationException) {
                        withContext(NonCancellable) { db.withTransaction { dao.updateUsage(attempt.copy(outcome = "UNKNOWN")); dao.updateChunk(running.copy(state = "INTERRUPTED", lastError = "请求已取消，费用未知")) } }
                        throw e
                    } catch (e: ApiException) {
                        db.withTransaction {
                            finishUsage(attempt, e.usage, if (e.usage != null) "FAILED" else "UNKNOWN", prefs)
                            dao.updateChunk(running.copy(state = "FAILED", lastError = e.message))
                        }
                        if (e.code in listOf(400, 401, 402, 403)) {
                            dao.updateJob(requireNotNull(dao.job(id)).copy(state = "PAUSED", error = e.message)); return@withLock
                        }
                        if (e.networkUnavailable) {
                            val current = requireNotNull(dao.job(id))
                            dao.updateJob(current.copy(state = "WAITING_NETWORK", error = e.message)); return@withLock
                        }
                        // No automatic retry for a timeout with unknown service-side outcome.
                        if (retry < 2 && e.code != null && (e.code == 429 || e.code >= 500) && (e.retryAfter ?: 0) <= 120) {
                            delay(maxOf((e.retryAfter ?: 0) * 1000, (1L shl retry) * 1000 + kotlin.random.Random.nextLong(500)))
                        } else break
                    } catch (e: Exception) {
                        db.withTransaction { dao.updateUsage(attempt.copy(outcome = "UNKNOWN")); dao.updateChunk(running.copy(state = "FAILED", lastError = "无法完成请求")) }
                        dao.updateJob(requireNotNull(dao.job(id)).copy(state = "PAUSED", error = e.message?.take(200))); return@withLock
                    }
                }
                if (!succeeded && only != null) break
            }
            val current = requireNotNull(dao.job(id))
            val all = dao.chunks(id)
            dao.updateJob(current.copy(state = if (all.all { it.state == "SUCCESS" }) "REVIEW" else "PARTIAL", error = null))
        } catch (e: CancellationException) {
            withContext(NonCancellable) { dao.updateJob(requireNotNull(dao.job(id)).copy(state = "PAUSED", error = "已暂停，请手动继续")) }; throw e
        } catch (e: Exception) {
            dao.updateJob(requireNotNull(dao.job(id)).copy(state = "PAUSED", error = e.message?.take(200))); throw e
        }
    } }

    private suspend fun finishUsage(attempt: ApiUsage, usage: CompletionUsage?, outcome: String, prefs: Preferences) {
        dao.updateUsage(attempt.copy(outcome = outcome, inputTokens = usage?.prompt_tokens, outputTokens = usage?.completion_tokens,
            estimatedCost = if (usage != null) price(prefs, usage.prompt_tokens, usage.completion_tokens) else attempt.estimatedCost))
    }

    private suspend fun saveResult(jobId: String, chunk: ImportChunk, result: ParseResult, texts: List<SourceLine>) = db.withTransaction {
        val targetJob = requireNotNull(dao.job(jobId))
        db.library().requireImportTarget(targetJob)
        val project = targetJob.importMode == ImportMode.PROJECT.name
        val json = Json.encodeToString(ParseResult.serializer(), result)
        dao.insertCache(ParseCache(chunk.cacheKey, json))
        val existing = dao.drafts(jobId).toMutableList()
        for (item in result.items) {
            val sources = item.source.map { SourceResolver.resolve(it, texts) }
            // Response-level warnings describe a block, not every question within it.
            val warnings = item.warnings + listOfNotNull(
                "NO_ANSWER".takeIf { item.answer.isNullOrBlank() }, "LOW_CONFIDENCE".takeIf { item.confidence == null || item.confidence < 0.7 },
                "SOURCE_UNVERIFIED".takeIf { sources.isEmpty() || sources.any { !it.verified } }, "CROSS_CHUNK".takeIf { item.leftOpen || item.rightOpen })
            val category = if (project) null else requireNotNull(item.category) { "通用解析结果缺少分类" }
            val draft = ParseDraft(jobId = jobId, chunkId = chunk.id, categorySuggestion = category, title = item.title,
                answer = item.answer?.takeIf { it.isNotBlank() }, confidence = item.confidence,
                warningsJson = Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(String.serializer()), warnings.distinct()),
                anchorsJson = Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(ResolvedSource.serializer()), sources))
            val match = existing.firstOrNull { old ->
                val oldSources = networkJson.decodeFromString<List<ResolvedSource>>(old.anchorsJson)
                old.lifecycle != "SUPERSEDED" && (DraftQuality.sameQuestion(old, draft) || (old.edited && sources.any { s -> s.verified && oldSources.any { it.verified && it.startAnchor == s.startAnchor } }))
            }
            if (match == null) { dao.insertDraft(draft); existing += draft }
            else if (match.edited && match.lifecycle == "ACTIVE") {
                val replacement = DraftReplacement(draft.categorySuggestion, draft.title, draft.answer, draft.confidence, draft.warningsJson, draft.anchorsJson)
                dao.updateDraft(match.copy(replacementJson = Json.encodeToString(DraftReplacement.serializer(), replacement)))
            } else if (match.lifecycle == "ACTIVE" && !match.edited) {
                val oldSources = Json.decodeFromString<List<ResolvedSource>>(match.anchorsJson)
                val preferred = DraftQuality.prefer(match, draft)
                val combined = match.copy(title = if (match.title.length >= draft.title.length) match.title else draft.title,
                    categorySuggestion = preferred.categorySuggestion, answer = preferred.answer,
                    confidence = preferred.confidence, warningsJson = preferred.warningsJson,
                    anchorsJson = Json.encodeToString(ListSerializer(ResolvedSource.serializer()), (oldSources + sources).distinct()))
                dao.updateDraft(combined)
                existing[existing.indexOfFirst { it.id == match.id }] = combined
            }
        }
        dao.updateChunk(chunk.copy(state = "SUCCESS", resultJson = json, lastError = null))
        val job = requireNotNull(dao.job(jobId)); dao.updateJob(job.copy(reviewRevision = job.reviewRevision + 1))
    }

    suspend fun cancel(id: String) = lock.withLock {
        val job = requireNotNull(dao.job(id)); require(job.state != "CONFIRMED")
        dao.updateJob(job.copy(state = "CANCELLED"))
    }

    suspend fun removeDocument(id: String) = withContext(Dispatchers.IO) { lock.withLock {
        val job = requireNotNull(dao.job(id)); require(job.state in listOf("CONFIRMED", "CANCELLED")) { "请先确认或取消任务" }
        val source = requireNotNull(dao.document(job.documentId))
        source.privateFilePath?.let { File(pipeline.directory, it).delete() }
        dao.chunks(job.id).forEach { File(pipeline.directory, it.textRef).delete() }
        dao.updateDocument(source.copy(privateFilePath = null, removedAt = now()))
    } }

    suspend fun clearCache() = lock.withLock { dao.clearCache() }

    suspend fun splitChunk(id: String, chunkId: String) = withContext(Dispatchers.IO) { lock.withLock {
        db.withTransaction {
            val job = requireNotNull(dao.job(id)); require(job.state in listOf("PARTIAL", "PAUSED", "INTERRUPTED", "WAITING_NETWORK", "PAUSED_BUDGET"))
            db.library().requireImportTarget(job)
            val chunks = dao.chunks(id); val chunk = requireNotNull(chunks.find { it.id == chunkId })
            require(chunk.state != "SUCCESS")
            val texts = lines(chunk); require(texts.size > 1) { "该块已无法按段拆分，请人工审核或重新拆分文件" }
            val midpoint = texts.size / 2
            chunks.filter { it.ordinal > chunk.ordinal }.asReversed().forEach { dao.updateChunk(it.copy(ordinal = it.ordinal + 1)) }
            val left = File(pipeline.directory, "${chunk.id}-left.json")
            val right = File(pipeline.directory, "${chunk.id}-right.json")
            left.writeText(Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(SourceLine.serializer()), texts.take(midpoint)))
            right.writeText(Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(SourceLine.serializer()), texts.drop(midpoint)))
            val split = (chunk.overlapStart + midpoint).coerceIn(chunk.primaryStart, chunk.primaryEnd)
            dao.updateChunk(chunk.copy(primaryEnd = split, textRef = left.name, state = "PENDING", cacheKey = "", lastError = null))
            dao.insertChunk(ImportChunk(jobId = id, ordinal = chunk.ordinal + 1, primaryStart = split, primaryEnd = chunk.primaryEnd,
                overlapStart = split, textRef = right.name))
            dao.updateJob(job.copy(totalChunks = job.totalChunks + 1))
        }
    } }
}
