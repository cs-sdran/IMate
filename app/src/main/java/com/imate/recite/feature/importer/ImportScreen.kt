package com.imate.recite.feature.importer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.data.local.ParseDraft
import com.imate.recite.core.domain.ImportMode
import com.imate.recite.core.data.remote.ParseResult
import com.imate.recite.core.ui.*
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
    var showChunks by rememberSaveable(selected, reviewable) { mutableStateOf(!reviewable) }
    val canImport = !importing && !busy && jobs.none { it.state !in setOf("CONFIRMED", "CANCELLED") }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        if (reviewable) {
            Surface(color = colors.background) {
                Column(Modifier.fillMaxWidth()) {
                    ActionButton("确认入库至 $targetLabel（${drafts.size} 道）", { confirming = true },
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        Icons.Outlined.Check, enabled = drafts.isNotEmpty() && !importing && !busy)
                    HorizontalDivider(color = colors.outlineVariant)
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(Icons.Outlined.UploadFile)
                        Column(Modifier.weight(1f)) {
                            Text("选择导入目标", style = MaterialTheme.typography.titleMedium)
                            Text("PDF / DOCX · 最大 50 MB · PDF 最多 500 页",
                                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                    ImportChoice("通用八股", "分类并提取题目和答案", Icons.AutoMirrored.Outlined.MenuBook, canImport) { chooseFile(ImportMode.GENERAL) }
                    ImportChoice("项目八股", "选择仓库，按原文整理问答", Icons.Outlined.FolderOpen, canImport) { selectingProject = true }
                    projects.find { it.id == preselectedProjectId }?.let { project ->
                        ActionButton("导入至 ${project.name}", { chooseFile(ImportMode.PROJECT, project.id) },
                            Modifier.fillMaxWidth(), Icons.Outlined.UploadFile, canImport)
                    }
                    Text(if (canImport) "先提取原文。需要 AI 解析时，会在发送前请你确认。"
                        else "当前有导入任务。完成或取消后可选择新文件。",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            if (importing) item {
                Panel {
                    Text(if (job?.state == "RUNNING") "DeepSeek 正在解析" else "正在处理资料", style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp))
                    TextButton(vm::pause) { Text("暂停当前处理") }
                }
            }
            if (jobs.isNotEmpty()) item {
                SectionTitle("导入记录")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    jobs.forEach { entry ->
                        val name = documents.find { it.id == entry.documentId }?.originalName ?: importStatus(entry.state).first
                        FilterChip(selected == entry.id, { vm.selectJob(entry.id); selectedDrafts = emptySet() },
                            label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.widthIn(max = 220.dp))
                    }
                }
            }
            job?.let { entry ->
                val projectMode = entry.importMode == ImportMode.PROJECT.name
                val finished = entry.state in setOf("CONFIRMED", "CANCELLED")
                val document = documents.find { it.id == entry.documentId }
                val completed = chunks.count { it.state == "SUCCESS" }
                item {
                    Panel {
                        ImportStatusTag(entry.state)
                        Text(document?.originalName ?: "导入任务", style = MaterialTheme.typography.titleMedium)
                        Text("目标：$targetLabel", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        if (entry.totalChunks > 0) {
                            Text("已处理 $completed / ${entry.totalChunks} 块", style = MaterialTheme.typography.labelMedium)
                            LinearProgressIndicator(progress = { (completed.toFloat() / entry.totalChunks).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp), trackColor = colors.surfaceContainerHighest,
                                gapSize = 0.dp, drawStopIndicator = {})
                        }
                        entry.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.error) }
                        if (entry.diagnostics.isNotBlank()) Text(entry.diagnostics, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        quote?.let { Text("剩余最大预估 $${"%.4f".format(it)} · 单文档预算 $${prefs.budget}",
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                        if (finished && document?.privateFilePath != null) {
                            TextButton({ removeFiles = true }, enabled = !busy) { Text("删除暂存文档") }
                        }
                        if (!finished) {
                            if (entry.state != "REVIEW") ActionButton(if (chunks.isEmpty()) "重新提取" else "开始 / 继续 AI 解析",
                                { if (chunks.isEmpty()) vm.parse(entry.id) else parseRequest = "all" },
                                Modifier.fillMaxWidth(), Icons.Outlined.PlayArrow, enabled = !importing && !busy)
                            if (projectMode && document?.privateFilePath != null) {
                                OutlinedButton({ repairing = true }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small,
                                    enabled = !importing && !busy && entry.state !in setOf("PREPARING", "RUNNING")) { Text("本地重新整理编号问答") }
                            }
                            TextButton({ cancel = true }, enabled = !importing && !busy) { Text("取消任务") }
                        }
                    }
                }
                if (chunks.isNotEmpty()) {
                    item {
                        TextButton({ showChunks = !showChunks }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
                            Text("分块详情 · ${chunks.size} 块", Modifier.weight(1f))
                            Icon(if (showChunks) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                        }
                    }
                    if (showChunks) items(chunks, key = { it.id }) { chunk ->
                        Panel {
                            Text("第 ${chunk.ordinal + 1} 块", style = MaterialTheme.typography.titleMedium)
                            ImportStatusTag(chunk.state)
                            Text("主范围 ${chunk.primaryStart + 1}–${chunk.primaryEnd}", style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant)
                            chunk.lastError?.let { Text(it, color = colors.error) }
                            val warnings = remember(chunk.resultJson) {
                                chunk.resultJson?.let { raw -> runCatching { Json.decodeFromString<ParseResult>(raw).warnings }.getOrNull() }.orEmpty()
                            }
                            if (warnings.isNotEmpty()) Text("块级提示：${warnings.distinct().joinToString("；")}", style = MaterialTheme.typography.bodySmall)
                            if (chunk.state in listOf("FAILED", "INTERRUPTED") && !importing && !finished) {
                                Row(Modifier.horizontalScroll(rememberScrollState())) {
                                    TextButton({ parseRequest = chunk.id }, enabled = !busy) { Text("单块重试") }
                                    TextButton({ vm.splitChunk(entry.id, chunk.id) }, enabled = !busy) { Text("拆分块") }
                                }
                            }
                        }
                    }
                }
                if (reviewable) {
                    val filters = listOf("全部", "低置信", "无答案", "来源异常", "跨块", "疑似重复")
                    val filtered = filters.associateWith { choice ->
                        drafts.filter { draft ->
                            when (choice) {
                                "低置信" -> !DraftQuality.local(draft) && (draft.confidence == null || draft.confidence < 0.7)
                                "无答案" -> draft.answer.isNullOrBlank()
                                "来源异常" -> "SOURCE_UNVERIFIED" in DraftQuality.warnings(draft)
                                "跨块" -> "CROSS_CHUNK" in DraftQuality.warnings(draft)
                                "疑似重复" -> draft.id in duplicateReview.exactIds || draft.id in duplicateReview.similarIds
                                else -> true
                            }
                        }
                    }
                    val visible = filtered[filter].orEmpty()
                    item {
                        SectionTitle("待确认 · ${drafts.size} 道") {
                            TextButton({ edit = null; editing = true }) { Text("新增") }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            filtered.forEach { (name, entries) ->
                                FilterChip(filter == name, { filter = name }, label = { Text("$name ${entries.size}") })
                            }
                        }
                        if (selectedDrafts.size >= 2) TextButton({ merging = true }) { Text("合并选中 ${selectedDrafts.size} 道") }
                    }
                    if (visible.isEmpty()) item {
                        EmptyState(Icons.AutoMirrored.Outlined.FactCheck, if (drafts.isEmpty()) "暂无待确认草稿" else "没有符合筛选的草稿",
                            if (drafts.isEmpty()) "可继续解析或手动新增题目。" else "切换筛选条件查看其他题目。")
                    }
                    items(visible, key = { it.id }) { draft ->
                        Panel {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(draft.id in selectedDrafts, { checked ->
                                    selectedDrafts = if (checked) selectedDrafts + draft.id else selectedDrafts - draft.id
                                })
                                Text(draft.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            }
                            val origin = if (DraftQuality.local(draft)) "本地提取 · 原文已定位" else "置信度 ${draft.confidence?.let { "%.2f".format(it) } ?: "未知"}"
                            Text(if (projectMode) origin else "${draft.categorySuggestion} · $origin",
                                style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            val warnings = DraftQuality.warnings(draft).filterNot { it == DraftQuality.LOCAL_STRUCTURED }.distinct()
                            if (warnings.isNotEmpty()) {
                                Tag(warnings.joinToString(" · ") { warningLabel(it) }, colors.onTertiaryContainer, colors.tertiaryContainer)
                            }
                            Text(draft.answer ?: "缺少答案", maxLines = 4, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            if (draft.id in duplicateReview.exactIds) Text("重复题 · 自动保留一条", color = colors.primary)
                            else if (draft.id in duplicateReview.similarIds) Text("相似题 · 可选审核", color = colors.tertiary)
                            draft.duplicateDecisionJson?.let { Text("重复决策：${Json.decodeFromString<DuplicateDecision>(it).action}") }
                            HorizontalDivider(color = colors.outlineVariant)
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton({ edit = draft; editing = true; vm.findDuplicates(entry.id, draft.title) }) { Text("原文 / 编辑") }
                                TextButton({ splitting = draft }) { Text("拆分") }
                                TextButton({ vm.deleteDraft(entry.id, draft.id) }) { Text("删除", color = colors.error) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (selectingProject) ProjectPickerDialog(vm, { selectingProject = false }) { id -> selectingProject = false; chooseFile(ImportMode.PROJECT, id) }
    if (repairing && job != null) ConfirmDialog("重新整理编号问答", "重新读取原 PDF 并按连续编号和题答排版提取。可识别时替换自动生成的草稿，保留手动编辑和正式题库，本次不调用 DeepSeek。", { repairing = false }, { repairing = false; vm.repairLocal(job.id) }, "本地重新整理")
    if (parseRequest != null && job != null) {
        val scope = if (parseRequest == "all") "尚未成功的分块" else "选中的分块"
        ConfirmDialog("确认 AI 解析", "$scope 如需联网解析，正文会发送至 DeepSeek 并按 API 计费。请确认资料允许传输。",
            { parseRequest = null }, { val request = parseRequest; parseRequest = null; vm.parse(job.id, request?.takeIf { it != "all" }) }, "确认解析")
    }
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

@Composable
private fun ImportChoice(title: String, description: String, icon: ImageVector, enabled: Boolean, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = select, enabled = enabled, shape = MaterialTheme.shapes.small, color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (enabled) colors.primary else colors.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
    }
}

private enum class ImportTone { ACTIVE, SUCCESS, WARNING, ERROR, NEUTRAL }

private fun importStatus(state: String): Pair<String, ImportTone> = when (state) {
    "PREPARING" -> "正在提取原文" to ImportTone.ACTIVE
    "READY" -> "原文已提取 · 待解析" to ImportTone.ACTIVE
    "RUNNING" -> "正在解析" to ImportTone.ACTIVE
    "REVIEW" -> "处理完成 · 待确认" to ImportTone.SUCCESS
    "CONFIRMED" -> "已入库" to ImportTone.SUCCESS
    "SUCCESS" -> "处理成功" to ImportTone.SUCCESS
    "FAILED" -> "处理失败" to ImportTone.ERROR
    "PARTIAL" -> "部分完成" to ImportTone.WARNING
    "PAUSED" -> "处理已暂停" to ImportTone.WARNING
    "PAUSED_BUDGET" -> "预算不足 · 已暂停" to ImportTone.WARNING
    "WAITING_NETWORK" -> "等待网络" to ImportTone.WARNING
    "INTERRUPTED" -> "处理中断" to ImportTone.WARNING
    "CANCELLED" -> "已取消" to ImportTone.NEUTRAL
    else -> "等待处理" to ImportTone.NEUTRAL
}

@Composable
private fun ImportStatusTag(state: String) {
    val colors = MaterialTheme.colorScheme
    val (label, tone) = importStatus(state)
    when (tone) {
        ImportTone.ACTIVE -> Tag(label)
        ImportTone.SUCCESS -> Tag(label, successColor(), successFill())
        ImportTone.WARNING -> Tag(label, colors.onTertiaryContainer, colors.tertiaryContainer)
        ImportTone.ERROR -> Tag(label, colors.onErrorContainer, colors.errorContainer)
        ImportTone.NEUTRAL -> Tag(label, colors.onSurfaceVariant, colors.surfaceVariant)
    }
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
