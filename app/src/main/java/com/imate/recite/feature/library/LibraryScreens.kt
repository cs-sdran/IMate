package com.imate.recite.feature.library

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.imate.recite.app.MainViewModel
import com.imate.recite.core.data.local.Category
import com.imate.recite.core.domain.*
import com.imate.recite.core.ui.*

@Composable fun LibraryScreen(vm: MainViewModel, onQuestions: (String?, QuestionStatus?) -> Unit, onStudy: () -> Unit, onAdd: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val total = stats.sumOf { it.total }; val mastered = stats.sumOf { it.mastered }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("通用八股", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text("$mastered / $total 道已背熟", style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { if (total == 0) 0f else mastered.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onStudy, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.PlayArrow, null); Text("开始背诵") }
                        OutlinedButton(onClick = onAdd) { Icon(Icons.Outlined.Add, null); Text("新增") }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple("未开始", stats.sumOf { it.notStarted }, QuestionStatus.NOT_STARTED), Triple("正在背", stats.sumOf { it.learning }, QuestionStatus.LEARNING), Triple("已背熟", mastered, QuestionStatus.MASTERED)).forEach { (label, count, status) ->
                    Card(onClick = { onQuestions(null, status) }, modifier = Modifier.weight(1f)) { Column(Modifier.padding(12.dp)) { Text("$count", style = MaterialTheme.typography.headlineMedium); Text(label, style = MaterialTheme.typography.labelMedium) } }
                }
            }
        }
        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text("知识分类", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f)); TextButton({ onQuestions(null, null) }) { Text("全部通用题") } } }
        items(stats, key = { it.id }) { category ->
            Card(onClick = { onQuestions(category.id, null) }) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(category.name, style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(6.dp)); Text("${category.notStarted} 未开始  ·  ${category.learning} 正在背  ·  ${category.mastered} 已熟", style = MaterialTheme.typography.bodySmall) }
                    Text("${category.total}", style = MaterialTheme.typography.titleLarge); Icon(Icons.Outlined.ChevronRight, null)
                }
            }
        }
    }
}

@Composable fun QuestionListScreen(vm: MainViewModel, onStudy: () -> Unit, onImport: () -> Unit, onEdit: (String?) -> Unit) {
    val filter by vm.filter.collectAsStateWithLifecycle(); val results by vm.questions.collectAsStateWithLifecycle(); val categories by vm.categories.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val project = filter.kind == BankKind.PROJECT
    val questions = if (project) results.filter { it.categoryId == filter.category }
        else results.filter { question -> categories.any { it.id == question.categoryId } && (filter.category == null || question.categoryId == filter.category) }
    var selected by remember { mutableStateOf(setOf<String>()) }; var action by remember { mutableStateOf<String?>(null) }; var target by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(filter.keyword, { vm.filter.value = filter.copy(keyword = it, limit = 100); selected = emptySet() }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text("搜索题目或答案") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (project) {
            Text(projects.find { it.id == filter.category }?.name ?: "项目仓库", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onStudy, Modifier.weight(1f), enabled = projects.any { it.id == filter.category }) { Text("开始背诵") }
                OutlinedButton(onImport, Modifier.weight(1f), enabled = projects.any { it.id == filter.category }) { Text("导入文档") }
            }
        } else CategoryPicker(categories, filter.category, { vm.filter.value = filter.copy(category = it, limit = 100); selected = emptySet() }, all = true)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf<QuestionStatus?>(null) + QuestionStatus.entries).forEach { status -> FilterChip(filter.status == status, { vm.filter.value = filter.copy(status = status, limit = 100); selected = emptySet() }, label = { Text(status?.let { statusLabel(it.name) } ?: "全部") }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (selected.isEmpty()) "已显示 ${questions.size} 道" else "已选 ${selected.size} 道", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton({ selected = if (selected.isEmpty()) questions.map { it.id }.toSet() else emptySet() }) { Text(if (selected.isEmpty()) "全选本页" else "取消选择") }
            IconButton({ onEdit(null) }) { Icon(Icons.Outlined.Add, "新增") }
        }
        if (selected.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
            if (!project) TextButton({ action = "move" }) { Text("改分类") }; TextButton({ action = "reset" }) { Text("重置状态") }; TextButton({ action = "delete" }) { Text("删除") }
        }
        if (questions.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("没有符合条件的题目") }
        else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(questions, key = { it.id }) { q -> Card(onClick = { onEdit(q.id) }) { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(q.id in selected, { checked -> selected = if (checked) selected + q.id else selected - q.id })
                Column(Modifier.weight(1f)) { Text(q.title, maxLines = 3, style = MaterialTheme.typography.titleMedium); Text("${statusLabel(q.status)}${if (!project) " · ${categories.find { it.id == q.categoryId }?.name.orEmpty()}" else ""}${if (q.isFavorite) " · 重点" else ""}${if (q.isFuzzy) " · 模糊" else ""}", style = MaterialTheme.typography.bodySmall) }
                Icon(Icons.Outlined.ChevronRight, null)
            } } }
            if (questions.size >= filter.limit) item { TextButton({ vm.filter.value = filter.copy(limit = filter.limit + 100) }, Modifier.fillMaxWidth()) { Text("加载更多") } }
        }
    }
    if (action == "move") AlertDialog(onDismissRequest = { action = null }, title = { Text("批量改分类") }, text = { CategoryPicker(categories, target, { target = it }) }, confirmButton = { TextButton({ target?.let { vm.bulk(selected, category = it) { selected = emptySet(); action = null } } }, enabled = target != null) { Text("移动") } }, dismissButton = { TextButton({ action = null }) { Text("取消") } })
    else if (action != null) ConfirmDialog(if (action == "delete") "删除题目" else "重置状态", "将对 ${selected.size} 道题执行操作。", { action = null }, { vm.bulk(selected, reset = action == "reset", delete = action == "delete") { selected = emptySet(); action = null } })
}

