package com.imate.recite.feature.importer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.data.local.ParseDraft
import com.imate.recite.core.domain.ImportMode
import com.imate.recite.core.data.remote.ParseResult
import com.imate.recite.core.ui.ConfirmDialog
import com.imate.recite.feature.library.ProjectPickerDialog
import com.imate.recite.feature.review.*
import kotlinx.serialization.json.Json

@Composable fun ImportScreen(vm: MainViewModel, preselectedProjectId: String? = null, done: () -> Unit) {
    val jobs by vm.jobs.collectAsStateWithLifecycle(); val selected by vm.selectedJob.collectAsStateWithLifecycle()
    val documents by vm.documents.collectAsStateWithLifecycle(); val duplicateReview by vm.duplicateReview.collectAsStateWithLifecycle()
    val chunkResults by vm.chunks.collectAsStateWithLifecycle(); val draftResults by vm.drafts.collectAsStateWithLifecycle(); val importing by vm.importing.collectAsStateWithLifecycle(); val quote by vm.quote.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val chunks = chunkResults.filter { it.jobId == selected }; val drafts = draftResults.filter { it.jobId == selected }
    val prefs by vm.preferences.collectAsStateWithLifecycle(); val job = jobs.find { it.id == selected }
    val projects by vm.projects.collectAsStateWithLifecycle()
    val targetLabel = if (job?.importMode == ImportMode.PROJECT.name) projects.find { it.id == job.targetBankId }?.name ?: job.targetBankNameSnapshot ?: "项目已删除" else "通用八股"
    val reviewable = job?.state in listOf("REVIEW", "PARTIAL", "PAUSED", "PAUSED_BUDGET", "INTERRUPTED", "WAITING_NETWORK")
    var pendingMode by rememberSaveable { mutableStateOf(ImportMode.GENERAL) }
    var pendingTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var selectingProject by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.stage(uri, pendingMode, pendingTarget)
    }
    fun chooseFile(mode: ImportMode, target: String? = null) {
        pendingMode = mode; pendingTarget = target
        picker.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/msword"))
    }
    var parseRequest by remember { mutableStateOf<String?>(null) }; var confirming by remember { mutableStateOf(false) }; var cancel by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<ParseDraft?>(null) }; var editing by remember { mutableStateOf(false) }; var selectedDrafts by remember { mutableStateOf(setOf<String>()) }; var merging by remember { mutableStateOf(false) }; var splitting by remember { mutableStateOf<ParseDraft?>(null) }
    var filter by rememberSaveable { mutableStateOf("全部") }; var removeFiles by remember { mutableStateOf(false) }
    var repairing by remember { mutableStateOf(false) }
    LaunchedEffect(jobs) { if (selected == null && jobs.isNotEmpty()) vm.selectJob(jobs.first().id) }
    Column(Modifier.fillMaxSize()) {
    if (reviewable) {
        Surface(tonalElevation = 2.dp) {
            Button(
                onClick = { confirming = true },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                enabled = drafts.isNotEmpty() && !importing && !busy
            ) { Text("确认入库至 $targetLabel（${drafts.size} 道）") }
        }
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PDF / DOCX", style = MaterialTheme.typography.headlineSmall); Text("本地提取文本，按块发送 DeepSeek；须经人工审核后才会入库。支持 50 MB、PDF 500 页以内的文本资料。")
            val canImport = !importing && jobs.none { it.state !in listOf("CONFIRMED", "CANCELLED") }
            Button({ chooseFile(ImportMode.GENERAL) }, Modifier.fillMaxWidth(), enabled = canImport) { Text("导入通用八股 · 自动分类") }
            Button({ selectingProject = true }, Modifier.fillMaxWidth(), enabled = canImport) { Text("导入项目八股 · 仅切题") }
            preselectedProjectId?.let { id -> projects.find { it.id == id }?.let { project ->
                OutlinedButton({ chooseFile(ImportMode.PROJECT, id) }, Modifier.fillMaxWidth(), enabled = canImport) { Text("导入至 ${project.name}") }
            } }
        } } }
        if (importing) item { LinearProgressIndicator(Modifier.fillMaxWidth()); OutlinedButton(vm::pause, Modifier.fillMaxWidth()) { Text("暂停当前处理") } }
        if (jobs.isNotEmpty()) item {
            Text("导入记录", style = MaterialTheme.typography.titleLarge); Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                jobs.forEach { entry -> FilterChip(selected == entry.id, { vm.selectJob(entry.id); selectedDrafts = emptySet() }, label = { Text(documents.find { it.id == entry.documentId }?.originalName ?: entry.state) }) }
            }
        }
        job?.let { entry ->
            val projectMode = entry.importMode == ImportMode.PROJECT.name
            item { Text("${documents.find { it.id == entry.documentId }?.originalName.orEmpty()} · ${entry.state}  ·  ${chunks.count { it.state == "SUCCESS" }} / ${entry.totalChunks} 块", style = MaterialTheme.typography.titleMedium); entry.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }; if (entry.diagnostics.isNotBlank()) Text(entry.diagnostics); quote?.let { Text("剩余请求最大预估约 $${"%.4f".format(it)}，单文档预算 $${prefs.budget}") }
                Text("将导入至：$targetLabel", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                if (entry.state in listOf("CONFIRMED", "CANCELLED") && documents.any { it.id == entry.documentId && it.privateFilePath != null }) TextButton({ removeFiles = true }) { Text("删除暂存文档") }
            }
            if (entry.state !in listOf("CONFIRMED", "CANCELLED")) item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ parseRequest = "all" }, enabled = !importing && entry.state != "REVIEW") { Text(if (chunks.isEmpty()) "重新提取" else "开始 / 继续解析") }
                    OutlinedButton({ cancel = true }, enabled = !importing) { Text("取消任务") }
                }
                if (projectMode && documents.any { it.id == entry.documentId && it.privateFilePath != null })
                    OutlinedButton({ repairing = true }, Modifier.fillMaxWidth(), enabled = !importing && entry.state !in listOf("PREPARING", "RUNNING")) { Text("重新整理编号问答（本地）") }
            }
            items(chunks, key = { it.id }) { chunk -> Card { Column(Modifier.padding(12.dp)) { Text("块 ${chunk.ordinal + 1} · ${chunk.state} · 主范围 ${chunk.primaryStart + 1}–${chunk.primaryEnd}"); chunk.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error) }; val blockWarnings = chunk.resultJson?.let { raw -> runCatching { Json.decodeFromString<ParseResult>(raw).warnings }.getOrNull() }.orEmpty(); if (blockWarnings.isNotEmpty()) Text("块级提示：${blockWarnings.distinct().joinToString("；")}", style = MaterialTheme.typography.bodySmall); if (chunk.state in listOf("FAILED", "INTERRUPTED") && !importing && entry.state !in listOf("CONFIRMED", "CANCELLED")) Row { TextButton({ parseRequest = chunk.id }) { Text("单块重试") }; TextButton({ vm.splitChunk(entry.id, chunk.id) }) { Text("拆分块") } } } } }
            if (reviewable) {
                val filtered = listOf("全部", "低置信", "无答案", "来源异常", "跨块", "疑似重复").associateWith { choice -> drafts.filter { draft -> when(choice) { "低置信" -> !DraftQuality.local(draft) && (draft.confidence == null || draft.confidence < 0.7); "无答案" -> draft.answer.isNullOrBlank(); "来源异常" -> "SOURCE_UNVERIFIED" in DraftQuality.warnings(draft); "跨块" -> "CROSS_CHUNK" in DraftQuality.warnings(draft); "疑似重复" -> draft.id in duplicateReview.exactIds || draft.id in duplicateReview.similarIds; else -> true } } }
                val visible = filtered[filter].orEmpty()
                item { Row(verticalAlignment = Alignment.CenterVertically) { Text("待确认 · ${drafts.size} 道", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge); TextButton({ edit = null; editing = true }) { Text("新增") } }; Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { filtered.forEach { (f, entries) -> FilterChip(filter == f, { filter = f }, label = { Text("$f ${entries.size}") }) } }; if (filter != "全部") Text("当前筛选 ${visible.size} 道", style = MaterialTheme.typography.bodySmall); if (selectedDrafts.size >= 2) TextButton({ merging = true }) { Text("合并选中 ${selectedDrafts.size} 道") } }
                items(visible, key = { it.id }) { draft -> Card { Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(draft.id in selectedDrafts, { value -> selectedDrafts = if (value) selectedDrafts + draft.id else selectedDrafts - draft.id }); Text(draft.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium) }
                    Text("${if (projectMode) "" else "${draft.categorySuggestion} · "}${if (DraftQuality.local(draft)) "本地结构提取 · 原文已定位" else "置信度 ${draft.confidence?.let { "%.2f".format(it) } ?: "未知"}"}")
                    val warnings = DraftQuality.warnings(draft).filterNot { it == DraftQuality.LOCAL_STRUCTURED }.distinct()
                    if (warnings.isNotEmpty()) Text(warnings.joinToString(" · ") { warningLabel(it) }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    Text(draft.answer ?: "缺少答案", maxLines = 4)
                    if (draft.id in duplicateReview.exactIds) Text("重复题 · 自动保留一条", color = MaterialTheme.colorScheme.primary)
                    else if (draft.id in duplicateReview.similarIds) Text("相似题 · 可选审核", color = MaterialTheme.colorScheme.tertiary)
                    draft.duplicateDecisionJson?.let { Text("重复决策：${Json.decodeFromString<DuplicateDecision>(it).action}") }
                    Row(Modifier.horizontalScroll(rememberScrollState())) { TextButton({ edit = draft; editing = true; vm.findDuplicates(entry.id, draft.title) }) { Text("原文 / 编辑") }; TextButton({ splitting = draft }) { Text("拆分") }; TextButton({ vm.deleteDraft(entry.id, draft.id) }) { Text("删除") } }
                } } }
            }
        }
    }
    }
    if (selectingProject) ProjectPickerDialog(vm, { selectingProject = false }) { id -> selectingProject = false; chooseFile(ImportMode.PROJECT, id) }
    if (repairing && job != null) ConfirmDialog("重新整理编号问答", "重新读取原 PDF 并按连续编号和题答排版提取。可识别时替换自动生成的草稿，保留手动编辑和正式题库，本次不调用 DeepSeek。", { repairing = false }, { repairing = false; vm.repairLocal(job.id) }, "本地重新整理")
    if (parseRequest != null && job != null) ConfirmDialog("确认解析", "当前块的资料正文会发送至 DeepSeek，并按 API 计费。请确认资料允许传输。", { parseRequest = null }, { val request = parseRequest; parseRequest = null; vm.parse(job.id, request?.takeIf { it != "all" }) }, "确认解析")
    if (cancel && job != null) ConfirmDialog("取消导入", "取消后本任务不再继续，已有正式题库不会受影响。", { cancel = false }, { cancel = false; vm.cancel(job.id) })
    if (confirming && job != null) ConfirmDialog("确认入库", "将审核入库 ${drafts.size} 道草稿，重复题自动保留一条并合并来源。请确认缺答案、来源异常、空块及 ${chunks.count { it.state != "SUCCESS" }} 个未成功块的覆盖范围。", { confirming = false }, { vm.confirm(job, emptyMap()) { confirming = false; done() } }, "确认并备份")
    if (removeFiles && job != null) ConfirmDialog("删除暂存文件", "删除原文件和分块文本，已入库题目的原文摘录仍保留。", { removeFiles = false }, { removeFiles = false; vm.removeDocument(job.id) })
    if (editing && job != null) DraftEditDialog(vm, job.id, edit, if (job.importMode == ImportMode.PROJECT.name) projects.find { it.id == job.targetBankId }?.name ?: job.targetBankNameSnapshot ?: "项目已删除" else null,
        edit?.let { it.id in duplicateReview.exactIds } == true, { editing = false }, { category, title, answer -> vm.editDraft(job.id, edit?.id, category, title, answer) { editing = false } }, { decision -> edit?.let { vm.decideDuplicate(job.id, it.id, decision) } })
    if (merging && job != null) {
        val entries = drafts.filter { it.id in selectedDrafts }; var title by remember { mutableStateOf(entries.firstOrNull()?.title.orEmpty()) }; var answer by remember { mutableStateOf(entries.mapNotNull { it.answer }.distinct().joinToString("\n")) }
        AlertDialog(onDismissRequest = { merging = false }, title = { Text("合并草稿") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { OutlinedTextField(title, { title = it }, label = { Text("保留题目") }); OutlinedTextField(answer, { answer = it }, label = { Text("保留答案") }) } }, confirmButton = { TextButton({ vm.mergeDrafts(job.id, selectedDrafts, title, answer) { merging = false; selectedDrafts = emptySet() } }) { Text("合并") } }, dismissButton = { TextButton({ merging = false }) { Text("取消") } })
    }
    splitting?.let { draft -> if (job != null) {
        var firstTitle by remember { mutableStateOf(draft.title) }; var firstAnswer by remember { mutableStateOf(draft.answer.orEmpty()) }; var title by remember { mutableStateOf("") }; var answer by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { splitting = null }, title = { Text("拆分草稿") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { OutlinedTextField(firstTitle, { firstTitle = it }, label = { Text("第一题") }); OutlinedTextField(firstAnswer, { firstAnswer = it }, label = { Text("第一题答案") }); OutlinedTextField(title, { title = it }, label = { Text("第二题") }); OutlinedTextField(answer, { answer = it }, label = { Text("第二题答案") }) } }, confirmButton = { TextButton({ vm.splitDraft(job.id, draft.id, firstTitle, firstAnswer, title, answer) { splitting = null } }, enabled = title.isNotBlank() && firstTitle.isNotBlank()) { Text("拆分") } }, dismissButton = { TextButton({ splitting = null }) { Text("取消") } })
    } }
}

