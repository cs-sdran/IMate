package com.imate.recite.feature.library

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.data.local.Category
import com.imate.recite.core.domain.*
import com.imate.recite.core.ui.*

@Composable
fun LibraryScreen(vm: MainViewModel, onQuestions: (String?, QuestionStatus?) -> Unit, onStudy: () -> Unit, onAdd: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val total = stats.sumOf { it.total }
    val mastered = stats.sumOf { it.mastered }
    val percent = if (total == 0) 0L else mastered * 100L / total
    val colors = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp)) {
        item {
            Panel {
                SectionTitle("学习进度")
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$mastered", style = MaterialTheme.typography.displaySmall)
                        Text("已背熟 · 共 $total 道", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    Tag("$percent% 掌握", successColor(), successFill())
                }
                MasteryProgress(mastered, total)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    ActionButton("开始背诵", onStudy, Modifier.weight(1f), Icons.Outlined.PlayArrow)
                    OutlinedButton(onAdd, Modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                        Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新增")
                    }
                }
            }
        }
        item {
            val counts = listOf(
                Triple(QuestionStatus.NOT_STARTED, stats.sumOf { it.notStarted }, colors.onSurfaceVariant),
                Triple(QuestionStatus.LEARNING, stats.sumOf { it.learning }, colors.primary),
                Triple(QuestionStatus.MASTERED, mastered, successColor())
            )
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                counts.forEach { (status, count, tint) ->
                    Surface(onClick = { onQuestions(null, status) }, modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.outlineVariant)) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("$count", style = MaterialTheme.typography.titleLarge)
                            Text(statusLabel(status.name), style = MaterialTheme.typography.labelMedium, color = tint)
                        }
                    }
                }
            }
        }
        if (total == 0) item {
            EmptyState(Icons.AutoMirrored.Outlined.MenuBook, "还没有通用题目", "可从导入页选择资料，也可以手动新增题目。")
        }
        item {
            SectionTitle("知识分类", Modifier.padding(top = 14.dp)) {
                TextButton({ onQuestions(null, null) }) { Text("全部题目") }
            }
        }
        items(stats, key = { it.id }) { category ->
            Surface(onClick = { onQuestions(category.id, null) }, color = colors.background) {
                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(categoryIcon(category.name))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(category.name, style = MaterialTheme.typography.titleMedium)
                        Text("已背熟 ${category.mastered} / ${category.total} 道", style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant)
                        if (category.total > 0) MasteryProgress(category.mastered, category.total, Modifier.widthIn(max = 180.dp))
                    }
                    Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

private fun categoryIcon(name: String) = when (normalizeName(name)) {
    "java" -> Icons.Outlined.Code
    "jvm" -> Icons.Outlined.Memory
    "并发" -> Icons.Outlined.Sync
    "mysql" -> Icons.Outlined.Storage
    "redis" -> Icons.Outlined.Bolt
    "计算机网络" -> Icons.Outlined.Language
    "操作系统" -> Icons.Outlined.Terminal
    "数据结构与算法" -> Icons.Outlined.AccountTree
    "spring" -> Icons.Outlined.Layers
    "消息队列" -> Icons.Outlined.Queue
    "系统设计" -> Icons.Outlined.Hub
    else -> Icons.Outlined.FolderOpen
}

@Composable
fun QuestionListScreen(vm: MainViewModel, onStudy: () -> Unit, onImport: () -> Unit, onEdit: (String?) -> Unit) {
    val filter by vm.filter.collectAsStateWithLifecycle()
    val results by vm.questions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val project = filter.kind == BankKind.PROJECT
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val questions = if (project) results.filter { it.categoryId == filter.category }
        else results.filter { it.categoryId in categoryNames && (filter.category == null || it.categoryId == filter.category) }
    var selected by remember(filter.category, filter.kind) { mutableStateOf(setOf<String>()) }
    var action by remember { mutableStateOf<String?>(null) }
    var target by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    val projectExists = projects.any { it.id == filter.category }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (project) item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("开始背诵", onStudy, Modifier.weight(1f), enabled = projectExists)
                OutlinedButton(onImport, Modifier.weight(1f).heightIn(min = 48.dp), enabled = projectExists,
                    shape = MaterialTheme.shapes.small, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) { Text("导入文档") }
            }
        }
        item {
            OutlinedTextField(filter.keyword, { vm.filter.value = filter.copy(keyword = it, limit = 100); selected = emptySet() },
                leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text("搜索题目或答案") },
                trailingIcon = {
                    if (filter.keyword.isNotBlank()) IconButton({ vm.filter.value = filter.copy(keyword = "", limit = 100); selected = emptySet() }) {
                        Icon(Icons.Outlined.Close, "清除搜索")
                    }
                }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small)
        }
        if (!project) item {
            CategoryPicker(categories, filter.category, { vm.filter.value = filter.copy(category = it, limit = 100); selected = emptySet() }, all = true)
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf<QuestionStatus?>(null) + QuestionStatus.entries).forEach { status ->
                    FilterChip(filter.status == status, { vm.filter.value = filter.copy(status = status, limit = 100); selected = emptySet() },
                        label = { Text(status?.let { statusLabel(it.name) } ?: "全部") })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (selected.isEmpty()) "已显示 ${questions.size} 道" else "已选 ${selected.size} 道",
                    Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                TextButton({ selected = if (selected.isEmpty()) questions.map { it.id }.toSet() else emptySet() },
                    enabled = questions.isNotEmpty() || selected.isNotEmpty()) {
                    Text(if (selected.isEmpty()) "全选本页" else "取消选择")
                }
                IconButton({ onEdit(null) }, enabled = !project || projectExists) { Icon(Icons.Outlined.Add, "新增题目") }
            }
            if (selected.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
                if (!project) TextButton({ action = "move" }) { Text("改分类") }
                TextButton({ action = "reset" }) { Text("重置状态") }
                TextButton({ action = "delete" }) { Text("删除", color = colors.error) }
            }
        }
        if (questions.isEmpty()) item {
            EmptyState(Icons.Outlined.Search, "没有符合条件的题目", "试试其他关键词或筛选条件，也可以新增题目。")
        }
        items(questions, key = { it.id }) { question ->
            Surface(shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, colors.outlineVariant)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(question.id in selected, { checked ->
                        selected = if (checked) selected + question.id else selected - question.id
                    })
                    Row(Modifier.weight(1f).clickable(onClickLabel = "编辑题目") { onEdit(question.id) }
                        .padding(top = 12.dp, bottom = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(question.title, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            val details = listOfNotNull(
                                statusLabel(question.status),
                                categoryNames[question.categoryId]?.takeUnless { project },
                                "重点".takeIf { question.isFavorite },
                                "模糊".takeIf { question.isFuzzy }
                            )
                            Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
        if (questions.size >= filter.limit) item {
            TextButton({ vm.filter.value = filter.copy(limit = filter.limit + 100) }, Modifier.fillMaxWidth()) { Text("加载更多") }
        }
    }

    if (action == "move") {
        AlertDialog(onDismissRequest = { action = null }, title = { Text("批量改分类") },
            text = { CategoryPicker(categories, target, { target = it }) },
            confirmButton = {
                TextButton({ target?.let { vm.bulk(selected, category = it) { selected = emptySet(); action = null } } },
                    enabled = target != null) { Text("移动") }
            }, dismissButton = { TextButton({ action = null }) { Text("取消") } })
    } else if (action != null) {
        ConfirmDialog(if (action == "delete") "删除题目" else "重置状态", "将对 ${selected.size} 道题执行操作。",
            { action = null }, { vm.bulk(selected, reset = action == "reset", delete = action == "delete") { selected = emptySet(); action = null } })
    }
}

@Composable
fun QuestionEditor(vm: MainViewModel, done: () -> Unit) {
    val id by vm.selectedQuestion.collectAsStateWithLifecycle()
    val question by vm.question.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val sources by vm.questionSources.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val existing = question?.takeIf { it.id == id }
    var title by rememberSaveable(id, existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var answer by rememberSaveable(id, existing?.id) { mutableStateOf(existing?.answer.orEmpty()) }
    var category by rememberSaveable(id, existing?.id, filter.category) { mutableStateOf(existing?.categoryId ?: filter.category ?: OTHER_ID) }
    var favorite by rememberSaveable(id, existing?.id) { mutableStateOf(existing?.isFavorite ?: false) }
    var fuzzy by rememberSaveable(id, existing?.id) { mutableStateOf(existing?.isFuzzy ?: false) }
    var delete by remember { mutableStateOf(false) }
    if (id != null && existing == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel {
            if (existing == null) Text("新增题目", style = MaterialTheme.typography.titleMedium) else Tag(statusLabel(existing.status))
            if (filter.kind == BankKind.PROJECT) {
                Text("项目仓库 · ${projects.find { it.id == filter.category }?.name.orEmpty()}", style = MaterialTheme.typography.bodyMedium)
            } else CategoryPicker(categories, category, { category = it ?: OTHER_ID })
            OutlinedTextField(title, { title = it }, label = { Text("题目") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            OutlinedTextField(answer, { answer = it }, label = { Text("答案（可留空）") }, modifier = Modifier.fillMaxWidth(), minLines = 5)
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(favorite, { favorite = it })
                Text("重点 / 收藏", Modifier.clickable { favorite = !favorite })
                Checkbox(fuzzy, { fuzzy = it })
                Text("模糊", Modifier.clickable { fuzzy = !fuzzy })
            }
            ActionButton("保存题目", { vm.saveQuestion(id, category, title, answer, favorite, fuzzy, done) },
                Modifier.fillMaxWidth(), enabled = title.isNotBlank() && !busy)
            id?.let { questionId ->
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton({ vm.bulk(setOf(questionId), reset = true) }, enabled = !busy) { Text("重置学习状态") }
                    TextButton({ delete = true }, enabled = !busy) { Text("删除题目", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        if (sources.isNotEmpty()) SectionTitle("题目来源")
        sources.forEach { source ->
            Panel {
                Text(source.sourceNameSnapshot, style = MaterialTheme.typography.titleMedium)
                Text("${source.locator} · ${if (source.anchorVerified) "已核验" else "未核验"}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(source.rawExcerpt, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (delete) id?.let { questionId ->
        ConfirmDialog("删除题目", "删除后该题将从题库和当前背诵队列移除。",
            { delete = false }, { vm.bulk(setOf(questionId), delete = true, done = done) }, "删除")
    }
}

@Composable
fun CategoryScreen(vm: MainViewModel) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<Category?>(null) }
    var editing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var merging by remember { mutableStateOf<Category?>(null) }
    var target by remember { mutableStateOf<String?>(OTHER_ID) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item { ActionButton("新增分类", { edit = null; name = ""; editing = true }, Modifier.fillMaxWidth(), Icons.Outlined.Add) }
        items(categories, key = { it.id }) { category ->
            var menu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(categoryIcon(category.name))
                Text(category.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (category.id != OTHER_ID) Box {
                    IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, "${category.name}的更多操作") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("重命名") }, onClick = { menu = false; edit = category; name = category.name; editing = true })
                        DropdownMenuItem(text = { Text("合并 / 删除") }, onClick = { menu = false; merging = category; target = OTHER_ID })
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
    if (editing) AlertDialog(onDismissRequest = { editing = false }, title = { Text(if (edit == null) "新增分类" else "重命名") },
        text = { OutlinedTextField(name, { name = it }, label = { Text("名称") }, modifier = Modifier.fillMaxWidth(), singleLine = true) },
        confirmButton = { TextButton({ vm.saveCategory(name, edit?.id) { editing = false } }, enabled = name.isNotBlank()) { Text("保存") } },
        dismissButton = { TextButton({ editing = false }) { Text("取消") } })
    merging?.let { category ->
        AlertDialog(onDismissRequest = { merging = null }, title = { Text("删除或合并 ${category.name}") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("全部题目将移到目标分类，再删除此分类。默认迁至其他。")
                CategoryPicker(categories.filter { it.id != category.id }, target, { target = it })
            }
        }, confirmButton = { TextButton({ vm.mergeCategory(category.id, target ?: OTHER_ID) { merging = null } }) { Text("确认迁移") } },
            dismissButton = { TextButton({ merging = null }) { Text("取消") } })
    }
}

@Composable
fun StudyStartScreen(vm: MainViewModel, projectId: String?, done: () -> Unit) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val round by vm.round.collectAsStateWithLifecycle()
    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val kind = if (projectId == null) BankKind.GENERAL_CATEGORY else BankKind.PROJECT
    val project = projects.find { it.id == projectId }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var modeOverride by rememberSaveable { mutableStateOf<StudyMode?>(null) }
    val mode = modeOverride ?: prefs.studyMode
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel {
            Text("背诵范围", style = MaterialTheme.typography.titleMedium)
            if (projectId != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconTile(Icons.Outlined.FolderOpen)
                    Text(project?.name ?: "项目已删除", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                }
            } else CategoryPicker(categories, category, { category = it }, all = true, label = "通用分类")
            Text("队列顺序", style = MaterialTheme.typography.titleMedium)
            SegmentedOptions(StudyMode.entries, mode, { if (it == StudyMode.RANDOM) "随机" else "顺序" }, { modeOverride = it })
            ActionButton("开始新一轮", { vm.start(projectId ?: category, mode, kind, done) }, Modifier.fillMaxWidth(),
                Icons.Outlined.PlayArrow, enabled = !busy && (projectId == null || project != null))
        }
        round?.takeIf { it.bankKind == kind && (kind != BankKind.PROJECT || it.categoryId == projectId) }?.let { last ->
            Panel {
                Text("上次会话", style = MaterialTheme.typography.titleMedium)
                Text("已看 ${last.visitedIds.size} 道 · 已背熟 ${last.masteredIds.size} 道", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton({ vm.resumeStudy(done) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, enabled = !busy) {
                    Text("继续上一轮")
                }
            }
        }
    }
}