@Composable fun QuestionEditor(vm: MainViewModel, done: () -> Unit) {
    val id by vm.selectedQuestion.collectAsStateWithLifecycle(); val question by vm.question.collectAsStateWithLifecycle(); val categories by vm.categories.collectAsStateWithLifecycle(); val sources by vm.questionSources.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle(); val projects by vm.projects.collectAsStateWithLifecycle()
    val existing = question?.takeIf { it.id == id }
    var title by rememberSaveable(id, existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var answer by rememberSaveable(id, existing?.id) { mutableStateOf(existing?.answer.orEmpty()) }
    var category by rememberSaveable(id, existing?.id, filter.category) { mutableStateOf(existing?.categoryId ?: filter.category ?: OTHER_ID) }
    var favorite by rememberSaveable(id, existing?.id) { mutableStateOf(existing?.isFavorite ?: false) }; var fuzzy by rememberSaveable(id, existing?.id) { mutableStateOf(existing?.isFuzzy ?: false) }
    var delete by remember { mutableStateOf(false) }
    if (id != null && existing == null) { CircularProgressIndicator(); return }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (existing == null) "新增题目" else statusLabel(existing.status), style = MaterialTheme.typography.titleLarge)
        if (filter.kind == BankKind.PROJECT) Text("项目仓库 · ${projects.find { it.id == filter.category }?.name.orEmpty()}") else CategoryPicker(categories, category, { category = it ?: OTHER_ID })
        OutlinedTextField(title, { title = it }, label = { Text("题目") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(answer, { answer = it }, label = { Text("答案（可留空）") }, modifier = Modifier.fillMaxWidth(), minLines = 6)
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(favorite, { favorite = it }); Text("重点 / 收藏"); Checkbox(fuzzy, { fuzzy = it }); Text("模糊") }
        Button({ vm.saveQuestion(id, category, title, answer, favorite, fuzzy, done) }, Modifier.fillMaxWidth(), enabled = title.isNotBlank()) { Text("保存题目") }
        if (id != null) Row { TextButton({ vm.bulk(setOf(id!!), reset = true) }) { Text("重置学习状态") }; TextButton({ delete = true }) { Text("删除题目") } }
        sources.forEach { source -> Card { Column(Modifier.padding(12.dp)) { Text(source.sourceNameSnapshot, fontWeight = FontWeight.Bold); Text(source.locator); Text(if (source.anchorVerified) "来源已核验" else "来源未核验"); Text(source.rawExcerpt) } } }
    }
    if (delete) ConfirmDialog("删除题目", "删除后该题将从题库和当前背诵队列移除。", { delete = false }, { vm.bulk(setOf(id!!), delete = true, done = done) }, "删除")
}