private fun warningLabel(warning: String): String = when (warning) {
    "LOW_CONFIDENCE" -> "低置信度"
    "NO_ANSWER" -> "缺少答案"
    "SOURCE_UNVERIFIED" -> "来源待核查"
    "CROSS_CHUNK", "CROSS_BLOCK_INCOMPLETE" -> "跨块不完整"
    "INCOMPLETE_ANSWER" -> "答案不完整"
    "TRUNCATED_AT_END" -> "块末截断"
    "POSSIBLE_DUPLICATE" -> "疑似重复"
    "UNEXPECTED_CATEGORY_IGNORED" -> "已忽略模型分类"
    else -> warning
}

@Composable private fun DraftEditDialog(vm: MainViewModel, jobId: String, draft: ParseDraft?, projectTarget: String?, exactDuplicate: Boolean, dismiss: () -> Unit, save: (String?, String, String?) -> Unit, decision: (DuplicateDecision) -> Unit) {
    var category by remember { mutableStateOf(draft?.categorySuggestion ?: "其他") }; var title by remember { mutableStateOf(draft?.title.orEmpty()) }; var answer by remember { mutableStateOf(draft?.answer.orEmpty()) }; val duplicates by vm.duplicateCandidates.collectAsStateWithLifecycle()
    LaunchedEffect(title) { vm.findDuplicates(jobId, title) }
    AlertDialog(onDismissRequest = dismiss, title = { Text("草稿审核") }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (projectTarget == null) OutlinedTextField(category, { category = it }, label = { Text("分类") }) else Text("固定项目仓库：$projectTarget")
        OutlinedTextField(title, { title = it }, label = { Text("题目") }); OutlinedTextField(answer, { answer = it }, label = { Text("答案，可留空") }, minLines = 3)
        draft?.let { old -> Json.decodeFromString<List<ResolvedSource>>(old.anchorsJson).forEach { source -> Text("${source.locator} · ${if (source.verified) "已核验" else "未核验"}", style = MaterialTheme.typography.titleSmall); Text(source.rawExcerpt) }; old.replacementJson?.let { raw ->
            val replacement = Json.decodeFromString<DraftReplacement>(raw)
            Text("重试结果", style = MaterialTheme.typography.titleSmall); Text("${replacement.title}\n${replacement.answer ?: "无答案"}")
            TextButton({ vm.acceptReplacement(old.jobId, old.id, dismiss) }) { Text("采用重试结果") }
        } }
        if (draft != null) { Text("重复处理", style = MaterialTheme.typography.titleSmall); if (exactDuplicate) Text("重复题自动保留已有题，并补充来源和缺失答案。") else Text("相似题可按需审核。")
            TextButton({ decision(DuplicateDecision(DuplicateAction.KEEP)) }) { Text("使用自动去重规则") }; TextButton({ decision(DuplicateDecision(DuplicateAction.SKIP)) }) { Text("跳过当前题") }; duplicates.forEach { q -> Text(q.title); Text(q.answer.orEmpty(), maxLines = 3); Row { TextButton({ decision(DuplicateDecision(DuplicateAction.MERGE_SOURCE, q.id)) }) { Text("合并来源") }; TextButton({ decision(DuplicateDecision(DuplicateAction.UPDATE, q.id)) }) { Text("更新已有") } } } }
    } }, confirmButton = { TextButton({ save(category.takeIf { projectTarget == null }, title, answer) }, enabled = title.isNotBlank()) { Text("保存") } }, dismissButton = { TextButton(dismiss) { Text("关闭") } })
}