@Composable fun CategoryScreen(vm: MainViewModel) {
    val categories by vm.categories.collectAsStateWithLifecycle(); var edit by remember { mutableStateOf<Category?>(null) }; var editing by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }; var merging by remember { mutableStateOf<Category?>(null) }; var target by remember { mutableStateOf<String?>(OTHER_ID) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Button({ edit = null; name = ""; editing = true }, Modifier.fillMaxWidth()) { Text("新增分类") } }
        items(categories, key = { it.id }) { c -> Card { Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); if (c.id != OTHER_ID) { TextButton({ edit = c; name = c.name; editing = true }) { Text("重命名") }; TextButton({ merging = c; target = OTHER_ID }) { Text("合并/删除") } } } } }
    }
    if (editing) AlertDialog(onDismissRequest = { editing = false }, title = { Text(if (edit == null) "新增分类" else "重命名") }, text = { OutlinedTextField(name, { name = it }, label = { Text("名称") }) }, confirmButton = { TextButton({ vm.saveCategory(name, edit?.id) { editing = false } }) { Text("保存") } }, dismissButton = { TextButton({ editing = false }) { Text("取消") } })
    merging?.let { c -> AlertDialog(onDismissRequest = { merging = null }, title = { Text("删除或合并 ${c.name}") }, text = { Column { Text("全部题目将移到目标分类，再删除此分类。默认迁至其他。"); CategoryPicker(categories.filter { it.id != c.id }, target, { target = it }) } }, confirmButton = { TextButton({ vm.mergeCategory(c.id, target ?: OTHER_ID) { merging = null } }) { Text("确认迁移") } }, dismissButton = { TextButton({ merging = null }) { Text("取消") } }) }
}

@Composable fun StudyStartScreen(vm: MainViewModel, projectId: String?, done: () -> Unit) {
    val categories by vm.categories.collectAsStateWithLifecycle(); val round by vm.round.collectAsStateWithLifecycle(); val prefs by vm.preferences.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle(); val kind = if (projectId == null) BankKind.GENERAL_CATEGORY else BankKind.PROJECT
    var category by rememberSaveable { mutableStateOf<String?>(null) }; var mode by rememberSaveable { mutableStateOf(prefs.studyMode) }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("选择背诵范围", style = MaterialTheme.typography.headlineSmall)
        if (projectId != null) Text(projects.find { it.id == projectId }?.name ?: "项目已删除", style = MaterialTheme.typography.titleLarge)
        else CategoryPicker(categories, category, { category = it }, all = true, label = "通用分类")
        Text("队列顺序", style = MaterialTheme.typography.titleMedium)
        Row { FilterChip(mode == StudyMode.RANDOM, { mode = StudyMode.RANDOM }, { Text("随机") }); Spacer(Modifier.width(12.dp)); FilterChip(mode == StudyMode.ORDERED, { mode = StudyMode.ORDERED }, { Text("顺序") }) }
        round?.takeIf { it.bankKind == kind && (kind != BankKind.PROJECT || it.categoryId == projectId) }?.let { Card { Column(Modifier.padding(16.dp)) { Text("上次会话 · 已看 ${it.visitedIds.size} 道"); OutlinedButton({ vm.resumeStudy(done) }, Modifier.fillMaxWidth()) { Text("继续上一轮") } } } }
        Button({ vm.start(projectId ?: category, mode, kind, done) }, Modifier.fillMaxWidth(), enabled = projectId == null || projects.any { it.id == projectId }) { Text("开始新一轮") }
    }
}
